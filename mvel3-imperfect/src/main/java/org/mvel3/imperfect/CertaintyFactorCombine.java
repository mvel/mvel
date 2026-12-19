package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "combine", imperfect = true)
public class CertaintyFactorCombine {
    public static CertaintyFactor evaluate(@Left CertaintyFactor a,
                                            @Right CertaintyFactor b) {
        return CertaintyFactor.combine(a, b);
    }
}
