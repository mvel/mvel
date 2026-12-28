---
layout: post
title: "Interpreting .mvel Files — The Sandboxing Backend"
date: 2026-12-28
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [interpreter, file-mode, classfilter, sandboxing]
---

# Interpreting .mvel Files — The Sandboxing Backend

Stage 3 of the file-mode design is the one I've been thinking about since the architecture was first drawn. The compiled backend transpiles `.mvel` files to Java, runs them through javac, and loads bytecode. The interpreted backend walks the AST directly with ClassFilter enforcement at every entry point. Same language, same front-end, different trust model.

The compiled path is the production workhorse. The interpreted path exists for one scenario: running LLM-generated MVEL code where you don't want the generated code calling `Runtime.exec()` or reaching into the classloader. ClassFilter provides defense-in-depth — not a security sandbox, but enough to catch accidental misuse of restricted APIs.

## The reuse insight

The original spec called for `MvelFileInterpreter` as a new class, separate from the expression-mode interpreter. That was right at the class level but wrong at the machinery level. `InterpretedClass` — the existing infrastructure for local class declarations in expression-mode scripts — already does the hard work. It generates real JVM classes via ASM where every method body delegates back to `Mvel3InterpreterVisitor`. Constructors, field access, method dispatch, inheritance, records, generics — all handled.

What it didn't handle was packages. `InterpretedClass` names everything `org.mvel3.script42.Calculator`. For file-mode, that needs to be `com.example.Calculator`. The fix was straightforward: new constructors that accept a package name and use it for the internal name instead of the synthetic counter.

## The forward reference problem

Cross-file references exposed the real design challenge. When `Warehouse.mvel` has a method returning `StockReport`, and `StockReport.mvel` hasn't been defined yet, `InterpretedClass` tries to resolve the type eagerly during bytecode generation. That fails.

The solution is two-phase processing. Phase 1 parses all files and registers forward declarations — simple name-to-internal-name mappings. Phase 2 creates the actual `InterpretedClass` instances. When `typeOf()` encounters `StockReport` during bytecode generation, it checks forward declarations first and gets the correct ASM type descriptor without needing the actual `Class<?>` to exist yet.

![MvelFileInterpreter two-phase architecture](images/mvel-file-interpreter-architecture.svg)

A `ProjectClassLoader` accumulates class definitions as they're created. Each `InterpretedClass` already adds the scope's ClassLoader to its own delegation chain, so the first class defined can reference the second at runtime — the JVM resolves class references lazily, and by the time any method body actually runs, all classes are registered.

This handles non-circular cross-file references cleanly. Circular field references — where `ServiceA` has a `ServiceB` field and `ServiceB` has a `ServiceA` field — still fail because the JVM eagerly resolves field types during `Class.getDeclaredFields0()`. The compiled backend handles this naturally because all classes are compiled and loaded in one batch. The interpreter creates them sequentially. Fixing this needs an `InterpretedClass` lifecycle split to separate bytecode generation from class definition — filed as #759 for a follow-up.

## ClassFilter enforcement — less work than expected

I expected to need new enforcement code for file-mode. `EvalContext.checkMember()` already enforces ClassFilter on method calls and property access across eight call sites in `Mvel3InterpreterVisitor`. `EvalContext.resolveClass()` already checks ClassFilter on class resolution, covering instantiation and imports. The three enforcement points the spec required — method calls, instantiation, imports — were already covered by the expression-mode infrastructure.

The only gap the code review surfaced: file-level `import` declarations are collected but not wired through `resolveClass()`, so import-time ClassFilter enforcement doesn't fire. Runtime enforcement still catches restricted access when the import is actually used, so this is defense-in-depth only. Filed as #760.

## Parity

Both backends now produce identical results for the same `.mvel` input — parameterised tests run every test project through `TranspileBackend` and `MvelFileInterpreter`, asserting the same return values. `Calculator.add(3, 7)` returns `10` whether the method body was compiled by javac or walked by `Mvel3InterpreterVisitor`.

This matters because mode selection becomes a deployment decision, not a correctness decision. Compiled for production throughput. Interpreted for sandboxed LLM execution. Same language, same semantics, different trust envelope.
