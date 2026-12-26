package org.mvel3.interpreter;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MethodInvoker {

    private record MethodCacheKey(Class<?> clazz, String name, List<Class<?>> argTypes) {}

    private static final Map<MethodCacheKey, Method> METHOD_CACHE = new ConcurrentHashMap<>();

    private static List<Class<?>> argTypeList(Object[] args) {
        if (args.length == 0) return List.of();
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            types[i] = args[i] == null ? Object.class : args[i].getClass();
        }
        return List.of(types);
    }

    public static Object invoke(Object target, String name, Object[] args) {
        var key = new MethodCacheKey(target.getClass(), name, argTypeList(args));
        Method method = METHOD_CACHE.get(key);
        if (method == null) {
            method = findMethod(target.getClass(), name, args);
            if (method == null) {
                throw new IllegalArgumentException(
                        "No method '" + name + "' on " + target.getClass().getName()
                        + " with " + args.length + " argument(s)");
            }
            method = findAccessibleMethod(method, target.getClass());
            METHOD_CACHE.put(key, method);
        }
        Object[] resolvedArgs = resolveLambdaArgs(method, args);
        resolvedArgs = coerceMapEnumKeysIfNeeded(method, resolvedArgs);
        try {
            return method.invoke(target, resolvedArgs);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException("Failed to invoke " + name + " on " + target.getClass().getName(), e);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke " + name + " on " + target.getClass().getName(), e);
        }
    }

    public static Object invokeStatic(Class<?> clazz, String name, Object[] args) {
        for (java.lang.reflect.Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) {continue;}
            if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) {continue;}
            if (m.getParameterCount() != args.length) {continue;}
            if (isAssignableOrAutobox(m.getParameterTypes(), args)) {
                try {
                    return m.invoke(null, coerceMapEnumKeysIfNeeded(m, coerceArgs(m.getParameterTypes(), args)));
                } catch (Exception e) {
                    throw new RuntimeException("Failed to invoke static " + clazz.getName() + "." + name, e);
                }
            }
        }
        for (java.lang.reflect.Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) {continue;}
            if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) {continue;}
            if (m.getParameterCount() != args.length) {continue;}
            if (isNumericWidening(m.getParameterTypes(), args)) {
                try {
                    return m.invoke(null, coerceMapEnumKeysIfNeeded(m, coerceArgs(m.getParameterTypes(), args)));
                } catch (Exception e) {
                    throw new RuntimeException("Failed to invoke static " + clazz.getName() + "." + name, e);
                }
            }
        }
        for (java.lang.reflect.Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) {continue;}
            if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) {continue;}
            if (m.isVarArgs() && m.getParameterCount() <= args.length + 1) {
                try {
                    Object[] coerced = coerceVarArgs(m, args);
                    return m.invoke(null, coerced);
                } catch (Exception e) {
                    continue;
                }
            }
        }
        throw new IllegalArgumentException(
                "No static method '" + name + "' on " + clazz.getName()
                + " with " + args.length + " argument(s)");
    }

    /**
     * Finds the static method that Java would pick for the arguments. The result does not depend on the order
     * of {@link Class#getMethods()}, which is unspecified.
     *
     * @return the method, or null if none accepts the arguments
     * @throws IllegalArgumentException if several methods fit equally well
     */
    static Method findMostSpecificStatic(Class<?> clazz, String name, Object[] args) {
        java.util.List<Method> candidates = new java.util.ArrayList<>();
        for (Method m : clazz.getMethods()) {
            if (m.getName().equals(name)
                && java.lang.reflect.Modifier.isStatic(m.getModifiers())
                && m.getParameterCount() == args.length
                && accepts(m.getParameterTypes(), args)) {
                candidates.add(m);
            }
        }
        for (Method m : candidates) {
            if (candidates.stream().allMatch(other -> isAtLeastAsSpecific(m.getParameterTypes(), other.getParameterTypes()))) {
                return m;
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        throw new IllegalArgumentException("call to '" + name + "' on " + clazz.getName() + " is ambiguous");
    }

    private static boolean accepts(Class<?>[] params, Object[] args) {
        for (int i = 0; i < params.length; i++) {
            if (args[i] == null ? params[i].isPrimitive() : !converts(args[i].getClass(), params[i])) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAtLeastAsSpecific(Class<?>[] params, Class<?>[] others) {
        for (int i = 0; i < params.length; i++) {
            // int is preferred over Integer, so that the order between them is defined
            boolean unboxes = others[i].isPrimitive() && params[i] == boxType(others[i]);
            if (unboxes || !converts(params[i], others[i])) {
                return false;
            }
        }
        return true;
    }

    /** Whether Java converts from one type to the other by subtyping, boxing or primitive widening. */
    private static boolean converts(Class<?> from, Class<?> to) {
        if (boxType(to).isAssignableFrom(boxType(from))) {return true;}
        if (!to.isPrimitive()) {return false;}
        Class<?> primitive = java.lang.invoke.MethodType.methodType(from).unwrap().returnType();
        return primitive.isPrimitive() && widens(primitive, to);
    }

    private static boolean widens(Class<?> from, Class<?> to) {
        java.util.List<Class<?>> wider = java.util.List.of(byte.class, short.class, int.class, long.class, float.class, double.class);
        if (from == char.class) {
            return wider.indexOf(to) >= wider.indexOf(int.class);
        }
        return wider.contains(from) && wider.indexOf(to) > wider.indexOf(from);
    }

    private static boolean isNumericWidening(Class<?>[] params, Object[] args) {
        for (int i = 0; i < params.length; i++) {
            Class<?> p = boxType(params[i]);
            Class<?> a = args[i] == null ? Object.class : boxType(args[i].getClass());
            if (!p.isAssignableFrom(a) && !p.equals(Object.class)
                && !(Number.class.isAssignableFrom(p) && Number.class.isAssignableFrom(a))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAssignableOrAutobox(Class<?>[] params, Object[] args) {
        for (int i = 0; i < params.length; i++) {
            Class<?> p = boxType(params[i]);
            Class<?> a = args[i] == null ? Object.class : boxType(args[i].getClass());
            if (!p.isAssignableFrom(a) && !p.equals(Object.class)) {
                return false;
            }
        }
        return true;
    }

    private static Object[] coerceArgs(Class<?>[] paramTypes, Object[] args) {
        Object[] result = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof Number num && paramTypes[i].isPrimitive()) {
                result[i] = switch (paramTypes[i].getName()) {
                    case "double" -> num.doubleValue();
                    case "float" -> num.floatValue();
                    case "long" -> num.longValue();
                    case "int" -> num.intValue();
                    case "short" -> num.shortValue();
                    case "byte" -> num.byteValue();
                    default -> args[i];
                };
            } else {
                result[i] = args[i];
            }
        }
        return result;
    }

    private static Object[] coerceVarArgs(java.lang.reflect.Method m, Object[] args) {
        Class<?>[] paramTypes = m.getParameterTypes();
        int        fixedCount = paramTypes.length - 1;
        Object[]   result     = new Object[paramTypes.length];
        System.arraycopy(args, 0, result, 0, fixedCount);
        Class<?> varArgType  = paramTypes[fixedCount].getComponentType();
        Object   varArgArray = java.lang.reflect.Array.newInstance(varArgType, args.length - fixedCount);
        for (int i = fixedCount; i < args.length; i++) {
            java.lang.reflect.Array.set(varArgArray, i - fixedCount, args[i]);
        }
        result[fixedCount] = varArgArray;
        return result;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object[] coerceMapEnumKeysIfNeeded(Method method, Object[] args) {
        java.lang.reflect.Type[] genericParams = method.getGenericParameterTypes();
        boolean                  changed       = false;
        Object[]                 result        = args;
        for (int i = 0; i < args.length && i < genericParams.length; i++) {
            if (!(args[i] instanceof java.util.Map<?, ?> map)) {continue;}
            if (!(genericParams[i] instanceof java.lang.reflect.ParameterizedType pt)) {continue;}
            if (pt.getRawType() != java.util.Map.class) {continue;}
            java.lang.reflect.Type[] mapTypeArgs = pt.getActualTypeArguments();
            if (mapTypeArgs.length < 1) {continue;}
            if (!(mapTypeArgs[0] instanceof java.lang.reflect.ParameterizedType keyPt)) {continue;}
            if (keyPt.getRawType() != java.util.EnumSet.class) {continue;}
            boolean needsCoercion = false;
            for (Object key : map.keySet()) {
                if (key instanceof Enum) {
                    needsCoercion = true;
                    break;
                }
            }
            if (!needsCoercion) {continue;}
            if (!changed) {
                result  = args.clone();
                changed = true;
            }
            java.util.Map coercedMap = new java.util.LinkedHashMap<>();
            for (var entry : ((java.util.Map<Object, Object>) map).entrySet()) {
                Object key = entry.getKey();
                if (key instanceof Enum e) {
                    key = java.util.EnumSet.of(e);
                }
                coercedMap.put(key, entry.getValue());
            }
            result[i] = coercedMap;
        }
        return result;
    }


    private static Method findAccessibleMethod(Method method, Class<?> targetClass) {
        if (java.lang.reflect.Modifier.isPublic(method.getDeclaringClass().getModifiers())) {
            return method;
        }
        for (Class<?> iface : getAllInterfaces(targetClass)) {
            if (!java.lang.reflect.Modifier.isPublic(iface.getModifiers())) {continue;}
            try {
                return iface.getMethod(method.getName(), method.getParameterTypes());
            } catch (NoSuchMethodException ignored) {
            }
        }
        Class<?> superClass = targetClass.getSuperclass();
        while (superClass != null) {
            if (java.lang.reflect.Modifier.isPublic(superClass.getModifiers())) {
                try {
                    return superClass.getMethod(method.getName(), method.getParameterTypes());
                } catch (NoSuchMethodException ignored) {
                }
            }
            superClass = superClass.getSuperclass();
        }
        method.trySetAccessible();
        return method;
    }

    private static java.util.Set<Class<?>> getAllInterfaces(Class<?> clazz) {
        java.util.Set<Class<?>>        result = new java.util.LinkedHashSet<>();
        java.util.ArrayDeque<Class<?>> queue  = new java.util.ArrayDeque<>();
        queue.add(clazz);
        while (!queue.isEmpty()) {
            Class<?> c = queue.poll();
            for (Class<?> iface : c.getInterfaces()) {
                if (result.add(iface)) {
                    queue.add(iface);
                }
            }
            if (c.getSuperclass() != null) {
                queue.add(c.getSuperclass());
            }
        }
        return result;
    }


    private static Object[] resolveLambdaArgs(Method method, Object[] args) {
        Class<?>[] paramTypes = method.getParameterTypes();
        Object[]   resolved   = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof InterpretedLambda lambda && isFunctionalInterface(paramTypes[i])) {
                resolved[i] = createSAMProxy(paramTypes[i], lambda);
            } else if (args[i] instanceof InterpretedMethodReference ref && isFunctionalInterface(paramTypes[i])) {
                resolved[i] = createMethodRefProxy(paramTypes[i], ref);
            } else {
                resolved[i] = args[i];
            }
        }
        return resolved;
    }

    static boolean isFunctionalInterface(Class<?> type) {
        if (!type.isInterface()) {return false;}
        int abstractCount = 0;
        for (Method m : type.getMethods()) {
            if (java.lang.reflect.Modifier.isAbstract(m.getModifiers())
                && !isObjectMethod(m)) {
                abstractCount++;
            }
        }
        return abstractCount == 1;
    }

    private static boolean isObjectMethod(Method m) {
        try {
            Object.class.getMethod(m.getName(), m.getParameterTypes());
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    static Method findSAMMethod(Class<?> type) {
        for (Method m : type.getMethods()) {
            if (java.lang.reflect.Modifier.isAbstract(m.getModifiers())
                && !isObjectMethod(m)) {
                return m;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T> T createSAMProxy(Class<T> iface, InterpretedLambda lambda) {
        return (T) java.lang.reflect.Proxy.newProxyInstance(
                iface.getClassLoader(),
                new Class<?>[]{iface},
                (proxy, method, invokeArgs) -> {
                    if ("toString".equals(method.getName()) && method.getParameterCount() == 0) {
                        return "InterpretedLambda[" + lambda.getParameterNames() + "]";
                    }
                    if ("hashCode".equals(method.getName()) && method.getParameterCount() == 0) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName()) && method.getParameterCount() == 1) {
                        return proxy == invokeArgs[0];
                    }
                    Object[]                args    = invokeArgs != null ? invokeArgs : new Object[0];
                    Mvel3InterpreterVisitor visitor = new Mvel3InterpreterVisitor("");
                    return lambda.invoke(visitor, args);
                }
                                                           );
    }

    @SuppressWarnings("unchecked")
    private static <T> T createMethodRefProxy(Class<T> iface, InterpretedMethodReference ref) {
        return (T) java.lang.reflect.Proxy.newProxyInstance(
                iface.getClassLoader(),
                new Class<?>[]{iface},
                (proxy, method, invokeArgs) -> {
                    if ("toString".equals(method.getName()) && method.getParameterCount() == 0) {
                        return "MethodRef[" + ref.getTargetType().getSimpleName() + "::" + ref.getMethodName() + "]";
                    }
                    if ("hashCode".equals(method.getName()) && method.getParameterCount() == 0) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName()) && method.getParameterCount() == 1) {
                        return proxy == invokeArgs[0];
                    }
                    Object[] args = invokeArgs != null ? invokeArgs : new Object[0];
                    if (ref.getKind() == InterpretedMethodReference.Kind.BOUND) {
                        return invoke(ref.getTarget(), ref.getMethodName(), args);
                    }
                    Method staticMethod = findStaticMethod(ref.getTargetType(), ref.getMethodName(), args.length);
                    if (staticMethod != null) {
                        staticMethod.setAccessible(true);
                        return staticMethod.invoke(null, args);
                    }
                    Object   receiver = args[0];
                    Object[] restArgs = Arrays.copyOfRange(args, 1, args.length);
                    return invoke(receiver, ref.getMethodName(), restArgs);
                }
                                                           );
    }

    private static Method findStaticMethod(Class<?> clazz, String name, int argCount) {
        for (Method m : clazz.getMethods()) {
            if (m.getName().equals(name)
                && m.getParameterCount() == argCount
                && java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                return m;
            }
        }
        return null;
    }


    private static Method findMethod(Class<?> clazz, String name, Object[] args) {
        Class<?>[] argTypes = Arrays.stream(args)
                                    .map(a -> a == null ? Object.class : a.getClass())
                                    .toArray(Class<?>[]::new);
        for (Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) {continue;}
            if (m.getParameterCount() != argTypes.length) {continue;}
            if (isAssignable(m.getParameterTypes(), argTypes)) {return m;}
        }
        for (Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) {continue;}
            if (m.getParameterCount() != argTypes.length) {continue;}
            if (isLooselyAssignable(m.getParameterTypes(), argTypes)) {return m;}
        }
        for (Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) {continue;}
            if (m.getParameterCount() != argTypes.length) {continue;}
            if (hasLambdaArgs(m.getParameterTypes(), args)) {return m;}
        }
        return null;
    }

    private static boolean hasLambdaArgs(Class<?>[] params, Object[] args) {
        for (int i = 0; i < params.length; i++) {
            if (args[i] instanceof InterpretedLambda && isFunctionalInterface(params[i])) {
                continue;
            }
            if (args[i] instanceof InterpretedMethodReference && isFunctionalInterface(params[i])) {
                continue;
            }
            Class<?> argType = args[i] == null ? Object.class : args[i].getClass();
            if (!boxType(params[i]).isAssignableFrom(boxType(argType))
                && !(Number.class.isAssignableFrom(boxType(params[i]))
                     && Number.class.isAssignableFrom(boxType(argType)))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAssignable(Class<?>[] params, Class<?>[] args) {
        for (int i = 0; i < params.length; i++) {
            if (args[i] == Object.class && !params[i].isPrimitive()) {continue;}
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

    static Class<?> boxType(Class<?> c) {
        if (c == int.class) {return Integer.class;}
        if (c == long.class) {return Long.class;}
        if (c == double.class) {return Double.class;}
        if (c == float.class) {return Float.class;}
        if (c == boolean.class) {return Boolean.class;}
        if (c == char.class) {return Character.class;}
        if (c == byte.class) {return Byte.class;}
        if (c == short.class) {return Short.class;}
        return c;
    }
}
