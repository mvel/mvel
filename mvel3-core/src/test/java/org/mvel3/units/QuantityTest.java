package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.units.temperature.Temperature;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class QuantityTest {

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Length.class);}
    }

    static class Feet implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return new BigDecimal("0.3048"); }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Length.class);}
    }

    static class Seconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Time.class);}
    }

    static class Milliseconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return new BigDecimal("0.001"); }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Time.class);}
    }

    @Test
    void ofConvertsToSIBase() {
        Quantity<Length> fiveFeet = Quantity.of("5", new Feet());
        assertThat(fiveFeet.siValue()).isEqualByComparingTo(new BigDecimal("1.5240"));
    }

    @Test
    void addSameDimension() {
        Quantity<Length> fiveMetres = Quantity.of("5", new Metres());
        Quantity<Length> tenFeet = Quantity.of("10", new Feet());
        Quantity<Length> sum = fiveMetres.add(tenFeet);
        assertThat(sum.siValue()).isEqualByComparingTo(new BigDecimal("8.0480"));
    }

    @Test
    void subtractSameDimension() {
        Quantity<Length> ten = Quantity.of("10", new Metres());
        Quantity<Length> three = Quantity.of("3", new Metres());
        assertThat(ten.subtract(three).siValue()).isEqualByComparingTo(new BigDecimal("7"));
    }

    @Test
    void convertToTargetUnit() {
        Quantity<Length> threeMetres = Quantity.of("3", new Metres());
        BigDecimal inFeet = threeMetres.in(new Feet());
        assertThat(inFeet.doubleValue()).isCloseTo(9.8425, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void multiplyByScalar() {
        Quantity<Length> two = Quantity.of("2", new Metres());
        Quantity<Length> six = two.multiply(new BigDecimal("3"));
        assertThat(six.siValue()).isEqualByComparingTo(new BigDecimal("6"));
    }

    @Test
    void divideByScalar() {
        Quantity<Length> ten = Quantity.of("10", new Metres());
        Quantity<Length> five = ten.divide(new BigDecimal("2"));
        assertThat(five.siValue()).isEqualByComparingTo(new BigDecimal("5"));
    }

    @Test
    void interopWithJavaTimeDuration() {
        Quantity<Time> fiveSeconds = Quantity.of("5", new Seconds());
        Quantity<Time> twoHundredMs = Quantity.of("200", new Milliseconds());
        Quantity<Time> total = fiveSeconds.add(twoHundredMs);

        long millis = total.siValue().multiply(new BigDecimal("1000")).longValue();
        Duration duration = Duration.ofMillis(millis);
        assertThat(duration).isEqualTo(Duration.ofMillis(5200));
    }

    @Test
    void precisionPreservedViaString() {
        Quantity<Length> precise = Quantity.of("0.1", new Metres());
        Quantity<Length> sum = precise;
        for (int i = 0; i < 9; i++) {
            sum = sum.add(Quantity.of("0.1", new Metres()));
        }
        assertThat(sum.siValue()).isEqualByComparingTo(BigDecimal.ONE);
    }

    // --- affine conversion tests ---

    static class Kelvin implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Temperature.class);}
    }

    static class Celsius implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public BigDecimal siOffset() { return new BigDecimal("273.15"); }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Temperature.class);}
    }

    static class Fahrenheit implements UnitType<Temperature> {
        private static final BigDecimal FACTOR = new BigDecimal("5").divide(new BigDecimal("9"), java.math.MathContext.DECIMAL128);
        private static final BigDecimal OFFSET = new BigDecimal("2298.35").divide(new BigDecimal("9"), java.math.MathContext.DECIMAL128);
        @Override public BigDecimal siFactor() { return FACTOR; }
        @Override public BigDecimal siOffset() { return OFFSET; }

        @Override
        public DimensionVector dimensionVector() {return DimensionVector.of(Temperature.class);}
    }

    @Test
    void siOffset_defaultsToZero() {
        assertThat(new Metres().siOffset()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void celsiusToKelvin_boilingPoint() {
        Quantity<Temperature> boiling = Quantity.of("100", new Celsius());
        assertThat(boiling.siValue()).isEqualByComparingTo(new BigDecimal("373.15"));
    }

    @Test
    void celsiusToKelvin_freezingPoint() {
        Quantity<Temperature> freezing = Quantity.of("0", new Celsius());
        assertThat(freezing.siValue()).isEqualByComparingTo(new BigDecimal("273.15"));
    }

    @Test
    void kelvinDisplayInCelsius() {
        Quantity<Temperature> boiling = Quantity.of("373.15", new Kelvin());
        BigDecimal inCelsius = boiling.in(new Celsius());
        assertThat(inCelsius).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void fahrenheitToKelvin_boilingPoint() {
        Quantity<Temperature> boiling = Quantity.of("212", new Fahrenheit());
        assertThat(boiling.siValue().doubleValue()).isCloseTo(373.15, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    void fahrenheitToKelvin_freezingPoint() {
        Quantity<Temperature> freezing = Quantity.of("32", new Fahrenheit());
        assertThat(freezing.siValue().doubleValue()).isCloseTo(273.15, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    void celsiusToFahrenheit_roundTrip() {
        Quantity<Temperature> body = Quantity.of("37", new Celsius());
        BigDecimal inF = body.in(new Fahrenheit());
        assertThat(inF.doubleValue()).isCloseTo(98.6, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    void existingMultiplicativeUnitsUnchanged() {
        Quantity<Length> fiveFeet = Quantity.of("5", new Feet());
        assertThat(fiveFeet.siValue()).isEqualByComparingTo(new BigDecimal("1.5240"));
    }

    // --- cross-dimension arithmetic tests ---

    @Test
    void multiplyBy_crossDimension() {
        Quantity<Length> fiveMetres = Quantity.of("5", new Metres());
        Quantity<Time> twoSeconds = Quantity.of("2", new Seconds());
        Quantity<?> result = fiveMetres.multiplyBy(twoSeconds);
        assertThat(result.siValue()).isEqualByComparingTo(new BigDecimal("10"));
        assertThat(result.dims().exponents()).containsEntry(Length.class, 1);
        assertThat(result.dims().exponents()).containsEntry(Time.class, 1);
    }

    @Test
    void divideBy_crossDimension() {
        Quantity<Length> tenMetres = Quantity.of("10", new Metres());
        Quantity<Time> twoSeconds = Quantity.of("2", new Seconds());
        Quantity<?> velocity = tenMetres.divideBy(twoSeconds);
        assertThat(velocity.siValue()).isEqualByComparingTo(new BigDecimal("5"));
        assertThat(velocity.dims().exponents()).containsEntry(Length.class, 1);
        assertThat(velocity.dims().exponents()).containsEntry(Time.class, -1);
    }

    @Test
    void divideBy_sameDimension_producesDimensionless() {
        Quantity<Length> a = Quantity.of("10", new Metres());
        Quantity<Length> b = Quantity.of("5", new Metres());
        Quantity<?> ratio = a.divideBy(b);
        assertThat(ratio.dims().isDimensionless()).isTrue();
        assertThat(ratio.siValue()).isEqualByComparingTo(new BigDecimal("2"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void add_dimensionMismatch_throws() {
        Quantity<Length> metres = Quantity.of("5", new Metres());
        Quantity<Time> seconds = Quantity.of("3", new Seconds());
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            metres.add((Quantity) seconds))
            .isInstanceOf(DimensionMismatchException.class);
    }

    @Test
    void dims_populatedFromUnit() {
        Quantity<Length> q = Quantity.of("5", new Metres());
        assertThat(q.dims()).isEqualTo(DimensionVector.of(Length.class));
    }
}
