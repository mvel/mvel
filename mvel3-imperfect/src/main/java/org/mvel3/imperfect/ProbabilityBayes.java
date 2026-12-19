package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("bayes")
public class ProbabilityBayes {
    public static Probability evaluate(@Left Probability prior,
                                       @Right double likelihoodRatio) {
        return prior.bayes(likelihoodRatio);
    }
}
