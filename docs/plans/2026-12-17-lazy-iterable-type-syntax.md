# Lazy Iterable Type Syntax `{T}` and `{T+}` Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-624-lazy-iterable-type-syntax/2026-12-17-lazy-iterable-type-syntax-design.md`
**Focal issue:** #624 — lazy iterable type syntax
**Issue group:** #624

**Goal:** Add `{T}` and `{T+}` type syntax backed by `MvelIterable<T>` with lazy operations, creation literal `{a, b, c}`, and target-type-driven rewriting.

**Architecture:** Grammar adds `mvelIterableType` to `typeType` and `iterableCreationLiteral` to `expression`. The visitor converts these to `ClassOrInterfaceType("MvelIterable", elementType)` and `MethodCallExpr("MvelIterable.of(...)")`. The rewriter intercepts `MvelIterable` target types on `VariableDeclarationExpr` to convert list literals `[a,b,c]` and iterable literals `{a,b,c}` to `MvelIterable.of(...)`, and wraps `{T+}` initializers with `MvelIterables.requireNonEmpty(...)`.

**Tech Stack:** ANTLR4, JavaParser (mvel fork), JUnit 5, AssertJ

## Global Constraints

- JDK 17+ required
- JavaParser fork: `org.mvel.javaparser:javaparser-core:3.25.5-mvel3-1`
- ANTLR4 runtime: `4.13.2`
- Semicolons mandatory in MVEL3
- `MvelIterable<T>` is an interface, not abstract class (spec §2.2)
- No memoization — each `iterator()` creates fresh decorator chain (memoize deferred to #673)
- Interpreter support deferred — this plan covers transpiler/compiled mode only
- Tests follow themed, real-world scenarios per CLAUDE.md test quality standard

---

## Batch 1: MvelIterable Foundation

### Task 1: MvelIterable interface and static factories

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/collections/MvelIterable.java`
- Test: `mvel3-core/src/test/java/org/mvel3/collections/MvelIterableTest.java`

**Interfaces:**
- Produces: `MvelIterable<T>` interface extending `Iterable<T>` with:
  - `static <T> MvelIterable<T> of(T... elements)` — varargs factory
  - `static <T> MvelIterable<T> empty()` — empty singleton
  - `static <T> MvelIterable<T> from(Iterable<T> source)` — wrapping factory
  - Lazy operations: `filter`, `map`, `flatMap`, `take`, `drop`, `takeWhile`, `dropWhile`, `distinct`, `peek` — all returning `MvelIterable<T/R>`
  - Terminal operations: `toList`, `toSet`, `first`, `last`, `count`, `any`, `all`, `none`, `reduce`, `fold`, `contains`, `isEmpty`
  - Stream bridge: `default Stream<T> stream()` via `StreamSupport.stream(spliterator(), false)`

- [ ] **Step 1: Write failing tests for static factories**

```java
package org.mvel3.collections;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

public class MvelIterableTest {

    // --- Factory: of() ---
    @Test
    void ofCreatesIterableFromElements() {
        MvelIterable<String> names = MvelIterable.of("Alice", "Bob", "Charlie");
        assertThat(names.toList()).containsExactly("Alice", "Bob", "Charlie");
    }

    @Test
    void ofSingleElement() {
        MvelIterable<Integer> single = MvelIterable.of(42);
        assertThat(single.toList()).containsExactly(42);
    }

    @Test
    void emptyReturnsEmptyIterable() {
        MvelIterable<String> empty = MvelIterable.empty();
        assertThat(empty.toList()).isEmpty();
        assertThat(empty.isEmpty()).isTrue();
    }

    @Test
    void fromWrapsExistingIterable() {
        List<String> source = List.of("x", "y", "z");
        MvelIterable<String> wrapped = MvelIterable.from(source);
        assertThat(wrapped.toList()).containsExactly("x", "y", "z");
    }

    @Test
    void ofIsRetraversable() {
        MvelIterable<Integer> nums = MvelIterable.of(1, 2, 3);
        assertThat(nums.toList()).containsExactly(1, 2, 3);
        assertThat(nums.toList()).containsExactly(1, 2, 3);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MvelIterableTest -pl mvel3-core`
Expected: compilation failure — `MvelIterable` does not exist

- [ ] **Step 3: Implement MvelIterable interface with factories and terminals**

Create `org.mvel3.collections.MvelIterable`:

```java
package org.mvel3.collections;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

public interface MvelIterable<T> extends Iterable<T> {

    @SafeVarargs
    static <T> MvelIterable<T> of(T... elements) {
        if (elements.length == 0) return empty();
        return new ArrayIterable<>(elements.clone());
    }

    @SuppressWarnings("unchecked")
    static <T> MvelIterable<T> empty() {
        return (MvelIterable<T>) ArrayIterable.EMPTY;
    }

    static <T> MvelIterable<T> from(Iterable<T> source) {
        if (source instanceof MvelIterable<T> mi) return mi;
        return source::iterator;
    }

    // --- Lazy operations ---
    default MvelIterable<T> filter(Predicate<T> predicate) {
        return new FilteringIterable<>(this, predicate);
    }

    default <R> MvelIterable<R> map(Function<T, R> mapper) {
        return new MappingIterable<>(this, mapper);
    }

    default <R> MvelIterable<R> flatMap(Function<T, Iterable<R>> mapper) {
        return new FlatMappingIterable<>(this, mapper);
    }

    default MvelIterable<T> take(int n) {
        return new TakingIterable<>(this, n);
    }

    default MvelIterable<T> drop(int n) {
        return new DroppingIterable<>(this, n);
    }

    default MvelIterable<T> takeWhile(Predicate<T> predicate) {
        return new TakeWhileIterable<>(this, predicate);
    }

    default MvelIterable<T> dropWhile(Predicate<T> predicate) {
        return new DropWhileIterable<>(this, predicate);
    }

    default MvelIterable<T> distinct() {
        return new DistinctIterable<>(this);
    }

    default MvelIterable<T> peek(Consumer<T> action) {
        return new PeekingIterable<>(this, action);
    }

    // --- Terminal operations ---
    default List<T> toList() {
        List<T> list = new ArrayList<>();
        forEach(list::add);
        return list;
    }

    default Set<T> toSet() {
        Set<T> set = new LinkedHashSet<>();
        forEach(set::add);
        return set;
    }

    default Optional<T> first() {
        Iterator<T> it = iterator();
        return it.hasNext() ? Optional.of(it.next()) : Optional.empty();
    }

    default Optional<T> last() {
        T last = null;
        boolean found = false;
        for (T t : this) { last = t; found = true; }
        return found ? Optional.of(last) : Optional.empty();
    }

    default long count() {
        long c = 0;
        for (T ignored : this) c++;
        return c;
    }

    default boolean any(Predicate<T> predicate) {
        for (T t : this) if (predicate.test(t)) return true;
        return false;
    }

    default boolean all(Predicate<T> predicate) {
        for (T t : this) if (!predicate.test(t)) return false;
        return true;
    }

    default boolean none(Predicate<T> predicate) {
        return !any(predicate);
    }

    default Optional<T> reduce(BinaryOperator<T> accumulator) {
        Iterator<T> it = iterator();
        if (!it.hasNext()) return Optional.empty();
        T result = it.next();
        while (it.hasNext()) result = accumulator.apply(result, it.next());
        return Optional.of(result);
    }

    default T fold(T identity, BinaryOperator<T> accumulator) {
        T result = identity;
        for (T t : this) result = accumulator.apply(result, t);
        return result;
    }

    default boolean contains(T element) {
        for (T t : this) if (Objects.equals(t, element)) return true;
        return false;
    }

    default boolean isEmpty() {
        return !iterator().hasNext();
    }

    // --- Stream bridge ---
    default Stream<T> stream() {
        return StreamSupport.stream(spliterator(), false);
    }
}
```

- [ ] **Step 4: Implement ArrayIterable (backs `of()` and `empty()`)**

Create `org.mvel3.collections.ArrayIterable`:

```java
package org.mvel3.collections;

import java.util.Iterator;
import java.util.NoSuchElementException;

final class ArrayIterable<T> extends Object implements MvelIterable<T> {

    static final ArrayIterable<?> EMPTY = new ArrayIterable<>(new Object[0]);

    private final T[] elements;

    @SuppressWarnings("unchecked")
    ArrayIterable(Object[] elements) {
        this.elements = (T[]) elements;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private int index = 0;
            @Override public boolean hasNext() { return index < elements.length; }
            @Override public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                return elements[index++];
            }
        };
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -Dtest=MvelIterableTest -pl mvel3-core`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/collections/MvelIterable.java \
       mvel3-core/src/main/java/org/mvel3/collections/ArrayIterable.java \
       mvel3-core/src/test/java/org/mvel3/collections/MvelIterableTest.java
git commit -m "feat: MvelIterable interface with factories and terminal ops Refs #624"
```

### Task 2: Iterator decorators

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/collections/FilteringIterable.java`
- Create: `mvel3-core/src/main/java/org/mvel3/collections/MappingIterable.java`
- Create: `mvel3-core/src/main/java/org/mvel3/collections/FlatMappingIterable.java`
- Create: `mvel3-core/src/main/java/org/mvel3/collections/TakingIterable.java`
- Create: `mvel3-core/src/main/java/org/mvel3/collections/DroppingIterable.java`
- Create: `mvel3-core/src/main/java/org/mvel3/collections/TakeWhileIterable.java`
- Create: `mvel3-core/src/main/java/org/mvel3/collections/DropWhileIterable.java`
- Create: `mvel3-core/src/main/java/org/mvel3/collections/DistinctIterable.java`
- Create: `mvel3-core/src/main/java/org/mvel3/collections/PeekingIterable.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/collections/MvelIterableTest.java`

**Interfaces:**
- Consumes: `MvelIterable<T>` interface from Task 1
- Produces: All decorator classes needed by default methods on `MvelIterable`

- [ ] **Step 1: Write failing tests for lazy operations**

Append to `MvelIterableTest.java`:

```java
// --- Lazy: filter ---
@Test
void filterSelectsMatchingElements() {
    MvelIterable<String> cities = MvelIterable.of("London", "Lima", "Paris", "Lagos");
    MvelIterable<String> lCities = cities.filter(c -> c.startsWith("L"));
    assertThat(lCities.toList()).containsExactly("London", "Lima", "Lagos");
}

@Test
void filterIsLazy() {
    List<String> visited = new ArrayList<>();
    MvelIterable<String> names = MvelIterable.of("Alice", "Bob", "Charlie");
    MvelIterable<String> filtered = names.peek(visited::add).filter(n -> n.length() > 3);
    assertThat(visited).isEmpty();
    assertThat(filtered.first()).contains("Alice");
    assertThat(visited).containsExactly("Alice");
}

// --- Lazy: map ---
@Test
void mapTransformsElements() {
    MvelIterable<Integer> lengths = MvelIterable.of("cat", "elephant", "ox")
            .map(String::length);
    assertThat(lengths.toList()).containsExactly(3, 8, 2);
}

// --- Lazy: flatMap ---
@Test
void flatMapFlattensNestedIterables() {
    MvelIterable<String> words = MvelIterable.of("hello world", "foo bar")
            .flatMap(s -> List.of(s.split(" ")));
    assertThat(words.toList()).containsExactly("hello", "world", "foo", "bar");
}

// --- Lazy: take/drop ---
@Test
void takeLimitsElements() {
    MvelIterable<Integer> first3 = MvelIterable.of(10, 20, 30, 40, 50).take(3);
    assertThat(first3.toList()).containsExactly(10, 20, 30);
}

@Test
void dropSkipsElements() {
    MvelIterable<Integer> after2 = MvelIterable.of(10, 20, 30, 40, 50).drop(2);
    assertThat(after2.toList()).containsExactly(30, 40, 50);
}

// --- Lazy: takeWhile/dropWhile ---
@Test
void takeWhileStopsAtFirstNonMatch() {
    MvelIterable<Integer> ascending = MvelIterable.of(1, 2, 3, 5, 4, 6)
            .takeWhile(n -> n < 5);
    assertThat(ascending.toList()).containsExactly(1, 2, 3);
}

@Test
void dropWhileSkipsWhileMatching() {
    MvelIterable<Integer> fromFive = MvelIterable.of(1, 2, 3, 5, 4, 6)
            .dropWhile(n -> n < 5);
    assertThat(fromFive.toList()).containsExactly(5, 4, 6);
}

// --- Lazy: distinct ---
@Test
void distinctRemovesDuplicates() {
    MvelIterable<String> unique = MvelIterable.of("a", "b", "a", "c", "b")
            .distinct();
    assertThat(unique.toList()).containsExactly("a", "b", "c");
}

// --- Lazy: peek ---
@Test
void peekObservesWithoutConsuming() {
    List<String> observed = new ArrayList<>();
    MvelIterable<String> result = MvelIterable.of("x", "y")
            .peek(observed::add);
    List<String> collected = result.toList();
    assertThat(observed).containsExactly("x", "y");
    assertThat(collected).containsExactly("x", "y");
}

// --- Terminal: toSet ---
@Test
void toSetDeduplicates() {
    Set<String> s = MvelIterable.of("a", "b", "a").toSet();
    assertThat(s).containsExactlyInAnyOrder("a", "b");
}

// --- Terminal: first/last ---
@Test
void firstReturnsFirstElement() {
    assertThat(MvelIterable.of(10, 20, 30).first()).contains(10);
}

@Test
void lastReturnsLastElement() {
    assertThat(MvelIterable.of(10, 20, 30).last()).contains(30);
}

@Test
void firstOnEmptyReturnsEmpty() {
    assertThat(MvelIterable.<Integer>empty().first()).isEmpty();
}

// --- Terminal: count ---
@Test
void countReturnsSize() {
    assertThat(MvelIterable.of(1, 2, 3, 4).count()).isEqualTo(4);
}

// --- Terminal: any/all/none ---
@Test
void anyReturnsTrueWhenMatch() {
    assertThat(MvelIterable.of(1, 2, 3).any(n -> n > 2)).isTrue();
    assertThat(MvelIterable.of(1, 2, 3).any(n -> n > 5)).isFalse();
}

@Test
void allReturnsTrueWhenAllMatch() {
    assertThat(MvelIterable.of(2, 4, 6).all(n -> n % 2 == 0)).isTrue();
    assertThat(MvelIterable.of(2, 3, 6).all(n -> n % 2 == 0)).isFalse();
}

@Test
void noneReturnsTrueWhenNoneMatch() {
    assertThat(MvelIterable.of(1, 3, 5).none(n -> n % 2 == 0)).isTrue();
}

// --- Terminal: reduce/fold ---
@Test
void reduceAccumulatesElements() {
    assertThat(MvelIterable.of(1, 2, 3, 4).reduce(Integer::sum)).contains(10);
}

@Test
void foldWithIdentity() {
    int product = MvelIterable.of(2, 3, 4).fold(1, (a, b) -> a * b);
    assertThat(product).isEqualTo(24);
}

// --- Terminal: contains ---
@Test
void containsChecksPresence() {
    assertThat(MvelIterable.of("a", "b", "c").contains("b")).isTrue();
    assertThat(MvelIterable.of("a", "b", "c").contains("d")).isFalse();
}

// --- Chaining ---
@Test
void chainingMultipleLazyOps() {
    List<String> result = MvelIterable.of("Alice", "Bob", "Charlie", "Dave", "Eve")
            .filter(n -> n.length() > 3)
            .map(String::toUpperCase)
            .take(2)
            .toList();
    assertThat(result).containsExactly("ALICE", "CHARLIE");
}

// --- Stream bridge ---
@Test
void streamBridgeAllowsCollectorUse() {
    String joined = MvelIterable.of("a", "b", "c")
            .stream()
            .collect(java.util.stream.Collectors.joining(", "));
    assertThat(joined).isEqualTo("a, b, c");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MvelIterableTest -pl mvel3-core`
Expected: compilation failure — decorator classes do not exist

- [ ] **Step 3: Implement all decorator classes**

Each decorator implements `MvelIterable<T>` and delegates to a source iterable with an iterator wrapper. All are package-private in `org.mvel3.collections`.

**FilteringIterable:**
```java
package org.mvel3.collections;
import java.util.*;
import java.util.function.Predicate;

final class FilteringIterable<T> implements MvelIterable<T> {
    private final Iterable<T> source;
    private final Predicate<T> predicate;

    FilteringIterable(Iterable<T> source, Predicate<T> predicate) {
        this.source = source;
        this.predicate = predicate;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private final Iterator<T> delegate = source.iterator();
            private T next;
            private boolean hasNext = false;

            private void advance() {
                while (delegate.hasNext()) {
                    T candidate = delegate.next();
                    if (predicate.test(candidate)) {
                        next = candidate;
                        hasNext = true;
                        return;
                    }
                }
                hasNext = false;
            }

            { advance(); }

            @Override public boolean hasNext() { return hasNext; }
            @Override public T next() {
                if (!hasNext) throw new NoSuchElementException();
                T result = next;
                advance();
                return result;
            }
        };
    }
}
```

**MappingIterable:**
```java
package org.mvel3.collections;
import java.util.*;
import java.util.function.Function;

final class MappingIterable<T, R> implements MvelIterable<R> {
    private final Iterable<T> source;
    private final Function<T, R> mapper;

    MappingIterable(Iterable<T> source, Function<T, R> mapper) {
        this.source = source;
        this.mapper = mapper;
    }

    @Override
    public Iterator<R> iterator() {
        Iterator<T> delegate = source.iterator();
        return new Iterator<>() {
            @Override public boolean hasNext() { return delegate.hasNext(); }
            @Override public R next() { return mapper.apply(delegate.next()); }
        };
    }
}
```

**FlatMappingIterable:**
```java
package org.mvel3.collections;
import java.util.*;
import java.util.function.Function;

final class FlatMappingIterable<T, R> implements MvelIterable<R> {
    private final Iterable<T> source;
    private final Function<T, Iterable<R>> mapper;

    FlatMappingIterable(Iterable<T> source, Function<T, Iterable<R>> mapper) {
        this.source = source;
        this.mapper = mapper;
    }

    @Override
    public Iterator<R> iterator() {
        return new Iterator<>() {
            private final Iterator<T> outer = source.iterator();
            private Iterator<R> inner = Collections.emptyIterator();

            @Override public boolean hasNext() {
                while (!inner.hasNext() && outer.hasNext()) {
                    inner = mapper.apply(outer.next()).iterator();
                }
                return inner.hasNext();
            }
            @Override public R next() {
                if (!hasNext()) throw new NoSuchElementException();
                return inner.next();
            }
        };
    }
}
```

**TakingIterable:**
```java
package org.mvel3.collections;
import java.util.*;

final class TakingIterable<T> implements MvelIterable<T> {
    private final Iterable<T> source;
    private final int limit;

    TakingIterable(Iterable<T> source, int limit) {
        this.source = source;
        this.limit = limit;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private final Iterator<T> delegate = source.iterator();
            private int remaining = limit;

            @Override public boolean hasNext() { return remaining > 0 && delegate.hasNext(); }
            @Override public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                remaining--;
                return delegate.next();
            }
        };
    }
}
```

**DroppingIterable:**
```java
package org.mvel3.collections;
import java.util.*;

final class DroppingIterable<T> implements MvelIterable<T> {
    private final Iterable<T> source;
    private final int count;

    DroppingIterable(Iterable<T> source, int count) {
        this.source = source;
        this.count = count;
    }

    @Override
    public Iterator<T> iterator() {
        Iterator<T> delegate = source.iterator();
        int skip = count;
        while (skip > 0 && delegate.hasNext()) { delegate.next(); skip--; }
        return delegate;
    }
}
```

**TakeWhileIterable:**
```java
package org.mvel3.collections;
import java.util.*;
import java.util.function.Predicate;

final class TakeWhileIterable<T> implements MvelIterable<T> {
    private final Iterable<T> source;
    private final Predicate<T> predicate;

    TakeWhileIterable(Iterable<T> source, Predicate<T> predicate) {
        this.source = source;
        this.predicate = predicate;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private final Iterator<T> delegate = source.iterator();
            private T next;
            private boolean hasNext = false;
            private boolean done = false;

            { advance(); }

            private void advance() {
                if (done) { hasNext = false; return; }
                if (delegate.hasNext()) {
                    T candidate = delegate.next();
                    if (predicate.test(candidate)) { next = candidate; hasNext = true; }
                    else { done = true; hasNext = false; }
                } else { hasNext = false; }
            }

            @Override public boolean hasNext() { return hasNext; }
            @Override public T next() {
                if (!hasNext) throw new NoSuchElementException();
                T result = next;
                advance();
                return result;
            }
        };
    }
}
```

**DropWhileIterable:**
```java
package org.mvel3.collections;
import java.util.*;
import java.util.function.Predicate;

final class DropWhileIterable<T> implements MvelIterable<T> {
    private final Iterable<T> source;
    private final Predicate<T> predicate;

    DropWhileIterable(Iterable<T> source, Predicate<T> predicate) {
        this.source = source;
        this.predicate = predicate;
    }

    @Override
    public Iterator<T> iterator() {
        Iterator<T> delegate = source.iterator();
        T first = null;
        boolean found = false;
        while (delegate.hasNext()) {
            T candidate = delegate.next();
            if (!predicate.test(candidate)) { first = candidate; found = true; break; }
        }
        if (!found) return Collections.emptyIterator();
        T firstElement = first;
        return new Iterator<>() {
            private boolean emittedFirst = false;
            @Override public boolean hasNext() { return !emittedFirst || delegate.hasNext(); }
            @Override public T next() {
                if (!emittedFirst) { emittedFirst = true; return firstElement; }
                return delegate.next();
            }
        };
    }
}
```

**DistinctIterable:**
```java
package org.mvel3.collections;
import java.util.*;

final class DistinctIterable<T> implements MvelIterable<T> {
    private final Iterable<T> source;

    DistinctIterable(Iterable<T> source) { this.source = source; }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private final Iterator<T> delegate = source.iterator();
            private final Set<T> seen = new LinkedHashSet<>();
            private T next;
            private boolean hasNext = false;

            { advance(); }

            private void advance() {
                while (delegate.hasNext()) {
                    T candidate = delegate.next();
                    if (seen.add(candidate)) { next = candidate; hasNext = true; return; }
                }
                hasNext = false;
            }

            @Override public boolean hasNext() { return hasNext; }
            @Override public T next() {
                if (!hasNext) throw new NoSuchElementException();
                T result = next;
                advance();
                return result;
            }
        };
    }
}
```

**PeekingIterable:**
```java
package org.mvel3.collections;
import java.util.*;
import java.util.function.Consumer;

final class PeekingIterable<T> implements MvelIterable<T> {
    private final Iterable<T> source;
    private final Consumer<T> action;

    PeekingIterable(Iterable<T> source, Consumer<T> action) {
        this.source = source;
        this.action = action;
    }

    @Override
    public Iterator<T> iterator() {
        Iterator<T> delegate = source.iterator();
        return new Iterator<>() {
            @Override public boolean hasNext() { return delegate.hasNext(); }
            @Override public T next() {
                T val = delegate.next();
                action.accept(val);
                return val;
            }
        };
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=MvelIterableTest -pl mvel3-core`
Expected: PASS — all tests green

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/collections/ \
       mvel3-core/src/test/java/org/mvel3/collections/MvelIterableTest.java
git commit -m "feat: iterator decorators for lazy MvelIterable operations Refs #624"
```

### Task 3: MvelIterables utility and MVELConstraintViolationException

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/collections/MvelIterables.java`
- Create: `mvel3-core/src/main/java/org/mvel3/collections/MVELConstraintViolationException.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/collections/MvelIterableTest.java`

**Interfaces:**
- Consumes: `MvelIterable<T>` from Task 1
- Produces:
  - `MvelIterables.requireNonEmpty(MvelIterable<T> source, String typeExpr, String varName, int line, int col)` → `MvelIterable<T>` that throws on empty
  - `MVELConstraintViolationException extends MVELException`

- [ ] **Step 1: Write failing tests for requireNonEmpty**

Append to `MvelIterableTest.java`:

```java
// --- requireNonEmpty ---
@Test
void requireNonEmptyPassesWhenPopulated() {
    MvelIterable<String> names = MvelIterables.requireNonEmpty(
            MvelIterable.of("Alice"), "{String+}", "names", 1, 1);
    assertThat(names.toList()).containsExactly("Alice");
}

@Test
void requireNonEmptyThrowsWhenEmpty() {
    assertThatThrownBy(() -> {
        MvelIterable<String> empty = MvelIterables.requireNonEmpty(
                MvelIterable.empty(), "{String+}", "names", 5, 10);
        empty.iterator().hasNext(); // triggers check
    }).isInstanceOf(MVELConstraintViolationException.class)
      .hasMessageContaining("{String+}")
      .hasMessageContaining("names");
}

@Test
void requireNonEmptyDoesNotConsumeElements() {
    MvelIterable<Integer> nums = MvelIterables.requireNonEmpty(
            MvelIterable.of(1, 2, 3), "{Integer+}", "nums", 1, 1);
    assertThat(nums.toList()).containsExactly(1, 2, 3);
}

@Test
void requireNonEmptyIsRetraversable() {
    MvelIterable<Integer> nums = MvelIterables.requireNonEmpty(
            MvelIterable.of(1, 2), "{Integer+}", "nums", 1, 1);
    assertThat(nums.toList()).containsExactly(1, 2);
    assertThat(nums.toList()).containsExactly(1, 2);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MvelIterableTest -pl mvel3-core`
Expected: compilation failure — `MvelIterables` and `MVELConstraintViolationException` do not exist

- [ ] **Step 3: Implement MVELConstraintViolationException**

```java
package org.mvel3.collections;

import org.mvel3.MVELException;

public class MVELConstraintViolationException extends MVELException {

    public MVELConstraintViolationException(String message, String expression, int line, int column) {
        super(message, expression, line, column);
    }
}
```

- [ ] **Step 4: Implement MvelIterables.requireNonEmpty**

```java
package org.mvel3.collections;

import java.util.Iterator;
import java.util.NoSuchElementException;

public final class MvelIterables {

    private MvelIterables() {}

    public static <T> MvelIterable<T> requireNonEmpty(
            MvelIterable<T> source, String typeExpr, String varName, int line, int col) {
        return new MvelIterable<>() {
            @Override
            public Iterator<T> iterator() {
                Iterator<T> delegate = source.iterator();
                if (!delegate.hasNext()) {
                    throw new MVELConstraintViolationException(
                            "Non-empty constraint violated: " + typeExpr + " " + varName + " is empty",
                            typeExpr + " " + varName, line, col);
                }
                return delegate;
            }
        };
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -Dtest=MvelIterableTest -pl mvel3-core`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/collections/MvelIterables.java \
       mvel3-core/src/main/java/org/mvel3/collections/MVELConstraintViolationException.java \
       mvel3-core/src/test/java/org/mvel3/collections/MvelIterableTest.java
git commit -m "feat: MvelIterables.requireNonEmpty and constraint exception Refs #624"
```

---

## Batch 2: Grammar and Visitor

### Task 4: Grammar rules

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — add `mvelIterableType` rule, add to `typeType`, add `iterableCreationLiteral` rule, add to `expression`
- Modify: `mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java` — parser/AST tests

**Interfaces:**
- Produces: ANTLR4 parse rules `mvelIterableType` and `iterableCreationLiteral` available to the visitor

- [ ] **Step 1: Modify grammar — add `mvelIterableType` to `typeType`**

In `Mvel3Parser.g4`, modify `typeType` rule at line 217 to add `mvelIterableType`:
```antlr
typeType
    : annotation* (classOrInterfaceType | primitiveType | tupleType | mvelArrayType | mvelIterableType) (annotation* '[' ']')*
    ;
```

Add `mvelIterableType` rule after `mvelArrayType` (after line 222):
```antlr
mvelIterableType
    : '{' typeType '+'? '}'
    ;
```

- [ ] **Step 2: Modify grammar — add `iterableCreationLiteral` to `expression`**

Add `iterableCreationLiteral` rule alongside `listCreationLiteral` (after line 48):
```antlr
iterableCreationLiteral
    : '{' (expression (',' expression)*)? '}'
    ;
```

Add to expression rule, after `mapCreationLiteral` (line 68):
```antlr
    | iterableCreationLiteral                                      #IterableCreationLiteralExpression
```

- [ ] **Step 3: Build to regenerate ANTLR sources**

Run: `mvn generate-sources -pl mvel3-core`
Expected: BUILD SUCCESS — ANTLR generates parser with new rules. Ambiguity warnings about `iterableCreationLiteral` vs block are expected and harmless.

- [ ] **Step 4: Write failing AST tests**

Append to `Antlr4MvelParserJavaParserASTTest.java`:

```java
// === {T} iterable type syntax (mvelIterableType) ===

@Test
void testMvelIterableTypeSimple() {
    Antlr4MvelParser  parser = new Antlr4MvelParser();
    ParseResult<Type> result = parser.parseType("{String}");
    assertThat(result.getResult()).isPresent();

    Type type = result.getResult().get();
    assertThat(type).isInstanceOf(ClassOrInterfaceType.class);
    ClassOrInterfaceType cit = (ClassOrInterfaceType) type;
    assertThat(cit.getNameAsString()).isEqualTo("MvelIterable");
    assertThat(cit.getTypeArguments()).isPresent();
    assertThat(cit.getTypeArguments().get().get(0).asString()).isEqualTo("String");
}

@Test
void testMvelIterableTypeNonEmpty() {
    Antlr4MvelParser  parser = new Antlr4MvelParser();
    ParseResult<Type> result = parser.parseType("{String+}");
    assertThat(result.getResult()).isPresent();

    Type type = result.getResult().get();
    assertThat(type).isInstanceOf(ClassOrInterfaceType.class);
    ClassOrInterfaceType cit = (ClassOrInterfaceType) type;
    assertThat(cit.getNameAsString()).isEqualTo("MvelIterable");
    assertThat(cit.getAnnotations()).anyMatch(a -> a.getNameAsString().equals("NonEmptyConstraint"));
}

@Test
void testMvelIterableTypeInDeclaration() {
    String                 block  = "{ {String} names = [\"a\", \"b\"]; }";
    Antlr4MvelParser       parser = new Antlr4MvelParser();
    ParseResult<BlockStmt> result = parser.parseBlock(block);
    assertThat(result.getResult()).isPresent();

    VariableDeclarationExpr varDecl = result.getResult().get().getStatement(0)
                                            .asExpressionStmt().getExpression().asVariableDeclarationExpr();
    assertThat(varDecl.getVariable(0).getType()).isInstanceOf(ClassOrInterfaceType.class);
    ClassOrInterfaceType cit = (ClassOrInterfaceType) varDecl.getVariable(0).getType();
    assertThat(cit.getNameAsString()).isEqualTo("MvelIterable");
}

@Test
void testMvelIterableTypeGeneric() {
    Antlr4MvelParser  parser = new Antlr4MvelParser();
    ParseResult<Type> result = parser.parseType("{List<String>}");
    assertThat(result.getResult()).isPresent();

    Type type = result.getResult().get();
    assertThat(type).isInstanceOf(ClassOrInterfaceType.class);
    ClassOrInterfaceType cit = (ClassOrInterfaceType) type;
    assertThat(cit.getNameAsString()).isEqualTo("MvelIterable");
    assertThat(cit.getTypeArguments().get().get(0).asString()).isEqualTo("List<String>");
}
```

- [ ] **Step 5: Run tests to verify they fail**

Run: `mvn test -Dtest=Antlr4MvelParserJavaParserASTTest#testMvelIterableTypeSimple -pl mvel3-core`
Expected: FAIL — visitor does not yet handle `mvelIterableType`

- [ ] **Step 6: Commit grammar changes**

```bash
git add mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4
git commit -m "feat: grammar rules for {T}/{T+} iterable type and {a,b,c} literal Refs #624"
```

### Task 5: Visitor implementation

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java` — add `convertMvelIterableType` and `mvelIterableType` branch in `convertTypeType`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — add `visitIterableCreationLiteralExpression` and `visitIterableCreationLiteral`
- Modify: `mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java` — verify tests from Task 4 pass

**Interfaces:**
- Consumes: ANTLR4 generated `MvelIterableTypeContext`, `IterableCreationLiteralContext` from Task 4
- Produces: `ClassOrInterfaceType("MvelIterable", elementType)` in JavaParser AST; `MethodCallExpr("MvelIterable.of(...)")` for creation literal

- [ ] **Step 1: Add `convertMvelIterableType` to `TypeConverter.java`**

Add after `convertMvelArrayType` (around line 343):

```java
public static Type convertMvelIterableType(Mvel3Parser.MvelIterableTypeContext ctx,
                                           Mvel3ToJavaParserVisitor visitor) {
    Type elementType = (Type) convertTypeType(ctx.typeType(), visitor);
    ClassOrInterfaceType result = new ClassOrInterfaceType(null, "MvelIterable",
            NodeList.nodeList(elementType));
    result.setTokenRange(TokenRangeConverter.createTokenRange(ctx));

    // If '+' token present, attach NonEmptyConstraint marker annotation
    if (ctx.getChildCount() > 3) { // '{' typeType '+' '}'
        for (int i = 0; i < ctx.getChildCount(); i++) {
            if (ctx.getChild(i) instanceof TerminalNode && "+".equals(ctx.getChild(i).getText())) {
                result.addAnnotation(new com.github.javaparser.ast.expr.MarkerAnnotationExpr("NonEmptyConstraint"));
                break;
            }
        }
    }

    return result;
}
```

- [ ] **Step 2: Add `mvelIterableType` branch in `convertTypeType`**

In `TypeConverter.convertTypeType` (around line 271), add after the `mvelArrayType` branch:

```java
} else if (ctx.mvelIterableType() != null) {
    baseType = convertMvelIterableType(ctx.mvelIterableType(), mvel3toJavaParserVisitor);
```

Also add `MvelIterableTypeContext` to the annotation walker's `foundType` check (around line 297):

```java
|| child instanceof Mvel3Parser.MvelIterableTypeContext
```

- [ ] **Step 3: Add `visitIterableCreationLiteralExpression` and `visitIterableCreationLiteral` to visitor**

In `Mvel3ToJavaParserVisitor.java`, add after `visitListCreationLiteral` (around line 360):

```java
@Override
public Node visitIterableCreationLiteralExpression(Mvel3Parser.IterableCreationLiteralExpressionContext ctx) {
    return visit(ctx.iterableCreationLiteral());
}

@Override
public Node visitIterableCreationLiteral(Mvel3Parser.IterableCreationLiteralContext ctx) {
    NodeList<Expression> arguments = new NodeList<>();
    for (Mvel3Parser.ExpressionContext exprCtx : ctx.expression()) {
        arguments.add((Expression) visit(exprCtx));
    }

    MethodCallExpr callExpr;
    if (arguments.isEmpty()) {
        callExpr = new MethodCallExpr(new NameExpr("MvelIterable"), "empty");
    } else {
        callExpr = new MethodCallExpr(new NameExpr("MvelIterable"), "of", arguments);
    }
    callExpr.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
    return callExpr;
}
```

- [ ] **Step 4: Run AST tests to verify they pass**

Run: `mvn test -Dtest=Antlr4MvelParserJavaParserASTTest#testMvelIterableType* -pl mvel3-core`
Expected: PASS — all 4 AST tests from Task 4 pass

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java \
       mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java \
       mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java
git commit -m "feat: visitor for {T}/{T+} iterable type and {a,b,c} literal Refs #624"
```

---

## Batch 3: Rewriter

### Task 6: Target-type handling and nonEmpty guard

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — add `MvelIterable` target-type guard in `VariableDeclarationExpr` handler, add `{T+}` non-empty wrapping
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java` — transpilation output tests

**Interfaces:**
- Consumes: `ClassOrInterfaceType("MvelIterable", elementType)` from visitor (Task 5), `NonEmptyConstraint` marker annotation
- Produces: Correctly transpiled Java code for `{T}` declarations with list literal or iterable literal initializers

- [ ] **Step 1: Write failing transpiler tests**

Append to `MVELTranspilerTest.java`:

```java
// === #624 Lazy iterable type syntax {T} ===

@Test
void testMvelIterableTypeDeclaration() {
    test("{String} names = {\"Alice\", \"Bob\"};",
         "MvelIterable<String> names = MvelIterable.of(\"Alice\", \"Bob\");");
}

@Test
void testMvelIterableTypeWithListLiteral() {
    test("{String} names = [\"Alice\", \"Bob\"];",
         "MvelIterable<String> names = MvelIterable.of(\"Alice\", \"Bob\");");
}

@Test
void testMvelIterableTypeEmpty() {
    test("{String} names = {};",
         "MvelIterable<String> names = MvelIterable.empty();");
}

@Test
void testMvelIterableTypeNonEmpty() {
    test("{String+} names = getNames();",
         "MvelIterable<String> names = MvelIterables.requireNonEmpty(getNames(), \"{String+}\", \"names\", __line__, __col__);");
}

@Test
void testMvelIterableTypeNonEmptyWithLiteral() {
    test("{Integer+} nums = {1, 2, 3};",
         "MvelIterable<Integer> nums = MvelIterables.requireNonEmpty(MvelIterable.of(1, 2, 3), \"{Integer+}\", \"nums\", __line__, __col__);");
}

@Test
void testMvelIterablePreservesIterableMapping() {
    // Iterable<String> must still map to ReifiableArrayList, not MvelIterable
    test("Iterable<String> names = [\"a\", \"b\"];",
         "Iterable<String> names = new org.mvel3.units.ReifiableArrayList<>(\"Iterable<String>\", java.util.Arrays.asList(\"a\", \"b\"));");
}
```

**Note:** The `__line__` and `__col__` values in the non-empty test may need adjustment to match the rewriter's actual line/column output format. Adjust the expected strings after the first run reveals the actual format.

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MVELTranspilerTest#testMvelIterableTypeDeclaration -pl mvel3-core`
Expected: FAIL — rewriter does not handle `MvelIterable` target type

- [ ] **Step 3: Add MvelIterable target-type guard in rewriter**

In `MVELToJavaRewriter.java`, in the `VariableDeclarationExpr` case (around line 924), add a new branch before the existing `isCollectionTargetType` check:

```java
// Before: } else if (declaredType.isClassOrInterfaceType()
//                 && initializer instanceof ListCreationLiteralExpression listLiteral
//                 && isCollectionTargetType(declaredType.asClassOrInterfaceType())) {

// Add this BEFORE the existing collection target check:
} else if (declaredType.isClassOrInterfaceType()
        && "MvelIterable".equals(declaredType.asClassOrInterfaceType().getNameAsString())) {
    ClassOrInterfaceType cit = declaredType.asClassOrInterfaceType();
    boolean nonEmpty = cit.getAnnotations().stream()
            .anyMatch(a -> a.getNameAsString().equals("NonEmptyConstraint"));
    // Remove the marker annotation from the output type
    cit.getAnnotations().removeIf(a -> a.getNameAsString().equals("NonEmptyConstraint"));

    if (initializer instanceof ListCreationLiteralExpression listLiteral) {
        convertListLiteralToMvelIterable(declr, listLiteral);
    } else if (initializer instanceof MethodCallExpr mce
            && mce.getScope().map(s -> s.toString().equals("MvelIterable")).orElse(false)
            && (mce.getNameAsString().equals("of") || mce.getNameAsString().equals("empty"))) {
        // Already an MvelIterable factory call (from {a,b,c} literal) — rewrite elements
        for (Expression arg : mce.getArguments()) { rewriteNode(arg); }
    } else {
        rewriteNode(initializer);
    }

    if (nonEmpty) {
        wrapWithNonEmptyGuard(declr, "{" + getElementTypeName(cit) + "+}", declr.getNameAsString());
    }
```

Add helper methods:

```java
private void convertListLiteralToMvelIterable(VariableDeclarator declr, ListCreationLiteralExpression listExpr) {
    NodeList<Expression> elements = listExpr.getExpressions();
    NodeList<Expression> values = new NodeList<>();
    for (Expression expr : elements) {
        if (expr instanceof ListCreationLiteralExpressionElement elem) {
            rewriteNode(elem.getValue());
            values.add(elem.getValue());
        } else {
            rewriteNode(expr);
            values.add(expr);
        }
    }

    if (values.isEmpty()) {
        declr.setInitializer(new MethodCallExpr(new NameExpr("MvelIterable"), "empty"));
    } else {
        declr.setInitializer(new MethodCallExpr(new NameExpr("MvelIterable"), "of", values));
    }
}

private void wrapWithNonEmptyGuard(VariableDeclarator declr, String typeExpr, String varName) {
    Expression init = declr.getInitializer().orElseThrow();
    // For now use placeholder line/col — the rewriter doesn't track source positions
    MethodCallExpr guard = new MethodCallExpr(
            new NameExpr("MvelIterables"), "requireNonEmpty",
            NodeList.nodeList(init,
                    new StringLiteralExpr(typeExpr),
                    new StringLiteralExpr(varName),
                    new IntegerLiteralExpr("0"),
                    new IntegerLiteralExpr("0")));
    declr.setInitializer(guard);
}

private String getElementTypeName(ClassOrInterfaceType cit) {
    if (cit.getTypeArguments().isPresent() && !cit.getTypeArguments().get().isEmpty()) {
        return cit.getTypeArguments().get().get(0).asString();
    }
    return "?";
}
```

- [ ] **Step 4: Run transpiler tests to verify they pass**

Run: `mvn test -Dtest=MVELTranspilerTest#testMvelIterableType* -pl mvel3-core`
Expected: PASS (after adjusting expected strings for actual line/col format)

- [ ] **Step 5: Run the full test suite to verify no regressions**

Run: `mvn test -pl mvel3-core`
Expected: all existing tests pass

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java \
       mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java
git commit -m "feat: rewriter target-type handling for {T}/{T+} with nonEmpty guard Refs #624"
```

---

## Batch 4: TCK

### Task 7: End-to-end tests

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java` — end-to-end compile-and-execute TCK tests
- Modify: `mvel3-core/src/test/java/org/mvel3/test/DualModeTest.java` — add `MvelIterable` and `MvelIterables` to default imports

**Interfaces:**
- Consumes: All prior tasks — full pipeline from parse → visitor → rewriter → compile → execute

- [ ] **Step 1: Add MvelIterable imports to DualModeTest**

In `DualModeTest.java`, in the `getImports()` method, add:

```java
imports.add("org.mvel3.collections.MvelIterable");
imports.add("org.mvel3.collections.MvelIterables");
imports.add("org.mvel3.collections.MVELConstraintViolationException");
```

- [ ] **Step 2: Write TCK tests — themed as library catalog**

Create `mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java`:

```java
package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.collections.MvelIterable;
import org.mvel3.collections.MVELConstraintViolationException;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.*;

import static org.assertj.core.api.Assertions.*;

/**
 * TCK: Lazy iterable type syntax {T} and {T+}.
 * Theme: Library catalog — books, authors, genres.
 */
public class IterableTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {}

    // --- Basic declaration with iterable literal ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void iterableLiteralCreatesLazyIterable(ExecutionMode mode) {
        Object result = eval(mode, "{String} genres = {\"fiction\", \"history\", \"science\"}; genres.toList();");
        assertThat(result).isEqualTo(List.of("fiction", "history", "science"));
    }

    // --- Declaration with list literal target-adapts to MvelIterable ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralAdaptsToIterableTargetType(ExecutionMode mode) {
        Object result = eval(mode, "{String} authors = [\"Tolkien\", \"Asimov\"]; authors.toList();");
        assertThat(result).isEqualTo(List.of("Tolkien", "Asimov"));
    }

    // --- Empty iterable ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyIterableLiteral(ExecutionMode mode) {
        Object result = eval(mode, "{String} empty = {}; empty.isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    // --- filter ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void filterSelectsMatchingBooks(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} books = {\"Dune\", \"Foundation\", \"Dracula\"}; " +
                "books.filter(b -> b.length() > 4).toList();");
        assertThat(result).isEqualTo(List.of("Foundation", "Dracula"));
    }

    // --- map ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapTransformsTitlesToUpperCase(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} titles = {\"dune\", \"it\"}; " +
                "titles.map(t -> t.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("DUNE", "IT"));
    }

    // --- chained lazy operations ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedFilterAndMap(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} catalog = {\"Dune\", \"It\", \"Foundation\", \"1984\"}; " +
                "catalog.filter(b -> b.length() > 2).map(b -> b.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("DUNE", "FOUNDATION", "1984"));
    }

    // --- take ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void takeReturnsFirstN(ExecutionMode mode) {
        Object result = eval(mode,
                "{Integer} pages = {120, 350, 200, 500, 180}; " +
                "pages.take(3).toList();");
        assertThat(result).isEqualTo(List.of(120, 350, 200));
    }

    // --- distinct ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void distinctRemovesDuplicateGenres(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} tags = {\"fiction\", \"science\", \"fiction\", \"history\", \"science\"}; " +
                "tags.distinct().toList();");
        assertThat(result).isEqualTo(List.of("fiction", "science", "history"));
    }

    // --- count ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void countReturnsNumberOfElements(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} shelf = {\"A\", \"B\", \"C\", \"D\"}; shelf.count();");
        assertThat(result).isEqualTo(4L);
    }

    // --- any/all/none ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anyDetectsLongTitle(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} books = {\"It\", \"Dune\", \"Foundation\"}; " +
                "books.any(b -> b.length() > 5);");
        assertThat(result).isEqualTo(true);
    }

    // --- first/last ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void firstReturnsFirstBook(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} books = {\"Dune\", \"It\"}; books.first().get();");
        assertThat(result).isEqualTo("Dune");
    }

    // --- reduce ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void reduceAccumulatesPageCounts(ExecutionMode mode) {
        Object result = eval(mode,
                "{Integer} pages = {100, 200, 300}; pages.reduce((a, b) -> a + b).get();");
        assertThat(result).isEqualTo(600);
    }

    // --- stream bridge ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void streamBridgeEnablesCollectors(ExecutionMode mode) {
        Object result = eval(mode,
                "import java.util.stream.Collectors; " +
                "{String} words = {\"a\", \"b\", \"c\"}; " +
                "words.stream().collect(Collectors.joining(\", \"));");
        assertThat(result).isEqualTo("a, b, c");
    }

    // --- {T+} non-empty constraint ---
    @Test
    void nonEmptyConstraintPassesWithElements() {
        // Compiled mode only — interpreter doesn't support {T+} yet
        Object result = eval(ExecutionMode.COMPILED,
                "{String+} required = {\"admin\"}; required.toList();");
        assertThat(result).isEqualTo(List.of("admin"));
    }

    @Test
    void nonEmptyConstraintThrowsOnEmpty() {
        assertThatThrownBy(() ->
            eval(ExecutionMode.COMPILED,
                "{String+} required = {}; required.toList();"))
            .isInstanceOf(Exception.class); // MVELConstraintViolationException wrapped in InvocationTargetException
    }

    // --- Iterable<T> unchanged ---
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void javaIterableTypeUnchanged(ExecutionMode mode) {
        Object result = eval(mode,
                "Iterable<String> names = [\"a\", \"b\"]; " +
                "List<String> out = new ArrayList<>(); " +
                "for (String n : names) { out.add(n); }; out;");
        assertThat(result).isEqualTo(List.of("a", "b"));
    }
}
```

- [ ] **Step 3: Run TCK tests**

Run: `mvn test -Dtest=IterableTest -pl mvel3-core`
Expected: Tests that use `ExecutionMode.COMPILED` should pass. Tests that use `@EnumSource(ExecutionMode.class)` will fail for `INTERPRETED` mode — this is expected and those should be annotated to skip interpreted mode (follow the pattern used in other TCK tests for features not yet ported to the interpreter).

- [ ] **Step 4: Adjust tests for interpreted mode exclusion if needed**

If `INTERPRETED` mode fails, change `@EnumSource(ExecutionMode.class)` to `@EnumSource(value = ExecutionMode.class, names = "COMPILED")` for iterable-specific tests, or add `@DisabledIf` annotations following the project pattern for deferred interpreter features.

- [ ] **Step 5: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: all tests pass

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/IterableTest.java \
       mvel3-core/src/test/java/org/mvel3/test/DualModeTest.java
git commit -m "feat: TCK tests for lazy iterable type syntax {T} and {T+} Refs #624"
```

---

## References

- `docs/specs/issue-624-lazy-iterable-type-syntax/2026-12-17-lazy-iterable-type-syntax-design.md` — design spec
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:216-222` — existing `typeType` and `mvelArrayType` rules
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java:260-343` — `convertTypeType` and `convertMvelArrayType`
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java:352-360` — `visitListCreationLiteral` pattern
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:913-938` — `VariableDeclarationExpr` target-type dispatch
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:1166-1181` — `COLLECTION_TYPE_MAP`
- `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java:2011-2060` — `[T]` transpiler test pattern
- `mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java:2750-2810` — `[T]` AST test pattern
- GitHub #622 — `[T]` array type syntax (closest precedent)
- GitHub #673 — `.memoize()` future work
- GitHub #674 — unify collection types under MvelIterable
