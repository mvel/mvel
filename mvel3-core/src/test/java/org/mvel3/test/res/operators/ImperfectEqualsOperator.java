package org.mvel3.test.res.operators;

import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "==", imperfect = true)
public class ImperfectEqualsOperator {
    public static double fuzzyEquals(@Left String a, @Right String b, @Arg double threshold) {
        double similarity = a.equalsIgnoreCase(b) ? 1.0 : 0.0;
        return similarity >= threshold ? similarity : 0.0;
    }
}
