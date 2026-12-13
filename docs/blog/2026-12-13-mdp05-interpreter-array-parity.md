---
layout: post
title: "Closing the Interpreter's Array Gaps"
date: 2026-12-13
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [interpreter, arrays, parity, collection-methods]
---

# Closing the Interpreter's Array Gaps

The array type syntax from #622 — `[int] x = [1, 2, 3]` and `var[] x = [1, 2, 3]` — landed in the transpiler weeks ago. The interpreter had no idea what to do with any of it. The `mvelArrayType` visitor didn't exist, `var[]` was silently ignored, and collection methods like `.filter()` on arrays threw because `MethodInvoker` can't find `filter` on `int[]`. Four issues, all touching `Mvel3InterpreterVisitor`, all in the same afternoon.

## Types First, Values Second

The first gap (#632) was the type system. When the interpreter encounters `[int] x = [1, 2, 3]`, it parses `[int]` through `mvelArrayType` in the grammar, but `visitLocalVariableDeclaration` had no handler for it. The list literal `[1, 2, 3]` evaluates to an `ArrayList` via `visitListCreationLiteral`, and without type-aware conversion, that's what `x` gets. The compiled path produces `int[]`. The interpreted path produces `ArrayList`. Same expression, different types.

The fix intercepts at declaration time. When the declared type is an array type (either `[int]` MVEL notation or `int[]` Java notation), the interpreter resolves the component type, then converts the `List` to a typed array using `java.lang.reflect.Array`. For `var[]`, it infers the common denominator type from the runtime values — all `Integer` becomes `int[]`, mixed numeric types widen to `double[]`, empty lists become `Object[]`.

## Collection Methods Without Streams

The harder gap (#661) was collection methods. In compiled mode, `a.filter(x -> x > 3)` rewrites to `java.util.Arrays.stream(a).filter(x -> x > 3).toArray()`. The transpiler has two rewriters — `PrimitiveArrayMethodRewriter` and `ObjectArrayMethodRewriter` — that handle the stream conversion at compile time. The interpreter has no equivalent.

We could have converted arrays to streams and used `MethodInvoker`'s existing SAM proxy support to wrap `InterpretedLambda` as `IntPredicate`. But each chain link (`filter(...).map(...)`) would need stream-to-array-to-stream round-trips. Instead, we implemented the operations directly — `tryDispatchArrayMethod` intercepts recognized method names before `MethodInvoker` runs, iterates the array elements, and applies the `InterpretedLambda` directly.

```java
case "filter" -> arrayFilter(array, length, componentType,
                             (InterpretedLambda) args[0]);
```

The chaining works because each transform method returns a typed array, so the next method call in the chain is intercepted again by the same dispatch.

![Interpreter array pipeline](images/2026-12-13-mdp05-interpreter-array-pipeline.svg)

## The Non-Issue

One issue (#662) turned out to be a non-problem. The concern was that `x.toString()` on an `int` would fail because the interpreter tries reflective dispatch on a primitive. But the interpreter stores everything as boxed objects — `int` becomes `Integer`. So `MethodInvoker.invoke(42, "toString", [])` already finds `Integer.toString()` via reflection. We added TCK tests to prove it and closed the issue.

## Recursion for Free

Multi-dimensional arrays (#631) mostly worked already. The grammar's `mvelArrayType` rule is `'[' typeType ']'`, and `typeType` can itself contain `mvelArrayType`. So `[[int]]` for `int[][]` parses naturally through recursion. The transpiler's `convertMvelArrayType` already handled this. The interpreter needed two small fixes: `listToTypedArray` needed to recursively convert nested `List` elements into nested arrays, and `resolveArrayComponentType` needed to account for multiple `[]` dimensions so that `int[][]` resolves its component type as `int[]` rather than `int`.

The syntax question the issue raised — whether `[[int]]` is too visually ambiguous with nested list literals `[[1, 2], [3, 4]]` — turns out to be a non-problem in practice. The parser disambiguates them because they appear in different grammar positions: type annotations vs expressions.

## What This Changes

Every TCK test for array features now runs in both compiled and interpreted modes. The `assumeTrue(mode == COMPILED)` guards that gated these tests are gone. Array types, `var[]` inference, collection methods, multi-dimensional notation — all verified to produce identical results regardless of execution path.
