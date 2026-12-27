package org.mvel3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MvelRuntime {

    public static Map<String, Type<?>> getTypeMap(Map<String, ?> vars) {
        Map<String, Type<?>> types = new HashMap<>();

        for (Map.Entry<String, ?> o : vars.entrySet()) {
            Class<?> rawType  = o.getValue() != null ? org.mvel3.util.ClassUtils.publicType(o.getValue().getClass()) : Object.class;
            String   generics = o.getValue() != null ? inferGenerics(o.getValue(), rawType) : "";
            types.put(o.getKey(), Type.type(rawType, generics));
        }

        return types;
    }

    /** The value of a list literal that a for loop goes through, whose variable needs the type of the elements. */
    @SafeVarargs
    public static <T> java.util.ArrayList<T> typedListOf(T... elements) {
        return new java.util.ArrayList<>(java.util.Arrays.asList(elements));
    }

    /** As {@link #typedListOf}, for one element, which can be null or an array. */
    public static <T> java.util.ArrayList<T> typedListOfOne(T element) {
        java.util.ArrayList<T> list = new java.util.ArrayList<>();
        list.add(element);
        return list;
    }

    /** The value of any other list literal. It fits every type of list. */
    @SuppressWarnings("rawtypes")
    public static java.util.ArrayList listOf(Object... elements) {
        return typedListOf(elements);
    }

    /** As {@link #listOf}, for one element, which can be null or an array. */
    @SuppressWarnings("rawtypes")
    public static java.util.ArrayList listOfOne(Object element) {
        return typedListOfOne(element);
    }

    /** The value of a map literal: it can be changed, holds null and keeps the order, as a list literal does. */
    @SafeVarargs
    public static <K, V> Map<K, V> mapOf(Map.Entry<? extends K, ? extends V>... entries) {
        Map<K, V> map = new java.util.LinkedHashMap<>();
        for (Map.Entry<? extends K, ? extends V> entry : entries) {
            map.put(entry.getKey(), entry.getValue());
        }
        return map;
    }

    public static <K, V> Map.Entry<K, V> entry(K key, V value) {
        return new java.util.AbstractMap.SimpleEntry<>(key, value);
    }

    /** What <code>throw value;</code> throws: the value itself, or an exception with its text if it is not one. */
    public static RuntimeException toThrow(Object value) {
        if (value instanceof Throwable t) {
            throw MvelRuntime.<RuntimeException>unchecked(t);
        }
        if (value == null) {
            throw new NullPointerException("Cannot throw null");
        }
        return new RuntimeException(String.valueOf(value));
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException unchecked(Throwable t) throws T {
        throw (T) t;
    }

    /** <code>left op right</code> for an order operator. The result is false if either value is null. */
    public static boolean relational(Object left, String op, Object right) {
        return org.mvel3.interpreter.ArithmeticOps.relational(left, op, right);
    }

    /** <code>left == right</code> for numbers of any type, characters, booleans and strings. Null equals only null. */
    public static boolean equal(Object left, Object right) {
        return org.mvel3.interpreter.ArithmeticOps.equal(left, right);
    }

    /** <code>value in container</code> for a range or a collection. */
    public static boolean in(Object value, Object container) {
        if (container instanceof org.mvel3.units.Range<?> range) {
            @SuppressWarnings({"unchecked", "rawtypes"})
            boolean result = ((org.mvel3.units.Range) range).contains((Comparable) value);
            return result;
        }
        if (container instanceof java.util.Collection<?> collection) {
            return collection.contains(value);
        }
        throw new IllegalArgumentException("Unsupported 'in' target: "
                                           + (container == null ? "null" : container.getClass().getName()));
    }

    private static String inferGenerics(Object value, Class<?> rawType) {
        if (value instanceof java.util.Collection<?> col && !col.isEmpty()) {
            Object first = col.iterator().next();
            if (first != null) {
                Class<?> elementType = org.mvel3.util.ClassUtils.publicType(first.getClass());
                return "<" + elementType.getCanonicalName() + ">";
            }
        }
        if (value instanceof java.util.Map<?, ?> map && !map.isEmpty()) {
            Class<?> keyType = null;
            Class<?> valType = null;
            for (java.util.Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    return "";
                }
                Class<?> k = org.mvel3.util.ClassUtils.publicType(entry.getKey().getClass());
                Class<?> v = org.mvel3.util.ClassUtils.publicType(entry.getValue().getClass());
                if (keyType == null) {
                    keyType = k;
                    valType = v;
                } else if (keyType != k || valType != v) {
                    return "";
                }
            }
            if (keyType != null) {
                return "<" + keyType.getCanonicalName() + ", " + valType.getCanonicalName() + ">";
            }
        }
        return "";
    }

    @SuppressWarnings("unchecked")
    public static <T> T putMap(Map map, String key, T v) {
        map.put(key, v);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static int postIncrementMap(Map map, String key, int v) {
        map.put(key, v + 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static long postIncrementMap(Map map, String key, long v) {
        map.put(key, v + 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static int postDecrementMap(Map map, String key, int v) {
        map.put(key, v - 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static long postDecrementMap(Map map, String key, long v) {
        map.put(key, v - 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static double postIncrementMap(Map map, String key, double v) {
        map.put(key, v + 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static double postDecrementMap(Map map, String key, double v) {
        map.put(key, v - 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static float postIncrementMap(Map map, String key, float v) {
        map.put(key, v + 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static float postDecrementMap(Map map, String key, float v) {
        map.put(key, v - 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static int postIncrementList(List list, int index, int v) {
        list.set(index, v + 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static long postIncrementList(List list, int index, long v) {
        list.set(index, v + 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static int postDecrementList(List list, int index, int v) {
        list.set(index, v - 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static long postDecrementList(List list, int index, long v) {
        list.set(index, v - 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static double postIncrementList(List list, int index, double v) {
        list.set(index, v + 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static double postDecrementList(List list, int index, double v) {
        list.set(index, v - 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static float postIncrementList(List list, int index, float v) {
        list.set(index, v + 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static float postDecrementList(List list, int index, float v) {
        list.set(index, v - 1);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static <T> T setList(List list, int index, T v) {
        list.set(index, v);
        return v;
    }

    static boolean containsBlockSemicolon(String expr) {
        String trimmed = expr.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            return true;
        }
        boolean inString   = false;
        char    quote      = 0;
        int     parenDepth = 0;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                    continue;
                }
                if (c == quote) {inString = false;}
            } else {
                if (c == '"' || c == '\'') {
                    inString = true;
                    quote    = c;
                } else if (c == '(') {
                    parenDepth++;
                } else if (c == ')') {
                    parenDepth--;
                } else if (c == ';' && parenDepth == 0) {
                    return true;
                }
            }
        }
        return false;
    }
}
