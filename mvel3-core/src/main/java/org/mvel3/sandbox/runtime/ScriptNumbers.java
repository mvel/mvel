package org.mvel3.sandbox.runtime;

import org.mvel3.sandbox.Limits;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * What is called for the members of {@code BigInteger} and {@code BigDecimal}, and to make numbers of texts. What was called on a number has that as its second parameter.
 *
 * <p>No number is larger than the {@link Limits} say, neither one that goes in nor one that comes out. So the work has a limit too, and is charged before it is done. Where the arguments could ask for more than the numbers do, as in {@code ONE.setBit(1_000_000_000)}, the size
 * is checked first. A number that would be too large is an {@link ArithmeticException}, which the script can catch.
 */
public final class ScriptNumbers {

    private ScriptNumbers() {}

    // Sizes

    private static ArithmeticException tooLarge(Values values) {
        Limits limits = values.meter.limits;
        return ScriptErrors.arithmetic("A number can have " + limits.numberDigits() + " digits and a scale of " + limits.numberScale() + " at most");
    }

    private static long bits(Values values) {
        return (long) Math.ceil(values.meter.limits.numberDigits() * 3.3219281);
    }

    private static BigInteger checked(Values values, BigInteger number) {
        if (number.bitLength() > bits(values)) {throw tooLarge(values);}
        return number;
    }

    private static BigDecimal checked(Values values, BigDecimal number) {
        checkScale(values, number.scale());
        values.meter.object(6);
        checked(values, number.unscaledValue());
        return number;
    }

    private static void checkScale(Values values, long scale) {
        if (Math.abs(scale) > values.meter.limits.numberScale()) {throw tooLarge(values);}
    }

    /** The digits of a number that goes in. */
    private static long digits(Values values, BigInteger number) {
        return NumberWork.digits(checked(values, ScriptObjects.value(number)));
    }

    private static long digits(Values values, BigDecimal number) {
        return NumberWork.digits(checked(values, ScriptObjects.value(number)));
    }

    /** 0 if the result is not rounded. */
    private static int precision(Values values, MathContext context) {
        int precision = context.getPrecision();
        if (precision > values.meter.limits.numberDigits()) {throw tooLarge(values);}
        return precision;
    }

    // BigInteger

    public static BigInteger newBigInteger(Values values, String text) {
        return newBigInteger(values, text, 10);
    }

    public static BigInteger newBigInteger(Values values, String text, int radix) {
        parse(values, text);
        NumberWork.PARSE.charge(values, text.length());
        return checked(values, new BigInteger(text, radix));
    }

    public static BigInteger add(Values values, BigInteger number, BigInteger other) {
        NumberWork.ADD.charge(values, Math.max(digits(values, number), digits(values, other)));
        return checked(values, number.add(other));
    }

    public static BigInteger subtract(Values values, BigInteger number, BigInteger other) {
        NumberWork.ADD.charge(values, Math.max(digits(values, number), digits(values, other)));
        return checked(values, number.subtract(other));
    }

    public static BigInteger multiply(Values values, BigInteger number, BigInteger other) {
        NumberWork.MULTIPLY.charge(values, digits(values, number) + digits(values, other));
        return checked(values, number.multiply(other));
    }

    public static BigInteger divide(Values values, BigInteger number, BigInteger other) {
        NumberWork.MULTIPLY.charge(values, digits(values, number) + digits(values, other));
        return checked(values, number.divide(other));
    }

    public static BigInteger remainder(Values values, BigInteger number, BigInteger other) {
        NumberWork.MULTIPLY.charge(values, digits(values, number) + digits(values, other));
        return checked(values, number.remainder(other));
    }

    public static BigInteger mod(Values values, BigInteger number, BigInteger other) {
        NumberWork.MULTIPLY.charge(values, digits(values, number) + digits(values, other));
        return checked(values, number.mod(other));
    }

    public static BigInteger[] divideAndRemainder(Values values, BigInteger number, BigInteger other) {
        NumberWork.MULTIPLY.charge(values, digits(values, number) + digits(values, other));
        return number.divideAndRemainder(other);
    }

    public static BigInteger pow(Values values, BigInteger number, int exponent) {
        power(values, number, digits(values, number), exponent);
        return checked(values, number.pow(exponent));
    }

    /** Checks how large the result gets, and charges for it. */
    private static void power(Values values, BigInteger number, long digits, int exponent) {
        double each = number.bitLength() <= 1 ? 0 : log10(number.abs()); // the others are 0, 1, -1 and -2, of which the last is too small here
        if (number.bitLength() == 1 && number.signum() < 0) {each = log10(BigInteger.TWO);}
        double result = Math.max(0, exponent) * each;
        if (result > values.meter.limits.numberDigits() + 1) {throw tooLarge(values);}
        NumberWork.MULTIPLY.charge(values, 2 * Math.max(digits, (long) result));
    }

    private static double log10(BigInteger number) {
        int more = Math.max(0, number.bitLength() - 60);
        return StrictMath.log10(number.shiftRight(more).doubleValue()) + more * 0.3010299956639812;
    }

    public static BigInteger gcd(Values values, BigInteger number, BigInteger other) {
        long digits = digits(values, number);
        long others = digits(values, other);
        NumberWork.MULTIPLY.charge(values, digits + others);
        NumberWork.GCD.charge(values, Math.min(digits, others));
        return number.gcd(other);
    }

    public static BigInteger sqrt(Values values, BigInteger number) {
        NumberWork.ROOT.charge(values, digits(values, number));
        if (number.signum() < 0) {throw ScriptErrors.arithmetic("The root of a negative number");}
        return Roots.of(number);
    }

    public static BigInteger abs(Values values, BigInteger number) {
        NumberWork.ADD.charge(values, digits(values, number));
        return checked(values, number.abs());
    }

    public static BigInteger negate(Values values, BigInteger number) {
        NumberWork.ADD.charge(values, digits(values, number));
        return checked(values, number.negate());
    }

    public static BigInteger not(Values values, BigInteger number) {
        NumberWork.ADD.charge(values, digits(values, number));
        return checked(values, number.not());
    }

    public static BigInteger and(Values values, BigInteger number, BigInteger other) {
        NumberWork.ADD.charge(values, Math.max(digits(values, number), digits(values, other)));
        return checked(values, number.and(other));
    }

    public static BigInteger or(Values values, BigInteger number, BigInteger other) {
        NumberWork.ADD.charge(values, Math.max(digits(values, number), digits(values, other)));
        return checked(values, number.or(other));
    }

    public static BigInteger xor(Values values, BigInteger number, BigInteger other) {
        NumberWork.ADD.charge(values, Math.max(digits(values, number), digits(values, other)));
        return checked(values, number.xor(other));
    }

    public static BigInteger andNot(Values values, BigInteger number, BigInteger other) {
        NumberWork.ADD.charge(values, Math.max(digits(values, number), digits(values, other)));
        return checked(values, number.andNot(other));
    }

    public static BigInteger min(Values values, BigInteger number, BigInteger other) {
        NumberWork.ADD.charge(values, Math.max(digits(values, number), digits(values, other)));
        return number.min(other);
    }

    public static BigInteger max(Values values, BigInteger number, BigInteger other) {
        NumberWork.ADD.charge(values, Math.max(digits(values, number), digits(values, other)));
        return number.max(other);
    }

    public static BigInteger shiftLeft(Values values, BigInteger number, int n) {
        shift(values, number, n);
        return number.shiftLeft(n);
    }

    public static BigInteger shiftRight(Values values, BigInteger number, int n) {
        shift(values, number, -(long) n);
        return number.shiftRight(n);
    }

    private static void shift(Values values, BigInteger number, long left) {
        long digits = digits(values, number);
        long bits   = number.signum() == 0 ? 0 : number.bitLength() + Math.max(0, left);
        if (bits > bits(values)) {throw tooLarge(values);}
        NumberWork.ADD.charge(values, Math.max(digits, bits / 3));
    }

    public static BigInteger setBit(Values values, BigInteger number, int n) {
        bit(values, number, n);
        return number.setBit(n);
    }

    public static BigInteger clearBit(Values values, BigInteger number, int n) {
        bit(values, number, n);
        return number.clearBit(n);
    }

    public static BigInteger flipBit(Values values, BigInteger number, int n) {
        bit(values, number, n);
        return number.flipBit(n);
    }

    /** The JDK makes a number with so many bits, also if it changes none. */
    private static void bit(Values values, BigInteger number, int n) {
        long digits = digits(values, number);
        if (n >= bits(values)) {throw tooLarge(values);}
        NumberWork.ADD.charge(values, Math.max(digits, n / 3));
    }

    public static boolean testBit(Values values, BigInteger number, int n) {
        NumberWork.ADD.charge(values, digits(values, number));
        return number.testBit(n);
    }

    public static int getLowestSetBit(Values values, BigInteger number) {
        NumberWork.ADD.charge(values, digits(values, number));
        return number.getLowestSetBit();
    }

    public static int bitCount(Values values, BigInteger number) {
        NumberWork.ADD.charge(values, digits(values, number));
        return number.bitCount();
    }

    public static String toString(Values values, BigInteger number, int radix) {
        long digits = digits(values, number);
        (radix == 10 ? NumberWork.PRINT : NumberWork.PRINT_BITS).charge(values, digits);
        return number.toString(radix);
    }

    public static long longValueExact(Values values, BigInteger number) {
        digits(values, number);
        values.meter.step();
        return number.longValueExact();
    }

    public static int intValueExact(Values values, BigInteger number) {
        digits(values, number);
        values.meter.step();
        return number.intValueExact();
    }

    public static short shortValueExact(Values values, BigInteger number) {
        digits(values, number);
        values.meter.step();
        return number.shortValueExact();
    }

    public static byte byteValueExact(Values values, BigInteger number) {
        digits(values, number);
        values.meter.step();
        return number.byteValueExact();
    }

    // Number: also of the boxes

    public static int intValue(Values values, Number number) {
        convert(values, number);
        return number.intValue();
    }

    public static long longValue(Values values, Number number) {
        convert(values, number);
        return number.longValue();
    }

    public static float floatValue(Values values, Number number) {
        convert(values, number);
        return number.floatValue();
    }

    public static double doubleValue(Values values, Number number) {
        convert(values, number);
        return number.doubleValue();
    }

    public static byte byteValue(Values values, Number number) {
        convert(values, number);
        return number.byteValue();
    }

    public static short shortValue(Values values, Number number) {
        convert(values, number);
        return number.shortValue();
    }

    private static void convert(Values values, Number number) {
        if (ScriptObjects.value(number) instanceof BigDecimal decimal) {
            long digits = digits(values, decimal);
            NumberWork.PRINT.charge(values, digits); // the double is made of a text
            values.meter.steps(digits >> 3);
            NumberWork.MULTIPLY.charge(values, digits);
        } else if (number instanceof BigInteger integer) {
            NumberWork.ADD.charge(values, digits(values, integer));
        } else {
            values.meter.step();
        }
    }

    // BigDecimal: made from others

    public static BigDecimal newBigDecimal(Values values, char[] text) {
        return newBigDecimal(values, ScriptTexts.newString(values, text));
    }

    public static BigDecimal newBigDecimal(Values values, String text) {
        return checked(values, exact(values, text));
    }

    public static BigDecimal newBigDecimal(Values values, String text, MathContext context) {
        return shortened(values, exact(values, text), context);
    }

    public static BigDecimal newBigDecimal(Values values, double number) {
        return checked(values, exact(values, number));
    }

    public static BigDecimal newBigDecimal(Values values, double number, MathContext context) {
        return shortened(values, exact(values, number), context);
    }

    public static BigDecimal newBigDecimal(Values values, BigInteger number) {
        return newBigDecimal(values, number, 0);
    }

    public static BigDecimal newBigDecimal(Values values, BigInteger number, MathContext context) {
        return newBigDecimal(values, number, 0, context);
    }

    public static BigDecimal newBigDecimal(Values values, BigInteger number, int scale) {
        return checked(values, exact(values, number, scale));
    }

    public static BigDecimal newBigDecimal(Values values, BigInteger number, int scale, MathContext context) {
        return shortened(values, exact(values, number, scale), context);
    }

    private static BigDecimal exact(Values values, String text) {
        parse(values, text);
        NumberWork.PARSE.charge(values, text.length());
        return new BigDecimal(text);
    }

    private static BigDecimal exact(Values values, double number) {
        int exponent = Math.getExponent(number);
        NumberWork.ADD.charge(values, 17 + (exponent < 0 ? 52L - exponent : exponent / 3));
        values.meter.memory(600);
        return new BigDecimal(number);
    }

    private static BigDecimal exact(Values values, BigInteger number, int scale) {
        digits(values, number);
        values.meter.step();
        return new BigDecimal(number, scale);
    }

    /** The exact number may be larger than allowed, as its size comes from a text or the like that is not. */
    private static BigDecimal shortened(Values values, BigDecimal number, MathContext context) {
        rounded(values, NumberWork.digits(number), context);
        return checked(values, number.round(context));
    }

    public static BigDecimal newBigDecimal(Values values, int number, MathContext context) {
        return round(values, new BigDecimal(number), context);
    }

    public static BigDecimal newBigDecimal(Values values, long number, MathContext context) {
        return round(values, new BigDecimal(number), context);
    }

    public static BigDecimal bigDecimalValueOf(Values values, long number, int scale) {
        values.meter.step();
        return checked(values, BigDecimal.valueOf(number, scale));
    }

    public static BigDecimal bigDecimalValueOf(Values values, double number) {
        values.meter.step();
        NumberWork.PARSE.charge(values, 24);
        values.meter.memory(350); // Java 17 needs more to print it
        return checked(values, BigDecimal.valueOf(number));
    }

    // BigDecimal: calculating. As in Java, a context without a precision means an exact result.

    public static BigDecimal add(Values values, BigDecimal number, BigDecimal other) {
        align(values, number, digits(values, number), other, digits(values, other));
        return checked(values, number.add(other));
    }

    public static BigDecimal subtract(Values values, BigDecimal number, BigDecimal other) {
        align(values, number, digits(values, number), other, digits(values, other));
        return checked(values, number.subtract(other));
    }

    /** Zeros are added until both have the same scale. */
    private static void align(Values values, BigDecimal number, long digits, BigDecimal other, long others) {
        long before = Math.max(digits - number.scale(), others - other.scale());
        NumberWork.ADD.charge(values, Math.max(Math.max(digits, others), before + Math.max(number.scale(), other.scale())) + 1);
    }

    public static BigDecimal add(Values values, BigDecimal number, BigDecimal other, MathContext context) {
        int precision = precision(values, context);
        if (precision == 0) {return add(values, number, other);}
        round(values, number, other, precision);
        return checked(values, number.add(other, context));
    }

    /** For adding. If one number is long, or far from the other, Java makes several long ones on the way. */
    private static void round(Values values, BigDecimal number, BigDecimal other, int precision) {
        long digits = digits(values, number) + digits(values, other);
        NumberWork.MULTIPLY.charge(values, digits + precision);
        if (digits > 36 || Math.abs((long) number.scale() - other.scale()) > 18) {values.meter.memory(2_100 + 5L * precision);}
    }

    public static BigDecimal subtract(Values values, BigDecimal number, BigDecimal other, MathContext context) {
        int precision = precision(values, context);
        if (precision == 0) {return subtract(values, number, other);}
        round(values, number, other, precision);
        return checked(values, number.subtract(other, context));
    }

    public static BigDecimal multiply(Values values, BigDecimal number, BigDecimal other) {
        NumberWork.MULTIPLY.charge(values, digits(values, number) + digits(values, other));
        return checked(values, number.multiply(other));
    }

    public static BigDecimal multiply(Values values, BigDecimal number, BigDecimal other, MathContext context) {
        int precision = precision(values, context);
        if (precision == 0) {return multiply(values, number, other);}
        NumberWork.MULTIPLY.charge(values, digits(values, number) + digits(values, other) + precision);
        return checked(values, number.multiply(other, context));
    }

    public static BigDecimal divide(Values values, BigDecimal number, BigDecimal other, MathContext context) {
        int precision = precision(values, context);
        if (precision == 0) {return divide(values, number, other);}
        NumberWork.MULTIPLY.charge(values, digits(values, number) + digits(values, other) + precision);
        values.meter.steps(2); // also for small numbers
        if (precision > 100) {NumberWork.chargeZeros(values, precision);}
        BigDecimal result = number.divide(other, context);
        // only an exact result has them, so for a small precision this is asked afterwards
        NumberWork.chargeZeros(values, precision <= 100 && result.precision() < precision ? precision : 0);
        return checked(values, result);
    }

    /** Works with as many digits as an exact result can have, and takes off the zeros at the end one by one. */
    public static BigDecimal divide(Values values, BigDecimal number, BigDecimal other) {
        values.meter.step();
        NumberWork.EXACT_DIVIDE.charge(values, digits(values, number) + 10 * digits(values, other) / 3 + 1);
        return checked(values, number.divide(other));
    }

    public static BigDecimal divide(Values values, BigDecimal number, BigDecimal other, RoundingMode rounding) {
        return divide(values, number, other, number.scale(), rounding);
    }

    public static BigDecimal divide(Values values, BigDecimal number, BigDecimal other, int scale, RoundingMode rounding) {
        long digits = digits(values, number);
        long others = digits(values, other);
        checkScale(values, scale);
        long result = digits - number.scale() - (others - other.scale()) + scale + 2;
        if (number.signum() != 0 && result > 2L * values.meter.limits.numberDigits() + 10) {throw tooLarge(values);}
        NumberWork.ADD.charge(values, digits + others + Math.abs((long) scale + other.scale() - number.scale())); // one of them gets zeros
        values.meter.memory(4 * Math.abs((long) scale + other.scale() - number.scale()));
        NumberWork.MULTIPLY.charge(values, digits + others + Math.max(0, Math.min(digits + others, result)));
        return checked(values, number.divide(other, scale, rounding));
    }

    public static BigDecimal divideToIntegralValue(Values values, BigDecimal number, BigDecimal other) {
        integral(values, number, other, 0);
        return checked(values, number.divideToIntegralValue(other));
    }

    public static BigDecimal divideToIntegralValue(Values values, BigDecimal number, BigDecimal other, MathContext context) {
        integral(values, number, other, precision(values, context));
        return checked(values, number.divideToIntegralValue(other, context));
    }

    public static BigDecimal remainder(Values values, BigDecimal number, BigDecimal other) {
        integral(values, number, other, 0);
        return checked(values, number.remainder(other));
    }

    public static BigDecimal remainder(Values values, BigDecimal number, BigDecimal other, MathContext context) {
        integral(values, number, other, precision(values, context));
        return checked(values, number.remainder(other, context));
    }

    public static BigDecimal[] divideAndRemainder(Values values, BigDecimal number, BigDecimal other) {
        return divideAndRemainder(values, number, other, MathContext.UNLIMITED);
    }

    public static BigDecimal[] divideAndRemainder(Values values, BigDecimal number, BigDecimal other, MathContext context) {
        integral(values, number, other, precision(values, context));
        BigDecimal[] result = number.divideAndRemainder(other, context);
        checked(values, result[0]);
        checked(values, result[1]);
        return result;
    }

    /** The JDK divides with as many digits as there can be before the point, and as an exact result can have, and cuts off what is too much. */
    private static void integral(Values values, BigDecimal number, BigDecimal other, int precision) {
        long digits = digits(values, number) + 10 * digits(values, other) / 3 + Math.abs((long) number.scale() - other.scale()) + 2 + precision;
        NumberWork.INTEGRAL.charge(values, digits);
        NumberWork.chargeZeros(values, digits);
    }

    public static BigDecimal pow(Values values, BigDecimal number, int exponent) {
        long digits = digits(values, number);
        checkScale(values, (long) number.scale() * Math.max(0, exponent));
        power(values, number.unscaledValue(), digits, exponent);
        return checked(values, number.pow(exponent));
    }

    /** Multiplies up to twice for each bit of the exponent. */
    public static BigDecimal pow(Values values, BigDecimal number, int exponent, MathContext context) {
        int precision = precision(values, context);
        if (precision == 0) {return pow(values, number, exponent);}
        long digits = Math.max(digits(values, number), precision + 12);
        int  times  = 2 * (32 - Integer.numberOfLeadingZeros(Math.abs(exponent))) + 1;
        for (int i = 0; i < times; i++) {NumberWork.MULTIPLY.charge(values, 4 * digits);}
        NumberWork.chargeZeros(values, exponent < 0 ? digits : 0);
        return checked(values, number.pow(exponent, context));
    }

    public static BigDecimal sqrt(Values values, BigDecimal number, MathContext context) {
        long digits    = digits(values, number);
        int  precision = precision(values, context);
        values.meter.steps(2);
        values.meter.memory(4_000);
        NumberWork.ROOT.charge(values, Roots.digits(digits, precision));
        if (number.signum() < 0) {throw ScriptErrors.arithmetic("The root of a negative number");}
        return checked(values, Roots.of(number, context));
    }

    // BigDecimal: the same number, or almost

    public static BigDecimal abs(Values values, BigDecimal number) {
        NumberWork.ADD.charge(values, digits(values, number));
        return number.abs();
    }

    public static BigDecimal abs(Values values, BigDecimal number, MathContext context) {
        rounded(values, digits(values, number), context);
        return checked(values, number.abs(context));
    }

    public static BigDecimal negate(Values values, BigDecimal number) {
        NumberWork.ADD.charge(values, digits(values, number));
        return number.negate();
    }

    public static BigDecimal negate(Values values, BigDecimal number, MathContext context) {
        rounded(values, digits(values, number), context);
        return checked(values, number.negate(context));
    }

    public static BigDecimal plus(Values values, BigDecimal number) {
        NumberWork.ADD.charge(values, digits(values, number));
        return number.plus();
    }

    public static BigDecimal plus(Values values, BigDecimal number, MathContext context) {
        rounded(values, digits(values, number), context);
        return checked(values, number.plus(context));
    }

    public static BigDecimal round(Values values, BigDecimal number, MathContext context) {
        rounded(values, digits(values, number), context);
        return checked(values, number.round(context));
    }

    private static void rounded(Values values, long digits, MathContext context) {
        NumberWork.MULTIPLY.charge(values, digits + precision(values, context));
    }

    public static BigDecimal setScale(Values values, BigDecimal number, int scale) {
        return setScale(values, number, scale, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal setScale(Values values, BigDecimal number, int scale, RoundingMode rounding) {
        checkScale(values, scale);
        move(values, number, scale);
        return checked(values, number.setScale(scale, rounding));
    }

    /** Adds or cuts off digits until the scale is as given. */
    private static void move(Values values, BigDecimal number, long scale) {
        long digits = digits(values, number);
        NumberWork.ADD.charge(values, digits + Math.abs(scale - number.scale()));
        if (scale < number.scale()) {NumberWork.MULTIPLY.charge(values, digits);}
    }

    public static BigDecimal movePointLeft(Values values, BigDecimal number, int n) {
        movePoint(values, number, (long) number.scale() + n);
        return checked(values, number.movePointLeft(n));
    }

    public static BigDecimal movePointRight(Values values, BigDecimal number, int n) {
        movePoint(values, number, (long) number.scale() - n);
        return checked(values, number.movePointRight(n));
    }

    /** Where the scale would be below zero, the JDK adds zeros instead. */
    private static void movePoint(Values values, BigDecimal number, long scale) {
        long digits = digits(values, number);
        if (number.signum() == 0 && scale < 0) {scale = 0;} // stays 0
        checkScale(values, scale);
        NumberWork.ADD.charge(values, digits + Math.max(0, -scale));
    }

    public static BigDecimal scaleByPowerOfTen(Values values, BigDecimal number, int n) {
        digits(values, number);
        values.meter.step();
        return checked(values, number.scaleByPowerOfTen(n));
    }

    public static BigDecimal stripTrailingZeros(Values values, BigDecimal number) {
        long digits = digits(values, number);
        // a number that ends with n zeros can be divided by 2 at least n times
        int  zeros  = Math.max(0, number.unscaledValue().getLowestSetBit());
        NumberWork.STRIP.charge(values, digits, Math.min(digits, zeros));
        values.meter.step();
        values.meter.memory(2 * digits); // Java 25 tries larger pieces first
        return checked(values, number.stripTrailingZeros());
    }

    public static BigDecimal ulp(Values values, BigDecimal number) {
        digits(values, number);
        values.meter.step();
        return number.ulp();
    }

    public static BigDecimal min(Values values, BigDecimal number, BigDecimal other) {
        NumberWork.ADD.charge(values, digits(values, number) + digits(values, other));
        return number.min(other);
    }

    public static BigDecimal max(Values values, BigDecimal number, BigDecimal other) {
        NumberWork.ADD.charge(values, digits(values, number) + digits(values, other));
        return number.max(other);
    }

    // BigDecimal: asked, or made into something else

    public static int precision(Values values, BigDecimal number) {
        NumberWork.ADD.charge(values, digits(values, number));
        return number.precision();
    }

    public static BigInteger unscaledValue(Values values, BigDecimal number) {
        digits(values, number);
        values.meter.step();
        return number.unscaledValue();
    }

    public static BigInteger toBigInteger(Values values, BigDecimal number) {
        move(values, number, 0);
        return checked(values, number.toBigInteger());
    }

    public static BigInteger toBigIntegerExact(Values values, BigDecimal number) {
        move(values, number, 0);
        return checked(values, number.toBigIntegerExact());
    }

    public static long longValueExact(Values values, BigDecimal number) {
        move(values, number, 0);
        return number.longValueExact();
    }

    public static int intValueExact(Values values, BigDecimal number) {
        move(values, number, 0);
        return number.intValueExact();
    }

    public static short shortValueExact(Values values, BigDecimal number) {
        move(values, number, 0);
        return number.shortValueExact();
    }

    public static byte byteValueExact(Values values, BigDecimal number) {
        move(values, number, 0);
        return number.byteValueExact();
    }

    public static String toEngineeringString(Values values, BigDecimal number) {
        NumberWork.PRINT.charge(values, digits(values, number));
        return number.toEngineeringString();
    }

    /** Writes each zero that the scale stands for. */
    public static String toPlainString(Values values, BigDecimal number) {
        long digits = digits(values, number);
        NumberWork.PRINT.charge(values, digits);
        long zeros = Math.abs((long) number.scale());
        values.meter.step();
        values.meter.bulk(zeros);
        values.meter.memory(4 * zeros);
        return number.toPlainString();
    }

    // Texts as numbers

    /** For the boxes. No number needs a longer text. */
    private static void parse(Values values, CharSequence text) {
        values.meter.step();
        if (text != null && ((String) ScriptObjects.value(text)).length() > values.meter.limits.numberTextLength()) {throw ScriptErrors.numberFormat("The text is too long for a number");}
    }

    private static void parseInteger(Values values, CharSequence text) {
        parse(values, text);
        if (text == null) {return;}
        values.meter.bulk(text.length());
        values.meter.memory(100 + 40L * text.length()); // for the message of the exception
    }

    private static void parseDecimal(Values values, String text) {
        parse(values, text);
        if (text == null) {return;}
        values.meter.steps(text.length() / 12);
        values.meter.memory(1_000 + 10L * text.length());
    }

    public static byte byteParseByte(Values values, String text) {
        parseInteger(values, text);
        return Byte.parseByte(text);
    }

    public static byte byteParseByte(Values values, String text, int radix) {
        parseInteger(values, text);
        return Byte.parseByte(text, radix);
    }

    public static Byte byteValueOf(Values values, String text) {
        parseInteger(values, text);
        return Byte.valueOf(text);
    }

    public static Byte byteValueOf(Values values, String text, int radix) {
        parseInteger(values, text);
        return Byte.valueOf(text, radix);
    }

    public static Byte byteDecode(Values values, String text) {
        parseInteger(values, text);
        return Byte.decode(text);
    }

    public static short shortParseShort(Values values, String text) {
        parseInteger(values, text);
        return Short.parseShort(text);
    }

    public static short shortParseShort(Values values, String text, int radix) {
        parseInteger(values, text);
        return Short.parseShort(text, radix);
    }

    public static Short shortValueOf(Values values, String text) {
        parseInteger(values, text);
        return Short.valueOf(text);
    }

    public static Short shortValueOf(Values values, String text, int radix) {
        parseInteger(values, text);
        return Short.valueOf(text, radix);
    }

    public static Short shortDecode(Values values, String text) {
        parseInteger(values, text);
        return Short.decode(text);
    }

    public static int integerParseInt(Values values, String text) {
        parseInteger(values, text);
        return Integer.parseInt(text);
    }

    public static int integerParseInt(Values values, String text, int radix) {
        parseInteger(values, text);
        return Integer.parseInt(text, radix);
    }

    public static int integerParseInt(Values values, CharSequence text, int from, int to, int radix) {
        parseInteger(values, text);
        return Integer.parseInt(text, from, to, radix);
    }

    public static int integerParseUnsignedInt(Values values, String text) {
        parseInteger(values, text);
        return Integer.parseUnsignedInt(text);
    }

    public static int integerParseUnsignedInt(Values values, String text, int radix) {
        parseInteger(values, text);
        return Integer.parseUnsignedInt(text, radix);
    }

    public static int integerParseUnsignedInt(Values values, CharSequence text, int from, int to, int radix) {
        parseInteger(values, text);
        return Integer.parseUnsignedInt(text, from, to, radix);
    }

    public static Integer integerValueOf(Values values, String text) {
        parseInteger(values, text);
        return Integer.valueOf(text);
    }

    public static Integer integerValueOf(Values values, String text, int radix) {
        parseInteger(values, text);
        return Integer.valueOf(text, radix);
    }

    public static Integer integerDecode(Values values, String text) {
        parseInteger(values, text);
        return Integer.decode(text);
    }

    public static long longParseLong(Values values, String text) {
        parseInteger(values, text);
        return Long.parseLong(text);
    }

    public static long longParseLong(Values values, String text, int radix) {
        parseInteger(values, text);
        return Long.parseLong(text, radix);
    }

    public static long longParseLong(Values values, CharSequence text, int from, int to, int radix) {
        parseInteger(values, text);
        return Long.parseLong(text, from, to, radix);
    }

    public static long longParseUnsignedLong(Values values, String text) {
        parseInteger(values, text);
        return Long.parseUnsignedLong(text);
    }

    public static long longParseUnsignedLong(Values values, String text, int radix) {
        parseInteger(values, text);
        return Long.parseUnsignedLong(text, radix);
    }

    public static long longParseUnsignedLong(Values values, CharSequence text, int from, int to, int radix) {
        parseInteger(values, text);
        return Long.parseUnsignedLong(text, from, to, radix);
    }

    public static Long longValueOf(Values values, String text) {
        parseInteger(values, text);
        return Long.valueOf(text);
    }

    public static Long longValueOf(Values values, String text, int radix) {
        parseInteger(values, text);
        return Long.valueOf(text, radix);
    }

    public static Long longDecode(Values values, String text) {
        parseInteger(values, text);
        return Long.decode(text);
    }

    public static float floatParseFloat(Values values, String text) {
        parseDecimal(values, text);
        return Float.parseFloat(text);
    }

    public static Float floatValueOf(Values values, String text) {
        parseDecimal(values, text);
        return Float.valueOf(text);
    }

    public static double doubleParseDouble(Values values, String text) {
        parseDecimal(values, text);
        return Double.parseDouble(text);
    }

    public static Double doubleValueOf(Values values, String text) {
        parseDecimal(values, text);
        return Double.valueOf(text);
    }

    public static boolean booleanParseBoolean(Values values, String text) {
        values.meter.step();
        return Boolean.parseBoolean(text);
    }

    public static Boolean booleanValueOf(Values values, String text) {
        values.meter.step();
        return Boolean.valueOf(text);
    }

    // Math

    /** Takes the longer, the more the numbers differ. */
    public static double mathIEEEremainder(Values values, double number, double other) {
        values.meter.steps(16);
        return Math.IEEEremainder(number, other);
    }
}
