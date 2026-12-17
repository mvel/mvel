# Lazy Iterable Type Syntax `{T}` and `{T+}`

**Issue:** mvel/mvel#624
**Date:** 2026-12-17
**Status:** Design approved

## Overview

Add lazy iterable type syntax and creation literal, backed by `MvelIterable<T>` — a custom type extending `Iterable<T>` with enriched operations (filter, map, flatMap, etc.). Follows the same pattern as #622: grammar extension in `typeType`, visitor conversion, and rewriter integration.

## Syntax Summary

```mvel
// Type syntax — {T} is sugar for Iterable<T>, backed by MvelIterable<T>
{String} names = getNames();              // MvelIterable<String>
{String+} required = getRequired();       // MvelIterable<String>, non-empty runtime assertion
Iterable<String> names = getNames();      // Java syntax — unchanged

// Creation literal — syntax mirror of [a, b, c]
{String} names = {"Alice", "Bob"};        // MvelIterable.of("Alice", "Bob")
{String} names = ["Alice", "Bob"];        // same — [a,b,c] adapts to {T} target

// Operations on MvelIterable
{String} long = names.filter(n -> n.length() > 3);   // lazy — returns MvelIterable
{String} upper = long.map(String::toUpperCase);       // lazy
List<String> result = upper.toList();                  // terminal — materializes

// Stream escape hatch
var stream = names.stream()               // rewritten to StreamSupport.stream(...)
    .collect(Collectors.groupingBy(...)); // full Stream API available
```

## 1. Grammar Changes

### 1.1 `mvelIterableType` in `typeType`

```antlr
// In Mvel3Parser.g4
typeType
    : annotation* (classOrInterfaceType | primitiveType | tupleType
                   | mvelArrayType | mvelIterableType) (annotation* '[' ']')*
    ;

mvelIterableType
    : '{' typeType '+'? '}'
    ;
```

**Disambiguation with blocks:** ANTLR4 ALL(*) looks past `}`. If followed by an identifier → type position (declaration). If followed by `;` or operator → expression position (iterable literal). Same proven mechanism as `[T]` from #622. Complex element types (e.g., `{Map<String, List<Integer>>}`) may generate ANTLR4 ambiguity warnings — expected and harmless (ANTLR4 picks the first alternative, `localVariableDeclaration`).

**Non-empty marker:** The optional `+` after the inner `typeType` signals non-empty constraint. `{T}` = zero-or-more, `{T+}` = one-or-more. Intentional departure from Ceylon's `{T*}`/`{T+}` — the common case gets the cleaner form.

### 1.2 `iterableCreationLiteral` in expression

```antlr
// In Mvel3Parser.g4
iterableCreationLiteral
    : '{' (expression (',' expression)*)? '}'
    ;
```

Added to the `expression` rule:
```antlr
expression
    : ...
    | iterableCreationLiteral                          #IterableCreationLiteralExpression
    | ...
    ;
```

**Disambiguation with blocks in statement position:** Blocks are NOT expressions in MVEL/Java. In expression position (after `=`, inside `()`, as method argument, in ternary), `{...}` can ONLY be an iterable literal. In statement position, mandatory semicolons disambiguate:

| Input | Interpretation |
|---|---|
| `{ x; }` | Block with expression statement `x;` |
| `{ x, y };` | Iterable literal `{x, y}` as expression statement |
| `{ x + 1; }` | Block with expression statement `x + 1;` |
| `{ x + 1 };` | Iterable literal `{x + 1}` as expression statement |
| `{ }` (statement position) | Empty block |
| `{ }` (expression position) | Empty iterable literal |
| `{a}` (statement position) | Parse error — not a valid block (`a` without `;` not a valid statement), not a valid expression statement (no trailing `;`). Use `{a};` |
| `{a};` (statement position) | Iterable literal `{a}` as expression statement |

**Disambiguation with compact-with:** Compact-with requires a leading identifier: `person{name = "Alice"}`. Iterable literal has no leading identifier: `{name = "Alice"}`. The leading identifier disambiguates.

## 2. MvelIterable<T> — Custom Type

### 2.1 Interface

```java
package org.mvel3.collections;

public interface MvelIterable<T> extends Iterable<T> {

    // --- Static factories ---
    @SafeVarargs
    static <T> MvelIterable<T> of(T... elements) { ... }
    static <T> MvelIterable<T> empty() { ... }
    static <T> MvelIterable<T> from(Iterable<T> source) { ... }

    // --- Lazy operations (return MvelIterable) ---
    default MvelIterable<T> filter(Predicate<T> predicate) { ... }
    default <R> MvelIterable<R> map(Function<T, R> mapper) { ... }
    default <R> MvelIterable<R> flatMap(Function<T, Iterable<R>> mapper) { ... }
    default MvelIterable<T> take(int n) { ... }
    default MvelIterable<T> drop(int n) { ... }
    default MvelIterable<T> takeWhile(Predicate<T> predicate) { ... }
    default MvelIterable<T> dropWhile(Predicate<T> predicate) { ... }
    default MvelIterable<T> distinct() { ... }
    default MvelIterable<T> peek(Consumer<T> action) { ... }

    // --- Terminal operations ---
    default List<T> toList() { ... }
    default Set<T> toSet() { ... }
    default Optional<T> first() { ... }
    default Optional<T> last() { ... }  // O(n) — traverses all elements
    default long count() { ... }
    default boolean any(Predicate<T> predicate) { ... }
    default boolean all(Predicate<T> predicate) { ... }
    default boolean none(Predicate<T> predicate) { ... }
    default Optional<T> reduce(BinaryOperator<T> accumulator) { ... }
    default T fold(T identity, BinaryOperator<T> accumulator) { ... }
    default boolean contains(T element) { ... }
    default boolean isEmpty() { ... }

    // --- Stream bridge ---
    default Stream<T> stream() {
        return StreamSupport.stream(spliterator(), false);
    }
}
```

### 2.2 Implementation Strategy

**Interface with default methods.** `MvelIterable<T>` is an interface (not abstract class) so that existing classes can implement it without single-inheritance constraints. All operations use `default` implementations via iterator decorators. This allows `ReifiableArrayList`, `ReifiableHashSet`, etc. to adopt `MvelIterable` in #674 without changing their class hierarchy.

**Iterator decorators.** Each lazy operation returns a new `MvelIterable<T>` backed by a lightweight decorator:

```java
// Package-private — internal implementation detail
class FilteringIterable<T> extends MvelIterable<T> {
    private final Iterable<T> source;
    private final Predicate<T> predicate;

    @Override
    public Iterator<T> iterator() {
        return new FilteringIterator<>(source.iterator(), predicate);
    }
}
```

Decorators: `FilteringIterable`, `MappingIterable`, `FlatMappingIterable`, `TakingIterable`, `DroppingIterable`, `TakeWhileIterable`, `DropWhileIterable`, `DistinctIterable`, `PeekingIterable`.

**No memoization.** Each `iterator()` call creates a fresh decorator chain. Elements are re-evaluated on each iteration. `.memoize()` deferred to #673.

**Re-traversal contract.** Factory-created instances (`of`, `empty`) are always re-traversable. `from(Iterable)` inherits the source's traversal contract — if the source is single-traversal (e.g., `DirectoryStream`), so is the wrapper.

### 2.3 Package Location

`org.mvel3.collections` — new package for `MvelIterable` and its internal decorators. Separate from `org.mvel3.units` (which contains `Reifiable*` collections) because `MvelIterable` has a different purpose: lazy operations rather than runtime type tracking. These will converge when #674 (unify collection types under MvelIterable) is implemented.

## 3. Visitor Changes

### 3.1 `visitMvelIterableType` and `TypeConverter.convertTypeType`

In `Mvel3ToJavaParserVisitor`:
- Visit the inner `typeType` to get the element `Type`
- Produce `ClassOrInterfaceType("MvelIterable", typeArgument=elementType)`
- If `+` is present, set a flag/annotation for the rewriter (non-empty constraint)

In `TypeConverter.convertTypeType`:
- Add `else if (ctx.mvelIterableType() != null)` branch to the type dispatch chain
- Recursively call `convertTypeType` on `ctx.mvelIterableType().typeType()` to get the element type
- Wrap in `ClassOrInterfaceType("MvelIterable", elementType)`
- In the annotation walker loop, add `MvelIterableTypeContext` to the foundType check

### 3.2 `visitIterableCreationLiteral`

In `Mvel3ToJavaParserVisitor`:
- Visit each child expression
- Produce a `MethodCallExpr` for `MvelIterable.of(elements...)`
- For empty literal `{}`: produce `MvelIterable.empty()`

### 3.3 Non-empty flag propagation

When `mvelIterableType` has the `+` token:
- The visitor attaches a `NonEmptyConstraint` marker annotation to the `ClassOrInterfaceType`
- The rewriter detects this marker and generates the wrapping guard (see §4.2)

## 4. Rewriter Changes

All changes in `MVELToJavaRewriter`.

### 4.1 `VariableDeclarationExpr` — target-type-driven conversion

When the declared type is `MvelIterable<T>` and the initializer is a `ListCreationLiteralExpression`:
- Same guard-before-`rewriteNode` pattern as #622 §3.1
- Convert the list literal directly to `MvelIterable.of(elements...)`
- Apply per-element dispatch (rewrite each element individually)

When the declared type is `MvelIterable<T>` and the initializer is an `IterableCreationLiteralExpression`:
- Convert directly to `MvelIterable.of(elements...)`

### 4.2 `{T+}` non-empty wrapping

When the rewriter encounters a variable declaration with the `NonEmptyConstraint` marker:

```java
// {String+} names = getNames();
// Transpiled:
MvelIterable<String> names = MvelIterables.requireNonEmpty(
    getNames(), "{String+}", "names", __line__, __col__);
```

`MvelIterables.requireNonEmpty()` returns a wrapping `MvelIterable<T>` whose `iterator()`:
1. First call: obtains the underlying iterator, calls `hasNext()` — if false, throws `MVELConstraintViolationException`. Returns that same iterator (nothing consumed).
2. Subsequent calls: delegates to the underlying iterable's `iterator()`.

Sound for both multi-traversal and single-traversal iterables because the emptiness check and first loop share the same underlying iterator.

**Exception type:** `MVELConstraintViolationException extends MVELException`.

### 4.3 `.stream()` — default method, no rewriter needed

`MvelIterable<T>` provides `.stream()` as a `default` method (see §2.1), delegating to `StreamSupport.stream(spliterator(), false)`. No rewriter intervention needed — works on all `MvelIterable` values regardless of scope (local variables, parameters, fields, expressions).

### 4.4 Target-type routing for `{T}`

The `{T}` target type is handled by the §4.1 guard, NOT by `COLLECTION_TYPE_MAP`. The existing `Iterable` → `ReifiableArrayList` mapping is **unchanged** — `Iterable<String> x = [a, b, c];` continues to produce a `ReifiableArrayList` with existing behavior preserved.

The routing:
- `{String} x = [a, b, c];` → guard in §4.1 fires → `MvelIterable.of("a", "b", "c")`
- `{String} x = {"a", "b"};` → guard in §4.1 fires → `MvelIterable.of("a", "b")`
- `Iterable<String> x = [a, b, c];` → existing COLLECTION_TYPE_MAP → `ReifiableArrayList` (unchanged)
- `List<String> x = [a, b, c];` → existing path → `ReifiableArrayList` (unchanged)

The guard identifies `MvelIterable` as the declared type (produced by the visitor from `{T}` syntax) and directly generates a `MvelIterable.of(...)` call, bypassing `buildCollectionFromLiteral` entirely.

### 4.5 Walking into nested expressions

Same pattern as #622 §3.6. The guard walks into ternary branches (`ConditionalExpr`) and parenthesized expressions (`EnclosedExpr`) but NOT into method call arguments or return statements (default to current behavior).

## 5. Files Changed

### Grammar
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — add `mvelIterableType` rule, modify `typeType`, add `iterableCreationLiteral`, modify `expression`

### Visitor
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — add `visitMvelIterableType`, add `visitIterableCreationLiteral`
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java` — add `mvelIterableType` branch to `convertTypeType`, add to annotation walker

### New classes
- `mvel3-core/src/main/java/org/mvel3/collections/MvelIterable.java` — abstract class with operations
- `mvel3-core/src/main/java/org/mvel3/collections/MvelIterables.java` — static utility (requireNonEmpty, etc.)
- `mvel3-core/src/main/java/org/mvel3/collections/MVELConstraintViolationException.java`
- `mvel3-core/src/main/java/org/mvel3/collections/FilteringIterable.java` — package-private
- `mvel3-core/src/main/java/org/mvel3/collections/MappingIterable.java` — package-private
- `mvel3-core/src/main/java/org/mvel3/collections/FlatMappingIterable.java` — package-private
- `mvel3-core/src/main/java/org/mvel3/collections/TakingIterable.java` — package-private
- `mvel3-core/src/main/java/org/mvel3/collections/DroppingIterable.java` — package-private
- `mvel3-core/src/main/java/org/mvel3/collections/TakeWhileIterable.java` — package-private
- `mvel3-core/src/main/java/org/mvel3/collections/DropWhileIterable.java` — package-private
- `mvel3-core/src/main/java/org/mvel3/collections/DistinctIterable.java` — package-private
- `mvel3-core/src/main/java/org/mvel3/collections/PeekingIterable.java` — package-private
- `mvel3-core/src/main/java/org/mvel3/collections/ArrayIterable.java` — package-private (backs `of()`)

### Rewriter
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — add `{T}` target-type handling, `{T+}` wrapping

### Tests
- `mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java` — parser/AST tests for `{T}`, `{T+}`, `{a,b,c}`
- `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java` — transpilation tests
- `mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java` — end-to-end compile-and-execute TCK tests
- `mvel3-core/src/test/java/org/mvel3/collections/MvelIterableTest.java` — unit tests for MvelIterable operations

### Interpreter (deferred)
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — NOT changed by this spec. In interpreted mode, `{T}` annotations ignored, `{a, b, c}` evaluates to List. Deferred to follow-up issue, following #622/#632 precedent.

## 6. Design Constraints

- **Pizza constraint:** Java syntax keeps Java semantics. `{T}` doesn't exist in Java, so no conflict.
- **`{T}` scope — full `typeType` coverage:** Since `mvelIterableType` is added to `typeType`, `{T}` is valid everywhere `typeType` appears:

  | Context | Example | Notes |
  |---|---|---|
  | Cast | `({String}) expr` | Lowers to `(MvelIterable<String>)` — works (casts allow generic types) |
  | instanceof | `expr instanceof {String}` | Lowers to raw `instanceof MvelIterable` — Java forbids parameterized instanceof due to type erasure |
  | Pattern variable | `if (obj instanceof {String} names)` | Lowers to `instanceof MvelIterable<String> names` — allowed in Java 16+ pattern matching (the type is reifiable enough for the pattern variable binding) |
  | Enhanced for-each | `for ({String} s : iterables)` | Loop variable typed as `MvelIterable<String>` — valid but rare (iterating a collection of iterables) |
  | Formal parameter | `({String} names) -> names.count()` | Parameter typed as `MvelIterable<String>` |

- **`{T+}` scope:** Anywhere `{T}` appears. The `+` is part of `mvelIterableType`, not a separate rule.
- **No TupleTypeRegistry participation:** `{T}` does not interact with #628's signature-key system.
- **Dependency on #622:** Conceptual ordering only — both are parallel `typeType` extensions sharing no code.

## 7. Known Limitations

- Empty `{}` in statement position is always parsed as an empty block — use `MvelIterable.empty()` or expression context (`var x = {};`)
- `{a, b, c}` in method arguments produces `MvelIterable`, not `List` — use `[a, b, c]` for list arguments
- Annotation on `{T}` (e.g., `@NonNull {String}`) — annotations precede the type per existing `typeType` rule; works without special handling
- Single-traversal sources wrapped via `MvelIterable.from()` are single-traversal — MVEL does not add buffering. Users who need re-traversal should call `.toList()` first
- `distinct()` requires O(n) memory (tracks seen elements in a HashSet) — it is lazy in evaluation but not in space
- `last()` is O(n) — must traverse all elements. `first()` is O(1). The asymmetry should be understood before use
- `instanceof {T}` erases to raw `instanceof MvelIterable` due to Java type erasure — the element type is not checked at runtime
- `{T+}` guard only applies at variable initialization, not at reassignment or method parameter call sites — full enforcement requires static analysis (deferred)

## 8. Future Work

- **#673** — `.memoize()` operation on MvelIterable
- **#674** — Unify all collection types (ReifiableArrayList, ReifiableHashSet, etc.) under MvelIterable interface
- **Interpreter support** — Follow-up issue for `{T}` and `{a,b,c}` in interpreted mode
- **`{T+}` static analysis** — Flow analysis across assignments/control flow, unguard for external inputs
- **Additional operations** — zip, sorted, grouped, windowed, batch, etc.
- **Comprehension syntax** — `{expr | var in source}` as a lazy comprehension (future issue)

## References

- #622 design spec — `[T]` and `[a,b,c]` pattern this follows
- #632 — interpreter follow-up for `[T]` (precedent for deferring interpreter)
- #673 — `.memoize()` future issue
- #674 — unify collection types under MvelIterable
- Mvel3Parser.g4:42-68, 215-222 — existing list/map literal and typeType rules
- TypeConverter.java:260-337 — existing typeType conversion
- MVELToJavaRewriter.java:1163-1181 — existing COLLECTION_TYPE_MAP
- Ceylon language spec — `{T*}`, `{T+}` prior art
- Kotlin Sequence — no-memoization reusable lazy model
- Scala LazyList — memoized lazy evolution
- Decision review: /Users/mdproctor/reviews/mvel/issue-624-decision-20261216-204000
