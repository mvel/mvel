package org.mvel3.units;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class PredicateCombinatorTest {

    @Test
    void predicate1AndCombinesTwoPredicates() {
        Predicate1<Integer> positive = n -> n > 0;
        Predicate1<Integer> even = n -> n % 2 == 0;
        assertThat(positive.and(even).test(4)).isTrue();
        assertThat(positive.and(even).test(3)).isFalse();
        assertThat(positive.and(even).test(-2)).isFalse();
    }

    @Test
    void predicate1OrCombinesTwoPredicates() {
        Predicate1<Integer> positive = n -> n > 0;
        Predicate1<Integer> even = n -> n % 2 == 0;
        assertThat(positive.or(even).test(3)).isTrue();
        assertThat(positive.or(even).test(-2)).isTrue();
        assertThat(positive.or(even).test(-3)).isFalse();
    }

    @Test
    void predicate1NegateInvertsPredicate() {
        Predicate1<Integer> positive = n -> n > 0;
        assertThat(positive.negate().test(-1)).isTrue();
        assertThat(positive.negate().test(1)).isFalse();
    }

    @Test
    void predicate2AndScalesWithArity() {
        Predicate2<String, Integer> longEnough = (s, n) -> s.length() >= n;
        Predicate2<String, Integer> startsWithA = (s, n) -> s.startsWith("A");
        assertThat(longEnough.and(startsWithA).test("Alice", 3)).isTrue();
        assertThat(longEnough.and(startsWithA).test("Al", 3)).isFalse();
        assertThat(longEnough.and(startsWithA).test("Bob", 3)).isFalse();
    }

    @Test
    void consumer1AndThenChains() {
        StringBuilder sb = new StringBuilder();
        Consumer1<String> append = s -> sb.append(s);
        Consumer1<String> appendBang = s -> sb.append("!");
        append.andThen(appendBang).accept("hello");
        assertThat(sb.toString()).isEqualTo("hello!");
    }

    @Test
    void consumer2AndThenScalesWithArity() {
        StringBuilder sb = new StringBuilder();
        Consumer2<String, Integer> appendN = (s, n) -> sb.append(s.repeat(n));
        Consumer2<String, Integer> appendDone = (s, n) -> sb.append("-done");
        appendN.andThen(appendDone).accept("ab", 2);
        assertThat(sb.toString()).isEqualTo("abab-done");
    }
}
