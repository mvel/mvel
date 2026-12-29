package org.mvel3.sandbox.runtime;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * What calculating with large numbers costs. For n digits that is 1 + n² / {@link #time} steps, and {@link #bytes} + {@link #perDigit} · n + n² / {@link #square} bytes.
 *
 * <p>All were measured with 5 to 1,000 digits and scales up to 10,000 on Java 17, 21 and 25, and are for the slowest of them. Which digits are counted, each user says.
 */
enum NumberWork {
    /** Also comparing, bits, and all else that goes through the digits once. The digits of the result, as with different scales zeros are added. */
    ADD(500_000, 200, 7, 600),
    /** Also dividing and rounding. The digits of both numbers and of the result. */
    MULTIPLY(120_000, 200, 6.5, 400),
    /** The part before the point, and the remainder. The digits that the JDK works with, see {@link ScriptNumbers}. */
    INTEGRAL(60_000, 300, 22, 160),
    /** Without rounding. The same. */
    EXACT_DIVIDE(1_800, 300, 240, 2.5),
    /** The digits of the smaller number. */
    GCD(1_500, 250, 35, 1e9),
    /** Of an integer. */
    ROOT(1_400, 4_000, 45, 1e9),
    /** The digits of the number and of the result. */
    DECIMAL_ROOT(2_400, 5_000, 25, 3.2),
    /** For each zero that is taken off at the end, the digits: so both together are the square. */
    STRIP(1_500, 200, 240, 4),
    /** The characters. */
    PARSE(16_000, 200, 12, 1e9),
    /** The digits. */
    PRINT(20_000, 300, 46, 1e9),
    /** With another base than 10. */
    PRINT_BITS(6_000, 400, 60, 1e9);

    private final long   time;
    private final long   bytes;
    private final double perDigit;
    private final double square;

    NumberWork(long time, long bytes, double perDigit, double square) {
        this.time     = time;
        this.bytes    = bytes;
        this.perDigit = perDigit;
        this.square   = square;
    }

    void charge(Values values, long digits) {
        charge(values, digits, digits);
    }

    /** @param times is multiplied with the digits instead of these */
    void charge(Values values, long digits, long times) {
        double product = (double) digits * times;
        values.meter.steps(1 + (long) (product / time));
        values.meter.memory((long) (bytes + perDigit * times + product / square));
    }

    /** A result that may end with as many zeros as it has digits, all of which Java takes off, one by one. Numbers of up to 18 digits are in a {@code long}. */
    static void chargeZeros(Values values, long digits) {
        if (digits <= 18) {return;}
        double product = (double) digits * digits;
        values.meter.steps((long) (product / STRIP.time));
        values.meter.memory((long) (STRIP.perDigit * digits + product / STRIP.square));
    }

    /** The decimal digits, or one more. */
    static long digits(BigInteger number) {
        return (number.bitLength() * 1234L >> 12) + 1;
    }

    /** The digits, whatever the scale. */
    static long digits(BigDecimal number) {
        return digits(number.unscaledValue()); // precision() would calculate
    }
}
