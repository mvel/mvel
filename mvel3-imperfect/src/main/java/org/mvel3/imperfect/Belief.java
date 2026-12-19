package org.mvel3.imperfect;

public record Belief(double belief, double disbelief, double uncertainty)
        implements Comparable<Belief> {

    public Belief {
        if (!(belief >= 0.0 && belief <= 1.0)) {
            throw new IllegalArgumentException("Belief must be in [0.0, 1.0], got: " + belief);
        }
        if (!(disbelief >= 0.0 && disbelief <= 1.0)) {
            throw new IllegalArgumentException("Disbelief must be in [0.0, 1.0], got: " + disbelief);
        }
        if (!(uncertainty >= 0.0 && uncertainty <= 1.0)) {
            throw new IllegalArgumentException("Uncertainty must be in [0.0, 1.0], got: " + uncertainty);
        }
        if (Math.abs(belief + disbelief + uncertainty - 1.0) > 1e-10) {
            throw new IllegalArgumentException(
                "Belief triple must sum to 1.0, got: " + (belief + disbelief + uncertainty));
        }
    }

    public static Belief of(double belief, double disbelief, double uncertainty) {
        return new Belief(belief, disbelief, uncertainty);
    }

    public static Belief vacuous() {
        return new Belief(0.0, 0.0, 1.0);
    }

    public static Belief combine(Belief a, Belief b) {
        double k = a.belief * b.disbelief + a.disbelief * b.belief;
        if (Math.abs(1.0 - k) < 1e-10) {
            throw new IllegalArgumentException("Total conflict — Dempster's rule undefined");
        }
        double norm = 1.0 / (1.0 - k);
        return new Belief(
            (a.belief * b.belief + a.belief * b.uncertainty + a.uncertainty * b.belief) * norm,
            (a.disbelief * b.disbelief + a.disbelief * b.uncertainty + a.uncertainty * b.disbelief) * norm,
            (a.uncertainty * b.uncertainty) * norm);
    }

    public static Belief discount(Belief b, double reliability) {
        if (!(reliability >= 0.0 && reliability <= 1.0)) {
            throw new IllegalArgumentException("Reliability must be in [0.0, 1.0], got: " + reliability);
        }
        return new Belief(
            reliability * b.belief,
            reliability * b.disbelief,
            1.0 - reliability * (b.belief + b.disbelief));
    }

    public double toCrisp() {
        return belief;
    }

    public SubjectiveOpinion withBaseRate(double baseRate) {
        return new SubjectiveOpinion(this, baseRate);
    }

    public static Belief dogmatic(Probability p) {
        return new Belief(p.value(), 1.0 - p.value(), 0.0);
    }

    public String toProseString() {
        if (uncertainty < 0.1) return String.format("b=%.0f%%, d=%.0f%% (certain)", belief * 100, disbelief * 100);
        if (uncertainty > 0.7) return String.format("b=%.0f%%, d=%.0f%%, u=%.0f%% (highly uncertain)", belief * 100, disbelief * 100, uncertainty * 100);
        return String.format("b=%.0f%%, d=%.0f%%, u=%.0f%%", belief * 100, disbelief * 100, uncertainty * 100);
    }

    public String toJsonString() {
        return "{\"belief\":" + belief + ",\"disbelief\":" + disbelief + ",\"uncertainty\":" + uncertainty + "}";
    }

    @Override
    public int compareTo(Belief other) {
        return Double.compare(this.belief, other.belief);
    }
}
