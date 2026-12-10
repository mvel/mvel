package org.mvel3.units;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Objects;

public record Quantity<D extends Dimension>(BigDecimal siValue, UnitType<D> unit, DimensionVector dims) {

    public Quantity {
        Objects.requireNonNull(dims, "dims must not be null");
    }

    public static <D extends Dimension> Quantity<D> of(String value, UnitType<D> unit) {
        BigDecimal raw = new BigDecimal(value);
        BigDecimal si  = raw.multiply(unit.siFactor());
        return new Quantity<>(si, unit, unit.dimensionVector());
    }

    public static <D extends Dimension> Quantity<D> of(BigDecimal value, UnitType<D> unit) {
        BigDecimal si = value.multiply(unit.siFactor());
        return new Quantity<>(si, unit, unit.dimensionVector());
    }

    public Quantity<D> add(Quantity<D> other) {
        if (unit != null && other.unit() != null) {
            unit.validateAdd(other.unit());
        }
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new Quantity<>(siValue.add(other.siValue), unit, dims);
    }

    public Quantity<D> subtract(Quantity<D> other) {
        if (unit != null && other.unit() != null) {
            unit.validateAdd(other.unit());
        }
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new Quantity<>(siValue.subtract(other.siValue), unit, dims);
    }

    public Quantity<D> multiply(BigDecimal scalar) {
        return new Quantity<>(siValue.multiply(scalar), unit, dims);
    }

    public Quantity<D> divide(BigDecimal scalar) {
        return new Quantity<>(siValue.divide(scalar, MathContext.DECIMAL128), unit, dims);
    }

    public Quantity<?> multiplyBy(Quantity<?> other) {
        BigDecimal      resultSi   = siValue.multiply(other.siValue);
        DimensionVector resultDims = dims.multiply(other.dims);
        UnitType<?>     resultUnit = null;
        if (unit != null && resultDims.equals(unit.dimensionVector())) {
            resultUnit = unit;
        } else if (other.unit() != null && resultDims.equals(other.unit().dimensionVector())) {
            resultUnit = other.unit();
        }
        return new Quantity<>(resultSi, resultUnit, resultDims);
    }

    public Quantity<?> divideBy(Quantity<?> other) {
        BigDecimal      resultSi   = siValue.divide(other.siValue, MathContext.DECIMAL128);
        DimensionVector resultDims = dims.divide(other.dims);
        UnitType<?>     resultUnit = null;
        if (unit != null && resultDims.equals(unit.dimensionVector())) {
            resultUnit = unit;
        } else if (other.unit() != null && resultDims.equals(other.unit().dimensionVector())) {
            resultUnit = other.unit();
        }
        return new Quantity<>(resultSi, resultUnit, resultDims);
    }

    public BigDecimal in(UnitType<D> targetUnit) {
        if (unit != null) {
            unit.validateConvert(targetUnit);
        }
        return siValue.divide(targetUnit.siFactor(), MathContext.DECIMAL128);
    }

    @Override
    public String toString() {
        if (unit != null) {
            return "Quantity[" + siValue + " " + unit.getClass().getSimpleName() + "]";
        }
        return "Quantity[" + siValue + " " + dims + "]";
    }
}
