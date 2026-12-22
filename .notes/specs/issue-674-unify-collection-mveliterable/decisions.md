# Decisions — #674 Unify Collection Types Under MvelIterable

## D1: Reifiable types implement MvelIterable<T>

**Choice:** All four Reifiable collection types add `implements MvelIterable<T>`:
ReifiableArrayList, ReifiableHashSet, ReifiableLinkedList, ReifiableTreeSet.
ReifiableHashMap is excluded (HashMap is not Iterable).

**Alternatives:**
- Transpiler-level rewriting (like array method rewriters) — adds transpiler complexity without removing the need for interface implementation; chaining still requires MvelIterable on the return type
- MvelIterable.from() wrapping at call sites — lazy-only, creates the .toList() tax

**Rationale:** The Reifiable types are MVEL3's own classes (rooted in Ceylon's reified generics concept). Because MVEL3 owns the type hierarchy, it can add interfaces that Java can't add to java.util.List. This is the design space that reification created.

**Trade-offs:** Collections must be Reifiable to get operations. External (non-Reifiable) collections are handled by D4.

**Sources:** Ceylon reified generics (Gavin King), MvelIterable.java, ReifiableArrayList.java, COLLECTION_TYPE_MAP in MVELToJavaRewriter.java
**Exploration:** deep-analysis
**Status:** captured

## D2: Eager operations, all returning ReifiableArrayList

**Choice:** All intermediate operations (filter, map, flatMap, take, drop, takeWhile, dropWhile, distinct, peek) on Reifiable collections are overridden with eager implementations that return ReifiableArrayList<T> (or ReifiableArrayList<R> for type-changing ops).

**Alternatives:**
- Lazy only (no overrides) — rejected: type surprise (filter on List returns MvelIterable, not List), .toList() tax on every assignment, no precedent for lazy-on-concrete-collections in any mainstream language
- Same-kind returns (filter on Set returns Set, filter on List returns List) — rejected: creates a matrix of return types per operation per collection type; take/drop on Sets is semantically broken (undefined order); mid-chain type changes when map follows filter on a Set
- Mixed (same-kind for type-preserving, List for type-changing) — rejected: same matrix problem, user must classify operations before predicting return type

**Rationale:** Kotlin model — one rule, no matrix: "operations on concrete collections return List." User predicts return type without classifying the operation. Kotlin's design is deliberate UX, not just an extension function limitation. The split: eager on materialized collections (data is in memory, give concrete results), lazy on {T} (computation pipeline, deferred evaluation).

**Trade-offs:** set.filter() returns List, not Set. Users who want a Set call .toSet(). Eager chains are O(N) at every step — users who need lazy efficiency use {T} or .stream().

**Depends on:** D1 (Reifiable types must implement MvelIterable for overrides to exist)

**Sources:** Kotlin stdlib (eager on Iterable, lazy on Sequence), Java Streams (lazy with explicit .stream() opt-in), Scala (same-kind via CanBuildFrom — complex)
**Exploration:** multi-agent-debate
**Status:** captured

## D3: {T} stays lazy via MvelIterable defaults

**Choice:** {T} (MvelIterable) operations use the existing lazy default methods — FilteringIterable, MappingIterable, etc. No changes to {T} behavior.

**Alternatives:**
- Make {T} eager too — defeats the purpose of lazy iterables, loses the performance path for chains
- Add parallel execution to {T} now — premature; the lazy architecture supports it in the future but the execution engine isn't needed yet

**Rationale:** {T} is MVEL3's declared lazy type — lighter than Kotlin's .asSequence() or Java's .stream(). It's the computation pipeline: today sequential, architecturally the path to auto-parallelism (runtime decides execution strategy, like a query optimizer). The lazy/eager split is the design: concrete collections for immediate results, {T} for pipelines.

**Trade-offs:** None for this issue. {T} behavior is unchanged.

**Sources:** MvelIterable.java defaults, FilteringIterable.java, MappingIterable.java, IterableTest.java (TCK)
**Exploration:** deep-analysis
**Status:** captured

## D4: External collections auto-wrapped at boundary

**Choice:** When external (non-Reifiable) collections enter MVEL3 evaluation, the transpiler generates wrapping code at the input boundary. External List becomes ReifiableArrayList, external Set becomes ReifiableHashSet, etc. This makes collection operations work on ANY collection, not just MVEL-created ones.

**Alternatives:**
- Leave external collections unwrapped — user must use .stream().filter() for external collections; "collection operations work on MVEL collections only" is a weaker value proposition
- Runtime instanceof check (wrap only if not already Reifiable) — adds runtime overhead; transpiler can resolve this statically instead

**Rationale:** The value proposition should be "collection operations work on any collection," not "collection operations work on MVEL collections." The wrapping is a one-time O(N) copy at evaluator entry. Snapshot semantics (copy, not view) gives isolation from concurrent modification.

**Trade-offs:** O(N) copy cost for external collections. If declared type is List but actual value is already Reifiable, redundant copy occurs (cost of using broad declared type).

**Depends on:** D1 (wrapping targets are Reifiable types)

**Sources:** COLLECTION_TYPE_MAP in MVELToJavaRewriter.java (existing type mapping logic), ReifiableArrayList(String, Collection) constructor
**Exploration:** quick
**Status:** captured

## D5: Transpiler resolves wrapping statically

**Choice:** The transpiler decides at compile time whether wrapping is needed based on declared types. No runtime instanceof checks. MVEL-created literals, results of filter/map/etc., and variables assigned from MvelIterable operations are known Reifiable — no wrapping. Only external inputs declared as JRE types get wrapping code generated.

**Alternatives:**
- Runtime instanceof (ensureReifiable pattern) — works but adds branching to every collection access
- Always wrap unconditionally — simpler but wastes copies on already-Reifiable inputs

**Rationale:** The transpiler has the type information. Use it. Static resolution is both faster and cleaner than runtime dispatch.

**Trade-offs:** If a user declares List<String> but passes a ReifiableArrayList, the transpiler generates wrapping code (redundant copy). Acceptable — cost of declaring a broad type.

**Depends on:** D4 (wrapping mechanism)

**Sources:** MVELToJavaRewriter.java COLLECTION_TYPE_MAP, TypeConverter.java
**Exploration:** quick
**Status:** captured
