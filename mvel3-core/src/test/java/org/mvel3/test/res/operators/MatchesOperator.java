package org.mvel3.test.res.operators;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("matches")
public class MatchesOperator {
    public static boolean matches(@Left String left, @Right String pattern) {
        return left.matches(pattern);
    }
}
