package org.mvel3.units;

import java.math.BigDecimal;

public final class Uncertainties {

    private Uncertainties() {}

    public static <D extends Dimension> Quantity<D> value(UncertainQuantity<D> uq) {
        return new Quantity<>(uq.siValue(), uq.unit(), uq.dims());
    }

    public static <D extends Dimension> Quantity<D> uncertainty(UncertainQuantity<D> uq) {
        return new Quantity<>(BigDecimal.valueOf(uq.siUncertainty()), uq.unit(), uq.dims());
    }
}
