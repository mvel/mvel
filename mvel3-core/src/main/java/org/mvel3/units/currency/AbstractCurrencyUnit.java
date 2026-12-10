package org.mvel3.units.currency;

import org.mvel3.units.DimensionVector;
import org.mvel3.units.UnitType;

import java.math.BigDecimal;

public abstract class AbstractCurrencyUnit implements UnitType<Currency> {
    @Override
    public BigDecimal siFactor() { return BigDecimal.ONE; }

    @Override
    public DimensionVector dimensionVector() { return DimensionVector.of(Currency.class); }

    @Override
    public void validateAdd(UnitType<Currency> other) {
        if (this != other) {
            throw new CurrencyMismatchException(this, other);
        }
    }

    @Override
    public void validateConvert(UnitType<Currency> target) {
        throw new UnsupportedOperationException(
            "Currency conversion requires ExchangeRateProvider — use CurrencyOps.convert()");
    }
}
