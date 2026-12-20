package org.mvel3.test.res.operators;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("before")
public class BeforeOperator {
    public static boolean before(@Left long left, @Right long right) {
        return left < right;
    }
}
