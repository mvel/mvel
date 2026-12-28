package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

final class ProbabilisticOrAggregation implements AggregationStrategy {

    static final ProbabilisticOrAggregation INSTANCE = new ProbabilisticOrAggregation();

    @Override
    public FuzzyValue aggregate(List<FuzzyValue> ruleOutputs) {
        Aggregations.requireNonEmpty(ruleOutputs);
        double product = 1.0;
        for (FuzzyValue fv : ruleOutputs) {
            product *= (1.0 - fv.degree());
        }
        return Aggregations.result(1.0 - product, ruleOutputs);
    }
}
