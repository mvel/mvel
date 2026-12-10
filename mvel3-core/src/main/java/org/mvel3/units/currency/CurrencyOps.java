package org.mvel3.units.currency;

import org.mvel3.units.Quantity;
import org.mvel3.units.UnitType;

import java.math.BigDecimal;

public class CurrencyOps {
    public static Quantity<Currency> convert(
            Quantity<Currency> amount,
            UnitType<Currency> targetUnit,
            ExchangeRateProvider provider) {
        BigDecimal rate = provider.rate(amount.unit(), targetUnit);
        BigDecimal converted = amount.siValue().multiply(rate);
        return new Quantity<>(converted, targetUnit, amount.dims());
    }
}
