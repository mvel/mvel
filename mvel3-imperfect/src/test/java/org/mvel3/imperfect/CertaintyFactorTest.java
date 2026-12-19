package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class CertaintyFactorTest {

    @Test
    void validConstruction() {
        assertThat(new CertaintyFactor(-1.0).cf()).isEqualTo(-1.0);
        assertThat(new CertaintyFactor(0.0).cf()).isEqualTo(0.0);
        assertThat(new CertaintyFactor(1.0).cf()).isEqualTo(1.0);
    }

    @Test
    void invalidConstruction() {
        assertThatThrownBy(() -> new CertaintyFactor(-1.1))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CertaintyFactor(1.1))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nanRejected() {
        assertThatThrownBy(() -> new CertaintyFactor(Double.NaN))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void andIsMin() {
        var result = CertaintyFactor.and(new CertaintyFactor(0.7), new CertaintyFactor(0.5));
        assertThat(result.cf()).isEqualTo(0.5);
    }

    @Test
    void orIsMax() {
        var result = CertaintyFactor.or(new CertaintyFactor(0.7), new CertaintyFactor(0.5));
        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    void notIsNegation() {
        assertThat(CertaintyFactor.not(new CertaintyFactor(0.7)).cf()).isCloseTo(-0.7, within(1e-10));
    }

    @Test
    void combineBothPositive() {
        var result = CertaintyFactor.combine(new CertaintyFactor(0.7), new CertaintyFactor(0.5));
        assertThat(result.cf()).isCloseTo(0.85, within(1e-10));
    }

    @Test
    void combineBothNegative() {
        var result = CertaintyFactor.combine(new CertaintyFactor(-0.4), new CertaintyFactor(-0.3));
        assertThat(result.cf()).isCloseTo(-0.58, within(1e-10));
    }

    @Test
    void combineMixedSign() {
        var result = CertaintyFactor.combine(new CertaintyFactor(0.6), new CertaintyFactor(-0.3));
        assertThat(result.cf()).isCloseTo(0.3 / 0.7, within(1e-10));
    }

    @Test
    void combineUndefinedThrows() {
        assertThatThrownBy(() ->
            CertaintyFactor.combine(new CertaintyFactor(1.0), new CertaintyFactor(-1.0)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("undefined");
    }

    @Test
    void toCrispReturnsCf() {
        assertThat(new CertaintyFactor(0.7).toCrisp()).isEqualTo(0.7);
    }

    @Test
    void compareToOrdering() {
        var neg = new CertaintyFactor(-0.5);
        var pos = new CertaintyFactor(0.5);
        assertThat(neg.compareTo(pos)).isLessThan(0);
        assertThat(pos.compareTo(neg)).isGreaterThan(0);
    }

    @Test
    void factoryFromString() {
        assertThat(CertaintyFactor.certainty("0.7")).isEqualTo(new CertaintyFactor(0.7));
    }

    @Test
    void factoryFromDouble() {
        assertThat(CertaintyFactor.certainty(0.7)).isEqualTo(new CertaintyFactor(0.7));
    }
}
