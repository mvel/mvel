package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;

public record PossibilityMeasure(double possibility, double necessity)
        implements Comparable<PossibilityMeasure> {

    public PossibilityMeasure {
        if (!(possibility >= 0.0 && possibility <= 1.0)) {
            throw new IllegalArgumentException(
                "Possibility must be in [0.0, 1.0], got: " + possibility);
        }
        if (!(necessity >= 0.0 && necessity <= 1.0)) {
            throw new IllegalArgumentException(
                "Necessity must be in [0.0, 1.0], got: " + necessity);
        }
        if (necessity > possibility + 1e-10) {
            throw new IllegalArgumentException(
                "Necessity (" + necessity + ") must be ≤ possibility (" + possibility + ")");
        }
    }

    public static PossibilityMeasure of(double possibility, double necessity) {
        return new PossibilityMeasure(possibility, necessity);
    }

    public static PossibilityMeasure and(PossibilityMeasure a, PossibilityMeasure b) {
        return new PossibilityMeasure(
            Math.min(a.possibility, b.possibility),
            Math.min(a.necessity, b.necessity));
    }

    public static PossibilityMeasure or(PossibilityMeasure a, PossibilityMeasure b) {
        return new PossibilityMeasure(
            Math.max(a.possibility, b.possibility),
            Math.max(a.necessity, b.necessity));
    }

    public static PossibilityMeasure not(PossibilityMeasure v) {
        return new PossibilityMeasure(1.0 - v.necessity, 1.0 - v.possibility);
    }

    public double toCrisp() {
        return possibility;
    }

    public double hesitancy() {
        return possibility - necessity;
    }

    public static PossibilityMeasure fromFuzzy(FuzzyValue fv) {
        return new PossibilityMeasure(fv.degree(), 0.0);
    }

    public String toProseString() {
        if (hesitancy() < 0.1) return String.format("Π=%.0f%%, N=%.0f%% (confirmed)", possibility * 100, necessity * 100);
        return String.format("Π=%.0f%%, N=%.0f%% (gap=%.0f%% — plausible but uncertain)", possibility * 100, necessity * 100, hesitancy() * 100);
    }

    public String toJsonString() {
        return "{\"possibility\":" + possibility + ",\"necessity\":" + necessity
            + ",\"hesitancy\":" + String.format("%.6f", hesitancy()) + "}";
    }

    @Override
    public int compareTo(PossibilityMeasure other) {
        return Double.compare(this.possibility, other.possibility);
    }
}
