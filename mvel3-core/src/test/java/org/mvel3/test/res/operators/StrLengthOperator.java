package org.mvel3.test.res.operators;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("strLength")
public class StrLengthOperator {
    public static boolean strLength(@Left String left, @Right int expectedLength) {
        return left.length() == expectedLength;
    }
}
