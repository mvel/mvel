package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class LogOddsTest {

    @Test
    void constructFromValue() {
        var lo = new LogOdds(1.5);
        assertThat(lo.logOdds()).isEqualTo(1.5);
    }

    @Test
    void nanRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new LogOdds(Double.NaN));
    }

    @Test
    void infinityAllowed() {
        var pos = new LogOdds(Double.POSITIVE_INFINITY);
        assertThat(pos.logOdds()).isEqualTo(Double.POSITIVE_INFINITY);
        var neg = new LogOdds(Double.NEGATIVE_INFINITY);
        assertThat(neg.logOdds()).isEqualTo(Double.NEGATIVE_INFINITY);
    }

    @Test
    void factoryFromString() {
        var lo = LogOdds.logodds("2.3");
        assertThat(lo.logOdds()).isCloseTo(2.3, within(1e-10));
    }

    @Test
    void factoryFromDouble() {
        var lo = LogOdds.logodds(1.5);
        assertThat(lo.logOdds()).isEqualTo(1.5);
    }

    @Test
    void combineAddsSumOfLogOdds() {
        var lo1 = new LogOdds(1.0);
        var lo2 = new LogOdds(0.5);
        var combined = LogOdds.combine(lo1, lo2);
        assertThat(combined.logOdds()).isCloseTo(1.5, within(1e-10));
    }

    @Test
    void notNegates() {
        var lo = new LogOdds(2.0);
        var negated = LogOdds.not(lo);
        assertThat(negated.logOdds()).isCloseTo(-2.0, within(1e-10));
    }

    @Test
    void notNotRoundTrips() {
        var lo = new LogOdds(1.7);
        assertThat(LogOdds.not(LogOdds.not(lo))).isEqualTo(lo);
    }

    @Test
    void toCrispReturnsLogisticProbability() {
        var lo = new LogOdds(0.0);
        assertThat(lo.toCrisp()).isCloseTo(0.5, within(1e-10));

        var positive = new LogOdds(2.0);
        assertThat(positive.toCrisp()).isCloseTo(1.0 / (1.0 + Math.exp(-2.0)), within(1e-10));
    }

    @Test
    void toProbability() {
        var lo = new LogOdds(1.5);
        var p = lo.toProbability();
        assertThat(p.value()).isCloseTo(lo.toCrisp(), within(1e-10));
    }

    @Test
    void compareTo() {
        var lo1 = new LogOdds(1.0);
        var lo2 = new LogOdds(2.0);
        assertThat(lo1).isLessThan(lo2);
    }

    @Test
    void medicalTestEvidenceCombination() {
        double prior = Math.log(0.01 / 0.99);
        double testA = Math.log(10.0);
        double testB = Math.log(5.0);

        var combined = LogOdds.combine(
            LogOdds.combine(new LogOdds(prior), new LogOdds(testA)),
            new LogOdds(testB));
        assertThat(combined.toCrisp()).isCloseTo(0.335, within(0.01));
    }

    @Test
    void serialization() {
        var lo = new LogOdds(1.5);
        assertThat(lo.toJsonString()).contains("\"logOdds\":");
        assertThat(lo.toProseString()).isNotBlank();
    }
}
