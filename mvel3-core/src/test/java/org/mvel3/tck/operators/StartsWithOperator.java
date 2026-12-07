package org.mvel3.tck.operators;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("startsWith")
public class StartsWithOperator {
    public static boolean startsWith(@Left String left, @Right String prefix) {
        return left.startsWith(prefix);
    }
}
