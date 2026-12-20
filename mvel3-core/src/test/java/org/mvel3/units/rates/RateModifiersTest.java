package org.mvel3.units.rates;

import org.junit.jupiter.api.Test;
import org.mvel3.transpiler.TranspilerTest;
import org.mvel3.units.DimensionVector;
import org.mvel3.units.Quantity;
import org.mvel3.units.Time;
import org.mvel3.units.currency.Currency;
import org.mvel3.units.currency.USD;
import org.mvel3.units.temporal.Hours;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mvel3.units.currency.CurrencyUnits.*;
import static org.mvel3.units.rates.RateModifiers.*;

class RateModifiersTest implements TranspilerTest {

    @Test
    void perHourCurrencyDimension() {
        var rate = ph(usd("50"));
        DimensionVector expected = DimensionVector.of(Currency.class).divide(DimensionVector.of(Time.class));
        assertThat(rate.dims()).isEqualTo(expected);
    }

    @Test
    void perHourCurrencyValue() {
        var rate = ph(usd("3600"));
        var hours = Quantity.of("1", new Hours());
        var cost = rate.multiplyBy(hours);
        assertThat(cost.siValue()).isEqualByComparingTo(new BigDecimal("3600"));
    }

    @Test
    void unitPreservedThroughAlgebra() {
        var rate = ph(usd("75"));
        var hours = Quantity.of("8", new Hours());
        var cost = rate.multiplyBy(hours);
        assertThat(cost.unit()).isSameAs(USD.INSTANCE);
    }

    @Test
    void rateModifierTranspilation() {
        test(ctx -> {
                 ctx.addStaticImport(org.mvel3.units.currency.CurrencyUnits.class.getCanonicalName() + ".*");
                 ctx.addStaticImport(RateModifiers.class.getCanonicalName() + ".*");
             },
             "var x = 50usd#ph;",
             "var x = ph(usd(\"50\"));");
    }

    @Test
    void perDayTranspilation() {
        test(ctx -> {
                 ctx.addStaticImport(org.mvel3.units.currency.CurrencyUnits.class.getCanonicalName() + ".*");
                 ctx.addStaticImport(RateModifiers.class.getCanonicalName() + ".*");
             },
             "var x = 120usd#pd;",
             "var x = pd(usd(\"120\"));");
    }
}
