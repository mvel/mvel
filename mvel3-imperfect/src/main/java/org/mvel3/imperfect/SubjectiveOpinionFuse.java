package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "fuse", imperfect = true)
public class SubjectiveOpinionFuse {
    public static SubjectiveOpinion evaluate(@Left SubjectiveOpinion a,
                                              @Right SubjectiveOpinion b) {
        return SubjectiveOpinion.combine(a, b);
    }
}
