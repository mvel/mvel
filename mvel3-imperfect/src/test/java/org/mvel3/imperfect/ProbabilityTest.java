package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class ProbabilityTest {

    @Test
    void validConstruction() {
        assertThat(new Probability(0.0).value()).isEqualTo(0.0);
        assertThat(new Probability(1.0).value()).isEqualTo(1.0);
        assertThat(new Probability(0.5).value()).isEqualTo(0.5);
    }

    @Test
    void invalidConstruction() {
        assertThatThrownBy(() -> new Probability(-0.1))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Probability(1.1))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nanRejected() {
        assertThatThrownBy(() -> new Probability(Double.NaN))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void andIsProduct() {
        var result = Probability.and(new Probability(0.8), new Probability(0.9));
        assertThat(result.value()).isCloseTo(0.72, within(1e-10));
    }

    @Test
    void orIsUnion() {
        var result = Probability.or(new Probability(0.8), new Probability(0.9));
        assertThat(result.value()).isCloseTo(0.98, within(1e-10));
    }

    @Test
    void notIsComplement() {
        var result = Probability.not(new Probability(0.8));
        assertThat(result.value()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void multiplyIsSynonymForAnd() {
        var a = new Probability(0.8);
        var b = new Probability(0.9);
        assertThat(Probability.multiply(a, b)).isEqualTo(Probability.and(a, b));
    }

    @Test
    void toCrispReturnsValue() {
        assertThat(new Probability(0.7).toCrisp()).isEqualTo(0.7);
    }

    @Test
    void compareToOrdering() {
        var low = new Probability(0.3);
        var high = new Probability(0.8);
        assertThat(low.compareTo(high)).isLessThan(0);
        assertThat(high.compareTo(low)).isGreaterThan(0);
        assertThat(low.compareTo(new Probability(0.3))).isEqualTo(0);
    }

    @Test
    void factoryFromString() {
        assertThat(Probability.probability("0.5")).isEqualTo(new Probability(0.5));
    }

    @Test
    void factoryFromDouble() {
        assertThat(Probability.probability(0.5)).isEqualTo(new Probability(0.5));
    }

    @Test
    void boundaryValues() {
        assertThat(Probability.and(new Probability(0.0), new Probability(1.0)).value()).isEqualTo(0.0);
        assertThat(Probability.or(new Probability(0.0), new Probability(1.0)).value()).isEqualTo(1.0);
        assertThat(Probability.not(new Probability(0.0)).value()).isEqualTo(1.0);
        assertThat(Probability.not(new Probability(1.0)).value()).isEqualTo(0.0);
    }
}
