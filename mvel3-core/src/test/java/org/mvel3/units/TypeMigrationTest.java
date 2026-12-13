package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.units.temperature.Celsius;
import org.mvel3.units.temperature.Fahrenheit;

import static org.assertj.core.api.Assertions.assertThat;

class TypeMigrationTest {

    private static final Celsius CELSIUS = new Celsius();
    private static final Fahrenheit FAHRENHEIT = new Fahrenheit();

    @Test
    void pointCompareToGreater() {
        var p1 = Point.of("100", CELSIUS);
        var p2 = Point.of("50", CELSIUS);
        assertThat(p1.compareTo(p2)).isGreaterThan(0);
    }

    @Test
    void pointCompareToLess() {
        var p1 = Point.of("20", CELSIUS);
        var p2 = Point.of("50", CELSIUS);
        assertThat(p1.compareTo(p2)).isLessThan(0);
    }

    @Test
    void pointCompareToEqual() {
        var p1 = Point.of("100", CELSIUS);
        var p2 = Point.of("100", CELSIUS);
        assertThat(p1.compareTo(p2)).isEqualTo(0);
    }

    @Test
    void pointCompareToSameUnit() {
        var p1 = Point.of("100", CELSIUS);
        var p2 = Point.of("100", CELSIUS);
        assertThat(p1.compareTo(p2)).isEqualTo(0);
        assertThat(p1).isNotSameAs(p2);
    }

    @Test
    void uncertainQuantityCompareToByValue() {
        var uq1 = UncertainQuantity.of(Quantity.of("100", CELSIUS), Quantity.of("5", CELSIUS));
        var uq2 = UncertainQuantity.of(Quantity.of("200", CELSIUS), Quantity.of("10", CELSIUS));
        assertThat(uq1.compareTo(uq2)).isLessThan(0);
    }

    @Test
    void uncertainQuantityCompareToIgnoresUncertainty() {
        var uq1 = UncertainQuantity.of(Quantity.of("100", CELSIUS), Quantity.of("5", CELSIUS));
        var uq2 = UncertainQuantity.of(Quantity.of("100", CELSIUS), Quantity.of("50", CELSIUS));
        assertThat(uq1.compareTo(uq2)).isEqualTo(0);
    }

    @Test
    void quantityAddUncertainQuantity() {
        var q = Quantity.of("100", CELSIUS);
        var uq = UncertainQuantity.of(Quantity.of("50", CELSIUS), Quantity.of("5", CELSIUS));
        UncertainQuantity<?> result = q.add(uq);
        assertThat(result.siValue()).isEqualByComparingTo(q.siValue().add(uq.siValue()));
    }

    @Test
    void quantitySubtractUncertainQuantity() {
        var q = Quantity.of("100", CELSIUS);
        var uq = UncertainQuantity.of(Quantity.of("50", CELSIUS), Quantity.of("5", CELSIUS));
        UncertainQuantity<?> result = q.subtract(uq);
        assertThat(result.siValue()).isEqualByComparingTo(q.siValue().subtract(uq.siValue()));
    }

    @Test
    void quantityMultiplyByUncertainQuantity() {
        var q = Quantity.of("10", CELSIUS);
        var uq = UncertainQuantity.of(Quantity.of("5", CELSIUS), Quantity.of("1", CELSIUS));
        UncertainQuantity<?> result = q.multiplyBy(uq);
        assertThat(result).isNotNull();
    }

    @Test
    void quantityDivideByUncertainQuantity() {
        var q = Quantity.of("100", CELSIUS);
        var uq = UncertainQuantity.of(Quantity.of("5", CELSIUS), Quantity.of("1", CELSIUS));
        UncertainQuantity<?> result = q.divideBy(uq);
        assertThat(result).isNotNull();
    }
}
