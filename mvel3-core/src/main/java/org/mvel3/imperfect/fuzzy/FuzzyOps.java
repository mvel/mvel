package org.mvel3.imperfect.fuzzy;

import org.mvel3.units.Quantity;
import org.mvel3.units.UnitType;

import java.math.BigDecimal;

public class FuzzyOps {

    public static FuzzyValue evaluate(Quantity<?> input, FuzzySetProvider provider,
                                       String setName) {
        MembershipFunction fn = provider.resolve(setName);
        if (fn == null) {
            throw new IllegalArgumentException("Unknown fuzzy set: " + setName);
        }
        BigDecimal crispValue;
        if (fn.unit() != null) {
            if (input.unit() == null) {
                throw new IllegalArgumentException(
                    "Cannot convert null-unit Quantity to " + fn.unit()
                    + " for fuzzy set '" + setName + "'. "
                    + "Quantities used in fuzzy evaluation must have an explicit unit.");
            }
            @SuppressWarnings("unchecked")
            BigDecimal converted = input.in((UnitType) fn.unit());
            crispValue = converted;
        } else {
            crispValue = input.siValue();
        }
        double degree = fn.evaluate(crispValue);
        return new FuzzyValue(degree, setName, fn);
    }

    public static FuzzyValue evaluate(Quantity<?> input, FuzzySetProvider provider,
                                      String setName, Object... args) {
        return evaluate(input, provider, setName);
    }


    public static FuzzyValue owa(java.util.List<FuzzyValue> values, double[] weights) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("OWA requires at least one value");
        }
        if (weights.length != values.size()) {
            throw new IllegalArgumentException(
                    "Weight count (" + weights.length + ") must equal value count (" + values.size() + ")");
        }
        double weightSum = 0.0;
        for (double w : weights) {
            if (w < 0.0 || w > 1.0) {
                throw new IllegalArgumentException("OWA weight must be in [0.0, 1.0], got: " + w);
            }
            weightSum += w;
        }
        if (Math.abs(weightSum - 1.0) > 1e-6) {
            throw new IllegalArgumentException(
                    "OWA weights must sum to 1.0, got: " + weightSum);
        }
        double[] sorted = values.stream()
                                .mapToDouble(FuzzyValue::degree)
                                .sorted()
                                .toArray();
        for (int i = 0; i < sorted.length / 2; i++) {
            double tmp = sorted[i];
            sorted[i]                     = sorted[sorted.length - 1 - i];
            sorted[sorted.length - 1 - i] = tmp;
        }
        double result = 0.0;
        for (int i = 0; i < sorted.length; i++) {
            result += weights[i] * sorted[i];
        }
        return new FuzzyValue(result, null);
    }
}
