---
layout: post
title: "Closing the Fallback Gaps"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [bytecode, irbuilder, enum, switch, tri-mode, constants, interfaces]
series: issue-805-close-irbuilder-fallback-gaps
---

# Closing the Fallback Gaps

The tri-mode TCK surfaced 15 constructs that IrBuilder can't compile — where the bytecode backend catches `UnsupportedConstructException` and falls back to javac. Two sessions on this branch brought that down to five.

The first thing I had to do was land 119 commits from `issue-500-mvel-repl` onto main. That branch had accumulated the REPL, the tri-mode TCK, bytecode record support, sealed types, and a CVE fix across months of work. Without it on main, the new branch couldn't even see the errors it was meant to fix. Squash-merged, resolved five conflicts, stamped the branch.

## The Enum Surprise

Four of the fifteen failures were enum declarations in methods. IrBuilder had `localEnumImpl()` fully written — the scaffolding, the constant fields, the synthetic constructor, the `Enums.addSynthetics` call — but the method above it, `localEnum()`, threw before reaching any of that code.

The comment said: *"ClassManager cannot load a local enum class by the name the evaluator references it (the evaluator uses `$EnumName` but javac/nameClasses uses `$1EnumName`)."*

That was no longer true. `nameClasses` already assigns the `$1EnumName` pattern for local enums, and `declareClass` reads it back via `getData(NAME_OF_CLASS)`. The naming mismatch had been fixed in a later commit, but nobody re-enabled the method.

The dead code wasn't quite right either. It rejected enums with constructor arguments, enums with constant-specific bodies, and enums that captured local variables — none of which the top-level `buildEnum` restricts. And it called `Enums.addSynthetics` instead of `buildEnumClinit`, which meant it couldn't generate the `<clinit>` for enums with arguments or class bodies.

![Local enum compilation pipeline](images/irbuilder-enum-pipeline.svg)

The rewrite follows `buildEnum`'s pattern: `declareClass` for naming, manual context management so `buildEnumClinit` runs while `cls` points at the enum class, `ACC_ABSTRACT` when constants have bodies. One thing that caught me: `build()` saves and restores the class context in a try/finally. If you call `buildEnumClinit` after `build()` returns, `cls` has already been restored to the outer evaluator class, and the clinit ends up on the wrong class. The `<clinit>` has to be built inside the enum's context window.

Three smaller fixes fell out of the enum work. `getEnumConstants()` returns null for script-defined enum types that haven't been loaded yet — the switch statement builder was calling `Arrays.stream()` on that null. Interface fields need `public static final` even when the source omits the keywords — `ClassRules.modifiers()` was returning 0x0 for implicit modifiers. And `default` as a method modifier needs to be skipped like `sealed` and `non-sealed` — it has no JVM access flag.

## Switch Expression Widening

The last fix was switch expressions with mixed types. `var grade = switch (onHand) { case 5 -> 'm'; default -> 0; }` — char and int in the same switch. The common type calculator only knew about int, long, float, and double. Adding char was straightforward, but the semantics are subtle: when an int constant fits in a char, the common type stays char. When it doesn't, it widens to int. And for `var stock = switch (x) { case 5 -> 1; default -> "none"; }` — int and String — the common type is Object with boxing.

## Reading Constants from Class Files

The ternary narrowing gap turned out to be about information the IrBuilder already had — just not from external classes. When javac sees `5 > 3 ? Desk.WIDTH : 'a'`, it knows `WIDTH` is 98 (a compile-time constant), knows 98 fits in a char, and narrows the result type to char. IrBuilder could already do this for script-defined constants through `findConstants`, but for external classes like `Desk` or `Character`, it only knew the field *might* be a constant — not its value. So `numericWithConstant` threw.

The fix reads the ConstantValue attribute straight from the class file. Every `static final` field that's a compile-time constant has this attribute in the bytecode — it's how javac communicates constant values across compilation units. The interpreter's `Constants` class was already doing exactly this. I added `resolveExternalConstants` to IrBuilder: on first access to any field of an external class, it reads all ConstantValue entries via ASM ClassReader, populates `fieldConstants`, and marks the class in `withKnownConstants`. After that, `mayBeConstant` returns false for non-constant finals — the right answer, not a guess.

One wrinkle: ASM rejects class files from newer JDKs than it supports. The JDK's own classes (like `Character`) might have a version ASM hasn't seen. But the ConstantValue attribute hasn't changed format since Java 1.0 — the bytes are the same, only the version header differs. `patchClassFileVersion` caps the version to V21 before reading, same trick the interpreter uses.

## Interfaces and the isInterface Flag

A test with generic interfaces and default methods — `Rule<T>` with a `not()` that returns a lambda — produced an `IncompatibleClassChangeError` about `CONSTANT_MethodRef` versus `CONSTANT_InterfaceMethodRef`. The JVM is strict about this: when a method handle points to a method on an interface, the constant pool entry must use the interface variant.

Three places in IrBuilder create `Handle` objects with `cls.name` as the owner: lambda bodies, array-creation method references, and method-reference forwarding stubs. All three hardcoded `isInterface = false`. When `cls` is a script-defined interface, all three are wrong.

The fix checks `(cls.access & ACC_INTERFACE) != 0` and passes it through. But fixing the Handle wasn't enough — the lambda body called `allows(value)` on `this`, which is the `Rule` interface. The call used `INVOKEVIRTUAL`, which the JVM rejects for interface receivers. The same `onThis` branch in the method call builder also hardcoded `Ir.CallKind.VIRTUAL` and `false` for `ownerIsInterface`. Now it checks the access flags of the ClassContext's definition.

## Teaching IrBuilder About Local Types

The deepest gap was symbol resolution. When a script defines `interface Greeter { ... }` and then writes `Greeter.of("Ann")` or `Greeter.END`, the symbol solver can't resolve `Greeter` — it only knows about classes on the classpath. IrBuilder already tracked local types through `classNamedInMethod` (using `scope.classes` in the method context), but the method call and field access paths never consulted it.

For method calls, the fix was in `namedClass`, which resolves a scope expression to a `Class<?>` for `callBySignature`. It already tried `classNamed(text)` to load the class by name from the hierarchy — but script-defined types have internal names like `GeneratorEvaluator___0$1Greeter`, not `Greeter`. Adding a fallback to `classNamedInMethod` connects the simple name to the stub.

For field access, there was a complication. The solver sometimes *does* resolve `Greeter.END` — to some field declaration — but gets the flags wrong. The resolved declaration claims the field isn't static, so IrBuilder takes the non-static branch and tries to evaluate `Greeter` as a scope expression, which fails. The fix wraps the solver's resolution in a try-catch: if it throws for a scope that matches a local class, the local class lookup takes over and resolves the field via reflection on the stub.

![IrBuilder name resolution for local types](images/irbuilder-local-type-resolution.svg)

## What Remains

![IrBuilder gap progress](images/irbuilder-gap-progress.svg)

Five errors remain. The constant narrowing and symbol resolution gaps that looked deepest are mostly closed — the remaining five are genuinely distinct features.

Inner class qualified access (`Account.Card` as a type, `Account.this` as a receiver) needs `classNamedInMethod` wired into the type resolution path, not just the expression path. Generic type parameters (`new T<X>()`, resolving `a.v` through bounds) need deeper solver integration. Pattern matching in switch (`case A a -> a.v`) needs IR support for type test patterns. Lambda argument type inference (overload resolution when a lambda produces an argument of unknown type) is a solver limitation.

Each is bounded. None has the cross-cutting character of the symbol resolution problem that's now mostly handled.
