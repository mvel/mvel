package org.mvel3.test.res.operators;

import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("includes")
public class IncludesOperator {
    public static boolean includes(@Left long left, @Right long right, @Arg Long tolerance) {
        if (tolerance == null) {
            return left == right;
        }
        return Math.abs(left - right) <= tolerance;
    }
}
