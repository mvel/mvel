package org.mvel3.imperfect;

import java.util.List;

final class NormalizedSumAggregation implements AggregationStrategy {

    static final NormalizedSumAggregation INSTANCE = new NormalizedSumAggregation();

    @Override
    public FuzzyValue aggregate(List<FuzzyValue> ruleOutputs) {
        Aggregations.requireNonEmpty(ruleOutputs);
        double sum = 0.0;
        for (FuzzyValue fv : ruleOutputs) {
            sum += fv.degree();
        }
        return Aggregations.result(sum / ruleOutputs.size(), ruleOutputs);
    }
}
