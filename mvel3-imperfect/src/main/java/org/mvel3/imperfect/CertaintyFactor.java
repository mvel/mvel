package org.mvel3.imperfect;

import org.mvel3.shadow.ShadowDimension;

@ShadowDimension("cf")
public record CertaintyFactor(double cf) implements Comparable<CertaintyFactor> {

    public CertaintyFactor {
        if (!(cf >= -1.0 && cf <= 1.0)) {
            throw new IllegalArgumentException(
                "Certainty factor must be in [-1.0, 1.0], got: " + cf);
        }
    }

    public static CertaintyFactor certainty(String v) {
        return new CertaintyFactor(Double.parseDouble(v));
    }

    public static CertaintyFactor certainty(double v) {
        return new CertaintyFactor(v);
    }

    public static CertaintyFactor and(CertaintyFactor a, CertaintyFactor b) {
        return new CertaintyFactor(Math.min(a.cf, b.cf));
    }

    public static CertaintyFactor or(CertaintyFactor a, CertaintyFactor b) {
        return new CertaintyFactor(Math.max(a.cf, b.cf));
    }

    public static CertaintyFactor not(CertaintyFactor v) {
        return new CertaintyFactor(-v.cf);
    }

    public static CertaintyFactor combine(CertaintyFactor a, CertaintyFactor b) {
        double x = a.cf, y = b.cf;
        if (x >= 0 && y >= 0) {
            return new CertaintyFactor(x + y * (1 - x));
        }
        if (x <= 0 && y <= 0) {
            return new CertaintyFactor(x + y * (1 + x));
        }
        double minAbs = Math.min(Math.abs(x), Math.abs(y));
        if (minAbs >= 1.0) {
            throw new IllegalArgumentException(
                "combine is undefined when opposite-sign certainty factors both have |CF| = 1.0 — "
                + "the denominator (1 - min(|CF_a|, |CF_b|)) would be zero or negative");
        }
        return new CertaintyFactor((x + y) / (1 - minAbs));
    }

    public double toCrisp() {
        return cf;
    }

    @Override
    public int compareTo(CertaintyFactor other) {
        return Double.compare(this.cf, other.cf);
    }
}
