package org.mvel3.imperfect;

import org.mvel3.shadow.ShadowDimension;

@ShadowDimension("ep")
public record EpistemicState(double known, double ambiguous,
                              double notKnown, double unknowable)
        implements Comparable<EpistemicState> {

    public EpistemicState {
        if (!(known >= 0.0 && known <= 1.0)) {
            throw new IllegalArgumentException(
                "Known must be in [0.0, 1.0], got: " + known);
        }
        if (!(ambiguous >= 0.0 && ambiguous <= 1.0)) {
            throw new IllegalArgumentException(
                "Ambiguous must be in [0.0, 1.0], got: " + ambiguous);
        }
        if (!(notKnown >= 0.0 && notKnown <= 1.0)) {
            throw new IllegalArgumentException(
                "NotKnown must be in [0.0, 1.0], got: " + notKnown);
        }
        if (!(unknowable >= 0.0 && unknowable <= 1.0)) {
            throw new IllegalArgumentException(
                "Unknowable must be in [0.0, 1.0], got: " + unknowable);
        }
        if (Math.abs(known + ambiguous + notKnown + unknowable - 1.0) > 1e-10) {
            throw new IllegalArgumentException(
                "Components must sum to 1.0, got: " +
                (known + ambiguous + notKnown + unknowable));
        }
    }

    public static EpistemicState of(double known, double ambiguous,
                                     double notKnown, double unknowable) {
        return new EpistemicState(known, ambiguous, notKnown, unknowable);
    }

    public static EpistemicState known(double degree) {
        return new EpistemicState(degree, 0.0, 1.0 - degree, 0.0);
    }

    public static EpistemicState ambiguous(double degree) {
        return new EpistemicState(0.0, degree, 1.0 - degree, 0.0);
    }

    public static EpistemicState unknowable(double degree) {
        return new EpistemicState(0.0, 0.0, 1.0 - degree, degree);
    }

    public static EpistemicState vacuous() {
        return new EpistemicState(0.0, 0.0, 1.0, 0.0);
    }

    public static EpistemicState combine(EpistemicState a, EpistemicState b) {
        double uA = a.notKnown;
        double uB = b.notKnown;

        if (uA < 1e-10 && uB < 1e-10) {
            return new EpistemicState(
                (a.known + b.known) / 2.0,
                (a.ambiguous + b.ambiguous) / 2.0,
                0.0,
                (a.unknowable + b.unknowable) / 2.0);
        }

        double d = uA + uB - uA * uB;
        return new EpistemicState(
            (a.known * uB + b.known * uA) / d,
            (a.ambiguous * uB + b.ambiguous * uA) / d,
            (uA * uB) / d,
            (a.unknowable * uB + b.unknowable * uA) / d);
    }

    public static EpistemicState discount(EpistemicState es, double reliability) {
        if (!(reliability >= 0.0 && reliability <= 1.0)) {
            throw new IllegalArgumentException(
                "Reliability must be in [0.0, 1.0], got: " + reliability);
        }
        double rKnown = reliability * es.known;
        double rAmbiguous = reliability * es.ambiguous;
        double rUnknowable = reliability * es.unknowable;
        return new EpistemicState(
            rKnown, rAmbiguous,
            1.0 - rKnown - rAmbiguous - rUnknowable,
            rUnknowable);
    }

    public double toCrisp() {
        return known;
    }

    public String toProseString() {
        if (known > 0.8) return String.format("known=%.0f%% (established)", known * 100);
        if (notKnown > 0.8) return String.format("notKnown=%.0f%% (seek)", notKnown * 100);
        if (unknowable > 0.5) return String.format("unknowable=%.0f%% (accept)", unknowable * 100);
        if (ambiguous > 0.5) return String.format("ambiguous=%.0f%% (resolve)", ambiguous * 100);
        return String.format("known=%.0f%%, amb=%.0f%%, notKnown=%.0f%%, unkn=%.0f%%",
            known * 100, ambiguous * 100, notKnown * 100, unknowable * 100);
    }

    public String toJsonString() {
        return "{\"known\":" + known + ",\"ambiguous\":" + ambiguous
            + ",\"notKnown\":" + notKnown + ",\"unknowable\":" + unknowable + "}";
    }

    @Override
    public int compareTo(EpistemicState other) {
        return Double.compare(this.known, other.known);
    }
}
