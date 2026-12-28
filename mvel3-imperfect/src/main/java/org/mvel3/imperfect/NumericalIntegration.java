package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

final class NumericalIntegration {

    private NumericalIntegration() {}

    static final int DEFAULT_POINTS = 200;

    static double[] unionDomain(List<FuzzyValue> activations) {
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (FuzzyValue fv : activations) {
            requireSource(fv);
            double[] d = fv.source().domain();
            if (d[0] < min) min = d[0];
            if (d[1] > max) max = d[1];
        }
        return new double[]{min, max};
    }

    static double aggregatedMembership(double x, List<FuzzyValue> activations) {
        double max = 0.0;
        for (FuzzyValue fv : activations) {
            double clipped = Math.min(fv.degree(),
                    fv.source().evaluate(BigDecimal.valueOf(x)));
            if (clipped > max) max = clipped;
        }
        return max;
    }

    static double simpsons(DoubleUnaryOperator f, double a, double b, int n) {
        if (n % 2 != 0) n++;
        double h = (b - a) / n;
        double sum = f.applyAsDouble(a) + f.applyAsDouble(b);
        for (int i = 1; i < n; i++) {
            double x = a + i * h;
            sum += (i % 2 == 0 ? 2 : 4) * f.applyAsDouble(x);
        }
        return sum * h / 3.0;
    }

    static void requireSource(FuzzyValue fv) {
        if (fv.source() == null) {
            throw new IllegalStateException(
                "Cannot defuzzify FuzzyValue without source MembershipFunction"
                + (fv.setName() != null ? " (set: " + fv.setName() + ")" : ""));
        }
    }

    static void requireNonEmpty(List<FuzzyValue> activations) {
        if (activations == null || activations.isEmpty()) {
            throw new IllegalArgumentException("Defuzzification requires at least one activation");
        }
    }
}
