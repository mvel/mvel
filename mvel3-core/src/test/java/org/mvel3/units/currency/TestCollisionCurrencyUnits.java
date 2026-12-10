package org.mvel3.units.currency;

import org.mvel3.units.Quantity;

public class TestCollisionCurrencyUnits {
    public static Quantity<Currency> ph(String v) {
        return Quantity.of(v, PH.INSTANCE);
    }
}
