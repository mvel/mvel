---
entry_type: note
subtype: diary
projects: mvel/mvel
date: 2026-12-11
title: "Papering Over Java's Original Sin"
---

# Papering Over Java's Original Sin

Java's type system has a crack running through it. Primitives and objects are separate kingdoms — `int` can't have methods, `int[]` can't be streamed without ceremony. This is the split that Valhalla has been trying to heal for a decade. MVEL3 doesn't wait for Valhalla. It papers over the crack at the language level, keeping primitives primitive at the generated code level while letting users pretend they don't exist.

The goal: write `scores.filter(s -> s > 3).map(s -> s * 2)` on an `int[]` and get a single `IntStream` pipeline with zero autoboxing. Write `x.toString()` on a primitive `int` and get `Integer.toString(x)`, not `Integer.valueOf(x).toString()`. The user writes one language; the transpiler picks the cheapest Java path.

## Two features, one interception point

Both features intercept at the same place in `MVELToJavaRewriter` — the `MethodCallExpr` handler at line 740. Before this work, that handler had one path for primitives: box them. `x.toString()` became `Integer.valueOf(x).toString()`. Correct, but every call to `valueOf` creates garbage.

I brought Claude in for the implementation. We replaced the single boxing branch with a three-way check:

1. **Is the scope a primitive array?** → delegate to a new `PrimitiveArrayMethodRewriter`
2. **Is the scope a primitive value?** → try static dispatch via the symbol solver, fall back to boxing
3. **Everything else** → existing behaviour unchanged

The grammar didn't need touching. The ANTLR4 parser already handles `expr.method(args)` uniformly through `MemberReferenceExpression`. All the intelligence lives in the rewriter.

## Stream lowering

`PrimitiveArrayMethodRewriter` maps primitive array types to Java's stream API:

| Array type | Stream class | Wrapping |
|---|---|---|
| `int[]` | `IntStream` | `Arrays.stream(arr)` |
| `long[]` | `LongStream` | `Arrays.stream(arr)` |
| `double[]` | `DoubleStream` | `Arrays.stream(arr)` |
| `byte[]`, `short[]`, `char[]` | `IntStream` | `IntStream.range(0, arr.length).map(i -> arr[i])` |
| `float[]` | `DoubleStream` | `IntStream.range(0, arr.length).mapToDouble(i -> arr[i])` |

The first three have direct `Arrays.stream()` overloads. The others need the index-mapping pattern — there's no `ByteStream` in Java, so `byte[]` widens to `IntStream`. The return type follows the stream: `short[].filter(...)` returns `int[]`, not `short[]`. Widening is safe; narrowing risks data loss.

The interesting design problem was **chaining**. MVEL's AST walker processes bottom-up — inner expressions rewrite first. So `a.filter(...).map(...)` rewrites `a.filter(...)` to `Arrays.stream(a).filter(...).toArray()`, and then `.map(...)` sees its scope is a `.toArray()` call. Without chain detection, you'd get:

```java
Arrays.stream(Arrays.stream(a).filter(...).toArray()).map(...).toArray()
```

Two streams, one intermediate array — exactly what we're trying to avoid.

The fix: before resolving the scope type, check if the scope is already one of our generated stream expressions. Walk the method chain back to the root — if it traces to `java.util.Arrays.stream` or `java.util.stream.IntStream.range`, it's ours. Strip the terminal `.toArray()`, append the new operation, re-add the terminal at the outermost position. Result:

```java
Arrays.stream(a).filter(...).map(...).toArray()
```

One stream, one materialisation. This root-verification also prevents false positives — if a user writes `list.stream().filter(...)` using Java's native Stream API, we don't touch it.

[![Chaining diagram](images/2026-12-11-mdp06-chain-detection.svg)](images/2026-12-11-mdp06-chain-detection.svg)

## Static dispatch

The second feature replaced the blind boxing in the primitive method handler. Instead of always wrapping `x` in `Integer.valueOf(x)` before calling `.toString()`, we ask the symbol solver: does `Integer` have a static method named `toString` that takes an `int` as its first parameter?

It does — `Integer.toString(int)`. So we rewrite directly:

```mvel
x.toString()      →  Integer.toString(x)
x.compareTo(10)   →  Integer.compare(x, 10)
x.hashCode()      →  Integer.hashCode(x)
```

The `compareTo` → `compare` mapping is the only special case. Java's `Integer` has a static `compare(int, int)` but the instance method is called `compareTo`. Everything else matches by name.

When no static equivalent exists — `x.byteValue()`, for instance — the solver finds nothing and we fall back to boxing. No regression, no whitelist maintenance.

## What this opens up

Object arrays (`String[].filter(...)`) are the obvious next step. The rewriter already checks `componentType.isPrimitive()` — an `else` branch handling reference arrays through `Arrays.stream()` → `Stream<T>` is mechanically straightforward, though return type inference for lambdas on generic streams is a harder problem.

The broader pattern here is MVEL acting as the language Java should have been. You write one surface syntax; the transpiler finds the optimal lowering. The user never thinks about whether they have an `int` or an `Integer`, an `int[]` or a `List<Integer>`. The transpiler does. 
