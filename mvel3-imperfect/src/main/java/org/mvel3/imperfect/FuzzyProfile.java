package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyOps;
import org.mvel3.imperfect.fuzzy.FuzzySetProvider;
import org.mvel3.imperfect.fuzzy.FuzzyValue;
import org.mvel3.units.Quantity;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public record FuzzyProfile(List<FuzzyValue> values, FuzzySetProvider provider) {

    public FuzzyProfile(List<FuzzyValue> values) {
        this(values, null);
    }

    public static FuzzyProfile of(Quantity<?> input, FuzzySetProvider provider) {
        List<FuzzyValue> evaluated = provider.setNames().stream()
                .map(name -> FuzzyOps.evaluate(input, provider, name))
                .sorted(Comparator.comparingDouble(FuzzyValue::degree).reversed())
                .toList();
        return new FuzzyProfile(evaluated, provider);
    }

    public double defuzzify(Defuzzifier method) {
        List<FuzzyValue> nonZero = values.stream()
                                         .filter(v -> v.degree() > 0.0)
                                         .toList();
        return method.defuzzify(nonZero);
    }


    public String toProse() {
        return values.stream()
                .filter(v -> v.degree() > 0.0)
                .map(FuzzyValue::toProseString)
                .collect(Collectors.joining(", "));
    }

    public String toJsonString() {
        return "[" + values.stream()
                .filter(v -> v.degree() > 0.0)
                .map(FuzzyValue::toJsonString)
                .collect(Collectors.joining(", ")) + "]";
    }
}
