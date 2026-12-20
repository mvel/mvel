package org.mvel3.test.res.operators;

import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("after")
public class AfterOperator {
    public static boolean after(@Left long left, @Right long right, @Arg Long minDist, @Arg Long maxDist) {
        if (minDist == null) {
            return left > right;
        }
        long distance = left - right;
        long max      = maxDist != null ? maxDist : Long.MAX_VALUE;
        return distance >= minDist && distance <= max;
    }
}
