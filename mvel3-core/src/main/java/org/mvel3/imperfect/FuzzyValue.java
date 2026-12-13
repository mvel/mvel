package org.mvel3.imperfect;

public record FuzzyValue(double degree, String setName)
        implements Comparable<FuzzyValue> {

    public FuzzyValue {
        if (!(degree >= 0.0 && degree <= 1.0)) {
            throw new IllegalArgumentException(
                "Fuzzy degree must be in [0.0, 1.0], got: " + degree);
        }
    }

    public static FuzzyValue and(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.min(a.degree, b.degree), null);
    }

    public static FuzzyValue or(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.max(a.degree, b.degree), null);
    }

    public static FuzzyValue not(FuzzyValue v) {
        return new FuzzyValue(1.0 - v.degree, null);
    }


    public double toCrisp() {
        return degree;
    }

    @Override
    public int compareTo(FuzzyValue other) {
        return Double.compare(this.degree, other.degree);
    }
}
