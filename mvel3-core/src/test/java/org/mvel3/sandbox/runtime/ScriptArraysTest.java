package org.mvel3.sandbox.runtime;

import org.mvel3.sandbox.Charge;
import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mvel3.sandbox.runtime.MeterTest.assertOver;

class ScriptArraysTest {

    private static final Comparator<Object> BY_TEXT = Made.comparator((l, r) -> String.valueOf(l).compareTo(String.valueOf(r)));

    private final Values values = ValuesTest.values(LikeJava.MANY);

    /** Those that have a replacement. */
    private static List<Method> methods() throws Exception {
        List<Method> result = new ArrayList<>();
        for (Method ours : ScriptArrays.class.getDeclaredMethods()) {
            if (!ours.getName().startsWith("arrays")) {continue;}
            Class<?>[] types = Arrays.copyOfRange(ours.getParameterTypes(), 1, ours.getParameterCount());
            result.add(Arrays.class.getMethod(Character.toLowerCase(ours.getName().charAt(6)) + ours.getName().substring(7), types));
        }
        return result;
    }

    private static Object element(Class<?> type, Random random) {
        int n = random.nextInt(4);
        if (type == boolean.class) {return n % 2 == 0;}
        if (type == byte.class) {return new Object[] {(byte) 0, Byte.MIN_VALUE, Byte.MAX_VALUE, (byte) random.nextInt()}[n];}
        if (type == short.class) {return new Object[] {(short) 0, Short.MIN_VALUE, Short.MAX_VALUE, (short) random.nextInt()}[n];}
        if (type == char.class) {return new Object[] {'a', '\0', '\uffff', (char) random.nextInt()}[n];}
        if (type == int.class) {return new Object[] {0, Integer.MIN_VALUE, Integer.MAX_VALUE, random.nextInt()}[n];}
        if (type == long.class) {return new Object[] {0L, Long.MIN_VALUE, Long.MAX_VALUE, random.nextLong()}[n];}
        if (type == float.class) {return new Object[] {0f, -0f, Float.NaN, random.nextFloat()}[n];}
        if (type == double.class) {return new Object[] {0d, -0d, Double.NaN, random.nextDouble()}[n];}
        return LikeJava.POOL[random.nextInt(LikeJava.POOL.length)];
    }

    private static Object array(Class<?> type, Random random) {
        if (random.nextInt(20) == 0) {return null;}
        int      length = random.nextInt(random.nextInt(10) == 0 ? 3000 : 6);
        Class<?> each   = type == Object.class && random.nextBoolean() ? Integer.class : type; // so that some can be sorted
        Object   result = Array.newInstance(each, length);
        for (int i = 0; i < length; i++) {Array.set(result, i, element(each == Integer.class ? int.class : each, random));}
        return result;
    }

    private static Object copy(Object value) {
        if (value == null || !value.getClass().isArray()) {return value;}
        Object result = Array.newInstance(value.getClass().getComponentType(), Array.getLength(value));
        System.arraycopy(value, 0, result, 0, Array.getLength(value));
        return result;
    }

    private static Object call(Method method, Object[] arguments) throws Exception {
        try {
            return method.invoke(null, arguments);
        } catch (InvocationTargetException e) {
            return LikeJava.kind(e.getCause().getClass());
        }
    }

    @Test
    void eachBehavesAsInJava() throws Exception {
        int count = 0;
        for (Method java : methods()) {
            Method ours = Guards.of(java, Charge.ELEMENTS).replacement();
            for (int seed = 0; seed < LikeJava.SEEDS; seed++) {
                Random   random    = new Random(seed);
                Object[] arguments = new Object[java.getParameterCount()];
                Object   first     = null;
                for (int i = 0; i < arguments.length; i++) {
                    Class<?> type = java.getParameterTypes()[i];
                    if (type.isArray()) {
                        arguments[i] = first != null && random.nextBoolean() ? random.nextBoolean() ? first : copy(first) : array(type.getComponentType(), random);
                        first        = arguments[i];
                    } else if (type == Comparator.class) {
                        arguments[i] = random.nextInt(10) == 0 ? null : BY_TEXT;
                    } else if (type == int.class && !(java.getName().equals("fill") && i == arguments.length - 1)) {
                        arguments[i] = random.nextInt(50) == 0 ? -1 : random.nextInt(first == null || random.nextInt(5) == 0 ? 7 : Array.getLength(first) + 1);
                    } else {
                        arguments[i] = element(type, random);
                    }
                }
                Object[] expected = arguments.clone();
                for (int i = 0; i < expected.length; i++) {expected[i] = copy(arguments[i]);}
                Object[] all = new Object[arguments.length + 1];
                all[0] = values;
                System.arraycopy(arguments, 0, all, 1, arguments.length);
                Object result = call(java, expected);
                assertThat(call(ours, all)).as("%s %s", java, seed).isEqualTo(result);
                if (!(result instanceof Class && java.getName().equals("sort"))) {assertThat(arguments).as("%s %s", java, seed).isEqualTo(expected);} // Java leaves it half sorted
            }
            count++;
        }
        assertThat(count).isEqualTo(8 * 8 + 7 * 2 + 14);
    }

    @Test
    void aCopyIsChargedBeforeItIsMade() {
        Values own = ValuesTest.values(Limits.DEFAULT);
        assertOver(Limit.MEMORY, () -> ScriptArrays.arraysCopyOf(own, new int[1], Integer.MAX_VALUE));
        assertOver(Limit.MEMORY, () -> ScriptArrays.arraysCopyOfRange(ValuesTest.values(Limits.DEFAULT), new Object[1], 0, 2_000_000_000));
        assertOver(Limit.MEMORY, () -> ScriptArrays.arraysToString(ValuesTest.values(Limits.DEFAULT), new double[200_000]));
        assertOver(Limit.STEPS, () -> ScriptArrays.arraysSort(ValuesTest.values(Limits.DEFAULT.withSteps(100)), new int[1000]));
        assertThatThrownBy(() -> ScriptArrays.arraysCopyOf(values, new int[1], -1)).isInstanceOf(NegativeArraySizeException.class);
    }

    /** The JDK has a table of 256 kB for them, but only if there are many. */
    @Test
    void sortingAFewCharactersIsCheap() {
        Values own = ValuesTest.values(Limits.DEFAULT);
        for (int i = 0; i < 1_000; i++) {ScriptArrays.arraysSort(own, "listen".toCharArray());}
        assertOver(Limit.MEMORY, () -> ScriptArrays.arraysSort(ValuesTest.values(Limits.DEFAULT.withAllocatedBytes(200_000)), new char[1_751]));
        // the JDK also takes the table for a few hundred that are chosen to be divided badly
        assertOver(Limit.MEMORY, () -> ScriptArrays.arraysSort(ValuesTest.values(Limits.DEFAULT.withAllocatedBytes(200_000)), new short[172]));
        assertOver(Limit.MEMORY, () -> ScriptArrays.arraysSort(ValuesTest.values(Limits.DEFAULT.withAllocatedBytes(1_000)), new byte[65]));
    }

    @Test
    void whatIsAskedFirst() {
        Object[] array = {1};
        Comparator<Object> never = Made.comparator((l, r) -> {
            throw new AssertionError("asked");
        });
        assertThat(ScriptArrays.arraysEquals(values, array, array, never)).as("the same array").isTrue();
        assertThatThrownBy(() -> ScriptArrays.arraysSort(values, array, -1, -2)).isInstanceOf(IllegalArgumentException.class).isNotInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> ScriptArrays.arraysSort(values, array, -1, 1)).isInstanceOf(ArrayIndexOutOfBoundsException.class);
    }

    @Test
    void aComparatorCannotDisturbSorting() {
        Integer[] array = {3, 1, 2};
        ScriptArrays.arraysSort(values, array, Made.comparator((l, r) -> {
            Arrays.fill(array, 7);
            return l - r;
        }));
        assertThat(array).containsExactly(1, 2, 3);
        assertThatThrownBy(() -> ScriptArrays.arraysSort(values, array, Made.comparator((l, r) -> {
            throw new IllegalStateException();
        }))).isInstanceOf(IllegalStateException.class);
        assertThat(array).containsExactly(1, 2, 3);
    }

    /** Neither a comparator nor an element of the host is called. */
    @Test
    void nothingOfTheHostIsCalled() {
        class Host implements Comparable<Host> {
            @Override
            public int compareTo(Host other) {
                throw new AssertionError("called");
            }

            @Override
            public boolean equals(Object other) {
                throw new AssertionError("called");
            }

            @Override
            public int hashCode() {
                throw new AssertionError("called");
            }

            @Override
            public String toString() {
                throw new AssertionError("called");
            }
        }
        Host[] array = {new Host(), new Host()};
        Host[] other = {new Host(), new Host()};
        Comparator<Object> order = (l, r) -> {
            throw new AssertionError("called");
        };
        List<Runnable> calls = List.of(() -> ScriptArrays.arraysSort(values, array), () -> ScriptArrays.arraysSort(values, array, 0, 2), () -> ScriptArrays.arraysSort(values, array, order), () -> ScriptArrays.arraysSort(values, array, 0, 2, order),
                                       () -> ScriptArrays.arraysEquals(values, array, other), () -> ScriptArrays.arraysEquals(values, array, 0, 2, other, 0, 2), () -> ScriptArrays.arraysEquals(values, array, other, order),
                                       () -> ScriptArrays.arraysEquals(values, array, 0, 2, other, 0, 2, order), () -> ScriptArrays.arraysHashCode(values, array), () -> ScriptArrays.arraysToString(values, array));
        for (Runnable call : calls) {
            assertThatThrownBy(call::run).isInstanceOf(SecurityException.class);
        }
    }
}
