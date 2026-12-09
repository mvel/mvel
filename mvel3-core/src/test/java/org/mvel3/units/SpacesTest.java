package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.units.temperature.Temperature;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class SpacesTest {

    static class Kelvin implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Celsius implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public BigDecimal siOffset() { return new BigDecimal("273.15"); }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Seconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Time.class); }
    }

    @Test
    void delta_celsiusPoint_producesQuantity() {
        Point<Temperature> p = Point.of("20", new Celsius());
        Quantity<Temperature> q = Spaces.delta(p);
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("20"));
    }

    @Test
    void point_celsiusQuantity_producesPoint() {
        Quantity<Temperature> q = Quantity.of("20", new Celsius());
        Point<Temperature> p = Spaces.point(q);
        assertThat(p.siValue()).isEqualByComparingTo(new BigDecimal("293.15"));
    }

    @Test
    void delta_kelvin_identity() {
        Point<Temperature> p = Point.of("100", new Kelvin());
        Quantity<Temperature> q = Spaces.delta(p);
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void point_seconds_identity() {
        Quantity<Time> q = Quantity.of("5", new Seconds());
        Point<Time> p = Spaces.point(q);
        assertThat(p.siValue()).isEqualByComparingTo(new BigDecimal("5"));
    }

    @Test
    void delta_then_point_roundTrip() {
        Point<Temperature> original = Point.of("20", new Celsius());
        Quantity<Temperature> q = Spaces.delta(original);
        Point<Temperature> restored = Spaces.point(q);
        assertThat(restored.siValue()).isEqualByComparingTo(original.siValue());
    }

    @Test
    void point_then_delta_roundTrip() {
        Quantity<Temperature> original = Quantity.of("20", new Celsius());
        Point<Temperature> p = Spaces.point(original);
        Quantity<Temperature> restored = Spaces.delta(p);
        assertThat(restored.siValue()).isEqualByComparingTo(original.siValue());
    }
}
