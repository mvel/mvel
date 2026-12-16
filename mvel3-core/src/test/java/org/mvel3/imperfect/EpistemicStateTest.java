package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.assertj.core.data.Offset.offset;
import static org.assertj.core.api.Assertions.within;

class EpistemicStateTest {

    @Test
    void constructValid() {
        var es = EpistemicState.of(0.7, 0.1, 0.15, 0.05);
        assertThat(es.known()).isEqualTo(0.7);
        assertThat(es.ambiguous()).isEqualTo(0.1);
        assertThat(es.notKnown()).isEqualTo(0.15);
        assertThat(es.unknowable()).isEqualTo(0.05);
    }

    @Test
    void componentsNotSummingToOneRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.of(0.5, 0.5, 0.5, 0.5));
    }

    @Test
    void negativeValueRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.of(-0.1, 0.5, 0.3, 0.3));
    }

    @Test
    void nanRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.of(Double.NaN, 0.5, 0.3, 0.2));
    }

    @Test
    void knownFactory() {
        var es = EpistemicState.known(0.8);
        assertThat(es.known()).isEqualTo(0.8);
        assertThat(es.ambiguous()).isEqualTo(0.0);
        assertThat(es.notKnown()).isCloseTo(0.2, within(1e-10));
        assertThat(es.unknowable()).isEqualTo(0.0);
    }

    @Test
    void ambiguousFactory() {
        var es = EpistemicState.ambiguous(0.5);
        assertThat(es.known()).isEqualTo(0.0);
        assertThat(es.ambiguous()).isEqualTo(0.5);
        assertThat(es.notKnown()).isCloseTo(0.5, within(1e-10));
        assertThat(es.unknowable()).isEqualTo(0.0);
    }

    @Test
    void unknowableFactory() {
        var es = EpistemicState.unknowable(1.0);
        assertThat(es.known()).isEqualTo(0.0);
        assertThat(es.ambiguous()).isEqualTo(0.0);
        assertThat(es.notKnown()).isCloseTo(0.0, within(1e-10));
        assertThat(es.unknowable()).isEqualTo(1.0);
    }

    @Test
    void vacuousFactory() {
        var es = EpistemicState.vacuous();
        assertThat(es.known()).isEqualTo(0.0);
        assertThat(es.ambiguous()).isEqualTo(0.0);
        assertThat(es.notKnown()).isEqualTo(1.0);
        assertThat(es.unknowable()).isEqualTo(0.0);
    }

    @Test
    void combineWithVacuousIsIdentity() {
        var es = EpistemicState.of(0.6, 0.1, 0.2, 0.1);
        var combined = EpistemicState.combine(es, EpistemicState.vacuous());
        assertThat(combined.known()).isCloseTo(0.6, within(1e-6));
        assertThat(combined.ambiguous()).isCloseTo(0.1, within(1e-6));
        assertThat(combined.notKnown()).isCloseTo(0.2, within(1e-6));
        assertThat(combined.unknowable()).isCloseTo(0.1, within(1e-6));
    }

    @Test
    void combineIsCommutative() {
        var a = EpistemicState.of(0.5, 0.1, 0.3, 0.1);
        var b = EpistemicState.of(0.3, 0.2, 0.4, 0.1);
        var ab = EpistemicState.combine(a, b);
        var ba = EpistemicState.combine(b, a);
        assertThat(ab.known()).isCloseTo(ba.known(), within(1e-10));
        assertThat(ab.ambiguous()).isCloseTo(ba.ambiguous(), within(1e-10));
        assertThat(ab.notKnown()).isCloseTo(ba.notKnown(), within(1e-10));
        assertThat(ab.unknowable()).isCloseTo(ba.unknowable(), within(1e-10));
    }

    @Test
    void combineIsAssociative() {
        var a = EpistemicState.of(0.4, 0.1, 0.4, 0.1);
        var b = EpistemicState.of(0.3, 0.2, 0.3, 0.2);
        var c = EpistemicState.of(0.5, 0.1, 0.3, 0.1);
        var ab_c = EpistemicState.combine(EpistemicState.combine(a, b), c);
        var a_bc = EpistemicState.combine(a, EpistemicState.combine(b, c));
        assertThat(ab_c.known()).isCloseTo(a_bc.known(), within(1e-10));
        assertThat(ab_c.ambiguous()).isCloseTo(a_bc.ambiguous(), within(1e-10));
        assertThat(ab_c.notKnown()).isCloseTo(a_bc.notKnown(), within(1e-10));
        assertThat(ab_c.unknowable()).isCloseTo(a_bc.unknowable(), within(1e-10));
    }

    @Test
    void combineReducesUncertainty() {
        var a = EpistemicState.of(0.5, 0.1, 0.3, 0.1);
        var b = EpistemicState.of(0.3, 0.2, 0.4, 0.1);
        var combined = EpistemicState.combine(a, b);
        assertThat(combined.notKnown()).isLessThan(Math.min(a.notKnown(), b.notKnown()));
    }

    @Test
    void combineSumPreserved() {
        var a = EpistemicState.of(0.5, 0.1, 0.3, 0.1);
        var b = EpistemicState.of(0.3, 0.2, 0.4, 0.1);
        var combined = EpistemicState.combine(a, b);
        assertThat(combined.known() + combined.ambiguous()
                 + combined.notKnown() + combined.unknowable())
            .isCloseTo(1.0, within(1e-10));
    }

    @Test
    void combineAgreementReinforces() {
        var a = EpistemicState.known(0.6);
        var b = EpistemicState.known(0.6);
        var combined = EpistemicState.combine(a, b);
        assertThat(combined.known()).isGreaterThan(0.6);
    }

    @Test
    void combineDogmatic_weightedAverage() {
        var a = EpistemicState.of(1.0, 0.0, 0.0, 0.0);
        var b = EpistemicState.unknowable(1.0);
        var combined = EpistemicState.combine(a, b);
        assertThat(combined.known()).isCloseTo(0.5, within(1e-10));
        assertThat(combined.unknowable()).isCloseTo(0.5, within(1e-10));
        assertThat(combined.notKnown()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void combineWorkedExample() {
        var discA = EpistemicState.discount(EpistemicState.known(0.8), 0.7);
        var discB = EpistemicState.discount(
            EpistemicState.of(0.5, 0.3, 0.2, 0.0), 0.5);
        var combined = EpistemicState.combine(discA, discB);

        assertThat(combined.known()).isCloseTo(0.574, within(0.001));
        assertThat(combined.ambiguous()).isCloseTo(0.085, within(0.001));
        assertThat(combined.notKnown()).isCloseTo(0.340, within(0.001));
        assertThat(combined.unknowable()).isCloseTo(0.0, within(0.001));
    }

    @Test
    void discountFullReliability_preservesOriginal() {
        var es = EpistemicState.of(0.6, 0.1, 0.2, 0.1);
        var discounted = EpistemicState.discount(es, 1.0);
        assertThat(discounted.known()).isCloseTo(0.6, within(1e-10));
        assertThat(discounted.ambiguous()).isCloseTo(0.1, within(1e-10));
        assertThat(discounted.notKnown()).isCloseTo(0.2, within(1e-10));
        assertThat(discounted.unknowable()).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void discountZeroReliability_becomesVacuous() {
        var es = EpistemicState.of(0.6, 0.1, 0.2, 0.1);
        var discounted = EpistemicState.discount(es, 0.0);
        assertThat(discounted.known()).isCloseTo(0.0, within(1e-10));
        assertThat(discounted.ambiguous()).isCloseTo(0.0, within(1e-10));
        assertThat(discounted.notKnown()).isCloseTo(1.0, within(1e-10));
        assertThat(discounted.unknowable()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void discountHalfReliability() {
        var discounted = EpistemicState.discount(EpistemicState.known(0.8), 0.5);
        assertThat(discounted.known()).isCloseTo(0.4, within(1e-10));
        assertThat(discounted.notKnown()).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void discountInvalidReliability_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.discount(EpistemicState.vacuous(), 1.5));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.discount(EpistemicState.vacuous(), -0.1));
    }

    @Test
    void toCrisp_returnsKnown() {
        assertThat(EpistemicState.of(0.7, 0.1, 0.15, 0.05).toCrisp()).isEqualTo(0.7);
        assertThat(EpistemicState.vacuous().toCrisp()).isEqualTo(0.0);
    }

    @Test
    void compareTo_ordersByKnown() {
        var low = EpistemicState.known(0.3);
        var high = EpistemicState.known(0.8);
        assertThat(low.compareTo(high)).isLessThan(0);
        assertThat(high.compareTo(low)).isGreaterThan(0);
        assertThat(low.compareTo(EpistemicState.known(0.3))).isEqualTo(0);
    }

    @Test
    void toProseString_behavioralLabels() {
        assertThat(EpistemicState.known(0.9).toProseString()).contains("established");
        assertThat(EpistemicState.vacuous().toProseString()).contains("seek");
        assertThat(EpistemicState.unknowable(0.8).toProseString()).contains("accept");
        assertThat(EpistemicState.ambiguous(0.7).toProseString()).contains("resolve");
    }

    @Test
    void toJsonString_allComponents() {
        var json = EpistemicState.of(0.7, 0.1, 0.15, 0.05).toJsonString();
        assertThat(json).contains("\"known\":0.7");
        assertThat(json).contains("\"ambiguous\":0.1");
        assertThat(json).contains("\"notKnown\":0.15");
        assertThat(json).contains("\"unknowable\":0.05");
    }
}
