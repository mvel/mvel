# Decisions — #624 Lazy Iterable Type Syntax `{T}` and `{T+}`

## D1: Lowering target — `Iterable<T>`, not `Stream<T>`

**Choice:** `{T}` lowers to `Iterable<T>` in Java, not `Stream<T>`
**Alternatives:**
- `Stream<T>` — richer functional API (`filter`, `map`, `reduce`) but single-use; a second iteration (common in rules engine re-evaluation across alpha nodes) throws `IllegalStateException` at runtime with no compile-time signal
- `Collection<T>` — guarantees re-traversal and has `.stream()`, but is too concrete: excludes genuinely lazy sources that produce elements on demand without buffering
**Rationale:** MVEL runs in Drools rules engines where the same expression may be re-evaluated multiple times in a session. `Stream<T>` is single-use and would silently fail on the second evaluation. `Iterable<T>` is chosen because most implementations in practice support re-traversal (all `Collection` implementations do, as do most custom ones), making it the safest general-purpose contract. Note: the `Iterable<T>` interface does NOT guarantee multiple `iterator()` calls — `java.nio.file.DirectoryStream` is a canonical counter-example (throws `IllegalStateException` on the second `iterator()` call). `{T}` variables therefore assume multi-traversal iterables; single-traversal iterables are accepted but constrained (a second for-each loop will fail per the underlying implementation, not per MVEL's design). This is still strictly better than `Stream<T>`, which is NEVER re-traversable. The word "lazy" describes the usage intent (the data source is computed on demand), not a JVM-enforced contract — `Iterable<T>` does not guarantee laziness, but it is honest about what MVEL can promise.
**Trade-offs:** `Iterable<T>` has no `.stream()` method (only `Collection<T>` does). Users who want `filter`/`map`/`collect` must use `StreamSupport.stream(x.spliterator(), false)` at the Java level. MVEL bridges this gap via a rewriter convenience (see D9). Single-traversal iterables work for the first for-each loop but cannot be re-iterated.
**Sources:** #624 issue body ("Streams are niche compared to lists and arrays in rules code"), Drools alpha-node evaluation semantics, `java.lang.Iterable` JDK source (no `.stream()` method), `java.nio.file.DirectoryStream` (single-traversal `Iterable`)
**Exploration:** quick
**Status:** revised — R2-02 correctly identified that `Iterable<T>` does not guarantee re-traversal; claim softened from "supports re-traversal" to "most implementations support re-traversal." R2-01 identified missing `.stream()` on `Iterable<T>`; trade-off wording corrected.

## D2: `{T}` is a reception type annotation, not a construction type

**Choice:** `{T}` annotates variables that RECEIVE values from Java — it is not a construction type. No literal syntax exists for creating `{T}` values in MVEL.
**Alternatives:**
- Provide a construction syntax — blocked by `{}` being permanently claimed as block syntax in expression position; no non-conflicting syntax is available without introducing a keyword or special form
- Accept the asymmetry with `[T]` (which has `[a, b, c]` literal syntax) — this is the design
**Rationale:** The `{}` token is blocks in expression position. In type position (after a declared type keyword), `{T}` is unambiguous. But `{}` as an empty lazy iterable literal is indistinguishable from an empty block. This is not a fixable grammar ambiguity — it is a fundamental conflict with MVEL's (and Java's) use of `{}` for blocks. The design consciously accepts it: users cannot construct `{T}` values via MVEL literals. Values of type `{T}` come exclusively from Java method calls, field access, or type coercions. This makes `{T}` a reception type annotation — it describes what the variable holds, not how to create it. This is consistent with how rules code works: context variables arrive from Java objects, not from MVEL construction.
**Trade-offs:** Asymmetry with `[T]`: users can write `var x = [1, 2, 3]` to create a `[T]` value, but there is no equivalent `{T}` literal. Users who need a lazy iterable from a known set of elements can use `Arrays.asList(1, 2, 3)` or `List.of(1, 2, 3)` and annotate the variable as `{Integer}`.
**Sources:** #624 issue body ("blocks use `{}` in statement position, but type position is unambiguous"), block grammar rule (Mvel3Parser.g4:192)
**Exploration:** quick
**Status:** captured

## D3: `{T}` syntax (not `{T*}`) — intentional departure from Ceylon

**Choice:** Use `{T}` for zero-or-more and `{T+}` for non-empty. Do NOT use Ceylon's `{T*}` for zero-or-more.
**Alternatives:**
- Use `{T*}` exactly as Ceylon does — symmetric with `+` via regex convention, but adds visual noise for the common case; the `*` is redundant when `{T}` already unambiguously means "lazy iterable" in type position
**Rationale:** MVEL is "Ceylon-inspired," not "Ceylon-identical." MVEL's design philosophy drops redundant markers where the meaning is unambiguous (e.g., `var` for inference, no explicit `val`). In type position, `{T}` can ONLY mean a lazy iterable — there is no other interpretation. The `*` conveys "zero-or-more" to readers familiar with regex/EBNF, but `{T}` with no quantifier is the common case and deserves the cleaner form. `{T+}` retains the `+` because non-emptiness is a constraint that adds information; the base form `{T}` has no such qualifier. Readers encountering `{String}` for the first time see "a lazy iterable of String" — which is exactly correct. The natural Java-developer reading of `{T}` is not "exactly one" (curly braces don't have that connotation in Java); the MVEL documentation explains the syntax.
**Trade-offs:** Breaks visual symmetry with Ceylon's `{T*}`/`{T+}` pair; first-time readers may not intuit cardinality. Mitigated by documentation and the fact that the type name "lazy iterable" in MVEL's type system is self-describing.
**Sources:** Ceylon language specification (Iterable types), #624 issue body ("Ceylon-inspired"), MVEL design philosophy
**Exploration:** quick
**Status:** captured

## D4: `{T+}` non-emptiness is a runtime assertion via wrapping, not a static compile-time check

**Choice:** When a variable of type `{T+}` is assigned, the transpiler wraps the value in a non-emptiness-checking `Iterable` that validates on first `iterator()` call. It is NOT a static (compile-time) guarantee for values produced by arbitrary Java methods.
**Alternatives:**
- Static check only — feasible only for literal initializers (which don't exist for `{T}` per D2), not for opaque Java method calls
- Documentation-only annotation — misleading; "compile-time guarantee" implies enforcement
- No enforcement at all — reduces `{T+}` to a documentation hint with no runtime value
- Separate `iterator().hasNext()` guard before for-each loop — UNSOUND: consumes the only iterator on single-traversal iterables like `DirectoryStream`, causing the subsequent for-each to throw `IllegalStateException`
**Rationale:** The issue says "compile-time guarantee" but MVEL's pipeline has no flow analysis to prove non-emptiness of a value returned by an arbitrary Java method. The transpiler wraps the assignment in a non-emptiness check:

```java
// {String+} names = getNames();
Iterable<String> names = MvelIterables.requireNonEmpty(getNames(), "{String+}", "names", __line__, __col__);
```

`MvelIterables.requireNonEmpty()` returns a wrapping `Iterable<T>` whose `iterator()`:
1. On first call: obtains the underlying iterator, calls `hasNext()` — if false, throws `MVELConstraintViolationException`. Returns that same iterator (positioned before the first element, nothing consumed).
2. On subsequent calls: delegates to the underlying iterable's `iterator()` for multi-traversal iterables.

This design is sound for both multi-traversal and single-traversal iterables because the emptiness check and the first for-each loop share the same underlying iterator. `hasNext()` is non-destructive — it peeks without consuming.

**Exception type:** `MVELConstraintViolationException extends MVELException`. Follows the `MVEL` naming convention (all caps). Extends `MVELException` so callers can catch all MVEL errors with `catch (MVELException e)` or specifically catch constraint violations. Constructor: `MVELConstraintViolationException(String message, String expression, int line, int column)` — the transpiler bakes source location into the emitted guard code.
**Trade-offs:** One wrapper allocation per `{T+}` assignment. Failure is at runtime, not at compile time. For values known to be non-empty at the call site, the check is redundant overhead.
**Sources:** #624 issue body ("compile-time guarantee"), VariableAnalyser.java, MVELTranspiler.java pipeline, `java.nio.file.DirectoryStream` (single-traversal counter-example that breaks the naive guard design), MVELException.java (naming convention and hierarchy)
**Exploration:** quick
**Status:** revised — R2-02 identified that the original guard design (separate `iterator().hasNext()` before for-each) is unsound for single-traversal iterables; redesigned as wrapping `Iterable`. R2-03 identified wrong exception naming; corrected to `MVELConstraintViolationException extends MVELException`.

## D5: Operations available on `{T}` values — for-each iteration and `.stream()` via rewriter

**Choice:** `{T}` variables support for-each iteration via `Iterable.iterator()` and `.stream()` via MVEL rewriter convenience (see D9). No `.size()`, `.isEmpty()`, or direct `.filter()`/`.map()` without going through `.stream()`.
**Alternatives:**
- Lower to `Stream<T>` to get functional combinators — rejected per D1 (single-use)
- Provide no `.stream()` convenience — users must write `StreamSupport.stream(x.spliterator(), false)` manually, which is significantly more verbose than `.stream()` and would make the stream upgrade path impractical
**Rationale:** `Iterable<T>` has one core operation: produce an `Iterator<T>`. That is enough for for-each loops and MVEL's existing iteration patterns. `Iterable<T>` does NOT have a `.stream()` method (only `Collection<T>` does). Without rewriter assistance, users who want stream operations would need to write `StreamSupport.stream(names.spliterator(), false)` — 46 characters of boilerplate to reach `filter`/`map`/`collect`. MVEL's rewriter bridges this gap (D9): `.stream()` on `{T}` variables is rewritten to `StreamSupport.stream(x.spliterator(), false)`.

```mvel
{String} names = getNames();
for (String n : names) { ... }     // OK — for-each via Iterable
var upper = names.stream()          // OK — MVEL rewrites to StreamSupport.stream(names.spliterator(), false)
    .map(String::toUpperCase)
    .collect(Collectors.toList());
names.filter(...)                   // ERROR — use names.stream().filter(...)
names.size()                        // ERROR — Iterable has no size()
```
**Trade-offs:** Narrower API than users might expect from a "lazy iterable" type. `.stream()` is available via rewriter but `.size()`/`.isEmpty()` are not — these would require consuming the entire iterable, which contradicts the lazy intent.
**Sources:** Java `Iterable` interface (no `.stream()`), `Collection.stream()` (exists only on `Collection`), D1 (Iterable<T> lowering), D9 (`.stream()` rewriter convenience)
**Exploration:** quick
**Status:** revised — R2-01 identified that `Iterable<T>` has no `.stream()` method; example code was incorrect. Fixed example, added D9 rewriter convenience to bridge the gap.

## D6: Grammar lookahead for `{T}` in type position — bounded for simple types, warnings expected for complex types

**Choice:** `{T}` in `typeType` uses ANTLR4 ALL(*) lookahead to disambiguate from block syntax. Simple element types (single identifier or qualified name) have bounded lookahead. Complex element types (generic parameters, nested brackets) may generate ANTLR4 ambiguity warnings.
**Alternatives:**
- Restrict `{T}` to non-generic element types only — reduces lookahead but excludes `{List<String>}` etc.
- Use a different syntax that avoids `{}` entirely — would require departing further from Ceylon
**Rationale:** In type position (within `localVariableDeclaration`, `typeType`), `{` can only start `mvelIterableType`. Blocks do not appear in type position. The disambiguation for `{String} x = ...` works as follows: ANTLR4 sees `{`, then `String`, then `}`, then `x` (identifier). The token after `}` being an identifier signals this is a declaration with a type annotation, not a block statement. For simple types this is a bounded lookahead. For `{Map<String, List<Integer>>} x`, the parser must skip over nested angle brackets and commas — this is an unbounded scan over non-trivial tokens, and ANTLR4 may generate ambiguity warnings. This is the same trade-off made in issue-622 for `[T]`. The warnings are expected and harmless: ANTLR4 picks the correct alternative.
**Trade-offs:** Complex element types may slow the parser for deeply nested generic types. Ambiguity warnings in generated code.
**Sources:** issue-622 design (§1.1 disambiguation note), ANTLR4 ALL(*) algorithm, Mvel3Parser.g4 block rule
**Exploration:** quick
**Status:** captured

## D7: Dependency on #622 is conceptual ordering, not a technical prerequisite

**Choice:** #624 marks itself as depending on #622 for conceptual ordering (establish eager collection types first, then lazy), not because any `mvelArrayType` grammar artifact is a prerequisite for `mvelIterableType`.
**Alternatives:**
- Implement #624 independently of #622 — grammatically feasible; both add parallel alternatives to `typeType`
**Rationale:** `mvelArrayType` and `mvelIterableType` are parallel grammar extensions to the same `typeType` rule. They share no code. The dependency is about coherent type story: `[T]` = eager/indexed, `{T}` = lazy/sequential. Establishing the eager story first ensures the design principles are settled before adding the lazy variant. The dependency should not block #624 if #622 is delayed; the grammar work is independent.
**Trade-offs:** None — clarifying this avoids blocking #624 unnecessarily if #622 is delayed.
**Sources:** #624 issue body ("Depends on: #622"), Mvel3Parser.g4 typeType rule
**Exploration:** quick
**Status:** captured

## D8: `{T}` does not participate in the TupleTypeRegistry from #628

**Choice:** `{T}` values are NOT tracked in `TupleTypeRegistry`. No signature key is attached to `Iterable<T>` values.
**Alternatives:**
- Add `ReifiableIterable<T>` analogous to `ReifiableArrayList` from #628 — adds complexity for a reception type that can't be constructed by MVEL
**Rationale:** The `TupleTypeRegistry` and reifiable collections from #628 apply to values CREATED by MVEL (via literals or transpiled code). `{T}` is a reception type (D2): values come from Java, not from MVEL construction. MVEL has no way to attach a signature key to an `Iterable<T>` returned by an arbitrary Java method. The registry mechanism is opt-in for external values via `MvelTypes.list(...)` helpers (see #628 D7); a similar helper could be provided for iterables in a future issue. For now, `{T}` and the type registry are independent systems.
**Trade-offs:** `{T}` values cannot participate in MVEL type discrimination (the signature-key pattern). Type checking on `{T}` variables is structural (the declared annotation) rather than identity-based (signature key). This is acceptable because `{T}` values come from Java with their own type hierarchy.
**Sources:** #628 decisions D2, D5, D7; #624 D2 (reception type)
**Exploration:** quick
**Status:** captured

## D9: MVEL rewriter provides `.stream()` convenience on `{T}` variables

**Choice:** When the MVEL rewriter encounters a `.stream()` method call on a variable whose declared type is `{T}` (lowered to `Iterable<T>`), it rewrites the call to `StreamSupport.stream(x.spliterator(), false)`.
**Alternatives:**
- No rewriter convenience — users must write `StreamSupport.stream(x.spliterator(), false)` manually; this is 46 characters of boilerplate that makes the stream upgrade path impractical
- Lower `{T}` to `Collection<T>` instead of `Iterable<T>` to get `.stream()` natively — rejected: `Collection<T>` is too concrete and excludes genuinely lazy sources
- Provide MVEL-level `.filter()`/`.map()` directly on `{T}` without `.stream()` — scope expansion; deferred to a future issue
**Rationale:** MVEL's rewriter already bridges numerous Java API gaps: property access → getters (`obj.name` → `obj.getName()`), `==` → `Objects.equals()`, BigDecimal operators → method calls, primitive autoboxing for method dispatch. Adding `.stream()` → `StreamSupport.stream(x.spliterator(), false)` for `Iterable<T>` variables is consistent with this philosophy. The rewriter uses the existing `declaredVars` type map (`Map<String, Type>` at `MVELToJavaRewriter.java:131`) to identify variables whose declared type is `{T}` / `Iterable<T>`. Variables declared as `Collection<T>` or its subtypes already have `.stream()` natively and are not rewritten.

```java
// MVEL source:
{String} names = getNames();
var upper = names.stream().map(String::toUpperCase).collect(Collectors.toList());

// Transpiled Java:
Iterable<String> names = getNames();
var upper = StreamSupport.stream(names.spliterator(), false)
    .map(String::toUpperCase).collect(Collectors.toList());
```
**Trade-offs:** Only works for local variables tracked in `declaredVars`, not for arbitrary expressions (e.g., `getIterable().stream()` would not be rewritten — the user must assign to a `{T}` variable first).
**Sources:** MVELToJavaRewriter.java:131 (`declaredVars` type map), MVELToJavaRewriter.java:917 (type stored at declaration), `java.lang.Iterable` (no `.stream()`), `java.util.stream.StreamSupport.stream()`, D1 (`Iterable<T>` lowering)
**Exploration:** quick
**Status:** revised — R3-01 observation: `declaredVars` is already `Map<String, Type>` in the current codebase; removed incorrect claim that this requires #622.
