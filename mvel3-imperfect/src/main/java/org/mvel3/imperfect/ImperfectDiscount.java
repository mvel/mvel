package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "discount", imperfect = true)
public class ImperfectDiscount {

    @SuppressWarnings("unchecked")
    public static Object evaluate(@Left Object value, @Right double reliability) {
        if (value instanceof Belief b) {
            return Belief.discount(b, reliability);
        }
        if (value instanceof SubjectiveOpinion so) {
            return SubjectiveOpinion.discount(so, reliability);
        }
        if (value instanceof MassFunction<?> m) {
            return MassFunction.discount((MassFunction) m, reliability);
        }
        if (value instanceof EpistemicState es) {
            return EpistemicState.discount(es, reliability);
        }
        throw new IllegalArgumentException(
            "discount not supported for " + value.getClass().getSimpleName());
    }
}
