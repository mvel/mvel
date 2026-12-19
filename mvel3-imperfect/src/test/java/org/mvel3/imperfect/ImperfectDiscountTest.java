package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class ImperfectDiscountTest {

    enum Hyp { A, B }

    @Test
    void evaluate_belief_delegatesToBeliefDiscount() {
        Belief b = Belief.of(0.8, 0.1, 0.1);
        Object result = ImperfectDiscount.evaluate(b, 0.5);
        assertThat(result).isInstanceOf(Belief.class);
        assertThat(((Belief) result).belief()).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void evaluate_subjectiveOpinion_delegatesToSubjectiveOpinionDiscount() {
        var so = SubjectiveOpinion.of(0.8, 0.1, 0.1, 0.5);
        Object result = ImperfectDiscount.evaluate(so, 0.5);
        assertThat(result).isInstanceOf(SubjectiveOpinion.class);
    }

    @Test
    void evaluate_massFunction_delegatesToMassFunctionDiscount() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Hyp.A), 0.8));
        Object result = ImperfectDiscount.evaluate(mf, 0.5);
        assertThat(result).isInstanceOf(MassFunction.class);
        @SuppressWarnings("unchecked")
        MassFunction<Hyp> discounted = (MassFunction<Hyp>) result;
        assertThat(discounted.belief(Hyp.A)).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void evaluate_unsupportedType_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> ImperfectDiscount.evaluate("string", 0.5));
    }
}
