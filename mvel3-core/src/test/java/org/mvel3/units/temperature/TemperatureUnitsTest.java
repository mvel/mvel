package org.mvel3.units.temperature;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Point;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

class TemperatureUnitsTest {

    @Test
    void kelvinIsSIBase() {
        assertThat(new Kelvin().siFactor()).isEqualByComparingTo(BigDecimal.ONE);
        assertThat(new Kelvin().siOffset()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void celsiusFactor() {
        assertThat(new Celsius().siFactor()).isEqualByComparingTo(BigDecimal.ONE);
        assertThat(new Celsius().siOffset()).isEqualByComparingTo(new BigDecimal("273.15"));
    }

    @Test
    void fahrenheitFactor() {
        Fahrenheit         f        = new Fahrenheit();
        Point<Temperature> freezing = Point.of("32", f);
        assertThat(freezing.siValue().doubleValue()).isCloseTo(273.15, offset(0.01));
    }

    @Test
    void alias_C_producesPoint() {
        Point<Temperature> p = TemperatureUnits.C("100");
        assertThat(p.siValue()).isEqualByComparingTo(new BigDecimal("373.15"));
    }

    @Test
    void alias_F_producesPoint() {
        Point<Temperature> p = TemperatureUnits.F("212");
        assertThat(p.siValue().doubleValue()).isCloseTo(373.15, offset(0.01));
    }

    @Test
    void alias_K_producesPoint() {
        Point<Temperature> p = TemperatureUnits.K("273.15");
        assertThat(p.siValue()).isEqualByComparingTo(new BigDecimal("273.15"));
    }

    @Test
    void celsiusToFahrenheit_bodyTemp() {
        Point<Temperature> body = TemperatureUnits.C("37");
        BigDecimal         inF  = body.in(new Fahrenheit());
        assertThat(inF.doubleValue()).isCloseTo(98.6, offset(0.01));
    }

    @Test
    void fahrenheitToCelsius_boiling() {
        Point<Temperature> boiling = TemperatureUnits.F("212");
        BigDecimal         inC     = boiling.in(new Celsius());
        assertThat(inC.doubleValue()).isCloseTo(100.0, offset(0.01));
    }

    @Test
    void absoluteZero_allScales() {
        Point<Temperature> absZeroK = TemperatureUnits.K("0");
        assertThat(absZeroK.in(new Celsius()).doubleValue()).isCloseTo(-273.15, offset(0.01));
        assertThat(absZeroK.in(new Fahrenheit()).doubleValue()).isCloseTo(-459.67, offset(0.01));
    }
}
