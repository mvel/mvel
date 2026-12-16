package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "combine", imperfect = true)
public class EpistemicStateCombine {
    public static EpistemicState evaluate(@Left EpistemicState a,
                                          @Right EpistemicState b) {
        return EpistemicState.combine(a, b);
    }
}
