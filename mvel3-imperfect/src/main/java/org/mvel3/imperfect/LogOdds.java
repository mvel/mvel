package org.mvel3.imperfect;

public record LogOdds(double logOdds) implements Comparable<LogOdds> {

    public LogOdds {
        if (Double.isNaN(logOdds)) {
            throw new IllegalArgumentException("LogOdds value must not be NaN");
        }
    }

    public static LogOdds logodds(String v) {
        return new LogOdds(Double.parseDouble(v));
    }

    public static LogOdds logodds(double v) {
        return new LogOdds(v);
    }

    public static LogOdds combine(LogOdds a, LogOdds b) {
        return new LogOdds(a.logOdds + b.logOdds);
    }

    public static LogOdds not(LogOdds v) {
        return new LogOdds(-v.logOdds);
    }

    public double toCrisp() {
        return 1.0 / (1.0 + Math.exp(-logOdds));
    }

    public Probability toProbability() {
        return new Probability(toCrisp());
    }

    public String toProseString() {
        double p = toCrisp();
        if (p >= 0.9) return "strong evidence for (lo=" + String.format("%.2f", logOdds) + ")";
        if (p >= 0.7) return "moderate evidence for (lo=" + String.format("%.2f", logOdds) + ")";
        if (p >= 0.3) return "weak evidence (lo=" + String.format("%.2f", logOdds) + ")";
        if (p >= 0.1) return "moderate evidence against (lo=" + String.format("%.2f", logOdds) + ")";
        return "strong evidence against (lo=" + String.format("%.2f", logOdds) + ")";
    }

    public String toJsonString() {
        return "{\"logOdds\":" + logOdds + ",\"probability\":" + String.format("%.6f", toCrisp()) + "}";
    }

    @Override
    public int compareTo(LogOdds other) {
        return Double.compare(this.logOdds, other.logOdds);
    }
}
