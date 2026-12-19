package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

class SubjectiveOpinionTest {

    @Test
    void constructViaFactory() {
        var so = SubjectiveOpinion.of(0.7, 0.2, 0.1, 0.5);
        assertThat(so.belief().belief()).isEqualTo(0.7);
        assertThat(so.baseRate()).isEqualTo(0.5);
    }

    @Test
    void constructFromBelief() {
        var b = Belief.of(0.7, 0.2, 0.1);
        var so = b.withBaseRate(0.3);
        assertThat(so.belief()).isEqualTo(b);
        assertThat(so.baseRate()).isEqualTo(0.3);
    }

    @Test
    void invalidBaseRateRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> SubjectiveOpinion.of(0.7, 0.2, 0.1, 1.5));
    }

    @Test
    void toCrispUsesBaseRate() {
        var so = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        assertThat(so.toCrisp()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void toProbability() {
        var so = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        var p = so.toProbability();
        assertThat(p.value()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void combineCumulativeFusion() {
        var so1 = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        var so2 = SubjectiveOpinion.of(0.5, 0.3, 0.2, 0.5);
        var combined = SubjectiveOpinion.combine(so1, so2);
        var b = combined.belief();
        assertThat(b.belief() + b.disbelief() + b.uncertainty())
            .isCloseTo(1.0, within(1e-10));
    }

    @Test
    void combineWithDifferingBaseRatesWeightsByUncertainty() {
        var so1      = SubjectiveOpinion.of(0.7, 0.2, 0.1, 0.3);
        var so2      = SubjectiveOpinion.of(0.3, 0.2, 0.5, 0.7);
        var combined = SubjectiveOpinion.combine(so1, so2);
        // Weighted: (0.3*0.5 + 0.7*0.1) / (0.5+0.1) = 0.22/0.6 ≈ 0.367
        assertThat(combined.baseRate()).isCloseTo(0.367, within(0.01));
    }

    @Test
    void combineWithDogmaticOpinionsFallsBackToFirst() {
        var so1      = SubjectiveOpinion.of(1.0, 0.0, 0.0, 0.3);
        var so2      = SubjectiveOpinion.of(1.0, 0.0, 0.0, 0.7);
        var combined = SubjectiveOpinion.combine(so1, so2);
        assertThat(combined.baseRate()).isEqualTo(0.3);
    }


    @Test
    void averageFusionIsCommutative() {
        var so1 = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        var so2 = SubjectiveOpinion.of(0.3, 0.5, 0.2, 0.4);
        var avg12 = SubjectiveOpinion.average(so1, so2);
        var avg21 = SubjectiveOpinion.average(so2, so1);
        assertThat(avg12.toCrisp()).isCloseTo(avg21.toCrisp(), within(1e-10));
    }

    @Test
    void averageFusionComponentsAveraged() {
        var so1 = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        var so2 = SubjectiveOpinion.of(0.4, 0.4, 0.2, 0.5);
        var avg = SubjectiveOpinion.average(so1, so2);
        assertThat(avg.belief().belief()).isCloseTo(0.5, within(1e-10));
        assertThat(avg.belief().disbelief()).isCloseTo(0.3, within(1e-10));
        assertThat(avg.belief().uncertainty()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void discountReducesCertainty() {
        var so = SubjectiveOpinion.of(0.8, 0.1, 0.1, 0.5);
        var discounted = SubjectiveOpinion.discount(so, 0.5);
        assertThat(discounted.belief().belief()).isCloseTo(0.4, within(1e-10));
        assertThat(discounted.baseRate()).isEqualTo(0.5);
    }

    @Test
    void compareTo() {
        var so1 = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        var so2 = SubjectiveOpinion.of(0.8, 0.1, 0.1, 0.5);
        assertThat(so1).isLessThan(so2);
    }

    @Test
    void serialization() {
        var so = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        assertThat(so.toJsonString()).contains("\"belief\":");
        assertThat(so.toJsonString()).contains("\"baseRate\":");
        assertThat(so.toProseString()).isNotBlank();
    }

    @Test
    void vacuousBeliefWithBaseRateProjectsToBaseRate() {
        var so = Belief.vacuous().withBaseRate(0.3);
        assertThat(so.toCrisp()).isCloseTo(0.3, within(1e-10));
    }

    @Test
    void dogmaticBeliefProjectsToOriginalProbability() {
        var so = Belief.dogmatic(new Probability(0.8)).withBaseRate(0.5);
        assertThat(so.toCrisp()).isCloseTo(0.8, within(1e-10));
    }
}
