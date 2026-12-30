package org.mvel3.sandbox.runtime;

import java.util.Arrays;
import java.util.Comparator;

/**
 * What is called for the members of {@link Arrays}, except {@code asList}. The array of a script is one of Java, whose length never changes. So what a function does to it meanwhile is seen or not, but breaks nothing.
 *
 * <p>For arrays of numbers the JDK does the work, once it is charged. Elements of an {@code Object[]} are asked through {@link Values}.
 */
public final class ScriptArrays {

    /**
     * Sorting many of them takes a table with an {@code int} for each possible value. The JDK does so from 1,751 on, but also if it has divided the array badly 64 times, for which somebody has to choose the
     * elements, and which takes at least 172. For bytes it is from 65 on.
     */
    private static final int ALL_OF_TWO_BYTES = 32 + (4 << 16);
    private static final int ALL_BYTES        = 32 + (4 << 8);

    private ScriptArrays() {}

    /** The length of a part, or 0 if there is no such part, so that the exception of Java follows. */
    private static int span(int length, int from, int to) {
        return from < 0 || to > length || from > to ? 0 : to - from;
    }

    private static void go(Values values, long elements) {
        values.meter.steps(1 + (elements >> 6));
    }

    private static void sorting(Values values, int elements, int bytes) {
        values.meter.steps(1 + (long) elements);
        values.meter.memory(48 + 2L * bytes * elements + (bytes == 2 && elements > 170 ? ALL_OF_TWO_BYTES : bytes == 1 && elements > 50 ? ALL_BYTES : 0));
    }

    /** An array that is about to be made. One with a length that Java refuses costs nothing. */
    private static void make(Values values, long length, int bytes) {
        long made = length < 0 || length > Integer.MAX_VALUE ? 0 : length;
        values.meter.memory(48 + bytes * made);
        go(values, made);
    }

    private static void print(Values values, int length, int bytes) {
        values.meter.steps(1 + 3L * length);
        values.meter.memory(180 + (long) bytes * length);
    }

    // long[]

    public static void arraysSort(Values values, long[] array) {
        sorting(values, array.length, 8);
        Arrays.sort(array);
    }

    public static void arraysSort(Values values, long[] array, int from, int to) {
        sorting(values, span(array.length, from, to), 8);
        Arrays.sort(array, from, to);
    }

    public static void arraysFill(Values values, long[] array, long element) {
        go(values, array.length);
        Arrays.fill(array, element);
    }

    public static void arraysFill(Values values, long[] array, int from, int to, long element) {
        go(values, span(array.length, from, to));
        Arrays.fill(array, from, to, element);
    }

    public static long[] arraysCopyOf(Values values, long[] array, int length) {
        make(values, length, 8);
        return Arrays.copyOf(array, length);
    }

    public static long[] arraysCopyOfRange(Values values, long[] array, int from, int to) {
        make(values, (long) to - from, 8);
        return Arrays.copyOfRange(array, from, to);
    }

    public static boolean arraysEquals(Values values, long[] left, long[] right) {
        go(values, left == null || right == null ? 0 : Math.min(left.length, right.length));
        return Arrays.equals(left, right);
    }

    public static boolean arraysEquals(Values values, long[] left, int leftFrom, int leftTo, long[] right, int rightFrom, int rightTo) {
        go(values, right == null ? 0 : Math.min(span(left.length, leftFrom, leftTo), span(right.length, rightFrom, rightTo)));
        return Arrays.equals(left, leftFrom, leftTo, right, rightFrom, rightTo);
    }

    public static int arraysHashCode(Values values, long[] array) {
        go(values, array == null ? 0 : array.length);
        return Arrays.hashCode(array);
    }

    public static String arraysToString(Values values, long[] array) {
        print(values, array == null ? 0 : array.length, 110);
        return Arrays.toString(array);
    }

    // int[]

    public static void arraysSort(Values values, int[] array) {
        sorting(values, array.length, 4);
        Arrays.sort(array);
    }

    public static void arraysSort(Values values, int[] array, int from, int to) {
        sorting(values, span(array.length, from, to), 4);
        Arrays.sort(array, from, to);
    }

    public static void arraysFill(Values values, int[] array, int element) {
        go(values, array.length);
        Arrays.fill(array, element);
    }

    public static void arraysFill(Values values, int[] array, int from, int to, int element) {
        go(values, span(array.length, from, to));
        Arrays.fill(array, from, to, element);
    }

    public static int[] arraysCopyOf(Values values, int[] array, int length) {
        make(values, length, 4);
        return Arrays.copyOf(array, length);
    }

    public static int[] arraysCopyOfRange(Values values, int[] array, int from, int to) {
        make(values, (long) to - from, 4);
        return Arrays.copyOfRange(array, from, to);
    }

    public static boolean arraysEquals(Values values, int[] left, int[] right) {
        go(values, left == null || right == null ? 0 : Math.min(left.length, right.length));
        return Arrays.equals(left, right);
    }

    public static boolean arraysEquals(Values values, int[] left, int leftFrom, int leftTo, int[] right, int rightFrom, int rightTo) {
        go(values, right == null ? 0 : Math.min(span(left.length, leftFrom, leftTo), span(right.length, rightFrom, rightTo)));
        return Arrays.equals(left, leftFrom, leftTo, right, rightFrom, rightTo);
    }

    public static int arraysHashCode(Values values, int[] array) {
        go(values, array == null ? 0 : array.length);
        return Arrays.hashCode(array);
    }

    public static String arraysToString(Values values, int[] array) {
        print(values, array == null ? 0 : array.length, 64);
        return Arrays.toString(array);
    }

    // short[]

    public static void arraysSort(Values values, short[] array) {
        sorting(values, array.length, 2);
        Arrays.sort(array);
    }

    public static void arraysSort(Values values, short[] array, int from, int to) {
        sorting(values, span(array.length, from, to), 2);
        Arrays.sort(array, from, to);
    }

    public static void arraysFill(Values values, short[] array, short element) {
        go(values, array.length);
        Arrays.fill(array, element);
    }

    public static void arraysFill(Values values, short[] array, int from, int to, short element) {
        go(values, span(array.length, from, to));
        Arrays.fill(array, from, to, element);
    }

    public static short[] arraysCopyOf(Values values, short[] array, int length) {
        make(values, length, 2);
        return Arrays.copyOf(array, length);
    }

    public static short[] arraysCopyOfRange(Values values, short[] array, int from, int to) {
        make(values, (long) to - from, 2);
        return Arrays.copyOfRange(array, from, to);
    }

    public static boolean arraysEquals(Values values, short[] left, short[] right) {
        go(values, left == null || right == null ? 0 : Math.min(left.length, right.length));
        return Arrays.equals(left, right);
    }

    public static boolean arraysEquals(Values values, short[] left, int leftFrom, int leftTo, short[] right, int rightFrom, int rightTo) {
        go(values, right == null ? 0 : Math.min(span(left.length, leftFrom, leftTo), span(right.length, rightFrom, rightTo)));
        return Arrays.equals(left, leftFrom, leftTo, right, rightFrom, rightTo);
    }

    public static int arraysHashCode(Values values, short[] array) {
        go(values, array == null ? 0 : array.length);
        return Arrays.hashCode(array);
    }

    public static String arraysToString(Values values, short[] array) {
        print(values, array == null ? 0 : array.length, 44);
        return Arrays.toString(array);
    }

    // char[]

    public static void arraysSort(Values values, char[] array) {
        sorting(values, array.length, 2);
        Arrays.sort(array);
    }

    public static void arraysSort(Values values, char[] array, int from, int to) {
        sorting(values, span(array.length, from, to), 2);
        Arrays.sort(array, from, to);
    }

    public static void arraysFill(Values values, char[] array, char element) {
        go(values, array.length);
        Arrays.fill(array, element);
    }

    public static void arraysFill(Values values, char[] array, int from, int to, char element) {
        go(values, span(array.length, from, to));
        Arrays.fill(array, from, to, element);
    }

    public static char[] arraysCopyOf(Values values, char[] array, int length) {
        make(values, length, 2);
        return Arrays.copyOf(array, length);
    }

    public static char[] arraysCopyOfRange(Values values, char[] array, int from, int to) {
        make(values, (long) to - from, 2);
        return Arrays.copyOfRange(array, from, to);
    }

    public static boolean arraysEquals(Values values, char[] left, char[] right) {
        go(values, left == null || right == null ? 0 : Math.min(left.length, right.length));
        return Arrays.equals(left, right);
    }

    public static boolean arraysEquals(Values values, char[] left, int leftFrom, int leftTo, char[] right, int rightFrom, int rightTo) {
        go(values, right == null ? 0 : Math.min(span(left.length, leftFrom, leftTo), span(right.length, rightFrom, rightTo)));
        return Arrays.equals(left, leftFrom, leftTo, right, rightFrom, rightTo);
    }

    public static int arraysHashCode(Values values, char[] array) {
        go(values, array == null ? 0 : array.length);
        return Arrays.hashCode(array);
    }

    public static String arraysToString(Values values, char[] array) {
        print(values, array == null ? 0 : array.length, 32);
        return Arrays.toString(array);
    }

    // byte[]

    public static void arraysSort(Values values, byte[] array) {
        sorting(values, array.length, 1);
        Arrays.sort(array);
    }

    public static void arraysSort(Values values, byte[] array, int from, int to) {
        sorting(values, span(array.length, from, to), 1);
        Arrays.sort(array, from, to);
    }

    public static void arraysFill(Values values, byte[] array, byte element) {
        go(values, array.length);
        Arrays.fill(array, element);
    }

    public static void arraysFill(Values values, byte[] array, int from, int to, byte element) {
        go(values, span(array.length, from, to));
        Arrays.fill(array, from, to, element);
    }

    public static byte[] arraysCopyOf(Values values, byte[] array, int length) {
        make(values, length, 1);
        return Arrays.copyOf(array, length);
    }

    public static byte[] arraysCopyOfRange(Values values, byte[] array, int from, int to) {
        make(values, (long) to - from, 1);
        return Arrays.copyOfRange(array, from, to);
    }

    public static boolean arraysEquals(Values values, byte[] left, byte[] right) {
        go(values, left == null || right == null ? 0 : Math.min(left.length, right.length));
        return Arrays.equals(left, right);
    }

    public static boolean arraysEquals(Values values, byte[] left, int leftFrom, int leftTo, byte[] right, int rightFrom, int rightTo) {
        go(values, right == null ? 0 : Math.min(span(left.length, leftFrom, leftTo), span(right.length, rightFrom, rightTo)));
        return Arrays.equals(left, leftFrom, leftTo, right, rightFrom, rightTo);
    }

    public static int arraysHashCode(Values values, byte[] array) {
        go(values, array == null ? 0 : array.length);
        return Arrays.hashCode(array);
    }

    public static String arraysToString(Values values, byte[] array) {
        print(values, array == null ? 0 : array.length, 36);
        return Arrays.toString(array);
    }

    // boolean[]

    public static void arraysFill(Values values, boolean[] array, boolean element) {
        go(values, array.length);
        Arrays.fill(array, element);
    }

    public static void arraysFill(Values values, boolean[] array, int from, int to, boolean element) {
        go(values, span(array.length, from, to));
        Arrays.fill(array, from, to, element);
    }

    public static boolean[] arraysCopyOf(Values values, boolean[] array, int length) {
        make(values, length, 1);
        return Arrays.copyOf(array, length);
    }

    public static boolean[] arraysCopyOfRange(Values values, boolean[] array, int from, int to) {
        make(values, (long) to - from, 1);
        return Arrays.copyOfRange(array, from, to);
    }

    public static boolean arraysEquals(Values values, boolean[] left, boolean[] right) {
        go(values, left == null || right == null ? 0 : Math.min(left.length, right.length));
        return Arrays.equals(left, right);
    }

    public static boolean arraysEquals(Values values, boolean[] left, int leftFrom, int leftTo, boolean[] right, int rightFrom, int rightTo) {
        go(values, right == null ? 0 : Math.min(span(left.length, leftFrom, leftTo), span(right.length, rightFrom, rightTo)));
        return Arrays.equals(left, leftFrom, leftTo, right, rightFrom, rightTo);
    }

    public static int arraysHashCode(Values values, boolean[] array) {
        go(values, array == null ? 0 : array.length);
        return Arrays.hashCode(array);
    }

    public static String arraysToString(Values values, boolean[] array) {
        print(values, array == null ? 0 : array.length, 36);
        return Arrays.toString(array);
    }

    // double[]

    public static void arraysSort(Values values, double[] array) {
        sorting(values, array.length, 8);
        Arrays.sort(array);
    }

    public static void arraysSort(Values values, double[] array, int from, int to) {
        sorting(values, span(array.length, from, to), 8);
        Arrays.sort(array, from, to);
    }

    public static void arraysFill(Values values, double[] array, double element) {
        go(values, array.length);
        Arrays.fill(array, element);
    }

    public static void arraysFill(Values values, double[] array, int from, int to, double element) {
        go(values, span(array.length, from, to));
        Arrays.fill(array, from, to, element);
    }

    public static double[] arraysCopyOf(Values values, double[] array, int length) {
        make(values, length, 8);
        return Arrays.copyOf(array, length);
    }

    public static double[] arraysCopyOfRange(Values values, double[] array, int from, int to) {
        make(values, (long) to - from, 8);
        return Arrays.copyOfRange(array, from, to);
    }

    public static boolean arraysEquals(Values values, double[] left, double[] right) {
        go(values, left == null || right == null ? 0 : Math.min(left.length, right.length));
        return Arrays.equals(left, right);
    }

    public static boolean arraysEquals(Values values, double[] left, int leftFrom, int leftTo, double[] right, int rightFrom, int rightTo) {
        go(values, right == null ? 0 : Math.min(span(left.length, leftFrom, leftTo), span(right.length, rightFrom, rightTo)));
        return Arrays.equals(left, leftFrom, leftTo, right, rightFrom, rightTo);
    }

    public static int arraysHashCode(Values values, double[] array) {
        go(values, array == null ? 0 : array.length);
        return Arrays.hashCode(array);
    }

    public static String arraysToString(Values values, double[] array) {
        print(values, array == null ? 0 : array.length, 520);
        return Arrays.toString(array);
    }

    // float[]

    public static void arraysSort(Values values, float[] array) {
        sorting(values, array.length, 4);
        Arrays.sort(array);
    }

    public static void arraysSort(Values values, float[] array, int from, int to) {
        sorting(values, span(array.length, from, to), 4);
        Arrays.sort(array, from, to);
    }

    public static void arraysFill(Values values, float[] array, float element) {
        go(values, array.length);
        Arrays.fill(array, element);
    }

    public static void arraysFill(Values values, float[] array, int from, int to, float element) {
        go(values, span(array.length, from, to));
        Arrays.fill(array, from, to, element);
    }

    public static float[] arraysCopyOf(Values values, float[] array, int length) {
        make(values, length, 4);
        return Arrays.copyOf(array, length);
    }

    public static float[] arraysCopyOfRange(Values values, float[] array, int from, int to) {
        make(values, (long) to - from, 4);
        return Arrays.copyOfRange(array, from, to);
    }

    public static boolean arraysEquals(Values values, float[] left, float[] right) {
        go(values, left == null || right == null ? 0 : Math.min(left.length, right.length));
        return Arrays.equals(left, right);
    }

    public static boolean arraysEquals(Values values, float[] left, int leftFrom, int leftTo, float[] right, int rightFrom, int rightTo) {
        go(values, right == null ? 0 : Math.min(span(left.length, leftFrom, leftTo), span(right.length, rightFrom, rightTo)));
        return Arrays.equals(left, leftFrom, leftTo, right, rightFrom, rightTo);
    }

    public static int arraysHashCode(Values values, float[] array) {
        go(values, array == null ? 0 : array.length);
        return Arrays.hashCode(array);
    }

    public static String arraysToString(Values values, float[] array) {
        print(values, array == null ? 0 : array.length, 420);
        return Arrays.toString(array);
    }

    // Object[]

    public static void arraysSort(Values values, Object[] array) {
        sort(values, array, 0, array.length, null);
    }

    public static void arraysSort(Values values, Object[] array, int from, int to) {
        sort(values, array, from, to, null);
    }

    /** @param order can be null for the natural order */
    public static <T> void arraysSort(Values values, T[] array, Comparator<? super T> order) {
        sort(values, array, 0, array.length, order);
    }

    /** @param order can be null for the natural order */
    public static <T> void arraysSort(Values values, T[] array, int from, int to, Comparator<? super T> order) {
        sort(values, array, from, to, order);
    }

    private static void sort(Values values, Object[] array, int from, int to, Comparator<?> order) {
        checkPart(array.length, from, to);
        if (order != null) {ScriptObjects.function(order);}
        values.meter.step();
        Object[] copy = copy(values, array, from, to);
        ScriptList.sort(values, copy, order);
        values.meter.bulk(copy.length);
        System.arraycopy(copy, 0, array, from, copy.length);
    }

    /** With the exceptions of {@link Arrays}. */
    private static void checkPart(int length, int from, int to) {
        if (from > to) {throw new IllegalArgumentException("fromIndex(" + from + ") > toIndex(" + to + ")");}
        if (from < 0) {throw new ArrayIndexOutOfBoundsException(from);}
        if (to > length) {throw new ArrayIndexOutOfBoundsException(to);}
    }

    private static Object[] copy(Values values, Object[] array, int from, int to) {
        values.meter.object(to - from);
        values.meter.bulk(to - from);
        Object[] copy = new Object[to - from];
        System.arraycopy(array, from, copy, 0, copy.length);
        return copy;
    }

    public static void arraysFill(Values values, Object[] array, Object element) {
        go(values, array.length);
        Arrays.fill(array, element);
    }

    public static void arraysFill(Values values, Object[] array, int from, int to, Object element) {
        go(values, span(array.length, from, to));
        Arrays.fill(array, from, to, element);
    }

    public static <T> T[] arraysCopyOf(Values values, T[] array, int length) {
        make(values, length, 8);
        return Arrays.copyOf(array, length);
    }

    public static <T> T[] arraysCopyOfRange(Values values, T[] array, int from, int to) {
        make(values, (long) to - from, 8);
        return Arrays.copyOfRange(array, from, to);
    }

    public static boolean arraysEquals(Values values, Object[] left, Object[] right) {
        values.meter.step();
        if (left == right) {return true;}
        return left != null && right != null && equalParts(values, left, 0, left.length, right, 0, right.length, null);
    }

    public static boolean arraysEquals(Values values, Object[] left, int leftFrom, int leftTo, Object[] right, int rightFrom, int rightTo) {
        values.meter.step();
        checkPart(left.length, leftFrom, leftTo);
        checkPart(right.length, rightFrom, rightTo);
        return equalParts(values, left, leftFrom, leftTo, right, rightFrom, rightTo, null);
    }

    public static <T> boolean arraysEquals(Values values, T[] left, T[] right, Comparator<? super T> order) {
        values.meter.step();
        ScriptObjects.function(order);
        if (left == right) {return true;}
        return left != null && right != null && equalParts(values, left, 0, left.length, right, 0, right.length, order);
    }

    public static <T> boolean arraysEquals(Values values, T[] left, int leftFrom, int leftTo, T[] right, int rightFrom, int rightTo, Comparator<? super T> order) {
        values.meter.step();
        ScriptObjects.function(order);
        checkPart(left.length, leftFrom, leftTo);
        checkPart(right.length, rightFrom, rightTo);
        return equalParts(values, left, leftFrom, leftTo, right, rightFrom, rightTo, order);
    }

    /** @param order null for {@code equals} */
    private static boolean equalParts(Values values, Object[] left, int leftFrom, int leftTo, Object[] right, int rightFrom, int rightTo, Comparator<?> order) {
        int length = leftTo - leftFrom;
        if (length != rightTo - rightFrom) {return false;}
        Comparator<Object> known = ScriptMap.cast(order);
        for (int i = 0; i < length; i++) {
            Object l = left[leftFrom + i];
            Object r = right[rightFrom + i];
            if (order == null) {
                if (!values.equal(l, r)) {return false;}
            } else {
                values.meter.step();
                if (known.compare(l, r) != 0) {return false;}
            }
        }
        return true;
    }

    public static int arraysHashCode(Values values, Object[] array) {
        return ScriptObjects.objectsHash(values, array);
    }

    /** An array in the array is only named, as in Java. */
    public static String arraysToString(Values values, Object[] array) {
        values.meter.step();
        if (array == null) {return "null";}
        Text   out       = new Text(values.meter);
        String separator = "[";
        for (Object element : array) {
            out.add(separator);
            values.print(element, out);
            separator = ", ";
        }
        return out.add(array.length == 0 ? "[]" : "]").toString();
    }
}
