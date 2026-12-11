# Collection Methods on Primitives Without Autoboxing

**Issue:** mvel/mvel#623
**Branch:** issue-623-collection-methods-primitives
**Date:** 2026-12-11

## Summary

Two features that eliminate autoboxing overhead when calling methods on primitives:

1. **Collection methods on primitive arrays** — `.filter()`, `.map()`, `.sum()`, etc. on `int[]`, `long[]`, `double[]` and other primitive array types, lowered to `IntStream`/`LongStream`/`DoubleStream` operations.
2. **Static dispatch for methods on primitive values** — `x.toString()` on a primitive `int x` lowered to `Integer.toString(x)` instead of `Integer.valueOf(x).toString()`.

Both features intercept at the same point in `MVELToJavaRewriter` and share type-resolution infrastructure.

## Architecture

### Interception point

`MVELToJavaRewriter.rewriteNode()`, the `MethodCallExpr` case (line 710). Currently at line 743, when `scopeType.isPrimitive()`, the rewriter boxes unconditionally. This is replaced with a three-way branch:

1. **Scope is a primitive array** (`scopeType.isArray()` and component type is primitive) — delegate to `PrimitiveArrayMethodRewriter`
2. **Scope is a primitive value** (`scopeType.isPrimitive()`) — try static dispatch via symbol solver, fall back to boxing
3. **Everything else** — existing behaviour unchanged

No grammar changes. No visitor changes. No changes to `CoerceRewriter` or `OverloadRewriter`.

### New class: PrimitiveArrayMethodRewriter

A new class in `org.mvel3.transpiler` that encapsulates all primitive array collection method rewriting. It is called from `MVELToJavaRewriter` when a `MethodCallExpr` has a scope that resolves to a primitive array type.

## Feature 1: Primitive Array Collection Methods

### Stream type mapping

| Array component | Stream class | Wrapping pattern | Widening |
|---|---|---|---|
| `int` | `IntStream` | `Arrays.stream(arr)` | none |
| `long` | `LongStream` | `Arrays.stream(arr)` | none |
| `double` | `DoubleStream` | `Arrays.stream(arr)` | none |
| `byte` | `IntStream` | `IntStream.range(0, arr.length).map(i -> arr[i])` | byte → int |
| `short` | `IntStream` | `IntStream.range(0, arr.length).map(i -> arr[i])` | short → int |
| `char` | `IntStream` | `IntStream.range(0, arr.length).map(i -> arr[i])` | char → int |
| `float` | `DoubleStream` | `IntStream.range(0, arr.length).mapToDouble(i -> arr[i])` | float → double |
| `boolean` | — | not supported | — |

For `int[]`, `long[]`, `double[]`, wrapping is a direct `Arrays.stream()` call. For the widened types, we generate a range-based indexing pattern that avoids boxing.

Return types follow the stream's natural type — `short[].filter(...)` returns `int[]`, `float[].map(...)` returns `double[]` (D3).

### Supported methods

#### Transform methods (chainable, non-terminal)

| MVEL | Lowered to | Notes |
|---|---|---|
| `arr.filter(pred)` | `.filter(pred)` | |
| `arr.map(fn)` | `.map(fn)` | |
| `arr.sorted()` | `.sorted()` | |
| `arr.distinct()` | `.distinct()` | boxes internally in IntStream |

#### Aggregate methods (terminal, return scalar)

| MVEL | Lowered to | Return type |
|---|---|---|
| `arr.sum()` | `.sum()` | `int` / `long` / `double` |
| `arr.min()` | `.min().orElseThrow()` | `int` / `long` / `double` |
| `arr.max()` | `.max().orElseThrow()` | `int` / `long` / `double` |
| `arr.average()` | `.average().orElseThrow()` | `double` |
| `arr.count()` | `.count()` | `long` |
| `arr.reduce(identity, op)` | `.reduce(identity, op)` | `int` / `long` / `double` |

`min()`, `max()`, and `average()` return `Optional*` in Java — we unwrap with `.orElseThrow()` for MVEL semantics (fail-fast on empty arrays, consistent with MVEL's non-null-by-default philosophy).

#### Predicate methods (terminal, return boolean)

| MVEL | Lowered to |
|---|---|
| `arr.anyMatch(pred)` | `.anyMatch(pred)` |
| `arr.allMatch(pred)` | `.allMatch(pred)` |
| `arr.noneMatch(pred)` | `.noneMatch(pred)` |

#### Side-effect methods (terminal, return void)

| MVEL | Lowered to |
|---|---|
| `arr.forEach(consumer)` | `.forEach(consumer)` |

### Chaining

Chained calls emit a single stream pipeline:

```mvel
int[] scores = [1, 2, 3, 4, 5];
var result = scores.filter(s -> s > 2).map(s -> s * 10);
```

Lowers to:

```java
int[] scores = new int[]{1, 2, 3, 4, 5};
int[] result = Arrays.stream(scores).filter(s -> s > 2).map(s -> s * 10).toArray();
```

**Mechanism:** The rewriter processes the outermost method call first (due to AST tree walk order). When it encounters a collection method on a primitive array scope, it:

1. Checks if the scope is itself a `MethodCallExpr` that is already a stream operation (i.e., was rewritten by a previous pass or is a recognized stream method). If so, the scope is already a stream — just append the new operation.
2. If the scope is a raw array, wrap it in `Arrays.stream()` (or the widening pattern).
3. Determine if this call is in **terminal position** — the result is assigned, returned, passed as an argument, or is the outermost expression in a statement. If terminal and the method returns a stream, append `.toArray()` to materialise.

The key insight: since `rewriteNode` processes the AST bottom-up (it recurses into children before processing the current node), inner calls are rewritten first. When the outer call runs, its scope is already a rewritten stream expression. The rewriter recognizes this and chains rather than re-wrapping.

### Import management

When primitive array methods are rewritten, the rewriter adds necessary imports to the compilation unit:
- `java.util.Arrays` (for `Arrays.stream()`)
- `java.util.stream.IntStream` / `LongStream` / `DoubleStream` (for widened types that use range patterns)

This follows the existing pattern used by array slicing (`Arrays.copyOfRange`).

## Feature 2: Primitive Value Static Dispatch

### Current behaviour (autoWrapPrimitiveWithMethod)

```mvel
var x = 42;
x.toString();
```

Currently generates:
```java
Integer.valueOf(x).toString()
```

### New behaviour

Before boxing, check if the wrapper class has a static method that can serve the call without boxing:

1. Resolve the primitive's wrapper class (e.g., `int` → `Integer`)
2. Enumerate the wrapper's static methods via the symbol solver
3. Find a static method where:
   - Name matches the called method name
   - First parameter accepts the primitive type
   - Remaining parameters match the call's argument types
4. If found, rewrite to static dispatch
5. If not found, fall back to boxing (existing behaviour)

### Examples

| MVEL | Static dispatch | Fallback (boxing) |
|---|---|---|
| `x.toString()` (int x) | `Integer.toString(x)` | — |
| `x.compareTo(10)` (int x) | `Integer.compare(x, 10)` | — |
| `x.hashCode()` (int x) | `Integer.hashCode(x)` | — |
| `x.toHexString()` (int x) | `Integer.toHexString(x)` | — |
| `x.byteValue()` (int x) | — | `Integer.valueOf(x).byteValue()` |

The `compareTo` → `compare` mapping is special: `Integer` has `compare(int, int)` as a static method, but its name differs from the instance method `compareTo`. We handle this by also checking for the static method name `compare` when the called method is `compareTo`. This is the only known case requiring name mapping.

### Implementation in MVELToJavaRewriter

The existing `autoWrapPrimitiveWithMethod` check at line 743 is replaced with:

```
if (scopeType.isPrimitive()) {
    // 1. Try static dispatch
    Expression staticCall = tryStaticDispatch(scopeType, methodCall);
    if (staticCall != null) {
        methodCall.replace(staticCall);
    } else {
        // 2. Fall back to boxing (existing code)
        MethodCallExpr wrapperMethodCall = ...
    }
}
```

The same logic applies at line 2504 where `autoWrapPrimitiveWithMethod` is used for field access resolution — if the primitive's wrapper has a static equivalent, prefer it.

## Scope exclusions

- **`boolean[]`** — no meaningful stream operations; excluded.
- **`mapToObj` / `mapToInt` / `mapToLong` / `mapToDouble`** — cross-type stream conversions. These change the stream type mid-chain. Excluded from this issue; can be added later if needed.
- **Object array methods** — `String[].filter(...)` etc. This issue is primitives only. Object arrays could use `Arrays.stream()` → `Stream<T>` but that's a separate feature.
- **`flatMap`** — requires nested array semantics. Excluded.
- **`collect`** — requires a Collector, which is an object-stream concept. Excluded.

## Testing strategy

### Transpiler tests (MVELTranspilerTest)

Verify MVEL input → Java output string matching for:
- Each supported method on `int[]`, `long[]`, `double[]`
- Widened types (`byte[]`, `short[]`, `char[]`, `float[]`) with correct stream type mapping
- Chained operations (2-3 methods deep)
- Mixed chains (filter + aggregate terminal)
- Edge cases: empty array, single-element array

### Compiler tests (MVELCompilerTest)

Verify compile-and-execute for:
- Each method produces correct runtime results across MAP/LIST/POJO contexts
- Widened types return the natural (widened) array type
- Primitive value static dispatch produces correct results
- Chained operations produce correct results

## References

- `MVELToJavaRewriter.java:710-756` — MethodCallExpr handling, autoWrapPrimitiveWithMethod
- `MVELToJavaRewriter.java:2504` — second autoWrapPrimitiveWithMethod usage in field access
- `MVELToJavaRewriter.java:2326` — Arrays.copyOfRange precedent for array → Arrays static call rewriting
- Java `IntStream` / `LongStream` / `DoubleStream` API
- Issue mvel/mvel#622 — array type unified literal (predecessor, just landed)
- Mvel3Parser.g4:86 — MemberReferenceExpression grammar rule (no changes needed)
