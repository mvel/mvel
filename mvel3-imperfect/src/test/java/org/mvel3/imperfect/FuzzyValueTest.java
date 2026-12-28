package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzyOps;
import org.mvel3.imperfect.fuzzy.FuzzySetProvider;
import org.mvel3.imperfect.fuzzy.FuzzyValue;
import org.mvel3.imperfect.fuzzy.MembershipFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class FuzzyValueTest {

    @Test
    void degreeClamping() {
        assertThatThrownBy(() -> new FuzzyValue(-0.1, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FuzzyValue(1.1, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nanRejected() {
        assertThatThrownBy(() -> new FuzzyValue(Double.NaN, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void infinityRejected() {
        assertThatThrownBy(() -> new FuzzyValue(Double.POSITIVE_INFINITY, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FuzzyValue(Double.NEGATIVE_INFINITY, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validDegrees() {
        assertThat(new FuzzyValue(0.0, "cold").degree()).isEqualTo(0.0);
        assertThat(new FuzzyValue(1.0, "hot").degree()).isEqualTo(1.0);
        assertThat(new FuzzyValue(0.7, "warm").degree()).isEqualTo(0.7);
    }

    @Test
    void andIsMin() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.3, "humid");
        var result = FuzzyValue.and(a, b);
        assertThat(result.degree()).isEqualTo(0.3);
        assertThat(result.setName()).isNull();
    }

    @Test
    void orIsMax() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.3, "humid");
        var result = FuzzyValue.or(a, b);
        assertThat(result.degree()).isEqualTo(0.7);
        assertThat(result.setName()).isNull();
    }

    @Test
    void notIsComplement() {
        var v = new FuzzyValue(0.7, "hot");
        var result = FuzzyValue.not(v);
        assertThat(result.degree()).isCloseTo(0.3, within(1e-10));
        assertThat(result.setName()).isNull();
    }

    @Test
    void compareToByDegree() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.3, "cold");
        assertThat(a.compareTo(b)).isGreaterThan(0);
        assertThat(b.compareTo(a)).isLessThan(0);
    }

    @Test
    void equalityIncludesSetName() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.7, "warm");
        assertThat(a).isNotEqualTo(b);
    }


    @Test
    void toCrispReturnsDegree() {
        assertThat(new FuzzyValue(0.7, "hot").toCrisp()).isEqualTo(0.7);
    }

    @Test
    void computedValuesWithSameDegreeAreEqual() {
        var a = FuzzyValue.and(new FuzzyValue(0.5, "hot"), new FuzzyValue(0.3, "cold"));
        var b = FuzzyValue.and(new FuzzyValue(0.3, "warm"), new FuzzyValue(0.9, "dry"));
        assertThat(a).isEqualTo(b);
    }

    @Test
    void evaluatedValueCarriesSource() {
        var fn = new TriangularMembership("warm", 18, 22, 26);
        var provider = new FuzzySetProvider() {
            @Override
            public MembershipFunction resolve(String name) {
                return "warm".equals(name) ? fn : null;
            }

            @Override
            public java.util.Set<String> setNames() {
                return java.util.Set.of("warm");
            }
        };
        FuzzyValue result = FuzzyOps.evaluate(
                org.mvel3.units.Quantity.of("22", new org.mvel3.units.temperature.Celsius()), provider, "warm");
        assertThat(result.source()).isSameAs(fn);
    }

    @Test
    void twoArgConstructorHasNullSource() {
        var fv = new FuzzyValue(0.5, "hot");
        assertThat(fv.source()).isNull();
    }

    @Test
    void andProducesNullSource() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.3, "cold");
        assertThat(FuzzyValue.and(a, b).source()).isNull();
    }

    @Test
    void orProducesNullSource() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.3, "cold");
        assertThat(FuzzyValue.or(a, b).source()).isNull();
    }

    @Test
    void notProducesNullSource() {
        var fv = new FuzzyValue(0.7, "hot");
        assertThat(FuzzyValue.not(fv).source()).isNull();
    }

}
