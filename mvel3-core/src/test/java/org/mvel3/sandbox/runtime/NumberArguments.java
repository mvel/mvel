package org.mvel3.sandbox.runtime;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Arguments for all methods of {@link ScriptNumbers}. */
final class NumberArguments {
    private final Random  random;
    private final int     digits;
    private final int     scale;
    private final boolean isHostile;

    /** @param isHostile whether to give the largest that the types can hold, and numbers of just the size that is allowed */
    NumberArguments(Random random, int digits, int scale, boolean isHostile) {
        this.random    = random;
        this.digits    = digits;
        this.scale     = scale;
        this.isHostile = isHostile;
    }

    static List<Method> methods() {
        List<Method> result = new ArrayList<>();
        for (Method method : ScriptNumbers.class.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers())) {result.add(method);}
        }
        result.sort((a, b) -> a.toString().compareTo(b.toString()));
        return result;
    }

    Object[] of(Method method, Values values) {
        Object[] result = new Object[method.getParameterCount()];
        result[0] = values;
        for (int i = 1; i < result.length; i++) {result[i] = of(method.getParameterTypes()[i], method.getName());}
        return result;
    }

    private Object of(Class<?> type, String name) {
        if (type == int.class) {return number();}
        if (type == long.class) {return isHostile && random.nextBoolean() ? pick(Long.MAX_VALUE, Long.MIN_VALUE, 0L) : random.nextLong() >> random.nextInt(64);}
        if (type == double.class) {return pick(0.1, -1.5, 1e300, Double.MIN_VALUE, Double.MIN_NORMAL, Double.NaN, Double.POSITIVE_INFINITY, 0.0, 123456.789, 1e22);}
        if (type == BigInteger.class) {return integer();}
        if (type == BigDecimal.class) {return decimal();}
        if (type == Number.class) {return pick(integer(), decimal(), 5, 7L, 1.5, 2.5f, (byte) 3, (short) 4);}
        if (type == MathContext.class) {return random.nextInt(5) == 0 ? MathContext.UNLIMITED : new MathContext(isHostile && random.nextInt(3) == 0 ? pick(Integer.MAX_VALUE, digits, digits + 1) : random.nextInt(digits), pick(RoundingMode.values()));}
        if (type == RoundingMode.class) {return pick(RoundingMode.values());}
        String text = name.startsWith("boolean") ? pick("true", "TRUE", "x", "") : pick(text(), String.valueOf(random.nextInt(300) - 150), "0x1F", "#7f", "-010", "1e5", " 12 ", "NaN", "-0.0", "", "7fffffff", "\u0661\u0662");
        if (type == char[].class) {return text.toCharArray();}
        return random.nextInt(30) == 0 ? null : text;
    }

    private String text() {
        int    length = isHostile ? pick(1024, 1023, 1025, 100_000) : random.nextInt(30) + 1;
        String result = pick("9", "1", "0", "07").repeat(length).substring(0, length);
        return random.nextInt(3) == 0 && length > 6 ? result.substring(0, length - 5) + pick(".1234", "1e-20", "e+100", "E9999", "e9999") : result;
    }

    @SafeVarargs
    private <T> T pick(T... values) {
        return values[random.nextInt(values.length)];
    }

    private int number() {
        if (isHostile && random.nextInt(3) > 0) {return pick(Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE - 1, -Integer.MAX_VALUE, 1_000_000_000, -1_000_000_000, 999_999_999, -999_999_999, digits, -digits, scale, -scale, scale + 1, 3322, 3321);}
        return random.nextInt(60) - 15;
    }

    private BigInteger integer() {
        BigInteger limit = BigInteger.TEN.pow(digits);
        if (isHostile && random.nextInt(4) > 0) {
            return pick(limit.subtract(BigInteger.ONE), limit.divide(BigInteger.TEN), BigInteger.ONE.shiftLeft(digits * 3), BigInteger.ONE.shiftLeft(digits * 3).subtract(BigInteger.ONE).negate(), limit.sqrt(), limit.divide(BigInteger.valueOf(7)).negate());
        }
        BigInteger result = switch (random.nextInt(4)) {
            case 0 -> BigInteger.valueOf(random.nextInt(7) - 3);
            case 1 -> BigInteger.TEN.pow(random.nextInt(Math.min(digits, 30)));
            case 2 -> BigInteger.valueOf(random.nextLong() >> random.nextInt(64));
            default -> new BigInteger(random.nextInt(130), random);
        };
        return random.nextInt(4) == 0 ? result.negate() : result;
    }

    private BigDecimal decimal() {
        return new BigDecimal(integer(), isHostile && random.nextInt(3) > 0 ? pick(scale, -scale, 0) : random.nextInt(40) - 10);
    }

    static Object call(Method method, Object[] arguments) {
        try {
            Object result = method.invoke(null, arguments);
            return result instanceof Object[] array ? Arrays.asList(array) : result;
        } catch (InvocationTargetException e) {
            return e.getCause();
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }
}
