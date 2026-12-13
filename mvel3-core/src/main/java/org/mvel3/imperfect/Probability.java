package org.mvel3.imperfect;

public record Probability(double value) implements Comparable<Probability> {

    public Probability {
        if (!(value >= 0.0 && value <= 1.0)) {
            throw new IllegalArgumentException(
                "Probability must be in [0.0, 1.0], got: " + value);
        }
    }

    public static Probability probability(String v) {
        return new Probability(Double.parseDouble(v));
    }

    public static Probability probability(double v) {
        return new Probability(v);
    }

    public static Probability and(Probability a, Probability b) {
        return new Probability(a.value * b.value);
    }

    public static Probability or(Probability a, Probability b) {
        return new Probability(a.value + b.value - a.value * b.value);
    }

    public static Probability not(Probability v) {
        return new Probability(1.0 - v.value);
    }

    public static Probability multiply(Probability a, Probability b) {
        return and(a, b);
    }

    public double toCrisp() {
        return value;
    }

    @Override
    public int compareTo(Probability other) {
        return Double.compare(this.value, other.value);
    }
}
