package org.mvel3.imperfect;

public record IntervalProbability(double lower, double upper) implements Comparable<IntervalProbability> {

    public IntervalProbability {
        if (!(lower >= 0.0 && lower <= 1.0)) {
            throw new IllegalArgumentException("Lower must be in [0.0, 1.0], got: " + lower);
        }
        if (!(upper >= 0.0 && upper <= 1.0)) {
            throw new IllegalArgumentException("Upper must be in [0.0, 1.0], got: " + upper);
        }
        if (lower > upper) {
            throw new IllegalArgumentException("Lower (" + lower + ") must be ≤ upper (" + upper + ")");
        }
    }

    public static IntervalProbability of(double lower, double upper) {
        return new IntervalProbability(lower, upper);
    }

    public static IntervalProbability and(IntervalProbability a, IntervalProbability b) {
        return new IntervalProbability(a.lower * b.lower, a.upper * b.upper);
    }

    public static IntervalProbability or(IntervalProbability a, IntervalProbability b) {
        return new IntervalProbability(
            Math.max(0.0, Math.min(1.0, a.lower + b.lower - a.lower * b.lower)),
            Math.max(0.0, Math.min(1.0, a.upper + b.upper - a.upper * b.upper)));
    }

    public static IntervalProbability not(IntervalProbability v) {
        return new IntervalProbability(1.0 - v.upper, 1.0 - v.lower);
    }

    public double toCrisp() {
        return (lower + upper) / 2.0;
    }

    public double width() {
        return upper - lower;
    }

    public static IntervalProbability beliefInterval(Belief b) {
        return new IntervalProbability(b.belief(), b.belief() + b.uncertainty());
    }


    public String toProseString() {
        if (width() < 0.05) return "precise probability ≈" + String.format("%.0f%%", toCrisp() * 100);
        return "probability in [" + String.format("%.0f%%", lower * 100) + ", " + String.format("%.0f%%", upper * 100) + "] (±" + String.format("%.0f%%", width() * 50) + ")";
    }

    public String toJsonString() {
        return "{\"lower\":" + lower + ",\"upper\":" + upper + ",\"midpoint\":" + String.format("%.6f", toCrisp()) + ",\"width\":" + String.format("%.6f", width()) + "}";
    }

    @Override
    public int compareTo(IntervalProbability other) {
        return Double.compare(this.toCrisp(), other.toCrisp());
    }
}
