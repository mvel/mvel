package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.units.temperature.Temperature;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PointTest {

    static class Kelvin implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Celsius implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public BigDecimal siOffset() { return new BigDecimal("273.15"); }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Fahrenheit implements UnitType<Temperature> {
        private static final BigDecimal FACTOR = new BigDecimal("5").divide(new BigDecimal("9"), java.math.MathContext.DECIMAL128);
        private static final BigDecimal OFFSET = new BigDecimal("2298.35").divide(new BigDecimal("9"), java.math.MathContext.DECIMAL128);
        @Override public BigDecimal siFactor() { return FACTOR; }
        @Override public BigDecimal siOffset() { return OFFSET; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Length.class); }
    }

    @Test
    void of_kelvin_noOffset() {
        Point<Temperature> p = Point.of("100", new Kelvin());
        assertThat(p.siValue()).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void of_celsius_appliesOffset() {
        Point<Temperature> boiling = Point.of("100", new Celsius());
        assertThat(boiling.siValue()).isEqualByComparingTo(new BigDecimal("373.15"));
    }

    @Test
    void of_celsius_freezing() {
        Point<Temperature> freezing = Point.of("0", new Celsius());
        assertThat(freezing.siValue()).isEqualByComparingTo(new BigDecimal("273.15"));
    }

    @Test
    void of_fahrenheit_boiling() {
        Point<Temperature> boiling = Point.of("212", new Fahrenheit());
        assertThat(boiling.siValue().doubleValue()).isCloseTo(373.15, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    void distance_sameDimension() {
        Point<Temperature> boiling = Point.of("100", new Celsius());
        Point<Temperature> freezing = Point.of("0", new Celsius());
        Quantity<Temperature> diff = boiling.distance(freezing);
        assertThat(diff.siValue()).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void distance_symmetry() {
        Point<Temperature> a = Point.of("100", new Celsius());
        Point<Temperature> b = Point.of("0", new Celsius());
        assertThat(a.distance(b).siValue().negate())
                .isEqualByComparingTo(b.distance(a).siValue());
    }

    @Test
    void shift_pointPlusQuantity() {
        Point<Temperature> freezing = Point.of("0", new Celsius());
        Quantity<Temperature> delta = Quantity.of("10", new Celsius());
        Point<Temperature> result = freezing.shift(delta);
        assertThat(result.siValue()).isEqualByComparingTo(new BigDecimal("283.15"));
    }

    @Test
    void unshift_pointMinusQuantity() {
        Point<Temperature> boiling = Point.of("100", new Celsius());
        Quantity<Temperature> delta = Quantity.of("50", new Celsius());
        Point<Temperature> result = boiling.unshift(delta);
        assertThat(result.siValue()).isEqualByComparingTo(new BigDecimal("323.15"));
    }

    @Test
    void in_extractsRawValue() {
        Point<Temperature> boiling = Point.of("100", new Celsius());
        BigDecimal inCelsius = boiling.in(new Celsius());
        assertThat(inCelsius).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void in_crossUnit() {
        Point<Temperature> body = Point.of("37", new Celsius());
        BigDecimal inF = body.in(new Fahrenheit());
        assertThat(inF.doubleValue()).isCloseTo(98.6, org.assertj.core.data.Offset.offset(0.01));
    }

    @SuppressWarnings("unchecked")
    @Test
    void distance_dimensionMismatch_throws() {
        Point<Temperature> temp = Point.of("20", new Celsius());
        Point<Length> length = Point.of("5", new Metres());
        assertThatThrownBy(() -> temp.distance((Point) length))
                .isInstanceOf(DimensionMismatchException.class);
    }

    @Test
    void dims_populatedFromUnit() {
        Point<Temperature> p = Point.of("20", new Celsius());
        assertThat(p.dims()).isEqualTo(DimensionVector.of(Temperature.class));
    }
}
