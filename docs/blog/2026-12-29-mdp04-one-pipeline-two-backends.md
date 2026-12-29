---
layout: post
title: "One Pipeline, Two Backends"
date: 2026-12-29
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [ir, interpreter, compiler-backend, architecture]
series: issue-763-ir-based-interpreter
---

# One Pipeline, Two Backends

*Continues from [The Printer Closes the Loop](2026-12-29-mdp03-the-printer-closes-the-loop.md).*

The previous session gave the transpile backend its own IR consumer (IrPrinter). The file-level interpreter already had one (IrMethodExecutor). But expression-level evaluation — the `MVEL.eval()` path that most users hit — was still walking ANTLR parse trees directly via `Mvel3InterpreterVisitor`, bypassing the transpiler entirely.

That bypass was the original sin. The compiled path ran expressions through the transpiler (type coercion, overload resolution, MVEL-specific rewriting) then compiled the result with javac. The interpreted path skipped all of that and walked the raw ANTLR tree with its own visitor. Two front-end pipelines, two sets of bugs, two sets of capabilities.

The fix is structural: route interpreted expressions through the same transpiler pipeline that compiled expressions use, then diverge only at the backend.

![Before and after: expression evaluation paths](images/2026-12-29-pipeline-convergence.svg)

## How it works

`MVELBuilder.buildInterpretedEvaluator()` used to construct an `InterpretedEvaluator` that parsed the expression to an ANTLR tree, built an `EvalContext`, and called `Mvel3InterpreterVisitor.evaluate()`. Now it calls `build()` to create `CompilerParameters` (the same object the compiled path uses), runs `MVELCompiler.transpileToCompilationUnit()` to get a fully rewritten CompilationUnit, then hands it to `IrExpressionEvaluator.from()`.

`IrExpressionEvaluator` sets up a `ClassHierarchy`, injects a `JavaSymbolSolver`, builds IR via `IrBuilder`, registers all classes with `IrClassRegistry`, and finds the `eval` method in the IR. When `eval(context)` is called at runtime, it creates an `IrFrame` with the stub instance and context, and executes the method body via `IrMethodExecutor`.

![IrExpressionEvaluator runtime dispatch](images/2026-12-29-ir-expression-dispatch.svg)

The generated evaluator class has variable extraction baked into its eval method body — `map.get("x")` calls for MAP context, `list.get(i)` for LIST, getter calls for POJO. The IrMethodExecutor walks these as `Ir.Call` nodes, dispatching to `MethodHandleCache` for external calls. No special variable-passing logic needed.

## Five bugs found by running the TCK

The migration surfaced five interpreter gaps, all in existing IR components:

**Static field getters.** `MethodHandleCache.lookupGetter()` used `findGetter()` for all fields. Static fields like `MathContext.DECIMAL128` or `DayOfWeek.MONDAY` need `findStaticGetter()`. The fix tries static first, then instance, then falls back to `unreflectGetter`.

**Class literals as ASM Types.** IrBuilder stores class literals (`Foo.class`) as ASM `Type` objects in `Ir.Const`. The old `IrMethodExecutor` returned these raw — fine for bytecode where LDC resolves them, wrong for the interpreter where the caller expects `java.lang.Class`. The fix converts `Type` to `Class` via `classForType()` at eval time.

**Integer in boolean context.** The IR's `And`/`Or`/`Not`/`If`/`Loop` nodes cast their conditions to `Boolean`. But some IR expressions produce `Integer` (0 or 1) for boolean results — from comparison operations, casts, or how IrBuilder represents certain patterns. Added `toBool()` that handles `Boolean`, `Integer`, `Number`, and null.

**Inner class resolution.** When an expression declares classes inside its body (`class A { int v = 1; }; return new A().v`), IrBuilder generates them and IrClassRegistry registers them. But `classForType()` and `cast()` used `Class.forName()` with the system classLoader, which doesn't see stub-loaded classes. Added dispatch-aware overloads that fall back to the registry.

**Interpreted field access.** `IrClassRegistry.getField()` used `receiver.getClass().getField()` for interpreted classes. Fields on stub classes are generated with package-private access, so `getField()` misses them. Changed to `getDeclaredField()` with `setAccessible(true)`.

## What's left

The two remaining gaps are pre-existing IR limitations, not expression-level issues:

**Ir.Dynamic (invokedynamic)** — lambdas and method references. The old interpreter handled these via `InterpretedLambda` and `InterpretedMethodReference`, which walked ANTLR trees to simulate functional interfaces. The IR path needs its own implementation. This affects ~30 TCK tests.

**IrBuilder unsupported constructs** — some switch-on-Object patterns, certain conditional expressions, and a few field access patterns that IrBuilder can't resolve. These affect ~7 tests and need IrBuilder improvements.

The old `InterpretedEvaluator` and `Mvel3InterpreterVisitor` still exist in the codebase. Task 9 deletes them — but only after Ir.Dynamic support closes the lambda gap.
