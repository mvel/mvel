package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

final class LargestOfMaximumDefuzzifier implements Defuzzifier {

    static final LargestOfMaximumDefuzzifier INSTANCE = new LargestOfMaximumDefuzzifier();

    @Override
    public double defuzzify(List<FuzzyValue> activations) {
        NumericalIntegration.requireNonEmpty(activations);
        double[] domain = NumericalIntegration.unionDomain(activations);
        int      n      = NumericalIntegration.DEFAULT_POINTS;

        double h     = (domain[1] - domain[0]) / n;
        double maxMu = -1.0;
        double maxX  = domain[1];

        for (int i = 0; i <= n; i++) {
            double x  = domain[0] + i * h;
            double mu = NumericalIntegration.aggregatedMembership(x, activations);
            if (mu > maxMu + 1e-10) {
                maxMu = mu;
                maxX  = x;
            } else if (Math.abs(mu - maxMu) <= 1e-10) {
                maxX = x;
            }
        }

        if (maxMu <= 0.0) {
            return (domain[0] + domain[1]) / 2.0;
        }
        return maxX;
    }
}
