package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.List;

public interface Defuzzifier {

    double defuzzify(List<FuzzyValue> activations);

    static Defuzzifier centroid()        { return CentroidDefuzzifier.INSTANCE; }
    static Defuzzifier bisector()        { return BisectorDefuzzifier.INSTANCE; }
    static Defuzzifier meanOfMaximum()   { return MeanOfMaximumDefuzzifier.INSTANCE; }
    static Defuzzifier weightedAverage() { return WeightedAverageDefuzzifier.INSTANCE; }
    static Defuzzifier smallestOfMaximum() { return SmallestOfMaximumDefuzzifier.INSTANCE; }
    static Defuzzifier largestOfMaximum()  { return LargestOfMaximumDefuzzifier.INSTANCE; }
}
