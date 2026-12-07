package org.mvel3.operators;

import java.util.Map;
import java.util.Set;

public final class Operators {

    private Operators() {}

    public static boolean soundslike(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        String sa = Soundex.soundex(a);
        String sb = Soundex.soundex(b);
        if (sa == null || sb == null) {
            return false;
        }
        return sa.equals(sb);
    }

    public static float strsim(String a, String b) {
        if (a == null || b == null) {
            return a == null && b == null ? 1f : 0f;
        }

        char[] c1 = a.toCharArray();
        char[] c2 = b.toCharArray();

        char[] comp;
        char[] against;

        float same = 0;
        float baselength;

        if (c1.length > c2.length) {
            baselength = c1.length;
            comp       = c1;
            against    = c2;
        } else {
            baselength = c2.length;
            comp       = c2;
            against    = c1;
        }

        int cur = 0;
        while (cur < comp.length && cur < against.length) {
            if (comp[cur] == against[cur]) {
                same++;
            }
            cur++;
        }

        if (baselength == 0) {
            return 1f;
        }
        return same / baselength;
    }

    public static boolean isdef(String varName, Map<?, ?> context) {
        return context != null && context.containsKey(varName);
    }

    private static final Set<Class<?>> WIDENING_TARGETS_BYTE = Set.of(
            Short.class, Integer.class, Long.class, Float.class, Double.class,
            short.class, int.class, long.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_SHORT = Set.of(
            Integer.class, Long.class, Float.class, Double.class,
            int.class, long.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_CHAR = Set.of(
            Integer.class, Long.class, Float.class, Double.class,
            int.class, long.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_INT = Set.of(
            Long.class, Float.class, Double.class,
            long.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_LONG = Set.of(
            Float.class, Double.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_FLOAT = Set.of(
            Double.class, double.class);

    public static boolean convertableTo(Object value, Class<?> type) {
        if (value == null) {
            return false;
        }
        if (type.isInstance(value)) {
            return true;
        }
        Class<?> valueClass = value.getClass();
        if (valueClass == Byte.class) return WIDENING_TARGETS_BYTE.contains(type);
        if (valueClass == Short.class) return WIDENING_TARGETS_SHORT.contains(type);
        if (valueClass == Character.class) return WIDENING_TARGETS_CHAR.contains(type);
        if (valueClass == Integer.class) return WIDENING_TARGETS_INT.contains(type);
        if (valueClass == Long.class) return WIDENING_TARGETS_LONG.contains(type);
        if (valueClass == Float.class) return WIDENING_TARGETS_FLOAT.contains(type);
        return false;
    }
}
