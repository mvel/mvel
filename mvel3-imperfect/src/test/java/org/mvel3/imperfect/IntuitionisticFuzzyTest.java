package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzyValue;
import org.mvel3.imperfect.fuzzy.IntuitionisticFuzzy;
import static org.assertj.core.api.Assertions.*;

class IntuitionisticFuzzyTest {

    @Test
    void constructValid() {
        var ifz = IntuitionisticFuzzy.of(0.6, 0.3);
        assertThat(ifz.membership()).isEqualTo(0.6);
        assertThat(ifz.nonMembership()).isEqualTo(0.3);
    }

    @Test
    void sumExceedingOneRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> IntuitionisticFuzzy.of(0.6, 0.5));
    }

    @Test
    void nanRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> IntuitionisticFuzzy.of(Double.NaN, 0.3));
    }

    @Test
    void hesitancyComputed() {
        var ifz = IntuitionisticFuzzy.of(0.6, 0.3);
        assertThat(ifz.hesitancy()).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void andTakesMinMembershipMaxNonMembership() {
        var a = IntuitionisticFuzzy.of(0.7, 0.2);
        var b = IntuitionisticFuzzy.of(0.5, 0.3);
        var result = IntuitionisticFuzzy.and(a, b);
        assertThat(result.membership()).isCloseTo(0.5, within(1e-10));
        assertThat(result.nonMembership()).isCloseTo(0.3, within(1e-10));
    }

    @Test
    void orTakesMaxMembershipMinNonMembership() {
        var a = IntuitionisticFuzzy.of(0.7, 0.2);
        var b = IntuitionisticFuzzy.of(0.5, 0.3);
        var result = IntuitionisticFuzzy.or(a, b);
        assertThat(result.membership()).isCloseTo(0.7, within(1e-10));
        assertThat(result.nonMembership()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void notSwapsComponents() {
        var ifz = IntuitionisticFuzzy.of(0.7, 0.2);
        var notIfz = IntuitionisticFuzzy.not(ifz);
        assertThat(notIfz.membership()).isCloseTo(0.2, within(1e-10));
        assertThat(notIfz.nonMembership()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void notNotRoundTrips() {
        var ifz = IntuitionisticFuzzy.of(0.6, 0.3);
        assertThat(IntuitionisticFuzzy.not(IntuitionisticFuzzy.not(ifz))).isEqualTo(ifz);
    }

    @Test
    void toCrispReturnsMembership() {
        var ifz = IntuitionisticFuzzy.of(0.6, 0.3);
        assertThat(ifz.toCrisp()).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void fromFuzzyMaximallyHesitant() {
        var fv = new FuzzyValue(0.8, "hot");
        var ifz = IntuitionisticFuzzy.fromFuzzy(fv);
        assertThat(ifz.membership()).isCloseTo(0.8, within(1e-10));
        assertThat(ifz.nonMembership()).isCloseTo(0.0, within(1e-10));
        assertThat(ifz.hesitancy()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void deMorgansLaw() {
        var a = IntuitionisticFuzzy.of(0.7, 0.2);
        var b = IntuitionisticFuzzy.of(0.5, 0.3);
        var notAndNot = IntuitionisticFuzzy.not(
            IntuitionisticFuzzy.and(IntuitionisticFuzzy.not(a), IntuitionisticFuzzy.not(b)));
        var orAB = IntuitionisticFuzzy.or(a, b);
        assertThat(notAndNot.membership()).isCloseTo(orAB.membership(), within(1e-10));
        assertThat(notAndNot.nonMembership()).isCloseTo(orAB.nonMembership(), within(1e-10));
    }

    @Test
    void serialization() {
        var ifz = IntuitionisticFuzzy.of(0.6, 0.3);
        assertThat(ifz.toJsonString()).contains("\"membership\":");
        assertThat(ifz.toProseString()).isNotBlank();
    }

    @Test
    void compareTo() {
        var a = IntuitionisticFuzzy.of(0.5, 0.3);
        var b = IntuitionisticFuzzy.of(0.7, 0.2);
        assertThat(a).isLessThan(b);
    }
}
