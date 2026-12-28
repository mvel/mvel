package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

final class BoundedSumAggregation implements AggregationStrategy {

    static final BoundedSumAggregation INSTANCE = new BoundedSumAggregation();

    @Override
    public FuzzyValue aggregate(List<FuzzyValue> ruleOutputs) {
        Aggregations.requireNonEmpty(ruleOutputs);
        double sum = 0.0;
        for (FuzzyValue fv : ruleOutputs) {
            sum += fv.degree();
        }
        return Aggregations.result(Math.min(1.0, sum), ruleOutputs);
    }
}
