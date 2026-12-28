package org.mvel3.imperfect.fuzzy;

import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("cand")
public class CompensatoryAndOperator {

    public static FuzzyValue eval(
            @Left FuzzyValue a, @Right FuzzyValue b,
            @Arg Double gamma,
            @Arg Double weightA, @Arg Double weightB) {
        if (gamma != null && (gamma < 0.0 || gamma > 1.0)) {
            throw new IllegalArgumentException("gamma must be in [0.0, 1.0], got: " + gamma);
        }
        double wA = weightA != null ? weightA : 1.0;
        double wB = weightB != null ? weightB : 1.0;
        BlendOperator.validateWeight(wA, "weightA");
        BlendOperator.validateWeight(wB, "weightB");
        double dA = wA * a.degree() + (1.0 - wA);
        double dB = wB * b.degree() + (1.0 - wB);

        if (gamma == null) {
            return new FuzzyValue(Math.sqrt(dA * dB), null);
        }
        double product = dA * dB;
        double probOr = 1.0 - (1.0 - dA) * (1.0 - dB);
        double degree = Math.pow(product, gamma) * Math.pow(probOr, 1.0 - gamma);
        return new FuzzyValue(degree, null);
    }
}
