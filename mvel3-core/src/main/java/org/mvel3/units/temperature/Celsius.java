package org.mvel3.units.temperature;

import org.mvel3.units.DimensionVector;
import org.mvel3.units.UnitType;

import java.math.BigDecimal;

public class Celsius implements UnitType<Temperature> {
    private static final BigDecimal OFFSET = new BigDecimal("273.15");
    @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
    @Override public BigDecimal siOffset() { return OFFSET; }

    @Override
    public DimensionVector dimensionVector() {return DimensionVector.of(Temperature.class);}
}
