package org.mvel3.units;

import java.math.BigDecimal;
import java.math.MathContext;

public record Quantity<D extends Dimension>(BigDecimal siValue, UnitType<D> unit) {

    public static <D extends Dimension> Quantity<D> of(String value, UnitType<D> unit) {
        BigDecimal raw = new BigDecimal(value);
        BigDecimal si = raw.multiply(unit.siFactor()).add(unit.siOffset());
        return new Quantity<>(si, unit);
    }

    public Quantity<D> add(Quantity<D> other) {
        return new Quantity<>(siValue.add(other.siValue), unit);
    }

    public Quantity<D> subtract(Quantity<D> other) {
        return new Quantity<>(siValue.subtract(other.siValue), unit);
    }

    public Quantity<D> multiply(BigDecimal scalar) {
        return new Quantity<>(siValue.multiply(scalar), unit);
    }

    public Quantity<D> divide(BigDecimal scalar) {
        return new Quantity<>(siValue.divide(scalar, MathContext.DECIMAL128), unit);
    }

    public BigDecimal in(UnitType<D> targetUnit) {
        return siValue.subtract(targetUnit.siOffset()).divide(targetUnit.siFactor(), MathContext.DECIMAL128);
    }
}
