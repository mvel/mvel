package org.mvel3.test.res.operators;

import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;
import org.mvel3.units.Quantity;
import org.mvel3.units.Time;
import org.mvel3.units.temporal.TemporalUnits;

@InfixOperator("after")
public class AfterTemporalOperator {
    public static boolean after(@Left long left, @Right long right, @Arg Quantity<Time> minDist, @Arg Quantity<Time> maxDist) {
        long min = minDist != null ? TemporalUnits.toMillis(minDist) : 0;
        long max = maxDist != null ? TemporalUnits.toMillis(maxDist) : Long.MAX_VALUE;
        long distance = left - right;
        return distance >= min && distance <= max;
    }
}
