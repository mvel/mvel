package org.mvel3.units;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TupleTest {

    @Test
    void tuple2Creation() {
        Tuple2<String, Integer> t = Tuple2.of("Alice", 42);
        assertThat(t.component1()).isEqualTo("Alice");
        assertThat(t.component2()).isEqualTo(42);
        assertThat(t.arity()).isEqualTo(2);
    }

    @Test
    void tuple2Equality() {
        Tuple2<String, Integer> a = Tuple2.of("Alice", 42);
        Tuple2<String, Integer> b = Tuple2.of("Alice", 42);
        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }

    @Test
    void tuple2ToString() {
        Tuple2<String, Integer> t = Tuple2.of("Alice", 42);
        assertThat(t.toString()).isEqualTo("(Alice, 42)");
    }

    @Test
    void tuple2ComponentByIndex() {
        Tuple2<String, Integer> t = Tuple2.of("Alice", 42);
        assertThat(t.component(0)).isEqualTo("Alice");
        assertThat(t.component(1)).isEqualTo(42);
        assertThatThrownBy(() -> t.component(2))
            .isInstanceOf(IndexOutOfBoundsException.class);
    }

    @Test
    void tuple3Creation() {
        Tuple3<String, Integer, Boolean> t = Tuple3.of("Alice", 42, true);
        assertThat(t.component1()).isEqualTo("Alice");
        assertThat(t.component2()).isEqualTo(42);
        assertThat(t.component3()).isTrue();
        assertThat(t.arity()).isEqualTo(3);
    }

    @Test
    void tuple3Equality() {
        var a = Tuple3.of("Alice", 42, true);
        var b = Tuple3.of("Alice", 42, true);
        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }

    @Test
    void tuple3Inequality() {
        var a = Tuple3.of("Alice", 42, true);
        var b = Tuple3.of("Alice", 42, false);
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void tuple4Creation() {
        var t = Tuple4.of("a", 1, true, 3.14);
        assertThat(t.arity()).isEqualTo(4);
        assertThat(t.component1()).isEqualTo("a");
        assertThat(t.component4()).isEqualTo(3.14);
    }

    @Test
    void tuple5Creation() {
        var t = Tuple5.of("a", "b", "c", "d", "e");
        assertThat(t.arity()).isEqualTo(5);
        assertThat(t.component5()).isEqualTo("e");
    }

    @Test
    void tuple6Creation() {
        var t = Tuple6.of("a", "b", "c", "d", "e", "f");
        assertThat(t.arity()).isEqualTo(6);
        assertThat(t.component6()).isEqualTo("f");
    }

    @Test
    void tuple7Creation() {
        var t = Tuple7.of("a", "b", "c", "d", "e", "f", "g");
        assertThat(t.arity()).isEqualTo(7);
        assertThat(t.component7()).isEqualTo("g");
    }

    @Test
    void tuple8Creation() {
        var t = Tuple8.of("a", "b", "c", "d", "e", "f", "g", "h");
        assertThat(t.arity()).isEqualTo(8);
        assertThat(t.component1()).isEqualTo("a");
        assertThat(t.component8()).isEqualTo("h");
    }

    @Test
    void tupleNullComponents() {
        Tuple2<String, String> t = Tuple2.of(null, "b");
        assertThat(t.component1()).isNull();
        assertThat(t.component2()).isEqualTo("b");
    }
}
