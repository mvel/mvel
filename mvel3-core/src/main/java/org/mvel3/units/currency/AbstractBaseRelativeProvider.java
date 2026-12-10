package org.mvel3.units.currency;

import org.mvel3.units.UnitType;

import java.math.BigDecimal;
import java.math.MathContext;

public abstract class AbstractBaseRelativeProvider implements ExchangeRateProvider {
    protected abstract BigDecimal rateToBase(UnitType<Currency> currency);

    @Override
    public BigDecimal rate(UnitType<Currency> from, UnitType<Currency> to) {
        if (from == to) return BigDecimal.ONE;
        BigDecimal fromRate = rateToBase(from);
        BigDecimal toRate = rateToBase(to);
        return fromRate.divide(toRate, MathContext.DECIMAL128);
    }
}
