package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

final class BisectorDefuzzifier implements Defuzzifier {

    static final BisectorDefuzzifier INSTANCE = new BisectorDefuzzifier();

    @Override
    public double defuzzify(List<FuzzyValue> activations) {
        NumericalIntegration.requireNonEmpty(activations);
        double[] domain = NumericalIntegration.unionDomain(activations);
        int n = NumericalIntegration.DEFAULT_POINTS;

        double totalArea = NumericalIntegration.simpsons(
                x -> NumericalIntegration.aggregatedMembership(x, activations),
                domain[0], domain[1], n);

        if (totalArea == 0.0) {
            return (domain[0] + domain[1]) / 2.0;
        }

        double halfArea = totalArea / 2.0;
        double lo = domain[0];
        double hi = domain[1];

        for (int i = 0; i < 50; i++) {
            double mid = (lo + hi) / 2.0;
            double leftArea = NumericalIntegration.simpsons(
                    x -> NumericalIntegration.aggregatedMembership(x, activations),
                    domain[0], mid, n / 2);
            if (leftArea < halfArea) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return (lo + hi) / 2.0;
    }
}
