package org.mvel3.units.currency;

import org.mvel3.units.UnitType;

import java.math.BigDecimal;

public interface ExchangeRateProvider {
    BigDecimal rate(UnitType<Currency> from, UnitType<Currency> to);
}
