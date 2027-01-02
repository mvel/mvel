package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RangeTest {

    @Test
    void closedRangeContainsEndpoints() {
        Range<Integer> range = Range.closed(1, 10);
        assertThat(range.contains(1)).isTrue();
        assertThat(range.contains(10)).isTrue();
        assertThat(range.contains(5)).isTrue();
        assertThat(range.contains(0)).isFalse();
        assertThat(range.contains(11)).isFalse();
    }

    @Test
    void halfOpenRangeExcludesEnd() {
        Range<Integer> range = Range.closedOpen(1, 10);
        assertThat(range.contains(1)).isTrue();
        assertThat(range.contains(9)).isTrue();
        assertThat(range.contains(10)).isFalse();
    }

    @Test
    void closedRangeProperties() {
        Range<Integer> range = Range.closed(1, 10);
        assertThat(range.begin()).isEqualTo(1);
        assertThat(range.end()).isEqualTo(10);
        assertThat(range.isInclusive()).isTrue();
    }

    @Test
    void halfOpenRangeProperties() {
        Range<Integer> range = Range.closedOpen(1, 10);
        assertThat(range.isInclusive()).isFalse();
    }

    @Test
    void emptyRangeWhenStartGreaterThanEnd() {
        Range<Integer> range = Range.closed(5, 3);
        assertThat(range.isEmpty()).isTrue();
    }

    @Test
    void nonEmptyRange() {
        Range<Integer> range = Range.closed(1, 10);
        assertThat(range.isEmpty()).isFalse();
    }

    @Test
    void rangeIntersectsOverlapping() {
        Range<Integer> a = Range.closed(1, 5);
        Range<Integer> b = Range.closed(3, 8);
        assertThat(a.intersects(b)).isTrue();
    }

    @Test
    void rangeDoesNotIntersectDisjoint() {
        Range<Integer> a = Range.closed(1, 3);
        Range<Integer> c = Range.closed(5, 8);
        assertThat(a.intersects(c)).isFalse();
    }

    @Test
    void rangeUnionThrowsForDisjoint() {
        Range<Integer> a = Range.closed(1, 3);
        Range<Integer> b = Range.closed(5, 7);
        assertThatThrownBy(() -> a.union(b))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rangeUnionOverlapping() {
        Range<Integer> a = Range.closed(1, 5);
        Range<Integer> b = Range.closed(3, 8);
        Range<Integer> u = a.union(b);
        assertThat(u.begin()).isEqualTo(1);
        assertThat(u.end()).isEqualTo(8);
    }

    @Test
    void rangeIntersection() {
        Range<Integer> a = Range.closed(1, 5);
        Range<Integer> b = Range.closed(3, 8);
        Range<Integer> inter = a.intersection(b);
        assertThat(inter.begin()).isEqualTo(3);
        assertThat(inter.end()).isEqualTo(5);
    }

    @Test
    void rangeIntersectionDisjointIsEmpty() {
        Range<Integer> a = Range.closed(1, 3);
        Range<Integer> b = Range.closed(5, 8);
        Range<Integer> inter = a.intersection(b);
        assertThat(inter.isEmpty()).isTrue();
    }

    @Test
    void stringRange() {
        Range<String> range = Range.closed("a", "m");
        assertThat(range.contains("f")).isTrue();
        assertThat(range.contains("z")).isFalse();
    }

    @Test
    void bigDecimalRange() {
        Range<BigDecimal> range = Range.closed(new BigDecimal("1.5"), new BigDecimal("9.5"));
        assertThat(range.contains(new BigDecimal("5.0"))).isTrue();
        assertThat(range.contains(new BigDecimal("10.0"))).isFalse();
    }

    // Quantity range tests

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Length.class); }
    }

    static Quantity<Length> m(String v) { return Quantity.of(v, new Metres()); }

    @Test
    void quantityRangeContains() {
        Range<Quantity<Length>> range = Range.closedQuantity(m("5"), m("10"));
        assertThat(range.contains(m("7"))).isTrue();
        assertThat(range.contains(m("11"))).isFalse();
        assertThat(range.contains(m("5"))).isTrue();
        assertThat(range.contains(m("10"))).isTrue();
    }

    @Test
    void quantityRangeHalfOpen() {
        Range<Quantity<Length>> range = Range.closedOpenQuantity(m("5"), m("10"));
        assertThat(range.contains(m("5"))).isTrue();
        assertThat(range.contains(m("10"))).isFalse();
        assertThat(range.contains(m("9"))).isTrue();
    }

    @Test
    void quantityHalfOpenRangesIntersectWhenOverlapping() {
        Range<Quantity<Length>> a = Range.closedOpenQuantity(m("5"), m("10"));
        Range<Quantity<Length>> b = Range.closedOpenQuantity(m("7"), m("12"));
        assertThat(a.intersects(b)).isTrue();
        assertThat(b.intersects(a)).isTrue();
    }

    @Test
    void quantityHalfOpenRangesDoNotIntersectWhenDisjoint() {
        Range<Quantity<Length>> a = Range.closedOpenQuantity(m("5"), m("10"));
        Range<Quantity<Length>> b = Range.closedOpenQuantity(m("20"), m("30"));
        assertThat(a.intersects(b)).isFalse();
        assertThat(b.intersects(a)).isFalse();
    }

    @Test
    void quantityMixedRangesIntersectAtSharedEndpoint() {
        // [5,10] and [10,20) share the point 10: it is the closed end of
        // the first range and the (always included) begin of the second.
        assertThat(Range.closedQuantity(m("5"), m("10"))
                .intersects(Range.closedOpenQuantity(m("10"), m("20")))).isTrue();
        // [5,10) and [10,20] share no point: 10 is excluded by the first range.
        assertThat(Range.closedOpenQuantity(m("5"), m("10"))
                .intersects(Range.closedQuantity(m("10"), m("20")))).isFalse();
        // [5,10) and [0,5] share the point 5.
        assertThat(Range.closedOpenQuantity(m("5"), m("10"))
                .intersects(Range.closedQuantity(m("0"), m("5")))).isTrue();
    }

    @Test
    void quantityUnionPreservesEndInclusivity() {
        Range<Quantity<Length>> halfOpenFirst = Range.closedOpenQuantity(m("5"), m("10"))
                .union(Range.closedQuantity(m("7"), m("12")));
        assertThat(halfOpenFirst.isInclusive()).isTrue();
        assertThat(halfOpenFirst.contains(m("12"))).isTrue();

        Range<Quantity<Length>> closedFirst = Range.closedQuantity(m("5"), m("10"))
                .union(Range.closedOpenQuantity(m("7"), m("12")));
        assertThat(closedFirst.isInclusive()).isFalse();
        assertThat(closedFirst.contains(m("12"))).isFalse();
        assertThat(closedFirst.contains(m("11"))).isTrue();
    }

    @Test
    void quantityIntersectionPreservesEndInclusivity() {
        Range<Quantity<Length>> closedFirst = Range.closedQuantity(m("5"), m("10"))
                .intersection(Range.closedOpenQuantity(m("7"), m("10")));
        assertThat(closedFirst.isInclusive()).isFalse();
        assertThat(closedFirst.contains(m("10"))).isFalse();
        assertThat(closedFirst.contains(m("9"))).isTrue();

        Range<Quantity<Length>> halfOpenFirst = Range.closedOpenQuantity(m("5"), m("12"))
                .intersection(Range.closedQuantity(m("7"), m("10")));
        assertThat(halfOpenFirst.isInclusive()).isTrue();
        assertThat(halfOpenFirst.contains(m("10"))).isTrue();
    }

    @Test
    void closedAndHalfOpenUnionPreservesEndInclusivity() {
        Range<Integer> halfOpenFirst = Range.closedOpen(5, 10).union(Range.closed(7, 12));
        assertThat(halfOpenFirst.isInclusive()).isTrue();
        assertThat(halfOpenFirst.contains(12)).isTrue();

        Range<Integer> closedFirst = Range.closed(5, 10).union(Range.closedOpen(7, 12));
        assertThat(closedFirst.isInclusive()).isFalse();
        assertThat(closedFirst.contains(12)).isFalse();
        assertThat(closedFirst.contains(11)).isTrue();
    }

    @Test
    void closedAndHalfOpenIntersectionPreservesEndInclusivity() {
        Range<Integer> closedFirst = Range.closed(5, 10).intersection(Range.closedOpen(7, 10));
        assertThat(closedFirst.isInclusive()).isFalse();
        assertThat(closedFirst.contains(10)).isFalse();
        assertThat(closedFirst.contains(9)).isTrue();

        Range<Integer> halfOpenFirst = Range.closedOpen(5, 12).intersection(Range.closed(7, 10));
        assertThat(halfOpenFirst.isInclusive()).isTrue();
        assertThat(halfOpenFirst.contains(10)).isTrue();
    }

    @Test
    void emptyRangeDoesNotIntersect() {
        assertThat(Range.closed(5, 3).intersects(Range.closedOpen(3, 10))).isFalse();
        assertThat(Range.closedOpen(3, 10).intersects(Range.closed(5, 3))).isFalse();
        assertThat(Range.closedQuantity(m("5"), m("3"))
                .intersects(Range.closedOpenQuantity(m("3"), m("10")))).isFalse();
    }
}
