package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzyValue;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

class PossibilityTest {

    @Test
    void constructValid() {
        var pm = PossibilityMeasure.of(0.8, 0.3);
        assertThat(pm.possibility()).isEqualTo(0.8);
        assertThat(pm.necessity()).isEqualTo(0.3);
    }

    @Test
    void necessityGreaterThanPossibilityRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> PossibilityMeasure.of(0.3, 0.8));
    }

    @Test
    void nanRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> PossibilityMeasure.of(Double.NaN, 0.3));
    }

    @Test
    void andTakesMinOfBothComponents() {
        var a = PossibilityMeasure.of(0.9, 0.3);
        var b = PossibilityMeasure.of(0.7, 0.5);
        var result = PossibilityMeasure.and(a, b);
        assertThat(result.possibility()).isCloseTo(0.7, within(1e-10));
        assertThat(result.necessity()).isCloseTo(0.3, within(1e-10));
    }

    @Test
    void orTakesMaxOfBothComponents() {
        var a = PossibilityMeasure.of(0.9, 0.3);
        var b = PossibilityMeasure.of(0.7, 0.5);
        var result = PossibilityMeasure.or(a, b);
        assertThat(result.possibility()).isCloseTo(0.9, within(1e-10));
        assertThat(result.necessity()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void notSwapsAndComplements() {
        var pm = PossibilityMeasure.of(0.8, 0.2);
        var notPm = PossibilityMeasure.not(pm);
        assertThat(notPm.possibility()).isCloseTo(0.8, within(1e-10));
        assertThat(notPm.necessity()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void notNotRoundTrips() {
        var pm = PossibilityMeasure.of(0.9, 0.1);
        var roundTripped = PossibilityMeasure.not(PossibilityMeasure.not(pm));
        assertThat(roundTripped.possibility()).isCloseTo(pm.possibility(), within(1e-10));
        assertThat(roundTripped.necessity()).isCloseTo(pm.necessity(), within(1e-10));
    }

    @Test
    void hesitancyIsGapBetweenComponents() {
        var pm = PossibilityMeasure.of(0.9, 0.1);
        assertThat(pm.hesitancy()).isCloseTo(0.8, within(1e-10));
    }

    @Test
    void toCrispReturnsPossibility() {
        var pm = PossibilityMeasure.of(0.8, 0.3);
        assertThat(pm.toCrisp()).isCloseTo(0.8, within(1e-10));
    }

    @Test
    void fromFuzzyVacuousNecessity() {
        var fv = new FuzzyValue(0.7, "warm");
        var pm = PossibilityMeasure.fromFuzzy(fv);
        assertThat(pm.possibility()).isCloseTo(0.7, within(1e-10));
        assertThat(pm.necessity()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void deMorgansLaw() {
        var a = PossibilityMeasure.of(0.9, 0.3);
        var b = PossibilityMeasure.of(0.7, 0.5);
        var notAndNot = PossibilityMeasure.not(
                PossibilityMeasure.and(PossibilityMeasure.not(a), PossibilityMeasure.not(b)));
        var orAB = PossibilityMeasure.or(a, b);
        assertThat(notAndNot.possibility()).isCloseTo(orAB.possibility(), within(1e-10));
        assertThat(notAndNot.necessity()).isCloseTo(orAB.necessity(), within(1e-10));
    }


    @Test
    void compareTo() {
        var a = PossibilityMeasure.of(0.6, 0.1);
        var b = PossibilityMeasure.of(0.9, 0.2);
        assertThat(a).isLessThan(b);
    }

    @Test
    void serialization() {
        var pm = PossibilityMeasure.of(0.8, 0.3);
        assertThat(pm.toJsonString()).contains("\"possibility\":");
        assertThat(pm.toProseString()).isNotBlank();
    }

    // --- PossibilityDistribution ---

    @Test
    void distributionNormalized() {
        var dist = PossibilityDistribution.of(Map.of(
            "rain", 0.8, "snow", 0.3, "clear", 1.0));
        assertThat(dist.possibility("clear")).isEqualTo(1.0);
    }

    @Test
    void unnormalizedDistributionRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> PossibilityDistribution.of(Map.of("a", 0.5, "b", 0.3)));
    }

    @Test
    void measureComputesPossibilityAndNecessity() {
        var dist = PossibilityDistribution.of(Map.of(
            "rain", 0.8, "snow", 0.3, "clear", 1.0));
        var rainMeasure = dist.measure("rain");
        assertThat(rainMeasure.possibility()).isCloseTo(0.8, within(1e-10));
        assertThat(rainMeasure.necessity()).isCloseTo(0.0, within(1e-10));

        var clearMeasure = dist.measure("clear");
        assertThat(clearMeasure.possibility()).isCloseTo(1.0, within(1e-10));
        assertThat(clearMeasure.necessity()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void unknownPropositionZeroPossibility() {
        var dist = PossibilityDistribution.of(Map.of("a", 1.0));
        assertThat(dist.possibility("b")).isEqualTo(0.0);
    }

    @Test
    void universeReturnsAllPropositions() {
        var dist = PossibilityDistribution.of(Map.of("rain", 0.8, "clear", 1.0));
        assertThat(dist.universe()).containsExactlyInAnyOrder("rain", "clear");
    }

    @Test
    void distributionValuesValidated() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> PossibilityDistribution.of(Map.of("a", 1.5)));
    }
}
