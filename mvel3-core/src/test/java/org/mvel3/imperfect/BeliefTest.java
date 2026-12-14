package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class BeliefTest {

    @Test
    void constructValid() {
        var b = Belief.of(0.7, 0.2, 0.1);
        assertThat(b.belief()).isEqualTo(0.7);
        assertThat(b.disbelief()).isEqualTo(0.2);
        assertThat(b.uncertainty()).isEqualTo(0.1);
    }

    @Test
    void tripleNotSummingToOneRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> Belief.of(0.5, 0.5, 0.5));
    }

    @Test
    void negativeValueRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> Belief.of(-0.1, 0.5, 0.6));
    }

    @Test
    void nanRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> Belief.of(Double.NaN, 0.5, 0.5));
    }

    @Test
    void vacuousStateTotalIgnorance() {
        var b = Belief.vacuous();
        assertThat(b.belief()).isEqualTo(0.0);
        assertThat(b.disbelief()).isEqualTo(0.0);
        assertThat(b.uncertainty()).isEqualTo(1.0);
    }

    @Test
    void combineWithVacuousIsIdentity() {
        var b = Belief.of(0.7, 0.2, 0.1);
        var combined = Belief.combine(b, Belief.vacuous());
        assertThat(combined.belief()).isCloseTo(0.7, within(1e-6));
        assertThat(combined.disbelief()).isCloseTo(0.2, within(1e-6));
        assertThat(combined.uncertainty()).isCloseTo(0.1, within(1e-6));
    }

    @Test
    void combineTwoBeliefs() {
        var b1 = Belief.of(0.6, 0.2, 0.2);
        var b2 = Belief.of(0.5, 0.3, 0.2);
        var combined = Belief.combine(b1, b2);
        assertThat(combined.belief() + combined.disbelief() + combined.uncertainty())
            .isCloseTo(1.0, within(1e-10));
        assertThat(combined.uncertainty()).isLessThan(Math.min(b1.uncertainty(), b2.uncertainty()));
    }

    @Test
    void totalConflictThrows() {
        var b1 = Belief.of(1.0, 0.0, 0.0);
        var b2 = Belief.of(0.0, 1.0, 0.0);
        assertThatIllegalArgumentException()
            .isThrownBy(() -> Belief.combine(b1, b2));
    }

    @Test
    void discountReducesCertainty() {
        var b = Belief.of(0.8, 0.1, 0.1);
        var discounted = Belief.discount(b, 0.5);
        assertThat(discounted.belief()).isCloseTo(0.4, within(1e-10));
        assertThat(discounted.disbelief()).isCloseTo(0.05, within(1e-10));
        assertThat(discounted.uncertainty()).isCloseTo(0.55, within(1e-10));
        assertThat(discounted.belief() + discounted.disbelief() + discounted.uncertainty())
            .isCloseTo(1.0, within(1e-10));
    }

    @Test
    void discountWithZeroReliabilityIsVacuous() {
        var b = Belief.of(0.8, 0.1, 0.1);
        var discounted = Belief.discount(b, 0.0);
        assertThat(discounted.belief()).isCloseTo(0.0, within(1e-10));
        assertThat(discounted.uncertainty()).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void discountWithFullReliabilityIsIdentity() {
        var b = Belief.of(0.8, 0.1, 0.1);
        var discounted = Belief.discount(b, 1.0);
        assertThat(discounted.belief()).isCloseTo(0.8, within(1e-10));
        assertThat(discounted.disbelief()).isCloseTo(0.1, within(1e-10));
        assertThat(discounted.uncertainty()).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void toCrispReturnsBelief() {
        var b = Belief.of(0.7, 0.2, 0.1);
        assertThat(b.toCrisp()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void dogmaticFromProbability() {
        var b = Belief.dogmatic(new Probability(0.8));
        assertThat(b.belief()).isCloseTo(0.8, within(1e-10));
        assertThat(b.disbelief()).isCloseTo(0.2, within(1e-10));
        assertThat(b.uncertainty()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void withBaseRateProducesSubjectiveOpinion() {
        var b = Belief.of(0.7, 0.2, 0.1);
        var so = b.withBaseRate(0.5);
        assertThat(so.belief()).isEqualTo(b);
        assertThat(so.baseRate()).isEqualTo(0.5);
    }

    @Test
    void beliefIntervalConversion() {
        var b = Belief.of(0.6, 0.2, 0.2);
        var ip = IntervalProbability.beliefInterval(b);
        assertThat(ip.lower()).isCloseTo(0.6, within(1e-10));
        assertThat(ip.upper()).isCloseTo(0.8, within(1e-10));
    }

    @Test
    void compareTo() {
        var b1 = Belief.of(0.5, 0.3, 0.2);
        var b2 = Belief.of(0.8, 0.1, 0.1);
        assertThat(b1).isLessThan(b2);
    }

    @Test
    void serialization() {
        var b = Belief.of(0.7, 0.2, 0.1);
        assertThat(b.toJsonString()).contains("\"belief\":");
        assertThat(b.toProseString()).isNotBlank();
    }
}
