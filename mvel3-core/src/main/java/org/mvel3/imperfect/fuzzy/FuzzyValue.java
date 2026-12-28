package org.mvel3.imperfect.fuzzy;

public record FuzzyValue(double degree, String setName, MembershipFunction source)
        implements Comparable<FuzzyValue> {

    public FuzzyValue {
        if (!(degree >= 0.0 && degree <= 1.0)) {
            throw new IllegalArgumentException(
                "Fuzzy degree must be in [0.0, 1.0], got: " + degree);
        }
    }

    public FuzzyValue(double degree, String setName) {
        this(degree, setName, null);
    }

    public static FuzzyValue and(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.min(a.degree, b.degree), null, null);
    }

    public static FuzzyValue or(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.max(a.degree, b.degree), null, null);
    }

    public static FuzzyValue not(FuzzyValue v) {
        return new FuzzyValue(1.0 - v.degree, null, null);
    }

    public static FuzzyValue blend(FuzzyValue a, FuzzyValue b, double andness) {
        return BlendOperator.eval(a, b, andness, null, null);
    }

    public static FuzzyValue blend(FuzzyValue a, FuzzyValue b, double andness,
                                   double weightA, double weightB) {
        return BlendOperator.eval(a, b, andness, weightA, weightB);
    }

    public static FuzzyValue cand(FuzzyValue a, FuzzyValue b) {
        return CompensatoryAndOperator.eval(a, b, null, null, null);
    }

    public static FuzzyValue cand(FuzzyValue a, FuzzyValue b, double gamma) {
        return CompensatoryAndOperator.eval(a, b, gamma, null, null);
    }

    public static FuzzyValue cand(FuzzyValue a, FuzzyValue b, double gamma,
                                  double weightA, double weightB) {
        return CompensatoryAndOperator.eval(a, b, gamma, weightA, weightB);
    }


    public double toCrisp() {
        return degree;
    }

    public String toProseString() {
        if (setName == null) {
            return String.valueOf(degree);
        }
        return setName + " (" + degree + ")";
    }

    public String toAnnotatedString(String template, String subject) {
        return template
                       .replace("{subject}", subject)
                       .replace("{set}", setName != null ? setName : "")
                       .replace("{degree}", String.valueOf(degree));
    }

    public String toJsonString() {
        if (setName == null) {
            return "{\"degree\": " + degree + "}";
        }
        return "{\"set\": \"" + setName + "\", \"degree\": " + degree + "}";
    }


    public static FuzzyValue fromIntuitionistic(IntuitionisticFuzzy ifz) {
        return new FuzzyValue(ifz.membership(), null);
    }

    @Override
    public int compareTo(FuzzyValue other) {
        return Double.compare(this.degree, other.degree);
    }
}
