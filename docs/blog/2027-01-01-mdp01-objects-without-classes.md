---
layout: post
title: "Objects Without Classes"
date: 2027-01-01
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [ir, interpreter, script-classes, irinstance, lambda, proxy, methodhandle, varargs]
series: issue-820-ir-interpreted-mode
---

# Objects Without Classes

The IR interpreted mode can evaluate expressions and statements, but until today it couldn't create script-defined objects. When a MVEL expression says `class P { int x = 3; }` and then `new P()`, the transpiler generates a real Java class and the bytecode compiler loads it. The interpreter has no such luxury — there's no classloader, no bytecode. The class exists only as `Ir.ClassDef`, a data structure describing fields and methods.

The problem showed up as 96 failures in `DeclaredTypeTest` alone, all with the same root cause: `Cannot resolve: org/mvel3/GeneratorEvaluator__$1P`. The IR walker tried to resolve script class names through `Class.forName()` and hit a wall.

## The IrInstance approach

The fix is straightforward in concept: when `Ir.New` names a class that exists in the IR's class registry rather than on the classpath, create a lightweight stand-in object instead of a real JVM instance.

![IR dispatch before and after IrInstance](images/2027-01-01-mdp01-ir-dispatch.svg)

`IrInstance` wraps an `Ir.ClassDef` and stores field values in a `Map<String, Object>` keyed by `owner.name` — the declaring class name plus the field name. The composite key matters because Java allows field hiding: when `B extends A`, both can declare `int v`, and `A.v` and `B.v` are separate storage locations. A flat name-only map would collapse them.

![IrInstance anatomy](images/2027-01-01-mdp01-irinstance-anatomy.svg)

Construction follows the same pattern as the JVM: create the instance, find the `<init>` method in the ClassDef, allocate a frame with `this` at slot 0, and execute the constructor body through the walker. The constructor body is already fully expanded by the IrBuilder — field initializers, instance initializer blocks, and the explicit constructor body are all baked in.

## Where it gets interesting: dispatch

Three kinds of calls touch IrInstance:

**Virtual calls** (`invokevirtual`) start from the runtime type and walk up the class hierarchy. When `A a = new B()` and both are script classes, calling `a.g()` must find B's override, not A's method. The walker checks `instance.classDef()` first, then follows `superName` through the class registry.

**Special calls** (`invokespecial`) — `super.get()`, `this()` chains, constructor delegation — use static dispatch on the declaring class. I initially dispatched all calls on IrInstance through virtual lookup, which caused `super.get()` to recurse infinitely back into the overriding method. The fix: check `call.kind == SPECIAL` and look up the method directly on `call.owner`.

**Super constructors** need careful handling at the boundary. When a script class extends another script class, `super()` finds the parent's constructor in the class registry and runs it on the same IrInstance. When it extends `java/lang/Object`, the call is a no-op — Object's constructor does nothing that an IrInstance needs.

## Static members and class initialization

Script classes can have static fields and methods. Since there's no real `Class` object to hold static state, `IrRuntime` gained a `staticFields` map and an `initializedClasses` set. The first time a script class is used — via `new`, a static field access, or a static method call — `ensureClassInitialized` runs the `<clinit>` body if one exists.

The tricky part: child executors (spawned for method calls) need to share static state with the parent. Copying the map would mean static field writes in a constructor wouldn't be visible to the caller. Instead, `shareStaticState` aliases the same map and set objects, so mutations propagate.

## Default values

A subtle bug surfaced with `class P { int x; } P p = new P(); p.x += 5;`. The `+=` reads `p.x` before writing it. Since IrInstance uses a HashMap, an uninitialized field returned `null` instead of `0`, producing a NullPointerException in the binary op.

The fix: IrInstance's constructor walks the class hierarchy and pre-populates every non-static field with its JVM default value (`0` for int, `null` for references, etc.). This happens before the IR constructor body runs, matching JVM semantics where fields are zero-initialized before `<init>` executes.

## Lambdas without LambdaMetafactory

The next gap was `Ir.Dynamic` — the IR representation of `invokedynamic`, which covers lambdas and method references. In compiled Java, `LambdaMetafactory.metafactory()` generates a class at runtime that implements the SAM interface. The IR walker has no class generation.

![Lambda proxy dispatch](images/2027-01-01-mdp01-lambda-proxy.svg)

The approach: `java.lang.reflect.Proxy`. When the walker encounters an `Ir.Dynamic` node whose bootstrap is `LambdaMetafactory`, it creates a JDK Proxy implementing the target SAM interface. The Proxy's `InvocationHandler` finds the synthetic method that the IrBuilder stored as a `MethodDef` — named `lambda$eval$0` or similar — and executes it through the same walker machinery. Captured values from the enclosing scope are evaluated once at proxy creation time and wired into the invocation arguments.

The interesting part is how mutable captures work. Java demands effectively-final captures, but MVEL doesn't. The IrBuilder handles this by boxing the mutable variable into a single-element array — `boolean[] holder = {false}`. The lambda captures the array reference (which is effectively final), and mutations go through `holder[0]`. Both the enclosing scope and the lambda body share the same array object, so writes in one are visible in the other.

This worked immediately for external method references too — `b::f`, `String::length`, `ArrayList::new`. The Handle's tag tells the walker whether it's static, virtual, or a constructor reference, and the Proxy delegates through a resolved `MethodHandle`.

## The varargs trap

The lambda work exposed a bug that had been silently corrupting list operations. `List<A> as = [new B()]; return as.get(0).v` was returning the entire backing `Object[]` instead of the first element.

The root cause: `MethodHandles.lookup().unreflect(method)` preserves the method's varargs flag. For `Arrays.asList(Object...)`, the returned handle is a `VarargsCollector`. When `invokeWithArguments` receives the pre-constructed `Object[]` that the IR already built at the call site, the collector wraps it in *another* `Object[]`. The list ends up containing a single element — the inner array — instead of the array's contents.

The fix is one line: `handle.asFixedArity()` before caching. The IrBuilder has already constructed the varargs array explicitly, matching what `javac` emits. The handle should treat its argument as a plain parameter, not re-collect it.

This wasn't visible until the lambda work because previously, `Ir.Dynamic` threw `UnsupportedOperationException` and the old interpreter handled these expressions through a completely different code path. Once the walker started executing the full IR for lambda-containing expressions, it had to get list operations right — and didn't.

## Results

The TCK failure count dropped from roughly 205 to 104 across two sessions. DeclaredTypeTest went from 96 errors to 8. ScriptClassTest dropped from 16 to 6. JavaRulesTest from 10 to 4 — all the mutable-capture lambda tests now pass in all three modes.

The 44 TraitTest failures remain the biggest block — traits use `TraitProxy` which passes ASM `Type` objects where `Class<?>` is expected. That's a systemic mismatch in how the trait infrastructure integrates with the IR walker, worth a dedicated session.

The gap that interests me most now is the type representation boundary. The JVM represents `boolean` and `char` as `int` everywhere in bytecode. The IR faithfully follows this convention. But `java.lang.reflect.Array.set(boolean[], 0, Integer)` throws `IllegalArgumentException` — the reflection API doesn't do the narrowing that bytecode instructions handle silently. I patched this for array operations, but the same coercion is missing in `evalCast` and comparison paths. Ten failures trace to this single mismatch between the IR's int-flavoured world and Java's typed reflection API.

## Closing the last gaps

Five subsequent sessions ground the failure count to zero. The TraitTest block fell once `IrRuntime.resolveType()` learned to distinguish ASM `Type` objects that name real classes from those naming script types — real classes get resolved to `Class<?>` for the reflection API, while script types keep the `Type` so that enum `valueOf` interception still works. The `__metaModel` evaluator field followed the same wiring pattern as `__operators`: passed from `InterpretedEvaluator.irEval()` into the IR walker's field store.

The hardest stretch was script enums. `IrInstance.equals()` and `hashCode()` had to key on class-name-plus-constant-name for identity semantics, and `EnumMap` — which relies on `Enum.ordinal()` — needed interception with a `TreeMap` sorted by ordinal. Enum instantiation outside `<clinit>` got a guard via a shared `boolean[]` reference threaded through `shareStaticState`.

Checked exceptions needed `CheckedExceptionWrapper` to preserve the original exception type through the IR walker's `RuntimeException` wrapping, so that `catch (IOException e)` handlers match correctly. Float comparison semantics needed primitive operators instead of `Double.compare` for correct NaN propagation and ±0.0 equality.

Final count: 7,870 TCK tests, zero IR interpreter failures. The five remaining test failures are all in the bytecode backend (`IrBuilder`), not the walker — two genuine IrBuilder gaps (anonymous class `ObjectCreationExpr` and `DrlNameExpr` in generic lambdas, filed as #839), three stale test expectations where the backend got better than the tests expected.
