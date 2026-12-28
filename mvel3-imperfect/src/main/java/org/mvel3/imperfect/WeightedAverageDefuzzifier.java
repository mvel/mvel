package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

final class WeightedAverageDefuzzifier implements Defuzzifier {

    static final WeightedAverageDefuzzifier INSTANCE = new WeightedAverageDefuzzifier();

    @Override
    public double defuzzify(List<FuzzyValue> activations) {
        NumericalIntegration.requireNonEmpty(activations);
        double numerator = 0.0;
        double denominator = 0.0;
        for (FuzzyValue fv : activations) {
            NumericalIntegration.requireSource(fv);
            numerator += fv.degree() * fv.source().peak();
            denominator += fv.degree();
        }
        if (denominator == 0.0) {
            throw new IllegalArgumentException(
                    "Weighted average requires at least one non-zero activation");
        }
        return numerator / denominator;
    }
}
