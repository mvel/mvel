package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class UncertaintiesTest {

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Length.class); }
    }

    private final Metres metres = new Metres();

    @Test
    void value_extractsQuantityFromUncertainQuantity() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        Quantity<Length> v = Uncertainties.value(uq);
        assertThat(v.siValue()).isEqualByComparingTo(new BigDecimal("5.2"));
        assertThat(v.dims()).isEqualTo(DimensionVector.of(Length.class));
    }

    @Test
    void uncertainty_extractsUncertaintyAsQuantity() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        Quantity<Length> u = Uncertainties.uncertainty(uq);
        assertThat(u.siValue()).isEqualByComparingTo(new BigDecimal("0.1"));
        assertThat(u.dims()).isEqualTo(DimensionVector.of(Length.class));
    }

    @Test
    void value_roundTrip_preservesPrecision() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("3.14159", metres), Quantity.of("0.00001", metres));
        Quantity<Length> v = Uncertainties.value(uq);
        assertThat(v.siValue()).isEqualByComparingTo(new BigDecimal("3.14159"));
    }
}
