package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

public interface AggregationStrategy {

    FuzzyValue aggregate(List<FuzzyValue> ruleOutputs);

    static AggregationStrategy max() { return MaxAggregation.INSTANCE; }
    static AggregationStrategy probabilisticOr() { return ProbabilisticOrAggregation.INSTANCE; }
    static AggregationStrategy boundedSum() { return BoundedSumAggregation.INSTANCE; }
    static AggregationStrategy normalizedSum() { return NormalizedSumAggregation.INSTANCE; }
}
