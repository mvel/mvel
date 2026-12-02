package org.mvel3.interpreter;

import java.lang.reflect.Method;
import java.util.Arrays;

public class MethodInvoker {

    public static Object invoke(Object target, String name, Object[] args) {
        Method method = findMethod(target.getClass(), name, args);
        if (method == null) {
            throw new IllegalArgumentException(
                    "No method '" + name + "' on " + target.getClass().getName()
                            + " with " + args.length + " argument(s)");
        }
        try {
            return method.invoke(target, args);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke " + name + " on " + target.getClass().getName(), e);
        }
    }

    private static Method findMethod(Class<?> clazz, String name, Object[] args) {
        Class<?>[] argTypes = Arrays.stream(args)
                .map(a -> a == null ? Object.class : a.getClass())
                .toArray(Class<?>[]::new);
        for (Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) continue;
            if (m.getParameterCount() != argTypes.length) continue;
            if (isAssignable(m.getParameterTypes(), argTypes)) return m;
        }
        for (Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) continue;
            if (m.getParameterCount() != argTypes.length) continue;
            if (isLooselyAssignable(m.getParameterTypes(), argTypes)) return m;
        }
        return null;
    }

    private static boolean isAssignable(Class<?>[] params, Class<?>[] args) {
        for (int i = 0; i < params.length; i++) {
            if (!boxType(params[i]).isAssignableFrom(boxType(args[i]))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLooselyAssignable(Class<?>[] params, Class<?>[] args) {
        for (int i = 0; i < params.length; i++) {
            Class<?> p = boxType(params[i]);
            Class<?> a = boxType(args[i]);
            if (!p.isAssignableFrom(a) &&
                    !(Number.class.isAssignableFrom(p) && Number.class.isAssignableFrom(a))) {
                return false;
            }
        }
        return true;
    }

    private static Class<?> boxType(Class<?> c) {
        if (c == int.class) return Integer.class;
        if (c == long.class) return Long.class;
        if (c == double.class) return Double.class;
        if (c == float.class) return Float.class;
        if (c == boolean.class) return Boolean.class;
        if (c == char.class) return Character.class;
        if (c == byte.class) return Byte.class;
        if (c == short.class) return Short.class;
        return c;
    }
}
