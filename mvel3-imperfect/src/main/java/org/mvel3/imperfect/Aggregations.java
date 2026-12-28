package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

final class Aggregations {

    private Aggregations() {}

    static void requireNonEmpty(List<FuzzyValue> ruleOutputs) {
        if (ruleOutputs == null || ruleOutputs.isEmpty()) {
            throw new IllegalArgumentException("Aggregation requires at least one rule output");
        }
    }

    static FuzzyValue result(double degree, List<FuzzyValue> ruleOutputs) {
        FuzzyValue first = ruleOutputs.get(0);
        return new FuzzyValue(degree, first.setName(), first.source());
    }
}
