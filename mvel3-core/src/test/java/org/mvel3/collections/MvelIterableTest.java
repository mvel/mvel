package org.mvel3.collections;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class MvelIterableTest {

    // === Static factories ===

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

    // === Lazy: filter ===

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
        assertThat(visited).as("no elements visited before terminal op").isEmpty();
        List<String> result = filtered.toList();
        assertThat(result).containsExactly("Alice", "Charlie");
        assertThat(visited).containsExactly("Alice", "Bob", "Charlie");
    }

    // === Lazy: map ===

    @Test
    void mapTransformsElements() {
        MvelIterable<Integer> lengths = MvelIterable.of("cat", "elephant", "ox")
                .map(String::length);
        assertThat(lengths.toList()).containsExactly(3, 8, 2);
    }

    // === Lazy: flatMap ===

    @Test
    void flatMapFlattensNestedIterables() {
        MvelIterable<String> words = MvelIterable.of("hello world", "foo bar")
                .flatMap(s -> List.of(s.split(" ")));
        assertThat(words.toList()).containsExactly("hello", "world", "foo", "bar");
    }

    // === Lazy: take/drop ===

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

    // === Lazy: takeWhile/dropWhile ===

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

    // === Lazy: distinct ===

    @Test
    void distinctRemovesDuplicates() {
        MvelIterable<String> unique = MvelIterable.of("a", "b", "a", "c", "b")
                .distinct();
        assertThat(unique.toList()).containsExactly("a", "b", "c");
    }

    // === Lazy: peek ===

    @Test
    void peekObservesWithoutConsuming() {
        List<String> observed = new ArrayList<>();
        MvelIterable<String> result = MvelIterable.of("x", "y")
                .peek(observed::add);
        List<String> collected = result.toList();
        assertThat(observed).containsExactly("x", "y");
        assertThat(collected).containsExactly("x", "y");
    }

    // === Terminal: toSet ===

    @Test
    void toSetDeduplicates() {
        Set<String> s = MvelIterable.of("a", "b", "a").toSet();
        assertThat(s).containsExactlyInAnyOrder("a", "b");
    }

    // === Terminal: first/last ===

    @Test
    void findFirstReturnsFirstElement() {
        assertThat(MvelIterable.of(10, 20, 30).findFirst()).contains(10);
    }

    @Test
    void findLastReturnsLastElement() {
        assertThat(MvelIterable.of(10, 20, 30).findLast()).contains(30);
    }

    @Test
    void findFirstOnEmptyReturnsEmpty() {
        assertThat(MvelIterable.<Integer>empty().findFirst()).isEmpty();
    }

    @Test
    void findFirstWithNullElementReturnsEmptyOptional() {
        MvelIterable<String> withNull = MvelIterable.of(null, "a");
        assertThat(withNull.findFirst()).isEmpty();
    }

    @Test
    void findLastWithNullElementReturnsEmptyOptional() {
        MvelIterable<String> withNull = MvelIterable.of("a", null);
        assertThat(withNull.findLast()).isEmpty();
    }

    // === Terminal: count ===

    @Test
    void countReturnsSize() {
        assertThat(MvelIterable.of(1, 2, 3, 4).count()).isEqualTo(4);
    }

    // === Terminal: any/all/none ===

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

    // === Terminal: reduce/fold ===

    @Test
    void reduceAccumulatesElements() {
        assertThat(MvelIterable.of(1, 2, 3, 4).reduce(Integer::sum)).contains(10);
    }

    @Test
    void foldWithIdentity() {
        int product = MvelIterable.of(2, 3, 4).fold(1, (a, b) -> a * b);
        assertThat(product).isEqualTo(24);
    }

    // === Terminal: contains ===

    @Test
    void containsChecksPresence() {
        assertThat(MvelIterable.of("a", "b", "c").contains("b")).isTrue();
        assertThat(MvelIterable.of("a", "b", "c").contains("d")).isFalse();
    }

    // === Chaining ===

    @Test
    void chainingMultipleLazyOps() {
        List<String> result = MvelIterable.of("Alice", "Bob", "Charlie", "Dave", "Eve")
                .filter(n -> n.length() > 3)
                .map(String::toUpperCase)
                .take(2)
                .toList();
        assertThat(result).containsExactly("ALICE", "CHARLIE");
    }

    // === Stream bridge ===

    @Test
    void streamBridgeAllowsCollectorUse() {
        String joined = MvelIterable.of("a", "b", "c")
                .stream()
                .collect(Collectors.joining(", "));
        assertThat(joined).isEqualTo("a, b, c");
    }

    // === requireNonEmpty ===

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
            empty.iterator().hasNext();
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

    // --- Memoization ---

    @Test
    void memoizeCachesElements() {
        int[] evalCount = {0};
        MvelIterable<Integer> source = MvelIterable.of(1, 2, 3)
                .map(n -> { evalCount[0]++; return n * 10; });
        MvelIterable<Integer> memo = source.memoize();
        assertThat(memo.toList()).containsExactly(10, 20, 30);
        assertThat(evalCount[0]).isEqualTo(3);
        assertThat(memo.toList()).containsExactly(10, 20, 30);
        assertThat(evalCount[0]).isEqualTo(3);
    }

    @Test
    void memoizeIsIdempotent() {
        MvelIterable<String> memo = MvelIterable.of("a", "b").memoize();
        assertThat(memo.memoize()).isSameAs(memo);
    }

    @Test
    void memoizePreservesOrder() {
        MvelIterable<Integer> memo = MvelIterable.of(3, 1, 4, 1, 5).memoize();
        assertThat(memo.toList()).containsExactly(3, 1, 4, 1, 5);
    }

    @Test
    void memoizeOfEmptyIsEmpty() {
        MvelIterable<String> memo = MvelIterable.<String>empty().memoize();
        assertThat(memo.isEmpty()).isTrue();
        assertThat(memo.toList()).isEmpty();
    }

    @Test
    void memoizePartialThenFullIteration() {
        MvelIterable<Integer> memo = MvelIterable.of(1, 2, 3, 4, 5).memoize();
        assertThat(memo.take(2).toList()).containsExactly(1, 2);
        assertThat(memo.toList()).containsExactly(1, 2, 3, 4, 5);
    }

    @Test
    void memoizeChainsWithFilterAndMap() {
        MvelIterable<String> memo = MvelIterable.of(1, 2, 3, 4, 5)
                .filter(n -> n % 2 != 0)
                .map(n -> "v" + n)
                .memoize();
        assertThat(memo.toList()).containsExactly("v1", "v3", "v5");
        assertThat(memo.toList()).containsExactly("v1", "v3", "v5");
    }
}
