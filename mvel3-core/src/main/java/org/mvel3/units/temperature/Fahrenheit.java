package org.mvel3.units.temperature;

import org.mvel3.units.DimensionVector;
import org.mvel3.units.UnitType;

import java.math.BigDecimal;
import java.math.MathContext;

public class Fahrenheit implements UnitType<Temperature> {
    private static final BigDecimal FACTOR = new BigDecimal("5").divide(new BigDecimal("9"), MathContext.DECIMAL128);
    private static final BigDecimal OFFSET = new BigDecimal("2298.35").divide(new BigDecimal("9"), MathContext.DECIMAL128);
    @Override public BigDecimal siFactor() { return FACTOR; }
    @Override public BigDecimal siOffset() { return OFFSET; }

    @Override
    public DimensionVector dimensionVector() {return DimensionVector.of(Temperature.class);}
}
