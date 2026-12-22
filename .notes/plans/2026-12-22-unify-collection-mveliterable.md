# Unify Collection Types Under MvelIterable — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-674-unify-collection-mveliterable/2026-12-22-unify-collection-mveliterable-design.md`
**Focal issue:** #674 — unify collection types under MvelIterable
**Issue group:** #674

**Goal:** Make filter, map, flatMap, and all MvelIterable operations available on every MVEL collection type — Lists, Sets, and LinkedLists — with eager semantics returning ReifiableArrayList.

**Architecture:** Reifiable collection types implement MvelIterable<T> with eager overrides delegating to a shared EagerCollectionOps helper. The transpiler changes declared types to Reifiable classes so JavaParser resolves MvelIterable methods. External collections are wrapped at the input boundary.

**Tech Stack:** Java 17, JavaParser (MVEL fork), ANTLR4, JUnit 5, AssertJ

## Global Constraints

- Spike code on branch validates: `implements MvelIterable<T>` compiles with `stream()` override, covariant returns work, declared type change fixes javac resolution.
- ReifiableHashMap excluded (HashMap not Iterable).
- Queue/Deque excluded (no Reifiable variants).
- Interpreter mode out of scope (#675).
- MvelIterable interface unchanged — no new methods.

---

## Batch 1: Foundation — EagerCollectionOps + ReifiableArrayList

After this batch: ReifiableArrayList has all 9 eager overrides delegating to EagerCollectionOps. Existing tests pass. Java-level unit tests verify eager behavior.

### Task 1: EagerCollectionOps helper class + ReifiableArrayList overrides

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/EagerCollectionOps.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/ReifiableArrayList.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/units/ReifiableCollectionsTest.java`

**Interfaces:**
- Consumes: `MvelIterable<T>` default method signatures (filter, map, flatMap, take, drop, takeWhile, dropWhile, distinct, peek)
- Produces: `EagerCollectionOps` static methods — `filter(Iterable<T>, String, Predicate<T>)`, `map(Iterable<T>, Function<T,R>)`, `flatMap(Iterable<T>, Function<T,Iterable<R>>)`, `take(Iterable<T>, String, int)`, `drop(Iterable<T>, String, int)`, `takeWhile(Iterable<T>, String, Predicate<T>)`, `dropWhile(Iterable<T>, String, Predicate<T>)`, `distinct(Iterable<T>, String)`, `peek(Iterable<T>, String, Consumer<T>)` — all returning `ReifiableArrayList`

- [ ] **Step 1: Write failing tests for eager filter, map, flatMap on ReifiableArrayList**

Add to `ReifiableCollectionsTest.java`:

```java
@Test
void filterReturnsEagerReifiableArrayList() {
    ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
            List.of("Alice", "Bob", "Charlie"));
    ReifiableArrayList<String> filtered = list.filter(n -> n.length() > 3);
    assertThat(filtered).containsExactly("Alice", "Charlie");
    assertThat(filtered).isInstanceOf(ReifiableArrayList.class);
    assertThat(filtered.signatureKey()).isEqualTo("List<String>");
}

@Test
void mapReturnsEagerReifiableArrayList() {
    ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
            List.of("Alice", "Bob"));
    ReifiableArrayList<Integer> lengths = list.map(String::length);
    assertThat(lengths).containsExactly(5, 3);
    assertThat(lengths).isInstanceOf(ReifiableArrayList.class);
}

@Test
void flatMapReturnsEagerReifiableArrayList() {
    ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
            List.of("hello world", "foo bar"));
    ReifiableArrayList<String> words = list.flatMap(s -> List.of(s.split(" ")));
    assertThat(words).containsExactly("hello", "world", "foo", "bar");
}

@Test
void takeReturnsEagerReifiableArrayList() {
    ReifiableArrayList<Integer> list = ReifiableArrayList.of("List<Integer>",
            List.of(10, 20, 30, 40, 50));
    ReifiableArrayList<Integer> first3 = list.take(3);
    assertThat(first3).containsExactly(10, 20, 30);
}

@Test
void dropReturnsEagerReifiableArrayList() {
    ReifiableArrayList<Integer> list = ReifiableArrayList.of("List<Integer>",
            List.of(10, 20, 30, 40, 50));
    ReifiableArrayList<Integer> after2 = list.drop(2);
    assertThat(after2).containsExactly(30, 40, 50);
}

@Test
void distinctReturnsEagerReifiableArrayList() {
    ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
            List.of("a", "b", "a", "c", "b"));
    ReifiableArrayList<String> unique = list.distinct();
    assertThat(unique).containsExactly("a", "b", "c");
}

@Test
void chainingEagerOpsWorks() {
    ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
            List.of("Alice", "Bob", "Charlie", "Dave", "Eve"));
    List<String> result = list.filter(n -> n.length() > 3)
            .map(String::toUpperCase)
            .take(2)
            .toList();
    assertThat(result).containsExactly("ALICE", "CHARLIE");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `/opt/homebrew/bin/mvn -f /Users/mdproctor/dev/mvel/pom.xml test -pl mvel3-core -Dtest=ReifiableCollectionsTest -q`
Expected: FAIL — map, flatMap, take, drop, distinct not overridden yet (filter was added in spike)

- [ ] **Step 3: Create EagerCollectionOps with all 9 static methods**

Create `mvel3-core/src/main/java/org/mvel3/units/EagerCollectionOps.java`:

```java
package org.mvel3.units;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

public final class EagerCollectionOps {

    private EagerCollectionOps() {}

    public static <T> ReifiableArrayList<T> filter(Iterable<T> source, String sigKey, Predicate<T> predicate) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        for (T t : source) if (predicate.test(t)) result.add(t);
        return result;
    }

    public static <T, R> ReifiableArrayList<R> map(Iterable<T> source, Function<T, R> mapper) {
        ReifiableArrayList<R> result = new ReifiableArrayList<>("List<?>");
        for (T t : source) result.add(mapper.apply(t));
        return result;
    }

    public static <T, R> ReifiableArrayList<R> flatMap(Iterable<T> source, Function<T, Iterable<R>> mapper) {
        ReifiableArrayList<R> result = new ReifiableArrayList<>("List<?>");
        for (T t : source) for (R r : mapper.apply(t)) result.add(r);
        return result;
    }

    public static <T> ReifiableArrayList<T> take(Iterable<T> source, String sigKey, int n) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        int count = 0;
        for (T t : source) {
            if (count >= n) break;
            result.add(t);
            count++;
        }
        return result;
    }

    public static <T> ReifiableArrayList<T> drop(Iterable<T> source, String sigKey, int n) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        int count = 0;
        for (T t : source) {
            if (count >= n) result.add(t);
            count++;
        }
        return result;
    }

    public static <T> ReifiableArrayList<T> takeWhile(Iterable<T> source, String sigKey, Predicate<T> predicate) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        for (T t : source) {
            if (!predicate.test(t)) break;
            result.add(t);
        }
        return result;
    }

    public static <T> ReifiableArrayList<T> dropWhile(Iterable<T> source, String sigKey, Predicate<T> predicate) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        boolean dropping = true;
        for (T t : source) {
            if (dropping && predicate.test(t)) continue;
            dropping = false;
            result.add(t);
        }
        return result;
    }

    public static <T> ReifiableArrayList<T> distinct(Iterable<T> source, String sigKey) {
        Set<T> seen = new LinkedHashSet<>();
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        for (T t : source) if (seen.add(t)) result.add(t);
        return result;
    }

    public static <T> ReifiableArrayList<T> peek(Iterable<T> source, String sigKey, Consumer<T> action) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        for (T t : source) {
            action.accept(t);
            result.add(t);
        }
        return result;
    }
}
```

- [ ] **Step 4: Update ReifiableArrayList — replace spike filter, add remaining 8 overrides + stream()**

Replace the spike's inline `filter` with delegation to `EagerCollectionOps`, and add all other overrides. The complete set of overrides in `ReifiableArrayList`:

```java
@Override
public ReifiableArrayList<T> filter(Predicate<T> predicate) {
    return EagerCollectionOps.filter(this, signatureKey, predicate);
}

@Override
public <R> ReifiableArrayList<R> map(Function<T, R> mapper) {
    return EagerCollectionOps.map(this, mapper);
}

@Override
public <R> ReifiableArrayList<R> flatMap(Function<T, Iterable<R>> mapper) {
    return EagerCollectionOps.flatMap(this, mapper);
}

@Override
public ReifiableArrayList<T> take(int n) {
    return EagerCollectionOps.take(this, signatureKey, n);
}

@Override
public ReifiableArrayList<T> drop(int n) {
    return EagerCollectionOps.drop(this, signatureKey, n);
}

@Override
public ReifiableArrayList<T> takeWhile(Predicate<T> predicate) {
    return EagerCollectionOps.takeWhile(this, signatureKey, predicate);
}

@Override
public ReifiableArrayList<T> dropWhile(Predicate<T> predicate) {
    return EagerCollectionOps.dropWhile(this, signatureKey, predicate);
}

@Override
public ReifiableArrayList<T> distinct() {
    return EagerCollectionOps.distinct(this, signatureKey);
}

@Override
public ReifiableArrayList<T> peek(Consumer<T> action) {
    return EagerCollectionOps.peek(this, signatureKey, action);
}

@Override
public java.util.stream.Stream<T> stream() {
    return super.stream();
}
```

Imports needed: `java.util.function.Function`, `java.util.function.Consumer`

- [ ] **Step 5: Run tests to verify they pass**

Run: `/opt/homebrew/bin/mvn -f /Users/mdproctor/dev/mvel/pom.xml test -pl mvel3-core -Dtest=ReifiableCollectionsTest -q`
Expected: ALL PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/EagerCollectionOps.java \
       mvel3-core/src/main/java/org/mvel3/units/ReifiableArrayList.java \
       mvel3-core/src/test/java/org/mvel3/units/ReifiableCollectionsTest.java
git commit -m "feat: EagerCollectionOps + ReifiableArrayList eager overrides

ReifiableArrayList implements MvelIterable<T> with 9 eager overrides
delegating to EagerCollectionOps static helpers. All operations return
ReifiableArrayList (Kotlin model). stream() override resolves
MvelIterable/Collection default method conflict.

Refs #674"
```

---

## Batch 2: Remaining Reifiable types

After this batch: All 4 Reifiable collection types implement MvelIterable with eager overrides. Java-level unit tests verify each type.

### Task 2: ReifiableHashSet, ReifiableLinkedList, ReifiableTreeSet implement MvelIterable

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/units/ReifiableHashSet.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/ReifiableLinkedList.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/ReifiableTreeSet.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/units/ReifiableCollectionsTest.java`

**Interfaces:**
- Consumes: `EagerCollectionOps` static methods from Task 1
- Produces: All Reifiable types implement `MvelIterable<T>` with eager overrides

- [ ] **Step 1: Write failing tests for each Reifiable type**

Add to `ReifiableCollectionsTest.java`:

```java
@Test
void hashSetFilterReturnsReifiableArrayList() {
    ReifiableHashSet<String> set = ReifiableHashSet.of("Set<String>",
            List.of("Alice", "Bob", "Charlie"));
    ReifiableArrayList<String> filtered = set.filter(n -> n.length() > 3);
    assertThat(filtered).contains("Alice", "Charlie");
    assertThat(filtered).isInstanceOf(ReifiableArrayList.class);
}

@Test
void hashSetMapReturnsReifiableArrayList() {
    ReifiableHashSet<String> set = ReifiableHashSet.of("Set<String>",
            List.of("Alice", "Bob"));
    ReifiableArrayList<Integer> lengths = set.map(String::length);
    assertThat(lengths).containsExactlyInAnyOrder(5, 3);
}

@Test
void linkedListFilterReturnsReifiableArrayList() {
    ReifiableLinkedList<String> list = ReifiableLinkedList.of("LinkedList<String>",
            List.of("Alice", "Bob", "Charlie"));
    ReifiableArrayList<String> filtered = list.filter(n -> n.length() > 3);
    assertThat(filtered).containsExactly("Alice", "Charlie");
}

@Test
void treeSetFilterReturnsReifiableArrayList() {
    ReifiableTreeSet<String> set = ReifiableTreeSet.of("TreeSet<String>",
            List.of("Charlie", "Alice", "Bob"));
    ReifiableArrayList<String> filtered = set.filter(n -> n.length() > 3);
    assertThat(filtered).contains("Alice", "Charlie");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `/opt/homebrew/bin/mvn -f /Users/mdproctor/dev/mvel/pom.xml test -pl mvel3-core -Dtest=ReifiableCollectionsTest -q`
Expected: FAIL — these types don't implement MvelIterable yet

- [ ] **Step 3: Add implements MvelIterable<T> + all overrides to each type**

Each Reifiable type gets the same pattern as ReifiableArrayList:
- `implements MvelIterable<T>, Reifiable` on the class declaration
- 9 eager override one-liners delegating to `EagerCollectionOps`
- `stream()` override: `return super.stream();`
- Imports: `org.mvel3.collections.MvelIterable`, `java.util.function.Predicate`, `java.util.function.Function`, `java.util.function.Consumer`

For `ReifiableHashSet`:
```java
public class ReifiableHashSet<T> extends HashSet<T> implements MvelIterable<T>, Reifiable {
    // ... existing constructors and signatureKey unchanged ...

    @Override public ReifiableArrayList<T> filter(Predicate<T> p) { return EagerCollectionOps.filter(this, signatureKey, p); }
    @Override public <R> ReifiableArrayList<R> map(Function<T, R> f) { return EagerCollectionOps.map(this, f); }
    @Override public <R> ReifiableArrayList<R> flatMap(Function<T, Iterable<R>> f) { return EagerCollectionOps.flatMap(this, f); }
    @Override public ReifiableArrayList<T> take(int n) { return EagerCollectionOps.take(this, signatureKey, n); }
    @Override public ReifiableArrayList<T> drop(int n) { return EagerCollectionOps.drop(this, signatureKey, n); }
    @Override public ReifiableArrayList<T> takeWhile(Predicate<T> p) { return EagerCollectionOps.takeWhile(this, signatureKey, p); }
    @Override public ReifiableArrayList<T> dropWhile(Predicate<T> p) { return EagerCollectionOps.dropWhile(this, signatureKey, p); }
    @Override public ReifiableArrayList<T> distinct() { return EagerCollectionOps.distinct(this, signatureKey); }
    @Override public ReifiableArrayList<T> peek(Consumer<T> a) { return EagerCollectionOps.peek(this, signatureKey, a); }
    @Override public java.util.stream.Stream<T> stream() { return super.stream(); }
}
```

Same pattern for `ReifiableLinkedList` and `ReifiableTreeSet` — identical overrides, only the class declaration and constructor code differ.

- [ ] **Step 4: Run tests to verify they pass**

Run: `/opt/homebrew/bin/mvn -f /Users/mdproctor/dev/mvel/pom.xml test -pl mvel3-core -Dtest=ReifiableCollectionsTest -q`
Expected: ALL PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/ReifiableHashSet.java \
       mvel3-core/src/main/java/org/mvel3/units/ReifiableLinkedList.java \
       mvel3-core/src/main/java/org/mvel3/units/ReifiableTreeSet.java \
       mvel3-core/src/test/java/org/mvel3/units/ReifiableCollectionsTest.java
git commit -m "feat: ReifiableHashSet/LinkedList/TreeSet implement MvelIterable

All four Reifiable collection types now implement MvelIterable<T> with
eager overrides delegating to EagerCollectionOps. All operations return
ReifiableArrayList (Kotlin model).

Refs #674"
```

---

## Batch 3: Transpiler — declared types + COLLECTION_TYPE_MAP fix

After this batch: The transpiler generates Reifiable declared types for collection variables and fixes the Set mapping. MVEL expressions can call .filter()/.map() on List and Set literals. Transpiler tests and E2E tests pass.

### Task 3: Transpiler declared type change + COLLECTION_TYPE_MAP fix

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:1205-1233`
- Modify: `mvel3-core/src/test/java/org/mvel3/transpiler/MVELTranspilerTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java`

**Interfaces:**
- Consumes: `COLLECTION_TYPE_MAP` (line 1205), `convertListLiteralToCollection` (line 1227)
- Produces: Transpiler generates `ReifiableArrayList<String>` as declared type (not `List<String>`) when target is a Reifiable collection type

- [ ] **Step 1: Write transpiler tests for declared type change**

Add to `MVELTranspilerTest.java` (replace the spike test):

```java
// === #674 Collection operations via MvelIterable ===

@Test
void testListFilterTranspilation() {
    test("List<String> names = [\"Alice\", \"Bob\"]; names.filter(n -> n.length() > 3).toList();",
         "org.mvel3.units.ReifiableArrayList<String> names = new org.mvel3.units.ReifiableArrayList(\"List<String>\", java.util.Arrays.asList(\"Alice\", \"Bob\")); names.filter(n -> n.length() > 3).toList();");
}

@Test
void testSetFilterTranspilation() {
    test("Set<String> tags = [\"java\", \"kotlin\", \"go\"]; tags.filter(t -> t.length() > 2).toList();",
         "org.mvel3.units.ReifiableHashSet<String> tags = new org.mvel3.units.ReifiableHashSet(\"Set<String>\", java.util.Arrays.asList(\"java\", \"kotlin\", \"go\")); tags.filter(t -> t.length() > 2).toList();");
}

@Test
void testListMapTranspilation() {
    test("List<String> names = [\"Alice\", \"Bob\"]; names.map(n -> n.length());",
         "org.mvel3.units.ReifiableArrayList<String> names = new org.mvel3.units.ReifiableArrayList(\"List<String>\", java.util.Arrays.asList(\"Alice\", \"Bob\")); names.map(n -> n.length());");
}
```

- [ ] **Step 2: Write E2E tests for collection operations in MVEL expressions**

Add to `IterableTest.java`:

```java
// === #674 Collection operations on List/Set ===

@Test
void listFilterE2E() {
    Object result = eval(ExecutionMode.COMPILED,
            "List<String> names = [\"Alice\", \"Bob\", \"Charlie\"]; " +
            "names.filter(n -> n.length() > 3).toList();");
    assertThat(result).isEqualTo(List.of("Alice", "Charlie"));
}

@Test
void listMapE2E() {
    Object result = eval(ExecutionMode.COMPILED,
            "List<String> names = [\"Alice\", \"Bob\"]; " +
            "names.map(n -> n.toUpperCase()).toList();");
    assertThat(result).isEqualTo(List.of("ALICE", "BOB"));
}

@Test
void listChainedOpsE2E() {
    Object result = eval(ExecutionMode.COMPILED,
            "List<String> names = [\"Alice\", \"Bob\", \"Charlie\", \"Dave\", \"Eve\"]; " +
            "names.filter(n -> n.length() > 3).map(n -> n.toUpperCase()).take(2).toList();");
    assertThat(result).isEqualTo(List.of("ALICE", "CHARLIE"));
}

@Test
void listCountE2E() {
    Object result = eval(ExecutionMode.COMPILED,
            "List<Integer> nums = [1, 2, 3, 4, 5]; " +
            "nums.filter(n -> n > 2).count();");
    assertThat(result).isEqualTo(3L);
}

@Test
void setFilterE2E() {
    Object result = eval(ExecutionMode.COMPILED,
            "Set<String> tags = [\"java\", \"kotlin\", \"go\"]; " +
            "tags.filter(t -> t.length() > 2).toList();");
    assertThat((List<?>) result).containsExactlyInAnyOrder("java", "kotlin");
}

@Test
void listDistinctE2E() {
    Object result = eval(ExecutionMode.COMPILED,
            "List<String> names = [\"a\", \"b\", \"a\", \"c\"]; " +
            "names.distinct().toList();");
    assertThat(result).isEqualTo(List.of("a", "b", "c"));
}

@Test
void listFirstE2E() {
    Object result = eval(ExecutionMode.COMPILED,
            "List<String> names = [\"Alice\", \"Bob\"]; " +
            "names.filter(n -> n.length() > 3).first().get();");
    assertThat(result).isEqualTo("Alice");
}

@Test
void listAnyE2E() {
    Object result = eval(ExecutionMode.COMPILED,
            "List<Integer> ages = [18, 25, 30]; " +
            "ages.any(a -> a >= 21);");
    assertThat(result).isEqualTo(true);
}
```

- [ ] **Step 3: Run tests to verify they fail**

Run: `/opt/homebrew/bin/mvn -f /Users/mdproctor/dev/mvel/pom.xml test -pl mvel3-core -Dtest="MVELTranspilerTest#testListFilterTranspilation+testSetFilterTranspilation+testListMapTranspilation,IterableTest#listFilterE2E+listMapE2E+listChainedOpsE2E" -q`
Expected: FAIL — Set still maps to LinkedHashSet, declared type not changed for Set

- [ ] **Step 4: Fix COLLECTION_TYPE_MAP — Set → ReifiableHashSet**

In `MVELToJavaRewriter.java` at line 1211, change:
```java
Map.entry("Set", "java.util.LinkedHashSet"),
```
to:
```java
Map.entry("Set", "org.mvel3.units.ReifiableHashSet"),
```

- [ ] **Step 5: Verify convertListLiteralToCollection already changes declared type**

The spike already added the declared type change to `convertListLiteralToCollection`. Verify it's present (lines ~1227-1234):

```java
private void convertListLiteralToCollection(...) {
    declr.setInitializer(buildCollectionFromLiteral(targetType, listExpr));
    String implClass = COLLECTION_TYPE_MAP.get(targetType.getNameAsString());
    if (implClass.startsWith("org.mvel3.units.Reifiable")) {
        ClassOrInterfaceType reifiableType = new ClassOrInterfaceType(null, implClass);
        targetType.getTypeArguments().ifPresent(reifiableType::setTypeArguments);
        declr.setType(reifiableType);
    }
}
```

If not present, add it.

- [ ] **Step 6: Update testMvelIterablePreservesIterableMapping expectation**

The test at line ~2487 expected `Iterable<String>` as declared type. Update to expect `ReifiableArrayList<String>`:

```java
@Test
void testMvelIterablePreservesIterableMapping() {
    test("Iterable<String> names = [\"a\", \"b\"];",
         "org.mvel3.units.ReifiableArrayList<String> names = new org.mvel3.units.ReifiableArrayList(\"Iterable<String>\", java.util.Arrays.asList(\"a\", \"b\"));");
}
```

- [ ] **Step 7: Run all tests to verify**

Run: `/opt/homebrew/bin/mvn -f /Users/mdproctor/dev/mvel/pom.xml test -pl mvel3-core -Dtest="MVELTranspilerTest,IterableTest,ReifiableCollectionsTest,ListTest,ArrayTest,LambdaTest" -q`
Expected: ALL PASS (except pre-existing ListTest#indexAccessInLoop in compiled mode)

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java \
       mvel3-core/src/test/java/org/mvel3/transpiler/MVELTranspilerTest.java \
       mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java
git commit -m "feat: transpiler declares Reifiable types + fix Set mapping

convertListLiteralToCollection now changes the declared type to the
Reifiable class (not just the initializer), so JavaParser resolves
MvelIterable methods on collection variables. COLLECTION_TYPE_MAP
Set entry changed from LinkedHashSet to ReifiableHashSet.

Refs #674"
```

---

## Batch 4: External collection wrapping

After this batch: External collections passed into MVEL3 from Java are auto-wrapped in Reifiable types at the input boundary. Collection operations work on any collection, not just MVEL-created ones.

### Task 4: Transpiler wraps external collection inputs

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java`

**Interfaces:**
- Consumes: `COLLECTION_TYPE_MAP`, `buildSignatureKey`, Reifiable constructors
- Produces: Generated evaluator code wraps external collection-typed inputs in Reifiable constructors

- [ ] **Step 1: Write E2E test for external collection**

Add to `IterableTest.java`:

```java
@Test
void externalListFilterE2E() {
    Map<String, Object> vars = new java.util.HashMap<>();
    vars.put("names", List.of("Alice", "Bob", "Charlie"));
    Object result = eval(ExecutionMode.COMPILED,
            ctx -> ctx.addDeclaration("names", new com.github.javaparser.resolution.types.ResolvedTypeParameterDeclaration... ),
            "names.filter(n -> n.length() > 3).toList();", vars);
    assertThat(result).isEqualTo(List.of("Alice", "Charlie"));
}
```

Note: The exact test API for external variables with type declarations needs to match the project's existing patterns. Check how `ListTest.indexAccessInLoop` passes external variables — it uses `Map<String, Object> vars` with `eval(mode, expr, vars)`. The type declaration for the variable is inferred from the MVEL expression or declared inline.

A simpler approach that follows existing patterns in ListTest:

```java
@Test
void externalListFilterE2E() {
    Map<String, Object> vars = new java.util.HashMap<>();
    vars.put("names", new ArrayList<>(List.of("Alice", "Bob", "Charlie")));
    Object result = eval(ExecutionMode.COMPILED,
            "List<String> names = names; names.filter(n -> n.length() > 3).toList();", vars);
    assertThat(result).isEqualTo(List.of("Alice", "Charlie"));
}
```

Exact test shape depends on how the evaluator handles external variable declarations. Investigate the existing test patterns (`DualModeTest.eval` with vars) during implementation.

- [ ] **Step 2: Investigate transpiler input variable handling**

Read how the transpiler accesses input variables from MAP/LIST/POJO contexts. Find where the generated evaluator code casts input values to their declared types. This is where wrapping code needs to be inserted.

Key files to examine:
- `CompilationUnitGenerator.java` — generates the evaluator class
- `VariableAnalyser.java` — determines which variables are inputs
- Templates in `src/main/resources/org/mvel3/` — evaluator templates

- [ ] **Step 3: Implement wrapping logic**

At the point where the generated evaluator accesses an input variable with a collection type (List, Set, etc. from COLLECTION_TYPE_MAP), generate wrapping code:

```java
// Instead of:
List<String> names = (List<String>) __ctx.get("names");
// Generate:
org.mvel3.units.ReifiableArrayList<String> names = new org.mvel3.units.ReifiableArrayList<>("List<String>", (java.util.List<String>) __ctx.get("names"));
```

The declared type is changed to the Reifiable type (same as Task 3 for literals), and the initializer wraps the external value.

- [ ] **Step 4: Run tests to verify**

Run: `/opt/homebrew/bin/mvn -f /Users/mdproctor/dev/mvel/pom.xml test -pl mvel3-core -Dtest="IterableTest,ListTest,ArrayTest" -q`
Expected: ALL PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java \
       mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java
git commit -m "feat: auto-wrap external collections at evaluator boundary

External List/Set/etc. inputs are wrapped in Reifiable types at the
evaluator input boundary. The transpiler resolves wrapping statically
based on declared types — no runtime instanceof.

Refs #674"
```

---

## Batch 5: Integration — full test suite verification

After this batch: Full test suite passes. Spike test code cleaned up. Branch is ready for review.

### Task 5: Clean up spike code + full regression pass

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/transpiler/MVELTranspilerTest.java` (remove spike test if still present)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java` (remove spike test if still present)

- [ ] **Step 1: Remove spike tests if they duplicate final tests**

The spike added `spikeListFilterTranspilation` and `spikeListFilterE2E`. If the final tests from Task 3 cover the same scenarios, remove the spike tests.

- [ ] **Step 2: Run full test suite**

Run: `/opt/homebrew/bin/mvn -f /Users/mdproctor/dev/mvel/pom.xml test -pl mvel3-core -q`
Expected: ALL PASS (except known pre-existing failures)

- [ ] **Step 3: Verify {T} lazy behavior unchanged**

Run: `/opt/homebrew/bin/mvn -f /Users/mdproctor/dev/mvel/pom.xml test -pl mvel3-core -Dtest=IterableTest -q`
Expected: ALL PASS — all existing {T} tests still work with lazy semantics

- [ ] **Step 4: Commit cleanup**

```bash
git add -u
git commit -m "chore: clean up spike tests, full regression pass

All tests pass. Lazy {T} behavior unchanged. Collection operations
work on List, Set, LinkedList, TreeSet via eager MvelIterable overrides.

Refs #674"
```

---

## References

- `docs/specs/issue-674-unify-collection-mveliterable/2026-12-22-unify-collection-mveliterable-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/collections/MvelIterable.java:17` — interface (20+ default methods)
- `mvel3-core/src/main/java/org/mvel3/units/ReifiableArrayList.java:9` — spike: implements MvelIterable, filter override, stream override
- `mvel3-core/src/main/java/org/mvel3/units/ReifiableHashSet.java:6` — needs MvelIterable
- `mvel3-core/src/main/java/org/mvel3/units/ReifiableLinkedList.java:6` — needs MvelIterable
- `mvel3-core/src/main/java/org/mvel3/units/ReifiableTreeSet.java:6` — needs MvelIterable
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:1205-1233` — COLLECTION_TYPE_MAP + convertListLiteralToCollection
- `mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java:18` — TCK for lazy iterables
- `mvel3-core/src/test/java/org/mvel3/units/ReifiableCollectionsTest.java:15` — Reifiable unit tests
- GitHub #674 — focal issue
- GitHub #624 — dependency (lazy iterable type syntax, done)
- GitHub #675 — interpreter support (out of scope)
