package org.mvel3.sandbox;

import java.time.Duration;
import java.util.Objects;

/**
 * How much a script may use. The defaults are rules of thumb to start from.
 *
 * @param steps            loop turns, calls, and what the members of {@link SandboxPolicy#VALUES} charge
 * @param depth            how deep calls of the script may nest; with the stack that Java gives a thread by default, 1,000 fit, but not 5,000. If each level is a stream of the host inside another, only about 700 do
 * @param hostDepth        the depth up to which members of the host may be called, so that they have room on the stack
 * @param time             the time for one evaluation
 * @param allocatedBytes   an estimate of the memory allocated by one evaluation
 * @param compileTime      the time to compile
 * @param sourceLength     the characters of the source
 * @param tokens           the tokens of the source
 * @param treeDepth        the depth of the syntax tree
 * @param constantLength   the characters of a constant that the compiler folds
 * @param numberDigits     the digits of a {@code BigInteger} or {@code BigDecimal}. Counted in bits, so slightly larger numbers fit, too. Below 34, much of what is calculated with decimals is refused, as
 *                         {@code MathContext.DECIMAL128} asks for that many
 * @param numberScale      the largest scale of a {@code BigDecimal}, positive or negative
 * @param numberTextLength the characters of a text that becomes a number or a date. The sign, point and exponent count, too
 * @param resultDepth      how deep collections may nest in a result
 */
public record Limits(long steps, int depth, int hostDepth, Duration time, long allocatedBytes, Duration compileTime,
                     int sourceLength, int tokens, int treeDepth, int constantLength,
                     int numberDigits, int numberScale, int numberTextLength, int resultDepth) {

    public static final Limits DEFAULT = new Limits(1_000_000, 256, 200, Duration.ofSeconds(1), 64L << 20, Duration.ofSeconds(5),
                                                    64 << 10, 20_000, 200, 1 << 20,
                                                    1_000, 10_000, 1_000, 100);

    public Limits {
        positive("steps", steps);
        positive("depth", depth);
        positive("hostDepth", hostDepth);
        positive("time", time);
        positive("allocatedBytes", allocatedBytes);
        positive("compileTime", compileTime);
        positive("sourceLength", sourceLength);
        positive("tokens", tokens);
        positive("treeDepth", treeDepth);
        positive("constantLength", constantLength);
        positive("numberDigits", numberDigits);
        positive("numberScale", numberScale);
        positive("numberTextLength", numberTextLength);
        positive("resultDepth", resultDepth);
        if (hostDepth > depth) {
            throw new IllegalArgumentException("hostDepth is " + hostDepth + ", but must not be above depth, which is " + depth);
        }
    }

    private static void positive(String name, long value) {
        if (value <= 0) {throw new IllegalArgumentException(name + " must be above 0, but is " + value);}
    }

    private static void positive(String name, Duration value) {
        Objects.requireNonNull(value, name);
        if (value.isZero() || value.isNegative()) {throw new IllegalArgumentException(name + " must be above 0, but is " + value);}
    }

    public Limits withSteps(long steps) {
        return new Limits(steps, depth, hostDepth, time, allocatedBytes, compileTime, sourceLength, tokens, treeDepth, constantLength,
                          numberDigits, numberScale, numberTextLength, resultDepth);
    }

    public Limits withDepth(int depth, int hostDepth) {
        return new Limits(steps, depth, hostDepth, time, allocatedBytes, compileTime, sourceLength, tokens, treeDepth, constantLength,
                          numberDigits, numberScale, numberTextLength, resultDepth);
    }

    public Limits withTime(Duration time) {
        return new Limits(steps, depth, hostDepth, time, allocatedBytes, compileTime, sourceLength, tokens, treeDepth, constantLength,
                          numberDigits, numberScale, numberTextLength, resultDepth);
    }

    public Limits withAllocatedBytes(long allocatedBytes) {
        return new Limits(steps, depth, hostDepth, time, allocatedBytes, compileTime, sourceLength, tokens, treeDepth, constantLength,
                          numberDigits, numberScale, numberTextLength, resultDepth);
    }

    public Limits withSource(Duration compileTime, int sourceLength, int tokens, int treeDepth, int constantLength) {
        return new Limits(steps, depth, hostDepth, time, allocatedBytes, compileTime, sourceLength, tokens, treeDepth, constantLength,
                          numberDigits, numberScale, numberTextLength, resultDepth);
    }

    public Limits withNumbers(int numberDigits, int numberScale, int numberTextLength) {
        return new Limits(steps, depth, hostDepth, time, allocatedBytes, compileTime, sourceLength, tokens, treeDepth, constantLength,
                          numberDigits, numberScale, numberTextLength, resultDepth);
    }

    public Limits withResultDepth(int resultDepth) {
        return new Limits(steps, depth, hostDepth, time, allocatedBytes, compileTime, sourceLength, tokens, treeDepth, constantLength,
                          numberDigits, numberScale, numberTextLength, resultDepth);
    }
}
