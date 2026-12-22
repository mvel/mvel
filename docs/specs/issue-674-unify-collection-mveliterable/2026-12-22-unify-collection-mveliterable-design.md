# Unify Collection Types Under MvelIterable

**Issue:** mvel/mvel#674
**Branch:** issue-674-unify-collection-mveliterable
**Depends on:** #624 (lazy iterable type syntax — defines MvelIterable interface) ✓ done

## Problem

Collection operations (filter, map, flatMap, toList, etc.) are only available on
`{T}` lazy iterables. A user with a `List<String>` must write
`list.stream().filter(n -> n.length() > 3).toList()`. This should be
`list.filter(n -> n.length() > 3)`.

Java never added collection operations to `java.util.List` because of backwards
compatibility with millions of third-party implementations, return type ambiguity
(which List implementation?), and the mutable/immutable split. MVEL3 has none of
these constraints — the Reifiable types are MVEL3's own classes, rooted in
Ceylon's reified generics concept. Because MVEL3 owns the type hierarchy, it can
add what Java cannot.

## Design

### Two rules, no matrix

| Source | Operations return | Evaluation |
|--------|------------------|------------|
| Concrete collection (`List`, `Set`, etc.) | `ReifiableArrayList` | Eager |
| `{T}` lazy iterable | `MvelIterable` (lazy wrapper) | Lazy |

All intermediate operations on concrete collections return `ReifiableArrayList`,
regardless of the receiver type or the specific operation. One rule — the user
never needs to classify operations or receiver types to predict the return type.

`{T}` behavior is unchanged — lazy wrappers (FilteringIterable, MappingIterable,
etc.) from MvelIterable's default methods.

### Why eager on concrete collections

Every mainstream language that offers collection operations on concrete types
makes them eager: Kotlin, Ruby, Python, Scala, Swift. The lazy alternative
(returning MvelIterable from filter on a List) was rejected because:

- **Type surprise:** user has a List, calls filter, gets back something that
  isn't a List — can't call `.size()`, can't assign to `List<T>`
- **No precedent:** no language makes lazy the default for concrete collection
  operations — Scala has `.view`, Rust has `.iter()`, Java has `.stream()`, all
  opt-in
- **The .toList() tax:** requiring `.toList()` after every filter in a language
  designed for conciseness

### Why all operations return List

Returning same-kind (filter on Set returns Set) was considered and rejected:

- **Creates a matrix:** filter on Set returns Set, but map on Set returns List
  (because map can produce duplicates that Sets silently drop). The user must
  classify each operation before predicting the return type.
- **take/drop on HashSet:** semantically broken — HashSet has no defined
  iteration order, so `set.take(2)` returns an arbitrary subset.
- **Mid-chain type shift:** `set.filter(...).map(...)` — filter returns Set,
  map returns List. Type changes mid-chain.

Returning List always (Kotlin model) eliminates all three. Users who want a Set
call `.toSet()`.

### Why {T} is lazy

`{T}` is MVEL3's declared lazy pipeline type — lighter than Kotlin's
`.asSequence()` or Java's `.stream()`. The lazy architecture is the foundation
for future auto-parallelism: the pipeline is declarative (describes what, not
how), so a future runtime could analyze it and choose sequential or parallel
execution — like a query optimizer.

The eager/lazy split is the design: concrete collections for immediate results,
`{T}` for computation pipelines.

## Changes

### 1. Reifiable types implement MvelIterable<T>

```java
class ReifiableArrayList<T>  extends ArrayList<T>  implements MvelIterable<T>, Reifiable { ... }
class ReifiableHashSet<T>    extends HashSet<T>     implements MvelIterable<T>, Reifiable { ... }
class ReifiableLinkedList<T> extends LinkedList<T>   implements MvelIterable<T>, Reifiable { ... }
class ReifiableTreeSet<T>    extends TreeSet<T>      implements MvelIterable<T>, Reifiable { ... }
```

ReifiableHashMap is excluded — HashMap is not Iterable.

### 2. Eager overrides returning ReifiableArrayList

Each Reifiable type overrides the 9 intermediate operations with eager
implementations. A static helper class avoids duplication — each override is a
one-liner delegating to the helper.

Type-preserving operations (filter, take, drop, takeWhile, dropWhile, distinct,
peek) use the source's signatureKey. Type-changing operations (map, flatMap)
use `"List<?>"` as a placeholder signatureKey.

```java
// Example override in ReifiableArrayList:
@Override
public ReifiableArrayList<T> filter(Predicate<T> predicate) {
    return EagerCollectionOps.filter(this, signatureKey(), predicate);
}

@Override
public <R> ReifiableArrayList<R> map(Function<T, R> mapper) {
    return EagerCollectionOps.map(this, mapper);
}
```

```java
// Static helper:
public final class EagerCollectionOps {
    public static <T> ReifiableArrayList<T> filter(Iterable<T> source, String sigKey, Predicate<T> pred) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        for (T t : source) if (pred.test(t)) result.add(t);
        return result;
    }

    public static <T, R> ReifiableArrayList<R> map(Iterable<T> source, Function<T, R> mapper) {
        ReifiableArrayList<R> result = new ReifiableArrayList<>("List<?>");
        for (T t : source) result.add(mapper.apply(t));
        return result;
    }
    // ... flatMap, take, drop, takeWhile, dropWhile, distinct, peek
}
```

Terminal operations (toList, toSet, count, any, all, none, first, last, reduce,
fold, contains, isEmpty, stream) use MvelIterable's defaults — no override
needed.

### 3. External collection wrapping at boundary

When an external (non-Reifiable) collection enters MVEL3 evaluation, the
transpiler generates wrapping code at the input boundary. The transpiler resolves
this statically based on declared types — no runtime instanceof.

| Declared input type | Generated wrapping |
|--------------------|--------------------|
| `List<T>`, `ArrayList<T>`, `Collection<T>`, `Iterable<T>` | `new ReifiableArrayList<>(sigKey, input)` |
| `Set<T>`, `HashSet<T>` | `new ReifiableHashSet<>(sigKey, input)` |
| `LinkedList<T>` | `new ReifiableLinkedList<>(sigKey, input)` |
| `SortedSet<T>`, `TreeSet<T>` | `new ReifiableTreeSet<>(sigKey, input)` |
| Already Reifiable | No wrapping (plain cast) |

This uses the existing COLLECTION_TYPE_MAP mapping and the existing
Reifiable constructors that accept a Collection.

MVEL-created literals, results of MvelIterable operations, and variables assigned
from other Reifiable expressions are known Reifiable at compile time — the
transpiler skips wrapping for these.

### 4. Transpiler: declared types changed to Reifiable

Currently, `convertListLiteralToCollection` changes the initializer to
`new ReifiableArrayList<>(...)` but leaves the declared type as `List<String>`.
JavaParser resolves methods on the DECLARED type, so `names.filter(...)` would
fail — `java.util.List` doesn't have `filter()`.

The fix: when converting a list literal to a Reifiable type, also change the
declared type to the Reifiable class. `List<String> names = [...]` becomes
`ReifiableArrayList<String> names = new ReifiableArrayList<>(...)` in the
generated Java — both type and initializer.

This matches how `{T}` already works: the parser converts the declared type to
`MvelIterable<T>`, so methods resolve correctly.

No new method REWRITING logic is needed (unlike the array method rewriters).
The generated Java calls `.filter()`, `.map()`, etc. directly — Java method
dispatch handles everything once the declared type is correct.

### 4a. Fix COLLECTION_TYPE_MAP: Set → ReifiableHashSet

`COLLECTION_TYPE_MAP` currently maps `"Set"` to `"java.util.LinkedHashSet"`
(not Reifiable). This must change to `"org.mvel3.units.ReifiableHashSet"` for
Set-typed variables to get MvelIterable operations.

`Queue` and `Deque` map to `java.util.ArrayDeque` (no Reifiable variant exists).
These are out of scope — no Reifiable Queue/Deque types are created by this
issue.

### 5. Java interoperability

ReifiableArrayList extends ArrayList, so results are:
- `java.util.List<T>` — passes to any Java API expecting List
- `java.util.Collection<T>` — compatible with Collections utilities
- `java.io.Serializable` — serialization works
- `java.util.RandomAccess` — random access optimizations apply
- `MvelIterable<T>` — further MVEL operations chain naturally

The Reifiable-specific interfaces (MvelIterable, Reifiable) are invisible to
Java code that doesn't look for them.

## Files to modify

### Production code

| File | Change |
|------|--------|
| `ReifiableArrayList.java` | Add `implements MvelIterable<T>`, add 9 eager overrides |
| `ReifiableHashSet.java` | Add `implements MvelIterable<T>`, add 9 eager overrides |
| `ReifiableLinkedList.java` | Add `implements MvelIterable<T>`, add 9 eager overrides |
| `ReifiableTreeSet.java` | Add `implements MvelIterable<T>`, add 9 eager overrides |
| `EagerCollectionOps.java` (new, `org.mvel3.units`) | Static helper methods for eager implementations |
| `MVELToJavaRewriter.java` | Fix COLLECTION_TYPE_MAP (`Set` → `ReifiableHashSet`); change declared types to Reifiable (not just initializers); extend input variable handling to wrap external collections |

### Test code

| File | Change |
|------|--------|
| `ReifiableCollectionsTest.java` | Test MvelIterable operations on each Reifiable type |
| `IterableTest.java` or new TCK class | E2E tests: filter/map/etc. on List and Set in MVEL expressions |
| `MVELTranspilerTest.java` | Transpiler output tests for collection operations |

## What this does NOT change

- MvelIterable interface — no new methods, no signature changes
- {T} behavior — lazy defaults unchanged
- Array method rewriting — PrimitiveArrayMethodRewriter and
  ObjectArrayMethodRewriter unchanged
- ReifiableHashMap — excluded (not Iterable)
- Interpreter mode — #675 (separate issue)

## Lineage

- **Ceylon** (Gavin King) — reified generics. The concept that generic type
  information should survive to runtime. MVEL3's Reifiable types carry
  signatureKey for this purpose. This design decision created the type hierarchy
  that makes collection operations possible — MVEL3 owns the classes, so it can
  add interfaces that Java cannot.

- **Kotlin** (JetBrains) — eager/lazy collection model. Eager operations on
  concrete collections, lazy on Sequences. MVEL3 adopts the same split: eager
  on Reifiable collections, lazy on {T}.

- **MVEL3's contribution** — `{T}` as a declared lazy type. Kotlin requires
  `.asSequence()` to enter lazy world. Java requires `.stream()`. MVEL3: declare
  `{T}` and you're lazy. It's a type, not a conversion. And the lazy
  architecture is the foundation for future auto-parallelism — the pipeline is
  declarative, so the runtime can optimize execution strategy.

## References

- MvelIterable.java:17 — interface with 20+ default methods
- ReifiableArrayList.java:6 — current class declaration
- Reifiable.java:3 — signatureKey() interface
- MVELToJavaRewriter.java:1205-1220 — COLLECTION_TYPE_MAP
- MVELToJavaRewriter.java:1292-1354 — MvelIterable literal handling
- TypeConverter.java:349-367 — {T} → MvelIterable<T> conversion
- IterableTest.java:18 — TCK for {T} lazy operations
- MvelIterableTest.java:13 — MvelIterable Java API tests
- mvel/mvel#624 — lazy iterable type syntax (defines MvelIterable)
- mvel/mvel#675 — interpreter support (separate, not in scope)
