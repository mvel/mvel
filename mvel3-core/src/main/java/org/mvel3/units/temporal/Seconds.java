package org.mvel3.units.temporal;

import org.mvel3.units.DimensionVector;
import org.mvel3.units.Time;
import org.mvel3.units.UnitType;

import java.math.BigDecimal;

public class Seconds implements UnitType<Time> {
    @Override
    public BigDecimal siFactor() { return BigDecimal.ONE; }

    @Override
    public DimensionVector dimensionVector() {return DimensionVector.of(Time.class);}
}
