package org.mvel3.imperfect;

import java.util.Map;
import java.util.Set;

public class PossibilityDistribution<T> {
    private final Map<T, Double> possibilities;

    public PossibilityDistribution(Map<T, Double> possibilities) {
        for (Map.Entry<T, Double> entry : possibilities.entrySet()) {
            double v = entry.getValue();
            if (!(v >= 0.0 && v <= 1.0)) {
                throw new IllegalArgumentException(
                    "Possibility value must be in [0.0, 1.0], got " + v + " for " + entry.getKey());
            }
        }
        double max = possibilities.values().stream()
                .mapToDouble(Double::doubleValue).max().orElse(0.0);
        if (Math.abs(max - 1.0) > 1e-10) {
            throw new IllegalArgumentException(
                "Distribution must be normalized (max=1.0), got max=" + max);
        }
        this.possibilities = Map.copyOf(possibilities);
    }

    public static <T> PossibilityDistribution<T> of(Map<T, Double> possibilities) {
        return new PossibilityDistribution<>(possibilities);
    }

    public PossibilityMeasure measure(T proposition) {
        double pi = possibilities.getOrDefault(proposition, 0.0);
        double maxOther = possibilities.entrySet().stream()
                .filter(e -> !e.getKey().equals(proposition))
                .mapToDouble(Map.Entry::getValue)
                .max().orElse(0.0);
        double n = 1.0 - maxOther;
        return new PossibilityMeasure(pi, Math.max(0.0, n));
    }

    public double possibility(T proposition) {
        return possibilities.getOrDefault(proposition, 0.0);
    }

    public Set<T> universe() {
        return possibilities.keySet();
    }
}
