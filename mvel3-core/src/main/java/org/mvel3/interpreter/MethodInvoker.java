package org.mvel3.interpreter;

import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MethodInvoker {

    private record MethodCacheKey(Class<?> clazz, String name, List<Object> argTypes) {}

    private static final Map<MethodCacheKey, Method> METHOD_CACHE = new ConcurrentHashMap<>();

    private static List<Object> argTypeList(Object[] args) {
        if (args.length == 0) return List.of();
        Object[] types = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            if (args[i] == null) {
                types[i] = Void.class;
            } else if (args[i] instanceof InterpretedLambda lambda) {
                types[i] = lambda.getArity(); // the overload depends on it
            } else {
                types[i] = args[i].getClass();
            }
        }
        return List.of(types);
    }

    public static Object invoke(Object target, String name, Object[] args) {
        var key = new MethodCacheKey(target.getClass(), name, argTypeList(args));
        Method method = METHOD_CACHE.get(key);
        if (method == null) {
            method = select(methods(target.getClass(), name, false), args);
            if (method == null) {
                throw new IllegalArgumentException(
                        "No method '" + name + "' on " + target.getClass().getName()
                        + " with " + args.length + " argument(s)");
            }
            method = findAccessibleMethod(method, target.getClass());
            METHOD_CACHE.put(key, method);
        }
        Object[] resolvedArgs = resolveLambdaArgs(method.getParameterTypes(), args);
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
        Method   method = select(methods(clazz, name, true), args);
        Object[] resolved;
        if (method != null) {
            Class<?>[] params = method.getParameterTypes();
            resolved = coerceMapEnumKeysIfNeeded(method, coerceArgs(params, resolveLambdaArgs(params, args)));
        } else {
            method = selectVarArgs(methods(clazz, name, true), args);
            if (method == null) {
                throw new IllegalArgumentException(
                        "No static method '" + name + "' on " + clazz.getName()
                        + " with " + args.length + " argument(s)");
            }
            resolved = coerceVarArgs(method, args);
        }
        try {
            return method.invoke(null, resolved);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke static " + clazz.getName() + "." + name, e);
        }
    }

    private static List<Method> methods(Class<?> clazz, String name, boolean isStatic) {
        List<Method> result = new ArrayList<>();
        for (Method m : clazz.getMethods()) {
            if (m.getName().equals(name) && (!isStatic || Modifier.isStatic(m.getModifiers()))) {
                result.add(m);
            }
        }
        return result;
    }

    /**
     * How strictly the arguments must fit the parameters. An overload that fits strictly is preferred.
     */
    private enum Fit {
        /** As Java converts them. A null, whose type is unknown at runtime, counts as an Object. */
        JAVA,
        /** A null fits any reference type, a lambda any functional interface. */
        LENIENT,
        /** A number fits any numeric type, even if that loses precision. */
        NUMERIC;

        boolean accepts(Class<?> param, Object arg) {
            if (arg == null) {
                return this == JAVA ? param == Object.class : !param.isPrimitive();
            }
            if (arg instanceof InterpretedLambda lambda) {
                return isFunctionalInterface(param)
                       ? this != JAVA || findSAMMethod(param).getParameterCount() == lambda.getArity()
                       : this == NUMERIC && param.isInstance(arg);
            }
            if (arg instanceof InterpretedMethodReference) {
                return isFunctionalInterface(param) || (this == NUMERIC && param.isInstance(arg));
            }
            return converts(arg.getClass(), param)
                   || (this == NUMERIC && arg instanceof Number && Number.class.isAssignableFrom(boxType(param)));
        }

        boolean accepts(Class<?>[] params, Object[] args) {
            if (params.length != args.length) {return false;}
            for (int i = 0; i < params.length; i++) {
                if (!accepts(params[i], args[i])) {return false;}
            }
            return true;
        }
    }

    /**
     * Selects the method or constructor that Java would pick, going by the types of the values. The result does not
     * depend on the order of the candidates, as reflection lists them in an unspecified order.
     *
     * @return the selected candidate, or null if none accepts the arguments
     */
    static <E extends Executable> E select(List<E> candidates, Object[] args) {
        for (Fit fit : Fit.values()) {
            List<E> fitting = new ArrayList<>();
            for (E candidate : candidates) {
                if (fit.accepts(candidate.getParameterTypes(), args)) {
                    fitting.add(candidate);
                }
            }
            if (!fitting.isEmpty()) {
                // where precision may be lost, the widest type loses the least
                return best(fitting, fit == Fit.NUMERIC);
            }
        }
        return null;
    }

    private static Method selectVarArgs(List<Method> candidates, Object[] args) {
        List<Method> fitting = new ArrayList<>();
        for (Method m : candidates) {
            Class<?>[] params = m.getParameterTypes();
            int        fixed  = params.length - 1;
            if (!m.isVarArgs() || args.length < fixed) {continue;}
            boolean accepts = true;
            for (int i = 0; i < args.length && accepts; i++) {
                accepts = Fit.LENIENT.accepts(i < fixed ? params[i] : params[fixed].getComponentType(), args[i]);
            }
            if (accepts) {
                fitting.add(m);
            }
        }
        return best(fitting, false);
    }

    /** Selects one of the candidates that fit, or null if there are none. */
    static <E extends Executable> E best(List<E> fitting, boolean widest) {
        if (fitting.isEmpty()) {return null;}
        return Collections.min(unbeaten(fitting, widest), TIE_BREAK);
    }

    /**
     * For candidates that fit equally well. The static types that Java would decide by are not known here, so all
     * that matters is that the choice is always the same.
     */
    private static final Comparator<Executable> TIE_BREAK =
            Comparator.<Executable>comparingLong(e -> Arrays.stream(e.getParameterTypes()).filter(Class::isArray).count())
                      .thenComparingLong(e -> Arrays.stream(e.getParameterTypes()).filter(MethodInvoker::returnsNothing).count())
                      .thenComparing(e -> Arrays.toString(e.getParameterTypes()))
                      .thenComparing(e -> e instanceof Method m && m.isBridge());

    private static boolean returnsNothing(Class<?> type) {
        return isFunctionalInterface(type) && findSAMMethod(type).getReturnType() == void.class;
    }

    /** The candidates that no other candidate beats, going by the most specific (or the widest) parameter types. */
    private static <E extends Executable> List<E> unbeaten(List<E> candidates, boolean widest) {
        List<E> result = new ArrayList<>();
        for (E candidate : candidates) {
            Class<?>[] params = candidate.getParameterTypes();
            boolean beaten = candidates.stream().map(Executable::getParameterTypes).anyMatch(
                    other -> isAtLeastAsSpecific(other, params) != isAtLeastAsSpecific(params, other)
                             && isAtLeastAsSpecific(other, params) != widest);
            if (!beaten) {
                result.add(candidate);
            }
        }
        return result;
    }

    /**
     * Finds the static method for <code>value#name</code>.
     *
     * @return the method, or null if none accepts the arguments
     * @throws IllegalArgumentException if several methods fit equally well
     */
    static Method findMostSpecificStatic(Class<?> clazz, String name, Object[] args) {
        List<Method> fitting = new ArrayList<>();
        for (Method m : methods(clazz, name, true)) {
            if (Fit.LENIENT.accepts(m.getParameterTypes(), args)) {
                fitting.add(m);
            }
        }
        if (fitting.isEmpty()) {
            return null;
        }
        List<Method> best = unbeaten(fitting, false);
        if (best.size() > 1) {
            throw new IllegalArgumentException("call to '" + name + "' on " + clazz.getName() + " is ambiguous");
        }
        return best.get(0);
    }

    private static boolean isAtLeastAsSpecific(Class<?>[] params, Class<?>[] others) {
        if (params.length != others.length) {return params.length > others.length;} // only with varargs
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


    static Object[] resolveLambdaArgs(Class<?>[] paramTypes, Object[] args) {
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
                    Method staticMethod = select(methods(ref.getTargetType(), ref.getMethodName(), true), args);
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
