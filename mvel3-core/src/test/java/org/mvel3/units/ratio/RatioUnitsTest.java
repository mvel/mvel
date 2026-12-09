package org.mvel3.units.ratio;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Dimensionless;
import org.mvel3.units.Quantity;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RatioUnitsTest {

    @Test
    void percentSiValueIsFraction() {
        Quantity<Dimensionless> q = RatioUnits.pct("20");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("0.20"));
    }

    @Test
    void percentAliasesAreEquivalent() {
        assertThat(RatioUnits.pct("15").siValue())
                .isEqualByComparingTo(RatioUnits.percent("15").siValue());
    }

    @Test
    void basisPointSiValue() {
        Quantity<Dimensionless> q = RatioUnits.bps("50");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("0.0050"));
    }

    @Test
    void perMilleSiValue() {
        Quantity<Dimensionless> q = RatioUnits.permille("5");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("0.005"));
    }

    @Test
    void ppmSiValue() {
        Quantity<Dimensionless> q = RatioUnits.ppm("100");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("0.000100"));
    }

    @Test
    void percentIsDimensionless() {
        Quantity<Dimensionless> q = RatioUnits.pct("10");
        assertThat(q.dims().isDimensionless()).isTrue();
    }

    @Test
    void percentMultiplyByBigDecimal() {
        Quantity<Dimensionless> tax = RatioUnits.pct("20");
        BigDecimal price = new BigDecimal("100.00");
        BigDecimal taxAmount = price.multiply(tax.siValue());
        assertThat(taxAmount).isEqualByComparingTo(new BigDecimal("20.00"));
    }
}
