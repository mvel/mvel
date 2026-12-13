---
layout: post
title: "Three Gaps, One Pass"
date: 2026-12-13
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [transpiler, printer, arrays, tuples, correctness]
---

# Three Gaps, One Pass

Three small issues today, each touching a different part of the transpiler pipeline. Individually unremarkable. Together they represent the kind of work that separates "it works on happy paths" from "it works."

## The Printer Lied About Precedence

JavaParser's pretty printer has never been precedence-aware for ternary expressions. When a `ConditionalExpr` appears as an operand of a `BinaryExpr`, the printer omits parentheses. The generated code re-parses with wrong precedence — javac silently accepts it, but the semantics change.

The elvis lowering in MVEL3 (`a?.b` becoming `a != null ? a.b : null`) produces exactly this pattern. Chained null-safe access like `a?.b?.c` nests ternaries inside binary comparisons. We'd been working around it by wrapping the inner `ConditionalExpr` in an explicit `EnclosedExpr` node — forcing parentheses into the AST rather than trusting the printer to emit them.

The fix went into javaparser-mvel itself: `DefaultPrettyPrinterVisitor.visit(ConditionalExpr)` now checks its parent node. If the parent is a `BinaryExpr`, `UnaryExpr`, `CastExpr`, or `InstanceOfExpr`, it emits parentheses. Both printer implementations got the same treatment. With the printer handling precedence correctly, the `EnclosedExpr` workaround in `wrapNullSafeInternal` could be removed — three lines deleted, and the generated code is cleaner for it.

## Object Arrays Get Collection Methods

Primitive array collection methods have been in since #623 — `int[].filter(x -> x > 3)` rewrites to `Arrays.stream(a).filter(x -> x > 3).toArray()`. The rewriter checks `componentType.isPrimitive()` and dispatches to `PrimitiveArrayMethodRewriter`. Object arrays fell through that guard and hit an `asReferenceType()` call that crashed.

`ObjectArrayMethodRewriter` mirrors the primitive rewriter for reference arrays. The interesting difference is `toArray()`: primitive streams have a parameterless `toArray()` that returns the right type, but `Stream<T>.toArray()` returns `Object[]`. To preserve the component type, the rewriter emits `toArray(String[]::new)` — a typed array constructor reference built from the resolved component type.

![Object array method dispatch flow](images/2026-12-13-mdp04-object-array-dispatch.svg)

Chaining required care. Both primitive and object streams start from the same `Arrays.stream()` root, so the primitive rewriter's `isStreamExpression` matches object streams too. The fix: check object streams first in the dispatch, since they're more specific — object stream terminals have `toArray(arg)` with an argument, primitive ones have bare `toArray()`.

Methods supported: `filter`, `sorted`, `distinct` (type-preserving, return `T[]`), `count`, `reduce`, `forEach`, `anyMatch`, `allMatch`, `noneMatch` (terminals), and `min`/`max` (inject `Comparator.naturalOrder()` when no comparator argument is given). `map` is intentionally excluded — the return type depends on the lambda body, and inferring that is a separate problem.

## Tuples Learn Their Own Types

When a tuple has an explicit type annotation — `(String, Integer) pair = ("Alice", 42)` — the transpiler builds the signature key from the declared type arguments and passes it to `Tuple2.of()`. But `var pair = ("Alice", 42)` or bare `return ("Alice", 42)` got an empty key, because the post-pass that injects keys only triggers on declared `Tuple[2-8]` types with type arguments.

The interpreter doesn't have this problem. It evaluates the components, calls `getClass()` on each, and builds the key dynamically. The compiled path should do the same at transpile time — the information is right there in the literal expressions.

![Tuple signature key inference before and after](images/2026-12-13-mdp04-tuple-key-inference.svg)

The fix infers types directly from the AST nodes: `StringLiteralExpr` maps to `String`, `IntegerLiteralExpr` to `Integer`, `BooleanLiteralExpr` to `Boolean`, and so on. Primitives are boxed to match the runtime key format. For non-literal expressions, `calculateResolvedType()` is attempted with a fallback to no key. The inference runs inside `rewriteTupleExpr` itself, so it works in every context — variable declarations, return statements, method arguments — not just the variable-declaration post-pass.

The post-pass still runs for explicit type annotations and overrides the inferred key with the declared one. Declared types are more authoritative — `(Number, Number) pair = (42, 3.14)` should key as `(Number, Number)`, not `(Integer, Double)`.
