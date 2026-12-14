package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

class IntervalProbabilityTest {

    @Test
    void constructValid() {
        var ip = IntervalProbability.of(0.3, 0.7);
        assertThat(ip.lower()).isEqualTo(0.3);
        assertThat(ip.upper()).isEqualTo(0.7);
    }

    @Test
    void lowerGreaterThanUpperRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> IntervalProbability.of(0.8, 0.2));
    }

    @Test
    void outOfRangeRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> IntervalProbability.of(-0.1, 0.5));
    }

    @Test
    void nanRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> IntervalProbability.of(Double.NaN, 0.5));
    }

    @Test
    void andMultipliesBounds() {
        var a = IntervalProbability.of(0.6, 0.8);
        var b = IntervalProbability.of(0.5, 0.9);
        var result = IntervalProbability.and(a, b);
        assertThat(result.lower()).isCloseTo(0.3, within(1e-10));
        assertThat(result.upper()).isCloseTo(0.72, within(1e-10));
    }

    @Test
    void orClampsToUnitInterval() {
        var a = IntervalProbability.of(0.1, 0.9);
        var b = IntervalProbability.of(0.1, 0.9);
        var result = IntervalProbability.or(a, b);
        assertThat(result.lower()).isGreaterThanOrEqualTo(0.0);
        assertThat(result.upper()).isLessThanOrEqualTo(1.0);
    }

    @Test
    void notComplementsAndSwaps() {
        var ip = IntervalProbability.of(0.3, 0.7);
        var notIp = IntervalProbability.not(ip);
        assertThat(notIp.lower()).isCloseTo(0.3, within(1e-10));
        assertThat(notIp.upper()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void notNotRoundTrips() {
        var ip = IntervalProbability.of(0.25, 0.75);
        var roundTripped = IntervalProbability.not(IntervalProbability.not(ip));
        assertThat(roundTripped.lower()).isCloseTo(ip.lower(), within(1e-10));
        assertThat(roundTripped.upper()).isCloseTo(ip.upper(), within(1e-10));
    }

    @Test
    void toCrispReturnsMidpoint() {
        var ip = IntervalProbability.of(0.3, 0.7);
        assertThat(ip.toCrisp()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void widthMeasuresImprecision() {
        var ip = IntervalProbability.of(0.3, 0.7);
        assertThat(ip.width()).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void degenerateIntervalZeroWidth() {
        var ip = IntervalProbability.of(0.5, 0.5);
        assertThat(ip.width()).isCloseTo(0.0, within(1e-10));
        assertThat(ip.toCrisp()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void andIdentityWithCertainEvent() {
        var a = IntervalProbability.of(0.3, 0.7);
        var certain = IntervalProbability.of(1.0, 1.0);
        var result = IntervalProbability.and(a, certain);
        assertThat(result.lower()).isCloseTo(0.3, within(1e-10));
        assertThat(result.upper()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void deMorgansLaw() {
        var a = IntervalProbability.of(0.3, 0.7);
        var b = IntervalProbability.of(0.4, 0.6);
        var notAndNot = IntervalProbability.not(
                IntervalProbability.and(IntervalProbability.not(a), IntervalProbability.not(b)));
        var orAB = IntervalProbability.or(a, b);
        assertThat(notAndNot.lower()).isCloseTo(orAB.lower(), within(1e-10));
        assertThat(notAndNot.upper()).isCloseTo(orAB.upper(), within(1e-10));
    }


    @Test
    void serialization() {
        var ip = IntervalProbability.of(0.3, 0.7);
        assertThat(ip.toJsonString()).contains("\"lower\":");
        assertThat(ip.toProseString()).isNotBlank();
    }
}
