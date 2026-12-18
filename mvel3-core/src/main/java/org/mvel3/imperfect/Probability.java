package org.mvel3.imperfect;

import org.mvel3.shadow.ShadowDimension;

@ShadowDimension("prob")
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


    public LogOdds toLogOdds() {
        return new LogOdds(Math.log(value / (1.0 - value)));
    }

    public static Probability pignistic(Belief b) {
        return new Probability(b.belief() + 0.5 * b.uncertainty());
    }

    public static Probability midpoint(IntervalProbability ip) {
        return new Probability((ip.lower() + ip.upper()) / 2.0);
    }


    public Probability bayes(double likelihoodRatio) {
        if (likelihoodRatio < 0) {
            throw new IllegalArgumentException(
                    "Likelihood ratio must be non-negative, got: " + likelihoodRatio);
        }
        if (Double.isNaN(likelihoodRatio)) {
            throw new IllegalArgumentException("Likelihood ratio must not be NaN");
        }
        if (value == 0.0 || value == 1.0) {return this;}
        if (likelihoodRatio == 0.0) {return new Probability(0.0);}
        if (likelihoodRatio == Double.POSITIVE_INFINITY) {return new Probability(1.0);}
        double posteriorOdds = (value / (1.0 - value)) * likelihoodRatio;
        return new Probability(posteriorOdds / (1.0 + posteriorOdds));
    }

    public Probability bayes(Probability pEgivenH, Probability pEgivenNotH) {
        if (pEgivenNotH.value == 0.0) {
            return pEgivenH.value > 0.0 ? new Probability(1.0) : this;
        }
        return bayes(pEgivenH.value / pEgivenNotH.value);
    }

    public Probability bayes(LogOdds logLR) {
        if (value == 0.0 || value == 1.0) {return this;}
        return LogOdds.combine(toLogOdds(), logLR).toProbability();
    }


    public static Probability bayes(Probability prior, Probability likelihood, Probability evidence) {
        if (evidence.value == 0.0) {
            throw new IllegalArgumentException("Evidence probability must not be zero");
        }
        return new Probability(likelihood.value * prior.value / evidence.value);
    }

    @Override
    public int compareTo(Probability other) {
        return Double.compare(this.value, other.value);
    }
}
