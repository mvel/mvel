package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "discount", imperfect = true)
public class BeliefDiscount {
    public static Belief evaluate(@Left Belief b, @Right double reliability) {
        return Belief.discount(b, reliability);
    }
}
