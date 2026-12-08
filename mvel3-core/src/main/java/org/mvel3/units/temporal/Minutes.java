package org.mvel3.units.temporal;

import org.mvel3.units.DimensionVector;
import org.mvel3.units.Time;
import org.mvel3.units.UnitType;

import java.math.BigDecimal;

public class Minutes implements UnitType<Time> {
    private static final BigDecimal FACTOR = new BigDecimal("60");

    @Override
    public BigDecimal siFactor() { return FACTOR; }

    @Override
    public DimensionVector dimensionVector() {return DimensionVector.of(Time.class);}
}
