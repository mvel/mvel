package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "combine", imperfect = true)
public class LogOddsCombine {
    public static LogOdds evaluate(@Left LogOdds a, @Right LogOdds b) {
        return LogOdds.combine(a, b);
    }
}
