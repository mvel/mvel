package org.mvel3.units;

import java.math.BigDecimal;

public interface UnitType<D extends Dimension> {
    BigDecimal siFactor();
    default BigDecimal siOffset() { return BigDecimal.ZERO; }

    DimensionVector dimensionVector();

    default void validateAdd(UnitType<D> other)      {}

    default void validateConvert(UnitType<D> target) {}

}
