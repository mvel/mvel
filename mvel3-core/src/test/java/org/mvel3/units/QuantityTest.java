package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class QuantityTest {

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
    }

    static class Feet implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return new BigDecimal("0.3048"); }
    }

    static class Seconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
    }

    static class Milliseconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return new BigDecimal("0.001"); }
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
}
