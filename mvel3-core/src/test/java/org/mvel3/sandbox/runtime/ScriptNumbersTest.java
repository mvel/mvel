package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScriptNumbersTest {

    private static final List<Class<?>> TYPES = List.of(BigInteger.class, BigDecimal.class, Byte.class, Short.class, Integer.class, Long.class, Float.class, Double.class, Boolean.class, Math.class);

    private static class HostDecimal extends BigDecimal {
        private static final long serialVersionUID = 1L;

        HostDecimal() {
            super("1");
        }

        @Override
        public BigDecimal add(BigDecimal other) {
            throw new AssertionError("called");
        }
    }

    private static Values values() {
        return ValuesTest.values(Limits.DEFAULT);
    }

    /** The member of the JDK that a method stands for: {@code add(values, a, b)} for {@code a.add(b)}, {@code intParse..} and {@code new..} for the others. */
    private static Executable member(Method method) {
        Class<?>[] types = method.getParameterTypes();
        for (Class<?> type : TYPES) {
            String prefix = type.getSimpleName();
            if (method.getName().equals("new" + prefix)) {return find(type, null, Arrays.copyOfRange(types, 1, types.length));}
            prefix = Character.toLowerCase(prefix.charAt(0)) + prefix.substring(1);
            if (method.getName().startsWith(prefix)) {
                String     name  = method.getName().substring(prefix.length());
                Executable found = name.isEmpty() ? null : find(type, name, Arrays.copyOfRange(types, 1, types.length));
                if (found == null && !name.isEmpty()) {found = find(type, Character.toLowerCase(name.charAt(0)) + name.substring(1), Arrays.copyOfRange(types, 1, types.length));}
                if (found != null) {return found;}
            }
        }
        return find(types[1], method.getName(), Arrays.copyOfRange(types, 2, types.length));
    }

    private static Executable find(Class<?> type, String name, Class<?>[] parameters) {
        for (Executable each : name == null ? type.getConstructors() : type.getMethods()) {
            if ((name == null || each.getName().equals(name)) && Arrays.equals(each.getParameterTypes(), parameters) && !(each instanceof Method method && method.isBridge())) {return each;}
        }
        return null;
    }

    private static Object java(Executable member, Object[] arguments) {
        try {
            Object result;
            if (member instanceof Constructor<?> constructor) {
                result = constructor.newInstance(Arrays.copyOfRange(arguments, 1, arguments.length));
            } else if (Modifier.isStatic(member.getModifiers())) {
                result = ((Method) member).invoke(null, Arrays.copyOfRange(arguments, 1, arguments.length));
            } else {
                result = ((Method) member).invoke(arguments[1], Arrays.copyOfRange(arguments, 2, arguments.length));
            }
            return result instanceof Object[] array ? Arrays.asList(array) : result;
        } catch (InvocationTargetException e) {
            return e.getCause();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean isTooLarge(Object number) {
        return number instanceof BigInteger integer ? integer.bitLength() > 3322
               : number instanceof BigDecimal decimal ? Math.abs((long) decimal.scale()) > 10_000 || isTooLarge(decimal.unscaledValue()) : number instanceof List<?> list && list.stream().anyMatch(ScriptNumbersTest::isTooLarge);
    }

    @Test
    void allBehaveAsInJava() {
        assertThat(NumberArguments.methods()).hasSizeGreaterThan(120);
        int refused = 0;
        for (Method method : NumberArguments.methods()) {
            Executable member = member(method);
            assertThat(member).as(method.toString()).isNotNull();
            for (int seed = 0; seed < 600; seed++) {
                Object[] arguments = new NumberArguments(new Random(seed), 50, 50, false).of(method, values());
                Object   ours      = NumberArguments.call(method, arguments);
                Object   java      = java(member, arguments);
                String   as        = member + " " + Arrays.asList(arguments).subList(1, arguments.length);
                if (ours instanceof ArithmeticException e && String.valueOf(e.getMessage()).startsWith("A number can have") && !(java instanceof Throwable)) {
                    assertThat(isTooLarge(java)).as(as).isTrue();
                    refused++;
                } else if (java instanceof Throwable) {
                    assertThat(ours).as(as).isInstanceOf(java.getClass());
                } else {
                    assertThat(ours).as(as).isEqualTo(java);
                }
            }
        }
        assertThat(refused).as("the powers").isBetween(1, 1000);
    }

    @Test
    void nothingGetsLargerThanAllowed() {
        for (Method method : NumberArguments.methods()) {
            for (int seed = 0; seed < 150; seed++) {
                Object[] arguments = new NumberArguments(new Random(seed), 1000, 10_000, true).of(method, values());
                Object   ours      = NumberArguments.call(method, arguments);
                String   as        = method.getName() + " " + seed;
                assertThat(ours instanceof Error && !(ours instanceof LimitReached)).as(as).isFalse();
                assertThat(isTooLarge(ours)).as(as).isFalse();
            }
        }
    }

    private static void refused(Consumer<Values> code) {
        Values values = values();
        assertThatThrownBy(() -> code.accept(values)).isInstanceOf(ArithmeticException.class).hasMessage("A number can have 1000 digits and a scale of 10000 at most");
        assertThat(values.meter.steps()).as("checked before it is done").isLessThan(200);
    }

    @Test
    void whatAsksForMoreIsRefusedFirst() {
        BigInteger one = BigInteger.ONE;
        BigDecimal ten = BigDecimal.TEN;
        refused(v -> ScriptNumbers.setBit(v, one, 1_000_000_000));
        refused(v -> ScriptNumbers.clearBit(v, one.negate(), 1_000_000_000));
        refused(v -> ScriptNumbers.flipBit(v, one, Integer.MAX_VALUE));
        refused(v -> ScriptNumbers.shiftLeft(v, one, 1_000_000_000));
        refused(v -> ScriptNumbers.shiftRight(v, one, Integer.MIN_VALUE));
        refused(v -> ScriptNumbers.pow(v, BigInteger.TWO, Integer.MAX_VALUE));
        refused(v -> ScriptNumbers.pow(v, BigInteger.TWO.negate(), Integer.MAX_VALUE));
        refused(v -> ScriptNumbers.pow(v, new BigDecimal("0.1"), 999_999_999));
        refused(v -> ScriptNumbers.setScale(v, ten, 1_000_000_000));
        refused(v -> ScriptNumbers.movePointRight(v, ten, 1_000_000_000));
        refused(v -> ScriptNumbers.movePointLeft(v, ten, Integer.MIN_VALUE));
        refused(v -> ScriptNumbers.scaleByPowerOfTen(v, ten, 1_000_000_000));
        refused(v -> ScriptNumbers.divide(v, ten, new BigDecimal("3"), new MathContext(1_000_000_000)));
        refused(v -> ScriptNumbers.divide(v, ten, new BigDecimal("3"), 1_000_000_000, RoundingMode.UP));
        refused(v -> ScriptNumbers.sqrt(v, ten, new MathContext(1_000_000)));
        refused(v -> ScriptNumbers.newBigDecimal(v, "1e1000000000"));
        refused(v -> ScriptNumbers.toBigInteger(v, new BigDecimal(one, Integer.MIN_VALUE)));
        refused(v -> ScriptNumbers.intValue(v, new BigDecimal(one, Integer.MIN_VALUE)));
    }

    @Test
    void aPowerOfOneOrZeroHasNoLimit() {
        for (int base : new int[]{0, 1, -1}) {
            assertThat(ScriptNumbers.pow(values(), BigInteger.valueOf(base), Integer.MAX_VALUE)).isEqualTo(BigInteger.valueOf(base));
        }
    }

    @Test
    void smallNumbersAreCheap() {
        Values values = values();
        ScriptNumbers.multiply(values, new BigDecimal("19.99"), new BigDecimal("3"));
        assertThat(values.meter.steps()).isEqualTo(1);
        ScriptNumbers.add(values, new BigDecimal("59.97"), new BigDecimal("4.95"));
        assertThat(values.meter.steps()).isEqualTo(2);
    }

    @Test
    void longTextsAreNoNumbers() {
        assertThatThrownBy(() -> ScriptNumbers.newBigInteger(values(), "1".repeat(100_000))).isInstanceOf(NumberFormatException.class).hasMessage("The text is too long for a number");
        assertThatThrownBy(() -> ScriptNumbers.doubleParseDouble(values(), "1".repeat(100_000))).isInstanceOf(NumberFormatException.class);
        assertThatThrownBy(() -> ScriptNumbers.integerParseInt(values(), "0".repeat(100_000))).isInstanceOf(NumberFormatException.class);
    }

    @Test
    void numbersOfTheHostAreNotCalled() {
        BigDecimal host = new HostDecimal();
        assertThatCode(() -> ScriptNumbers.add(values(), BigDecimal.ONE, BigDecimal.ONE)).doesNotThrowAnyException();
        assertThatThrownBy(() -> ScriptNumbers.add(values(), host, BigDecimal.ONE)).isNotInstanceOf(AssertionError.class);
        assertThatThrownBy(() -> ScriptNumbers.add(values(), BigDecimal.ONE, host)).isNotInstanceOf(AssertionError.class);
        assertThatThrownBy(() -> ScriptNumbers.intValue(values(), host)).isNotInstanceOf(AssertionError.class);
        assertThatThrownBy(() -> ScriptNumbers.integerParseInt(values(), new StringBuilder("12"), 0, 2, 10)).as("could change in between").isInstanceOf(RuntimeException.class);
    }

    /** Before Java 25, the last digit is sometimes wrong. So there it is asked for many more, which are rounded here. */
    private static BigDecimal root(BigDecimal number, MathContext context) {
        if (Runtime.version().feature() >= 25 || context.getPrecision() == 0) {return number.sqrt(context);}
        return number.sqrt(new MathContext(context.getPrecision() + 80, RoundingMode.DOWN)).round(context);
    }

    @Test
    void rootsAreAsInJava() {
        Random random = new Random(1);
        for (int i = 0; i < 6_000; i++) {
            BigInteger root   = new BigInteger(random.nextInt(i % 10 == 0 ? 600 : 90), random);
            BigInteger number = root.multiply(root).add(BigInteger.valueOf(random.nextInt(3) - 1)).max(BigInteger.ZERO);
            assertThat(ScriptNumbers.sqrt(values(), number)).isEqualTo(number.sqrt());
            int         zeros     = random.nextInt(4) == 0 ? random.nextInt(20) : 0;
            BigDecimal  decimal   = new BigDecimal(number.multiply(BigInteger.TEN.pow(zeros)), random.nextInt(60) - 20);
            int         precision = random.nextInt(8) == 0 ? 0 : 1 + random.nextInt(random.nextBoolean() ? 5 : 60);
            MathContext context   = precision == 0 ? MathContext.UNLIMITED : new MathContext(precision, RoundingMode.values()[random.nextInt(8)]);
            Object      java;
            Object      ours;
            try {java = root(decimal, context);} catch (ArithmeticException e) {java = ArithmeticException.class;}
            try {ours = ScriptNumbers.sqrt(values(), decimal, context);} catch (ArithmeticException e) {ours = ArithmeticException.class;}
            if (ours instanceof BigDecimal result && java instanceof BigDecimal expected && Runtime.version().feature() < 25) {
                assertThat(result).as(decimal + " " + context).isEqualByComparingTo(expected);
            } else {
                assertThat(ours).as(decimal + " " + context).isEqualTo(java);
            }
        }
    }

    @Test
    void largeRoots() {
        BigInteger root = BigInteger.TEN.pow(499).subtract(BigInteger.ONE);
        assertThat(ScriptNumbers.sqrt(values(), root.multiply(root))).isEqualTo(root);
        assertThat(ScriptNumbers.sqrt(values(), root.multiply(root).subtract(BigInteger.ONE))).isEqualTo(root.subtract(BigInteger.ONE));
        assertThat(ScriptNumbers.sqrt(values(), new BigDecimal(4), new MathContext(1000))).isEqualTo(new BigDecimal(2));
    }

    @Test
    void whatFitsAfterRoundingIsAllowed() {
        assertThat(ScriptNumbers.newBigDecimal(values(), "123456789E-10005", new MathContext(2))).isEqualTo(new BigDecimal("1.2E-9997"));
        assertThat(ScriptNumbers.movePointRight(values(), BigDecimal.ZERO, 20_000)).isEqualTo(BigDecimal.ZERO);
        Values small = ValuesTest.values(Limits.DEFAULT.withNumbers(40, 100, 100));
        assertThat(ScriptNumbers.newBigDecimal(small, 0.1, MathContext.DECIMAL128)).isEqualTo(new BigDecimal(0.1, MathContext.DECIMAL128));
    }

    @Test
    void largeWorkIsRefusedBeforeItIsDone() {
        Values values = ValuesTest.values(Limits.DEFAULT.withNumbers(50_000, 50_000, 50_000));
        com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long   start  = threads.getCurrentThreadAllocatedBytes();
        MeterTest.assertOver(LimitReached.Limit.STEPS, () -> ScriptNumbers.divide(values, BigDecimal.ONE, new BigDecimal(2), new MathContext(50_000)));
        assertThat(threads.getCurrentThreadAllocatedBytes() - start).as("it would be 500 MB before Java 25").isLessThan(20_000_000L);
    }
}
