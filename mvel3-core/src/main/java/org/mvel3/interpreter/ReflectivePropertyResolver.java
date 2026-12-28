package org.mvel3.interpreter;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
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

    /** Whether the type has the property. */
    static boolean has(Class<?> owner, String name) {
        Accessor accessor = findAccessor(owner, name);
        return accessor != null && accessor != NO_ACCESSOR;
    }

    /** Reads the property as the type has it, which is the one of the object or a supertype. */
    static Object get(Class<?> owner, Object target, String name) {
        return findAccessor(owner, name).get(target);
    }

    /** The declared type of the property, or null if it is not known, as it may depend on type arguments. */
    static Class<?> typeOf(Class<?> owner, String name) {
        if ("length".equals(name) && owner.isArray()) {return int.class;}
        Member member = memberOf(owner, name);
        java.lang.reflect.Type type = member instanceof Field field ? field.getGenericType() : member instanceof Method method ? method.getGenericReturnType() : null;
        return type instanceof Class<?> known ? known : null;
    }

    /** The field or the method from which the property is read, or null if there is none. */
    static Member memberOf(Class<?> owner, String name) {
        Accessor accessor = findAccessor(owner, name);
        return accessor == null || accessor == NO_ACCESSOR ? null : accessor.member();
    }

    private static Accessor findAccessor(Class<?> clazz, String name) {
        if (InterpretedObject.class.isAssignableFrom(clazz)) {return buildAccessor(clazz, name);} // the cache would keep the class for ever
        return CACHE.computeIfAbsent(clazz, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(name, n -> buildAccessor(clazz, n));
    }

    private static Accessor buildAccessor(Class<?> clazz, String name) {
        if ("length".equals(name) && clazz.isArray()) {
            return java.lang.reflect.Array::getLength;
        }
        Field own = InterpretedClass.findOwnField(clazz, name);
        if (own != null) {return toFieldAccessor(own);}
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        Method method = findMethod(clazz, "get" + capitalized);
        if (method != null) return toMethodAccessor(MethodInvoker.findAccessibleMethod(method, clazz));
        method = findMethod(clazz, "is" + capitalized);
        if (method != null) return toMethodAccessor(MethodInvoker.findAccessibleMethod(method, clazz));
        method = findMethod(clazz, name);
        if (method != null) return toMethodAccessor(MethodInvoker.findAccessibleMethod(method, clazz));
        try {
            Field field = clazz.getField(name);
            return toFieldAccessor(field);
        } catch (NoSuchFieldException e) {
            return NO_ACCESSOR;
        }
    }

    private static Accessor toMethodAccessor(Method method) {
        try {
            MethodHandle handle = MethodHandles.publicLookup().unreflect(method);
            if (java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
                handle = MethodHandles.dropArguments(handle, 0, Object.class);
            }
            return new MethodHandleAccessor(handle, method.getName(), method);
        } catch (IllegalAccessException e) {
            return new MethodAccessor(method);
        }
    }

    private static Accessor toFieldAccessor(Field field) {
        try {
            MethodHandle handle = MethodHandles.publicLookup().unreflectGetter(field);
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                handle = MethodHandles.dropArguments(handle, 0, Object.class);
            }
            return new MethodHandleAccessor(handle, field.getName(), field);
        } catch (IllegalAccessException e) {
            return new FieldAccessor(field);
        }
    }

    private static Method findMethod(Class<?> clazz, String name) {
        try {
            // the class itself may not be public, such as that of Map.entry
            return MethodInvoker.findAccessibleMethod(clazz.getMethod(name), clazz);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private interface Accessor {
        Object get(Object target);

        default Member member() {
            return null;
        }
    }

    private record MethodHandleAccessor(MethodHandle handle, String name, Member member) implements Accessor {
        public Object get(Object target) {
            try {
                return handle.invoke(target);
            } catch (Throwable e) {
                throw MethodInvoker.sneaky(e); // as the getter throws it
            }
        }
    }

    private record MethodAccessor(Method member) implements Accessor {
        public Object get(Object target) {
            try {
                return member.invoke(target);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw MethodInvoker.sneaky(e.getCause());
            } catch (Exception e) {
                throw new RuntimeException("Failed to invoke " + member.getName(), e);
            }
        }
    }

    private record FieldAccessor(Field member) implements Accessor {
        public Object get(Object target) {
            try {
                return member.get(target);
            } catch (Exception e) {
                throw new RuntimeException("Failed to access field " + member.getName(), e);
            }
        }
    }
}
