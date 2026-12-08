package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class UnitTypeTest {

    @Test
    void secondsHasSIFactorOfOne() {
        UnitType<Time> seconds = new TestSeconds();
        assertThat(seconds.siFactor()).isEqualByComparingTo(BigDecimal.ONE);
    }

    @Test
    void minutesHasSIFactorOfSixty() {
        UnitType<Time> minutes = new TestMinutes();
        assertThat(minutes.siFactor()).isEqualByComparingTo(new BigDecimal("60"));
    }

    @Test
    void dimensionTypeParameterEnforcesCompileTimeSafety() {
        UnitType<Time> temporal = new TestSeconds();
        UnitType<Length> spatial = new TestMetres();
        assertThat(temporal).isNotNull();
        assertThat(spatial).isNotNull();
    }

    static class TestSeconds implements UnitType<Time> {
        @Override
        public BigDecimal siFactor() { return BigDecimal.ONE; }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Time.class);}
    }

    static class TestMinutes implements UnitType<Time> {
        @Override
        public BigDecimal siFactor() { return new BigDecimal("60"); }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Time.class);}
    }

    static class TestMetres implements UnitType<Length> {
        @Override
        public BigDecimal siFactor() { return BigDecimal.ONE; }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Length.class);}
    }
}
