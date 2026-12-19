package org.mvel3.imperfect;

public record SubjectiveOpinion(Belief belief, double baseRate)
        implements Comparable<SubjectiveOpinion> {

    public SubjectiveOpinion {
        if (!(baseRate >= 0.0 && baseRate <= 1.0)) {
            throw new IllegalArgumentException("Base rate must be in [0.0, 1.0], got: " + baseRate);
        }
    }

    public static SubjectiveOpinion of(double b, double d, double u, double baseRate) {
        return new SubjectiveOpinion(Belief.of(b, d, u), baseRate);
    }

    public static SubjectiveOpinion combine(SubjectiveOpinion a, SubjectiveOpinion b) {
        Belief combined = Belief.combine(a.belief, b.belief);
        double aU = a.belief.uncertainty();
        double bU = b.belief.uncertainty();
        double combinedBaseRate = (aU + bU < 1e-10)
            ? a.baseRate
            : (a.baseRate * bU + b.baseRate * aU) / (aU + bU);
        return new SubjectiveOpinion(combined, combinedBaseRate);
    }

    public static SubjectiveOpinion average(SubjectiveOpinion a, SubjectiveOpinion b) {
        return new SubjectiveOpinion(
            Belief.of(
                (a.belief.belief() + b.belief.belief()) / 2.0,
                (a.belief.disbelief() + b.belief.disbelief()) / 2.0,
                (a.belief.uncertainty() + b.belief.uncertainty()) / 2.0),
            (a.baseRate + b.baseRate) / 2.0);
    }

    public static SubjectiveOpinion discount(SubjectiveOpinion so, double reliability) {
        Belief discounted = Belief.discount(so.belief, reliability);
        return new SubjectiveOpinion(discounted, so.baseRate);
    }

    public double toCrisp() {
        return belief.belief() + baseRate * belief.uncertainty();
    }

    public Probability toProbability() {
        return new Probability(toCrisp());
    }

    public String toProseString() {
        double p = toCrisp();
        return String.format("opinion: b=%.0f%%, d=%.0f%%, u=%.0f%%, a=%.0f%% → P≈%.0f%%",
            belief.belief() * 100, belief.disbelief() * 100, belief.uncertainty() * 100,
            baseRate * 100, p * 100);
    }

    public String toJsonString() {
        return "{\"belief\":" + belief.belief() + ",\"disbelief\":" + belief.disbelief()
            + ",\"uncertainty\":" + belief.uncertainty() + ",\"baseRate\":" + baseRate
            + ",\"projection\":" + String.format("%.6f", toCrisp()) + "}";
    }

    @Override
    public int compareTo(SubjectiveOpinion other) {
        return Double.compare(this.toCrisp(), other.toCrisp());
    }
}
