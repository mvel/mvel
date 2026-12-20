package org.mvel3.test.res.operators;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("endsWith")
public class EndsWithOperator {
    public static boolean endsWith(@Left String left, @Right String suffix) {
        return left.endsWith(suffix);
    }
}
