package org.mvel3.tck.operators;

import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("after")
public class AfterOperator {
    public static boolean after(@Left long left, @Right long right) {
        return left > right;
    }
}
