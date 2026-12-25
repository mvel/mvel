package org.mvel3.units;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class TupleBridgeTest {

    @Test
    void tuple1MapAppliesFunction1() {
        var t = new BaseTuple.Tuple1<>("hello");
        int result = t.map((Function1<String, Integer>) String::length);
        assertThat(result).isEqualTo(5);
    }

    @Test
    void tuple2MapAppliesFunction2() {
        var t = new BaseTuple.Tuple2<>("ab", 3);
        String result = t.map((Function2<String, Integer, String>) (s, n) -> s.repeat(n));
        assertThat(result).isEqualTo("ababab");
    }

    @Test
    void tuple2TestAppliesPredicate2() {
        var t = new BaseTuple.Tuple2<>("hello", 3);
        boolean result = t.test((Predicate2<String, Integer>) (s, n) -> s.length() > n);
        assertThat(result).isTrue();
    }

    @Test
    void tuple1ApplyExecutesConsumer1() {
        var sb = new StringBuilder();
        var t = new BaseTuple.Tuple1<>("world");
        t.apply((Consumer1<String>) s -> sb.append(s));
        assertThat(sb.toString()).isEqualTo("world");
    }

    @Test
    void tuple3MapExpandsAllFields() {
        var t = new BaseTuple.Tuple3<>(1, 2, 3);
        int result = t.map((Function3<Integer, Integer, Integer, Integer>) (a, b, c) -> a + b + c);
        assertThat(result).isEqualTo(6);
    }
}
