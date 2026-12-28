package org.mvel3.imperfect.fuzzy;

public record IntuitionisticFuzzy(double membership, double nonMembership)
        implements Comparable<IntuitionisticFuzzy> {

    public IntuitionisticFuzzy {
        if (!(membership >= 0.0 && membership <= 1.0)) {
            throw new IllegalArgumentException(
                "Membership must be in [0.0, 1.0], got: " + membership);
        }
        if (!(nonMembership >= 0.0 && nonMembership <= 1.0)) {
            throw new IllegalArgumentException(
                "Non-membership must be in [0.0, 1.0], got: " + nonMembership);
        }
        if (membership + nonMembership > 1.0 + 1e-10) {
            throw new IllegalArgumentException(
                "μ + ν must be ≤ 1.0, got: " + (membership + nonMembership));
        }
    }

    public static IntuitionisticFuzzy of(double membership, double nonMembership) {
        return new IntuitionisticFuzzy(membership, nonMembership);
    }

    public static IntuitionisticFuzzy and(IntuitionisticFuzzy a, IntuitionisticFuzzy b) {
        return new IntuitionisticFuzzy(
            Math.min(a.membership, b.membership),
            Math.max(a.nonMembership, b.nonMembership));
    }

    public static IntuitionisticFuzzy or(IntuitionisticFuzzy a, IntuitionisticFuzzy b) {
        return new IntuitionisticFuzzy(
            Math.max(a.membership, b.membership),
            Math.min(a.nonMembership, b.nonMembership));
    }

    public static IntuitionisticFuzzy not(IntuitionisticFuzzy v) {
        return new IntuitionisticFuzzy(v.nonMembership, v.membership);
    }

    public double toCrisp() {
        return membership;
    }

    public double hesitancy() {
        return 1.0 - membership - nonMembership;
    }

    public static IntuitionisticFuzzy fromFuzzy(FuzzyValue fv) {
        return new IntuitionisticFuzzy(fv.degree(), 0.0);
    }

    public String toProseString() {
        double h = hesitancy();
        if (h < 0.1) return String.format("μ=%.0f%%, ν=%.0f%% (decisive)", membership * 100, nonMembership * 100);
        return String.format("μ=%.0f%%, ν=%.0f%%, hesitancy=%.0f%%", membership * 100, nonMembership * 100, h * 100);
    }

    public String toJsonString() {
        return "{\"membership\":" + membership + ",\"nonMembership\":" + nonMembership
            + ",\"hesitancy\":" + String.format("%.6f", hesitancy()) + "}";
    }

    @Override
    public int compareTo(IntuitionisticFuzzy other) {
        return Double.compare(this.membership, other.membership);
    }
}
