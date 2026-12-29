package org.mvel3.sandbox.runtime;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;

/**
 * Roots of large numbers. Those of the JDK take up to 14 ms and 11 MB for 1,000 digits before Java 25, if the result is exact.
 */
final class Roots {

    private Roots() {}

    /** The largest integer whose square is not above a number that is not negative. Each round doubles the bits that are right, so that all but the last cost little. */
    static BigInteger of(BigInteger number) {
        int bits = number.bitLength();
        if (bits <= 63) {return number.sqrt();}
        int        half   = (bits - 1) / 2;
        BigInteger result = BigInteger.ONE;
        int        done   = 0;
        for (int shift = 31 - Integer.numberOfLeadingZeros(half); shift >= 0; shift--) {
            int before = done;
            done   = half >> shift;
            result = result.shiftLeft(done - before - 1).add(number.shiftRight(2 * half - before - done + 1).divide(result));
        }
        return result.multiply(result).compareTo(number) > 0 ? result.subtract(BigInteger.ONE) : result;
    }

    /** The digits of the integer that {@link #of(BigDecimal, MathContext)} takes the root of. */
    static long digits(long digits, int precision) {
        return Math.max(digits, 2L * precision + 2) + 1;
    }

    /** As in Java 25; the last digit of older ones is sometimes wrong. The number is not negative. */
    static BigDecimal of(BigDecimal number, MathContext context) {
        int preferred = number.scale() / 2;
        if (number.signum() == 0) {return BigDecimal.valueOf(0, preferred);}
        BigInteger digits    = number.unscaledValue();
        int        precision = context.getPrecision();
        int        more      = (int) Math.max(0, 2L * precision + 2 - number.precision());
        if (((number.scale() + more) & 1) != 0) {more++;}
        BigInteger scaled = digits.multiply(BigInteger.TEN.pow(more));
        BigInteger root   = of(scaled);
        int        scale  = (number.scale() + more) / 2;
        if (!root.multiply(root).equals(scaled)) {
            if (precision == 0) {throw ScriptErrors.arithmetic("The root is not exact");}
            // one more digit, that is not zero, so that it is rounded to the right side
            root = root.multiply(BigInteger.TEN).add(BigInteger.ONE);
            scale++;
        }
        BigDecimal result = withoutZeros(new BigDecimal(root, scale).round(context));
        return result.add(BigDecimal.valueOf(0, preferred), new MathContext(precision == 0 ? number.precision() / 2 + 1 : precision, java.math.RoundingMode.UNNECESSARY));
    }

    /** Takes off half as many zeros in each round, not one, as the JDK does. */
    private static BigDecimal withoutZeros(BigDecimal number) {
        BigInteger digits = number.unscaledValue();
        int        scale  = number.scale();
        // each zero at the end needs a factor of 2
        for (int zeros = Integer.highestOneBit(Math.max(1, digits.getLowestSetBit())); zeros > 0; zeros >>= 1) {
            BigInteger[] parts = digits.divideAndRemainder(BigInteger.TEN.pow(zeros));
            if (parts[1].signum() == 0) {
                digits = parts[0];
                scale -= zeros;
            }
        }
        return new BigDecimal(digits, scale);
    }
}
