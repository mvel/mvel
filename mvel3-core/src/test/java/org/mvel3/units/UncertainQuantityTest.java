package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;

class UncertainQuantityTest {

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Length.class); }
    }

    static class Seconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Time.class); }
    }

    private final Metres metres = new Metres();
    private final Seconds seconds = new Seconds();

    // --- factory methods ---

    @Test
    void of_createsFromTwoQuantities() {
        Quantity<Length> value = Quantity.of("5.2", metres);
        Quantity<Length> uncertainty = Quantity.of("0.1", metres);
        UncertainQuantity<Length> uq = UncertainQuantity.of(value, uncertainty);
        assertThat(uq.siValue()).isEqualByComparingTo(new BigDecimal("5.2"));
        assertThat(uq.siUncertainty()).isCloseTo(0.1, offset(1e-15));
        assertThat(uq.dims()).isEqualTo(DimensionVector.of(Length.class));
    }

    @SuppressWarnings("unchecked")
    @Test
    void of_dimensionMismatch_throws() {
        Quantity<Length> value = Quantity.of("5", metres);
        Quantity<Time> uncertainty = Quantity.of("1", seconds);
        assertThatThrownBy(() -> UncertainQuantity.of(value, (Quantity) uncertainty))
            .isInstanceOf(DimensionMismatchException.class);
    }

    @Test
    void exact_wrapsWithZeroUncertainty() {
        Quantity<Length> q = Quantity.of("5", metres);
        UncertainQuantity<Length> uq = UncertainQuantity.exact(q);
        assertThat(uq.siValue()).isEqualByComparingTo(new BigDecimal("5"));
        assertThat(uq.siUncertainty()).isEqualTo(0.0);
    }

    // --- addition/subtraction (quadrature) ---

    @Test
    void add_uncertainQuantity_propagatesQuadrature() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        UncertainQuantity<Length> b = UncertainQuantity.of(
            Quantity.of("3.0", metres), Quantity.of("0.2", metres));
        UncertainQuantity<Length> sum = a.add(b);
        assertThat(sum.siValue()).isEqualByComparingTo(new BigDecimal("8.2"));
        assertThat(sum.siUncertainty()).isCloseTo(Math.sqrt(0.05), offset(1e-10));
    }

    @Test
    void subtract_uncertainQuantity_propagatesQuadrature() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("10", metres), Quantity.of("0.3", metres));
        UncertainQuantity<Length> b = UncertainQuantity.of(
            Quantity.of("3", metres), Quantity.of("0.4", metres));
        UncertainQuantity<Length> diff = a.subtract(b);
        assertThat(diff.siValue()).isEqualByComparingTo(new BigDecimal("7"));
        assertThat(diff.siUncertainty()).isCloseTo(0.5, offset(1e-15));
    }

    @Test
    void add_plainQuantity_preservesUncertainty() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5", metres), Quantity.of("0.1", metres));
        Quantity<Length> b = Quantity.of("3", metres);
        UncertainQuantity<Length> sum = a.add(b);
        assertThat(sum.siValue()).isEqualByComparingTo(new BigDecimal("8"));
        assertThat(sum.siUncertainty()).isCloseTo(0.1, offset(1e-15));
    }

    // --- scalar multiply/divide ---

    @Test
    void multiply_scalar_scalesLinearly() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("5", metres), Quantity.of("0.1", metres));
        UncertainQuantity<Length> scaled = uq.multiply(new BigDecimal("3"));
        assertThat(scaled.siValue()).isEqualByComparingTo(new BigDecimal("15"));
        assertThat(scaled.siUncertainty()).isCloseTo(0.3, offset(1e-15));
    }

    @Test
    void divide_scalar_scalesLinearly() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("10", metres), Quantity.of("0.4", metres));
        UncertainQuantity<Length> scaled = uq.divide(new BigDecimal("2"));
        assertThat(scaled.siValue()).isEqualByComparingTo(new BigDecimal("5"));
        assertThat(scaled.siUncertainty()).isCloseTo(0.2, offset(1e-15));
    }

    // --- cross-dimension multiply/divide (relative quadrature) ---

    @Test
    void multiplyBy_uncertainQuantity_relativeQuadrature() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        UncertainQuantity<Time> b = UncertainQuantity.of(
            Quantity.of("3.0", seconds), Quantity.of("0.2", seconds));
        UncertainQuantity<?> product = a.multiplyBy(b);
        assertThat(product.siValue()).isEqualByComparingTo(new BigDecimal("15.60"));
        double expected = 15.6 * Math.sqrt(
            Math.pow(0.1 / 5.2, 2) + Math.pow(0.2 / 3.0, 2));
        assertThat(product.siUncertainty()).isCloseTo(expected, offset(1e-10));
        assertThat(product.dims().exponents()).containsEntry(Length.class, 1);
        assertThat(product.dims().exponents()).containsEntry(Time.class, 1);
    }

    @Test
    void divideBy_uncertainQuantity_relativeQuadrature() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        UncertainQuantity<Time> b = UncertainQuantity.of(
            Quantity.of("2.0", seconds), Quantity.of("0.05", seconds));
        UncertainQuantity<?> velocity = a.divideBy(b);
        assertThat(velocity.siValue()).isEqualByComparingTo(new BigDecimal("2.6"));
        double expected = 2.6 * Math.sqrt(
            Math.pow(0.1 / 5.2, 2) + Math.pow(0.05 / 2.0, 2));
        assertThat(velocity.siUncertainty()).isCloseTo(expected, offset(1e-10));
        assertThat(velocity.dims().exponents()).containsEntry(Length.class, 1);
        assertThat(velocity.dims().exponents()).containsEntry(Time.class, -1);
    }

    @Test
    void multiplyBy_plainQuantity_singleRelativeUncertainty() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5", metres), Quantity.of("0.1", metres));
        Quantity<Time> b = Quantity.of("2", seconds);
        UncertainQuantity<?> product = a.multiplyBy(b);
        assertThat(product.siValue()).isEqualByComparingTo(new BigDecimal("10"));
        assertThat(product.siUncertainty()).isCloseTo(0.2, offset(1e-15));
    }
}
