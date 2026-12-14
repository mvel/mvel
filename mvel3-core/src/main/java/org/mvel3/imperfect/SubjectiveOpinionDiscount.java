package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "discount", imperfect = true)
public class SubjectiveOpinionDiscount {
    public static SubjectiveOpinion evaluate(@Left SubjectiveOpinion so,
                                              @Right double reliability) {
        return SubjectiveOpinion.discount(so, reliability);
    }
}
