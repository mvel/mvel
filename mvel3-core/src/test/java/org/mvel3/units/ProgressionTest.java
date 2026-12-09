package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProgressionTest {

    @Test
    void intProgressionIterates() {
        Progression<Integer> prog = Progression.ofInt(1, 10, 2);
        List<Integer> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).containsExactly(1, 3, 5, 7, 9);
    }

    @Test
    void intProgressionIncludesEndWhenAligned() {
        Progression<Integer> prog = Progression.ofInt(1, 9, 2);
        List<Integer> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).containsExactly(1, 3, 5, 7, 9);
    }

    @Test
    void intProgressionStepOne() {
        Progression<Integer> prog = Progression.ofInt(1, 5, 1);
        List<Integer> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).containsExactly(1, 2, 3, 4, 5);
    }

    @Test
    void zeroStepThrows() {
        assertThatThrownBy(() -> Progression.ofInt(1, 10, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void negativeStepReverses() {
        Progression<Integer> prog = Progression.ofInt(10, 1, -2);
        List<Integer> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).containsExactly(10, 8, 6, 4, 2);
    }

    @Test
    void negativeStepIncludesEndWhenAligned() {
        Progression<Integer> prog = Progression.ofInt(10, 2, -2);
        List<Integer> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).containsExactly(10, 8, 6, 4, 2);
    }

    @Test
    void longProgression() {
        Progression<Long> prog = Progression.ofLong(0L, 10L, 3L);
        List<Long> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).containsExactly(0L, 3L, 6L, 9L);
    }

    @Test
    void doubleProgression() {
        Progression<Double> prog = Progression.ofDouble(0.0, 1.0, 0.25);
        List<Double> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).containsExactly(0.0, 0.25, 0.5, 0.75, 1.0);
    }

    @Test
    void bigDecimalProgression() {
        Progression<BigDecimal> prog = Progression.ofBigDecimal(
                new BigDecimal("0"), new BigDecimal("10"), new BigDecimal("3"));
        List<BigDecimal> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).containsExactly(
                new BigDecimal("0"), new BigDecimal("3"),
                new BigDecimal("6"), new BigDecimal("9"));
    }

    // Quantity progression

    static class Seconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Time.class); }
    }

    static Quantity<Time> s(String v) { return Quantity.of(v, new Seconds()); }

    @Test
    void quantityProgressionIterates() {
        Progression<Quantity<Time>> prog = Progression.ofQuantity(s("5"), s("30"), s("5"));
        List<Quantity<Time>> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).hasSize(6); // 5s, 10s, 15s, 20s, 25s, 30s
        assertThat(result.get(0).siValue()).isEqualByComparingTo(new BigDecimal("5"));
        assertThat(result.get(5).siValue()).isEqualByComparingTo(new BigDecimal("30"));
    }

    @Test
    void emptyProgressionWhenStartBeyondEnd() {
        Progression<Integer> prog = Progression.ofInt(10, 1, 2);
        List<Integer> result = new ArrayList<>();
        prog.forEach(result::add);
        assertThat(result).isEmpty();
    }
}
