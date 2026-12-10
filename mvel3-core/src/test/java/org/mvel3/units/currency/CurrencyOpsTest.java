package org.mvel3.units.currency;

import org.junit.jupiter.api.Test;
import org.mvel3.units.UnitType;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mvel3.units.currency.CurrencyUnits.*;

class CurrencyOpsTest {

    private final ExchangeRateProvider fixedProvider = (from, to) -> {
        if (from == USD.INSTANCE && to == EUR.INSTANCE) return new BigDecimal("0.92");
        if (from == EUR.INSTANCE && to == USD.INSTANCE) return new BigDecimal("1.08");
        if (from == to) return BigDecimal.ONE;
        throw new IllegalArgumentException("No rate for " + from + " → " + to);
    };

    @Test
    void convertEurToUsd() {
        var euros = eur("50");
        var result = CurrencyOps.convert(euros, USD.INSTANCE, fixedProvider);
        assertThat(result.siValue()).isEqualByComparingTo(new BigDecimal("54.00"));
        assertThat(result.unit()).isSameAs(USD.INSTANCE);
    }

    @Test
    void convertSameCurrency() {
        var dollars = usd("100");
        var result = CurrencyOps.convert(dollars, USD.INSTANCE, fixedProvider);
        assertThat(result.siValue()).isEqualByComparingTo(new BigDecimal("100"));
        assertThat(result.unit()).isSameAs(USD.INSTANCE);
    }

    @Test
    void abstractBaseRelativeProvider() {
        ExchangeRateProvider usdBased = new AbstractBaseRelativeProvider() {
            @Override
            protected BigDecimal rateToBase(UnitType<Currency> currency) {
                if (currency == USD.INSTANCE) return BigDecimal.ONE;
                if (currency == EUR.INSTANCE) return new BigDecimal("0.92");
                if (currency == GBP.INSTANCE) return new BigDecimal("0.79");
                throw new IllegalArgumentException("Unknown currency");
            }
        };
        var result = CurrencyOps.convert(gbp("100"), EUR.INSTANCE, usdBased);
        assertThat(result.unit()).isSameAs(EUR.INSTANCE);
    }

    @Test
    void sameCurrencyRateIsOne() {
        ExchangeRateProvider provider = new AbstractBaseRelativeProvider() {
            @Override
            protected BigDecimal rateToBase(UnitType<Currency> currency) {
                return BigDecimal.ONE;
            }
        };
        assertThat(provider.rate(USD.INSTANCE, USD.INSTANCE)).isEqualByComparingTo(BigDecimal.ONE);
    }
}
