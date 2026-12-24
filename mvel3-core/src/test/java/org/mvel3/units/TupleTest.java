package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.units.BaseTuple.Tuple2;
import org.mvel3.units.BaseTuple.Tuple3;
import org.mvel3.units.BaseTuple.Tuple4;
import org.mvel3.units.BaseTuple.Tuple5;
import org.mvel3.units.BaseTuple.Tuple6;
import org.mvel3.units.BaseTuple.Tuple7;
import org.mvel3.units.BaseTuple.Tuple8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TupleTest {

    @Test
    void tuple2Creation() {
        Tuple2<String, Integer> t = new Tuple2<>("Alice", 42);
        assertThat(t.getA()).isEqualTo("Alice");
        assertThat(t.getB()).isEqualTo(42);
        assertThat(t.size()).isEqualTo(2);
    }

    @Test
    void tuple2Equality() {
        Tuple2<String, Integer> a = new Tuple2<>("Alice", 42);
        Tuple2<String, Integer> b = new Tuple2<>("Alice", 42);
        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }

    @Test
    void tuple2ToString() {
        Tuple2<String, Integer> t = new Tuple2<>("Alice", 42);
        assertThat(t.toString()).isEqualTo("(Alice, 42)");
    }

    @Test
    void tuple2ComponentByIndex() {
        Tuple2<String, Integer> t = new Tuple2<>("Alice", 42);
        assertThat((Object) t.get(0)).isEqualTo("Alice");
        assertThat((Object) t.get(1)).isEqualTo(42);
        assertThatThrownBy(() -> t.get(2))
            .isInstanceOf(IndexOutOfBoundsException.class);
    }

    @Test
    void tuple3Creation() {
        Tuple3<String, Integer, Boolean> t = new Tuple3<>("Alice", 42, true);
        assertThat(t.getA()).isEqualTo("Alice");
        assertThat(t.getB()).isEqualTo(42);
        assertThat(t.getC()).isTrue();
        assertThat(t.size()).isEqualTo(3);
    }

    @Test
    void tuple3Equality() {
        var a = new Tuple3<>("Alice", 42, true);
        var b = new Tuple3<>("Alice", 42, true);
        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }

    @Test
    void tuple3Inequality() {
        var a = new Tuple3<>("Alice", 42, true);
        var b = new Tuple3<>("Alice", 42, false);
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void tuple4Creation() {
        var t = new Tuple4<>("a", 1, true, 3.14);
        assertThat(t.size()).isEqualTo(4);
        assertThat(t.getA()).isEqualTo("a");
        assertThat(t.getD()).isEqualTo(3.14);
    }

    @Test
    void tuple5Creation() {
        var t = new Tuple5<>("a", "b", "c", "d", "e");
        assertThat(t.size()).isEqualTo(5);
        assertThat(t.getE()).isEqualTo("e");
    }

    @Test
    void tuple6Creation() {
        var t = new Tuple6<>("a", "b", "c", "d", "e", "f");
        assertThat(t.size()).isEqualTo(6);
        assertThat(t.getF()).isEqualTo("f");
    }

    @Test
    void tuple7Creation() {
        var t = new Tuple7<>("a", "b", "c", "d", "e", "f", "g");
        assertThat(t.size()).isEqualTo(7);
        assertThat(t.getG()).isEqualTo("g");
    }

    @Test
    void tuple8Creation() {
        var t = new Tuple8<>("a", "b", "c", "d", "e", "f", "g", "h");
        assertThat(t.size()).isEqualTo(8);
        assertThat(t.getA()).isEqualTo("a");
        assertThat(t.getH()).isEqualTo("h");
    }

    @Test
    void tupleNullComponents() {
        Tuple2<String, String> t = new Tuple2<>(null, "b");
        assertThat(t.getA()).isNull();
        assertThat(t.getB()).isEqualTo("b");
    }
}
