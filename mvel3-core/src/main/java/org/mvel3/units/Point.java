package org.mvel3.units;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Objects;

public record Point<D extends Dimension>(BigDecimal siValue, UnitType<D> unit, DimensionVector dims)
        implements Comparable<Point<D>> {

    public Point {
        Objects.requireNonNull(dims, "dims must not be null");
    }

    public static <D extends Dimension> Point<D> of(String value, UnitType<D> unit) {
        BigDecimal raw = new BigDecimal(value);
        BigDecimal si = raw.multiply(unit.siFactor()).add(unit.siOffset());
        return new Point<>(si, unit, unit.dimensionVector());
    }

    public static <D extends Dimension> Point<D> of(BigDecimal value, UnitType<D> unit) {
        BigDecimal si = value.multiply(unit.siFactor()).add(unit.siOffset());
        return new Point<>(si, unit, unit.dimensionVector());
    }

    public Quantity<D> distance(Point<D> other) {
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new Quantity<>(siValue.subtract(other.siValue), unit, dims);
    }

    public Point<D> shift(Quantity<D> displacement) {
        if (!dims.equals(displacement.dims())) {
            throw new DimensionMismatchException(dims, displacement.dims());
        }
        return new Point<>(siValue.add(displacement.siValue()), unit, dims);
    }

    public Point<D> unshift(Quantity<D> displacement) {
        if (!dims.equals(displacement.dims())) {
            throw new DimensionMismatchException(dims, displacement.dims());
        }
        return new Point<>(siValue.subtract(displacement.siValue()), unit, dims);
    }


    @Override
    public int compareTo(Point<D> other) {
        return siValue.compareTo(other.siValue);
    }

    public BigDecimal in(UnitType<D> targetUnit) {
        return siValue.subtract(targetUnit.siOffset())
                .divide(targetUnit.siFactor(), MathContext.DECIMAL128);
    }

    @Override
    public String toString() {
        return "Point[" + siValue + " " + unit.getClass().getSimpleName() + "]";
    }
}
