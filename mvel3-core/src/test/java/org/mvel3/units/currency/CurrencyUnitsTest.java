package org.mvel3.units.currency;

import org.junit.jupiter.api.Test;
import org.mvel3.units.DimensionVector;
import org.mvel3.units.Quantity;
import org.mvel3.units.UnitType;
import org.mvel3.units.temporal.Hours;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mvel3.units.currency.CurrencyUnits.*;

class CurrencyUnitsTest {

    @Test
    void createUsdQuantity() {
        var price = usd("100");
        assertThat(price.siValue()).isEqualByComparingTo(new BigDecimal("100"));
        assertThat(price.unit()).isSameAs(USD.INSTANCE);
        assertThat(price.dims()).isEqualTo(DimensionVector.of(Currency.class));
    }

    @Test
    void singletonIdentity() {
        var a = usd("100");
        var b = usd("50");
        assertThat(a.unit()).isSameAs(b.unit());
    }

    @Test
    void sameCurrencyAddition() {
        var total = usd("100").add(usd("50"));
        assertThat(total.siValue()).isEqualByComparingTo(new BigDecimal("150"));
        assertThat(total.unit()).isSameAs(USD.INSTANCE);
    }

    @Test
    void dimensionVectorMatchesAcrossCurrencies() {
        assertThat(usd("1").dims()).isEqualTo(eur("1").dims());
    }

    @Test
    void crossCurrencyAddThrows() {
        assertThatThrownBy(() -> usd("100").add(eur("50")))
            .isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    void currencyInThrows() {
        assertThatThrownBy(() -> usd("100").in(EUR.INSTANCE))
            .isInstanceOf(UnsupportedOperationException.class);
    }
}
