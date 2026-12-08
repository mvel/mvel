package org.mvel3.units;

public class DimensionMismatchException extends IllegalArgumentException {
    private final DimensionVector expected;
    private final DimensionVector actual;

    public DimensionMismatchException(DimensionVector expected, DimensionVector actual) {
        super("Dimension mismatch: expected " + expected + " but got " + actual);
        this.expected = expected;
        this.actual = actual;
    }

    public DimensionVector expected() { return expected; }
    public DimensionVector actual() { return actual; }
}
