package org.mvel3.imperfect.fuzzy;

import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("blend")
public class BlendOperator {

    public static FuzzyValue eval(
            @Left FuzzyValue a, @Right FuzzyValue b,
            @Arg double andness,
            @Arg Double weightA, @Arg Double weightB) {
        if (andness < 0.0 || andness > 1.0) {
            throw new IllegalArgumentException("andness must be in [0.0, 1.0], got: " + andness);
        }
        double wA = weightA != null ? weightA : 1.0;
        double wB = weightB != null ? weightB : 1.0;
        validateWeight(wA, "weightA");
        validateWeight(wB, "weightB");
        double dA = wA * a.degree() + (1.0 - wA);
        double dB = wB * b.degree() + (1.0 - wB);
        double min = Math.min(dA, dB);
        double max = Math.max(dA, dB);
        return new FuzzyValue(andness * min + (1.0 - andness) * max, null);
    }

    static void validateWeight(double w, String name) {
        if (w < 0.0 || w > 1.0) {
            throw new IllegalArgumentException(name + " must be in [0.0, 1.0], got: " + w);
        }
    }
}
