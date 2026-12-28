package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

final class CentroidDefuzzifier implements Defuzzifier {

    static final CentroidDefuzzifier INSTANCE = new CentroidDefuzzifier();

    @Override
    public double defuzzify(List<FuzzyValue> activations) {
        NumericalIntegration.requireNonEmpty(activations);
        double[] domain = NumericalIntegration.unionDomain(activations);
        int n = NumericalIntegration.DEFAULT_POINTS;

        double numerator = NumericalIntegration.simpsons(
                x -> x * NumericalIntegration.aggregatedMembership(x, activations),
                domain[0], domain[1], n);
        double denominator = NumericalIntegration.simpsons(
                x -> NumericalIntegration.aggregatedMembership(x, activations),
                domain[0], domain[1], n);

        if (denominator == 0.0) {
            return (domain[0] + domain[1]) / 2.0;
        }
        return numerator / denominator;
    }
}
