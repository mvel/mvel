package org.mvel3.units;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class FunctionalTypeTest {

    @Test
    void function1AppliesCorrectly() {
        Function1<String, Integer> strlen = s -> s.length();
        assertThat(strlen.apply("hello")).isEqualTo(5);
    }

    @Test
    void function2AppliesCorrectly() {
        Function2<Integer, Integer, Integer> add = (a, b) -> a + b;
        assertThat(add.apply(3, 4)).isEqualTo(7);
    }

    @Test
    void consumer1AcceptsCorrectly() {
        StringBuilder sb = new StringBuilder();
        Consumer1<String> append = sb::append;
        append.accept("hello");
        assertThat(sb.toString()).isEqualTo("hello");
    }

    @Test
    void consumer2AcceptsCorrectly() {
        StringBuilder sb = new StringBuilder();
        Consumer2<String, Integer> appendWithCount = (s, n) -> {
            for (int i = 0; i < n; i++) sb.append(s);
        };
        appendWithCount.accept("x", 3);
        assertThat(sb.toString()).isEqualTo("xxx");
    }

    @Test
    void predicate1TestsCorrectly() {
        Predicate1<Integer> isPositive = n -> n > 0;
        assertThat(isPositive.test(5)).isTrue();
        assertThat(isPositive.test(-1)).isFalse();
    }

    @Test
    void predicate2TestsCorrectly() {
        Predicate2<String, Integer> hasLength = (s, len) -> s.length() == len;
        assertThat(hasLength.test("hello", 5)).isTrue();
        assertThat(hasLength.test("hi", 5)).isFalse();
    }

    @Test
    void function1IsFunctionalInterface() {
        assertThat(Function1.class.isAnnotationPresent(FunctionalInterface.class)).isTrue();
    }

    @Test
    void consumer1IsFunctionalInterface() {
        assertThat(Consumer1.class.isAnnotationPresent(FunctionalInterface.class)).isTrue();
    }

    @Test
    void predicate1IsFunctionalInterface() {
        assertThat(Predicate1.class.isAnnotationPresent(FunctionalInterface.class)).isTrue();
    }

    @Test
    void function8HasCorrectArity() {
        Function8<String, String, String, String, String, String, String, String, String> concat8 =
                (a, b, c, d, e, f, g, h) -> a + b + c + d + e + f + g + h;
        assertThat(concat8.apply("a", "b", "c", "d", "e", "f", "g", "h")).isEqualTo("abcdefgh");
    }
}
