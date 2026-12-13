package org.mvel3.units;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Objects;

public record UncertainQuantity<D extends Dimension>(
        BigDecimal siValue, double siUncertainty,
        UnitType<D> unit, DimensionVector dims)
        implements Comparable<UncertainQuantity<D>> {

    public UncertainQuantity {
        Objects.requireNonNull(dims, "dims must not be null");
        if (siUncertainty < 0) {
            throw new IllegalArgumentException("uncertainty must be non-negative");
        }
    }

    public static <D extends Dimension> UncertainQuantity<D> of(Quantity<D> value, Quantity<D> uncertainty) {
        if (!value.dims().equals(uncertainty.dims())) {
            throw new DimensionMismatchException(value.dims(), uncertainty.dims());
        }
        return new UncertainQuantity<>(value.siValue(), uncertainty.siValue().doubleValue(),
                                       value.unit(), value.dims());
    }

    public static <D extends Dimension> UncertainQuantity<D> exact(Quantity<D> value) {
        return new UncertainQuantity<>(value.siValue(), 0.0, value.unit(), value.dims());
    }

    public UncertainQuantity<D> add(UncertainQuantity<D> other) {
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new UncertainQuantity<>(siValue.add(other.siValue),
                quadrature(siUncertainty, other.siUncertainty), unit, dims);
    }

    public UncertainQuantity<D> add(Quantity<D> other) {
        if (!dims.equals(other.dims())) {
            throw new DimensionMismatchException(dims, other.dims());
        }
        return new UncertainQuantity<>(siValue.add(other.siValue()), siUncertainty, unit, dims);
    }

    public UncertainQuantity<D> subtract(UncertainQuantity<D> other) {
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new UncertainQuantity<>(siValue.subtract(other.siValue),
                quadrature(siUncertainty, other.siUncertainty), unit, dims);
    }

    public UncertainQuantity<D> subtract(Quantity<D> other) {
        if (!dims.equals(other.dims())) {
            throw new DimensionMismatchException(dims, other.dims());
        }
        return new UncertainQuantity<>(siValue.subtract(other.siValue()), siUncertainty, unit, dims);
    }

    public UncertainQuantity<D> multiply(BigDecimal scalar) {
        return new UncertainQuantity<>(siValue.multiply(scalar),
                Math.abs(scalar.doubleValue()) * siUncertainty, unit, dims);
    }

    public UncertainQuantity<D> divide(BigDecimal scalar) {
        return new UncertainQuantity<>(siValue.divide(scalar, MathContext.DECIMAL128),
                siUncertainty / Math.abs(scalar.doubleValue()), unit, dims);
    }

    public UncertainQuantity<?> multiplyBy(UncertainQuantity<?> other) {
        BigDecimal resultSi = siValue.multiply(other.siValue);
        DimensionVector resultDims = dims.multiply(other.dims);
        double resultUncertainty = Math.abs(resultSi.doubleValue())
                * relativeQuadrature(siUncertainty, siValue.doubleValue(),
                                     other.siUncertainty, other.siValue.doubleValue());
        return new UncertainQuantity<>(resultSi, resultUncertainty, null, resultDims);
    }

    public UncertainQuantity<?> multiplyBy(Quantity<?> other) {
        BigDecimal resultSi = siValue.multiply(other.siValue());
        DimensionVector resultDims = dims.multiply(other.dims());
        double resultUncertainty = Math.abs(resultSi.doubleValue())
                * (siUncertainty / Math.abs(siValue.doubleValue()));
        return new UncertainQuantity<>(resultSi, resultUncertainty, null, resultDims);
    }

    public UncertainQuantity<?> divideBy(UncertainQuantity<?> other) {
        BigDecimal resultSi = siValue.divide(other.siValue, MathContext.DECIMAL128);
        DimensionVector resultDims = dims.divide(other.dims);
        double resultUncertainty = Math.abs(resultSi.doubleValue())
                * relativeQuadrature(siUncertainty, siValue.doubleValue(),
                                     other.siUncertainty, other.siValue.doubleValue());
        return new UncertainQuantity<>(resultSi, resultUncertainty, null, resultDims);
    }

    public UncertainQuantity<?> divideBy(Quantity<?> other) {
        BigDecimal resultSi = siValue.divide(other.siValue(), MathContext.DECIMAL128);
        DimensionVector resultDims = dims.divide(other.dims());
        double resultUncertainty = Math.abs(resultSi.doubleValue())
                * (siUncertainty / Math.abs(siValue.doubleValue()));
        return new UncertainQuantity<>(resultSi, resultUncertainty, null, resultDims);
    }


    @Override
    public int compareTo(UncertainQuantity<D> other) {
        return siValue.compareTo(other.siValue);
    }

    @Override
    public String toString() {
        if (unit != null) {
            return "UncertainQuantity[" + siValue + " ± " + siUncertainty + " " + unit.getClass().getSimpleName() + "]";
        }
        return "UncertainQuantity[" + siValue + " ± " + siUncertainty + " " + dims + "]";
    }

    private static double quadrature(double a, double b) {
        return Math.sqrt(a * a + b * b);
    }

    private static double relativeQuadrature(double sigmaA, double valA, double sigmaB, double valB) {
        double relA = sigmaA / Math.abs(valA);
        double relB = sigmaB / Math.abs(valB);
        return Math.sqrt(relA * relA + relB * relB);
    }
}
