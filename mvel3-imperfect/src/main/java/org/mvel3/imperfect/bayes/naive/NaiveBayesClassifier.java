package org.mvel3.imperfect.bayes.naive;

import org.mvel3.imperfect.Probability;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class NaiveBayesClassifier {

    private final List<String> outcomes;
    private final double[] logPriors;
    private final Map<String, FeatureLikelihood> features;

    private NaiveBayesClassifier(List<String> outcomes, double[] priors,
                                  Map<String, FeatureLikelihood> features) {
        if (outcomes == null || outcomes.size() < 2) {
            throw new IllegalArgumentException("outcomes must have at least 2 entries");
        }
        this.outcomes = List.copyOf(outcomes);
        Objects.requireNonNull(priors, "priors");
        if (priors.length != outcomes.size()) {
            throw new IllegalArgumentException(
                    "priors length (" + priors.length
                    + ") must match outcomes size (" + outcomes.size() + ")");
        }
        for (int i = 0; i < priors.length; i++) {
            if (Double.isNaN(priors[i]) || priors[i] <= 0.0) {
                throw new IllegalArgumentException(
                        "priors[" + i + "] must be > 0.0 and not NaN, got: " + priors[i]);
            }
        }
        double sum = Arrays.stream(priors).sum();
        if (Math.abs(sum - 1.0) > 1e-6) {
            throw new IllegalArgumentException(
                    "priors must sum to 1.0, got: " + sum);
        }
        this.logPriors = Arrays.stream(priors).map(Math::log).toArray();

        this.features = Map.copyOf(features);
        for (var entry : this.features.entrySet()) {
            if (entry.getValue().likelihoods().length != outcomes.size()) {
                throw new IllegalArgumentException(
                        "Feature '" + entry.getKey() + "' has "
                        + entry.getValue().likelihoods().length
                        + " likelihood rows but there are " + outcomes.size() + " outcomes");
            }
        }
    }

    public Map<String, Probability> classify(Map<String, String> observations) {
        double[] logPosteriors = Arrays.copyOf(logPriors, logPriors.length);

        for (var entry : observations.entrySet()) {
            FeatureLikelihood fl = features.get(entry.getKey());
            if (fl == null) { continue; }
            int valueIndex = fl.values().indexOf(entry.getValue());
            if (valueIndex < 0) { continue; }
            for (int i = 0; i < logPosteriors.length; i++) {
                logPosteriors[i] += Math.log(fl.likelihoods()[i][valueIndex]);
            }
        }

        double[] posteriors = normalizeLogPosteriors(logPosteriors);

        Map<String, Probability> result = new LinkedHashMap<>();
        for (int i = 0; i < outcomes.size(); i++) {
            result.put(outcomes.get(i), new Probability(posteriors[i]));
        }
        return result;
    }

    public String classifyWinner(Map<String, String> observations) {
        Map<String, Probability> posteriors = classify(observations);
        return posteriors.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElseThrow();
    }

    private static double[] normalizeLogPosteriors(double[] logP) {
        double max = logP[0];
        for (int i = 1; i < logP.length; i++) {
            if (logP[i] > max) { max = logP[i]; }
        }
        double[] exp = new double[logP.length];
        double sum = 0;
        for (int i = 0; i < logP.length; i++) {
            exp[i] = Math.exp(logP[i] - max);
            sum += exp[i];
        }
        for (int i = 0; i < exp.length; i++) {
            exp[i] /= sum;
        }
        return exp;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private List<String> outcomes;
        private double[] priors;
        private final Map<String, FeatureLikelihood> features = new LinkedHashMap<>();

        private Builder() {}

        public Builder outcomes(String... outcomes) {
            this.outcomes = List.of(outcomes);
            return this;
        }

        public Builder priors(double... priors) {
            this.priors = Arrays.copyOf(priors, priors.length);
            return this;
        }

        public Builder feature(String name, FeatureLikelihood likelihood) {
            this.features.put(name, likelihood);
            return this;
        }

        public NaiveBayesClassifier build() {
            return new NaiveBayesClassifier(outcomes, priors, features);
        }
    }
}
