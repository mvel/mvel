package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "combine", imperfect = true)
public class BeliefCombine {
    public static Belief evaluate(@Left Belief a, @Right Belief b) {
        return Belief.combine(a, b);
    }
}
