package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

final class MaxAggregation implements AggregationStrategy {

    static final MaxAggregation INSTANCE = new MaxAggregation();

    @Override
    public FuzzyValue aggregate(List<FuzzyValue> ruleOutputs) {
        Aggregations.requireNonEmpty(ruleOutputs);
        FuzzyValue best = ruleOutputs.get(0);
        for (int i = 1; i < ruleOutputs.size(); i++) {
            if (ruleOutputs.get(i).degree() > best.degree()) {
                best = ruleOutputs.get(i);
            }
        }
        return best;
    }
}
