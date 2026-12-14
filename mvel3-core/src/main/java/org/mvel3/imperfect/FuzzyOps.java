package org.mvel3.imperfect;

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

}
