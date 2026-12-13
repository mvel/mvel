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
