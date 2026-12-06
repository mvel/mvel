package org.mvel3.interpreter;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ReflectivePropertyResolver implements PropertyResolver {

    private static final Map<Class<?>, Map<String, Accessor>> CACHE = new ConcurrentHashMap<>();
    private static final Accessor NO_ACCESSOR = target -> { throw new IllegalStateException(); };

    @Override
    public boolean canResolve(Object target, String name) {
        if (target == null) return false;
        Accessor accessor = findAccessor(target.getClass(), name);
        return accessor != null && accessor != NO_ACCESSOR;
    }

    @Override
    public Object resolve(Object target, String name) {
        Accessor accessor = findAccessor(target.getClass(), name);
        if (accessor == null || accessor == NO_ACCESSOR) {
            throw new IllegalArgumentException(
                    "No property '" + name + "' on " + target.getClass().getName());
        }
        return accessor.get(target);
    }

    private Accessor findAccessor(Class<?> clazz, String name) {
        return CACHE.computeIfAbsent(clazz, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(name, n -> buildAccessor(clazz, n));
    }

    private static Accessor buildAccessor(Class<?> clazz, String name) {
        if ("length".equals(name) && clazz.isArray()) {
            return target -> java.lang.reflect.Array.getLength(target);
        }
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        Method method = findMethod(clazz, "get" + capitalized);
        if (method != null) return new MethodAccessor(method);
        method = findMethod(clazz, "is" + capitalized);
        if (method != null) return new MethodAccessor(method);
        method = findMethod(clazz, name);
        if (method != null) return new MethodAccessor(method);
        try {
            Field field = clazz.getField(name);
            return new FieldAccessor(field);
        } catch (NoSuchFieldException e) {
            return NO_ACCESSOR;
        }
    }

    private static Method findMethod(Class<?> clazz, String name) {
        try {
            return clazz.getMethod(name);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private interface Accessor {
        Object get(Object target);
    }

    private record MethodAccessor(Method method) implements Accessor {
        public Object get(Object target) {
            try {
                return method.invoke(target);
            } catch (Exception e) {
                throw new RuntimeException("Failed to invoke " + method.getName(), e);
            }
        }
    }

    private record FieldAccessor(Field field) implements Accessor {
        public Object get(Object target) {
            try {
                return field.get(target);
            } catch (Exception e) {
                throw new RuntimeException("Failed to access field " + field.getName(), e);
            }
        }
    }
}
