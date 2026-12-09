package org.mvel3.units.ratio;

import org.mvel3.units.Dimensionless;
import org.mvel3.units.DimensionVector;
import org.mvel3.units.UnitType;

import java.math.BigDecimal;

public class BasisPoint implements UnitType<Dimensionless> {

    @Override
    public BigDecimal siFactor() {
        return new BigDecimal("0.0001");
    }

    @Override
    public DimensionVector dimensionVector() {
        return DimensionVector.DIMENSIONLESS;
    }
}
