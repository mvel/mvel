package org.mvel3.interpreter;

import org.mvel3.collections.MvelIterable;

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

    /** A selected method or constructor, and whether the last arguments go into an array. */
    record Target<E extends Executable>(E executable, boolean varArgs) {

        static <E extends Executable> Target<E> select(List<E> candidates, Object[] args) {
            E selected = MethodInvoker.select(candidates, args, Fit.STRICT, Fit.JAVA);
            if (selected != null) {return new Target<>(selected, false);}
            if (Arrays.stream(args).anyMatch(TypedArgument.class::isInstance)) {
                selected = selectVarArgs(candidates, args, Fit.JAVA);
                if (selected != null) {return new Target<>(selected, true);}
            }
            selected = MethodInvoker.select(candidates, args, Fit.LENIENT, Fit.NUMERIC);
            if (selected != null) {return new Target<>(selected, false);}
            selected = selectVarArgs(candidates, args, Fit.LENIENT);
            if (selected != null) {return new Target<>(selected, true);}
            List<E> fitting = candidates.stream().filter(c -> Fit.CONVERTED.accepts(c.getParameterTypes(), args)).toList();
            return fitting.isEmpty() ? null : new Target<>(best(fitting, false), false);
        }

        /** The arguments as the method or constructor takes them. */
        Object[] arguments(Object[] args) {
            args = TypedArgument.valuesOf(args);
            Class<?>[] params = executable.getParameterTypes();
            if (varArgs) {return coerceVarArgs(executable, args);}
            return coerceMapEnumKeysIfNeeded(executable, coerceArgs(params, resolveLambdaArgs(genericParameterTypes(executable), args)));
        }
    }

    private static final Map<MethodCacheKey, Target<Method>> METHOD_CACHE = new ConcurrentHashMap<>();

    /** Throws any exception or error as it is, so that a script can catch it by its own type. */
    @SuppressWarnings("unchecked")
    static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T {
        throw (T) t;
    }

    private static List<Object> argTypeList(Object[] args) {
        if (args.length == 0) return List.of();
        Object[] types = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof TypedArgument typed) {
                types[i] = List.of(typed.type(), typed.value() == null ? Void.class : typed.value().getClass());
            } else if (args[i] == null) {
                types[i] = Void.class;
            } else if (args[i] instanceof InterpretedLambda lambda) {
                types[i] = lambda.getArity(); // the overload depends on it
            } else {
                types[i] = args[i].getClass();
            }
        }
        return List.of(types);
    }

    /**
     * What a lambda can be whose type is not known, such as one taken out of a list. Only the name of the functional
     * method is needed, so that one interface for each name and number of parameters is enough.
     */
    private static final List<Class<?>> JDK_FUNCTIONS = List.of(
            Runnable.class, java.util.concurrent.Callable.class, java.util.Comparator.class,
            java.util.function.Supplier.class, java.util.function.Function.class, java.util.function.BiFunction.class,
            java.util.function.Predicate.class, java.util.function.BiPredicate.class,
            java.util.function.Consumer.class, java.util.function.BiConsumer.class);

    public static Object invoke(Object target, String name, Object[] args) {
        return invoke(target, target.getClass(), name, args, method -> {});
    }

    /**
     * @param type     the type that has the methods to choose from: the class of the object, or the declared type
     * @param selected gets the method that is called
     */
    static Object invoke(Object target, Class<?> type, String name, Object[] args, java.util.function.Consumer<Method> selected) {
        Target<Method> method = find(type, name, args);
        if (method == null && type != target.getClass()) {method = find(target.getClass(), name, args);}
        if (method != null) {selected.accept(method.executable());}
        if (method == null && target instanceof Iterable<?> iterable && !(target instanceof MvelIterable)
            && !methods(MvelIterable.class, name, false).isEmpty()) {
            return invoke(MvelIterable.from(iterable), name, args); // as in compiled mode
        }
        if (method == null && (target instanceof InterpretedLambda || target instanceof InterpretedMethodReference)) {
            for (Class<?> function : JDK_FUNCTIONS) {
                Method functional = findSAMMethod(function);
                if (functional.getName().equals(name) && functional.getParameterCount() == args.length) {
                    return invoke(asFunctional(target, function), name, args);
                }
            }
        }
        if (method == null) {
            throw new IllegalArgumentException(
                    "No method '" + name + "' on " + target.getClass().getName()
                    + " with " + args.length + " argument(s)");
        }
        return invoke(target, method, method.arguments(args));
    }

    /** @return the method of the type that accepts the arguments, or null if there is none */
    static Target<Method> find(Class<?> type, String name, Object[] args) {
        var key = new MethodCacheKey(type, name, argTypeList(args));
        Target<Method> method = METHOD_CACHE.get(key);
        if (method == null) {
            method = Target.select(methods(type, name, false), args);
            if (method != null) {
                method = new Target<>(findAccessibleMethod(method.executable(), type), method.varArgs());
                if (!InterpretedObject.class.isAssignableFrom(type)) {METHOD_CACHE.put(key, method);} // else it would keep the class for ever
            }
        }
        return method;
    }

    /** @param arguments the arguments as {@link Target#arguments} gives them */
    static Object invoke(Object target, Target<Method> method, Object[] arguments) {
        try {
            return method.executable().invoke(target, arguments);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw sneaky(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke " + method.executable().getName() + " on " + target.getClass().getName(), e);
        }
    }

    static boolean hasStatic(Class<?> clazz, String name, Object[] args) {
        return Target.select(methods(clazz, name, true), args) != null;
    }

    public static Object invokeStatic(Class<?> clazz, String name, Object[] args) {
        return invokeStatic(clazz, name, args, method -> {});
    }

    /** @param selected gets the method that is called */
    static Object invokeStatic(Class<?> clazz, String name, Object[] args, java.util.function.Consumer<Method> selected) {
        Target<Method> method = Target.select(methods(clazz, name, true), args);
        if (method != null) {selected.accept(method.executable());}
        if (method == null) {
            throw new IllegalArgumentException(
                    "No static method '" + name + "' on " + clazz.getName()
                    + " with " + args.length + " argument(s)");
        }
        try {
            return method.executable().invoke(null, method.arguments(args));
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw sneaky(e.getCause());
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
        /** As Java converts them without boxing, where the type is known. */
        STRICT,
        /** As Java converts them. A null, whose type is unknown at runtime, counts as an Object. */
        JAVA,
        /** A null fits any reference type, a lambda any functional interface. */
        LENIENT,
        /** A number fits any numeric type, even if that loses precision. */
        NUMERIC,
        /** A value fits what it can be converted to, such as a number to a String. The last resort. */
        CONVERTED;

        boolean accepts(Class<?> param, Object arg) {
            if (arg instanceof TypedArgument typed) {
                Class<?> type = typed.type();
                if (type == void.class) {
                    if (this == STRICT || this == JAVA) {return !param.isPrimitive();}
                } else if (this == STRICT) {
                    return param == type || (type.isPrimitive() ? param.isPrimitive() && widens(type, param) : param.isAssignableFrom(type));
                } else if (this == JAVA) {
                    return converts(type, param);
                }
                return accepts(param, typed.value());
            }
            if (this == CONVERTED) {
                return NUMERIC.accepts(param, arg) || isConverted(arg, param);
            }
            if (arg == null) {
                return this == STRICT || this == JAVA ? param == Object.class : !param.isPrimitive();
            }
            if (arg instanceof InterpretedLambda lambda) {
                return isFunctionalInterface(param)
                       ? this != STRICT && this != JAVA || findSAMMethod(param).getParameterCount() == lambda.getArity()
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
    private static <E extends Executable> E select(List<E> candidates, Object[] args, Fit... fits) {
        for (Fit fit : fits) {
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

    private static boolean isConverted(Object arg, Class<?> param) {
        boolean isSimple = arg instanceof Number || arg instanceof Character || arg instanceof String || arg instanceof java.util.Date;
        if (!isSimple || param == Object.class) {
            return false;
        }
        try {
            return boxType(param).isInstance(Conversions.argument(arg, param));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static <E extends Executable> E selectVarArgs(List<E> candidates, Object[] args, Fit fit) {
        List<E> fitting = new ArrayList<>();
        for (E m : candidates) {
            Class<?>[] params = m.getParameterTypes();
            int        fixed  = params.length - 1;
            if (!m.isVarArgs() || args.length < fixed) {continue;}
            boolean accepts = true;
            for (int i = 0; i < args.length && accepts; i++) {
                accepts = fit.accepts(i < fixed ? params[i] : params[fixed].getComponentType(), args[i]);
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

    static boolean isBox(Class<?> type) {
        return java.lang.invoke.MethodType.methodType(type).unwrap().returnType().isPrimitive();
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
            result[i] = Conversions.argument(args[i], paramTypes[i]);
        }
        return result;
    }

    private static Object[] coerceVarArgs(Executable m, Object[] args) {
        Class<?>[] paramTypes = m.getParameterTypes();
        int        fixedCount = paramTypes.length - 1;
        Object[]   result     = new Object[paramTypes.length];
        Class<?>   varArgType = paramTypes[fixedCount].getComponentType();
        Class<?>[] argTypes   = Arrays.copyOf(paramTypes, args.length);
        Arrays.fill(argTypes, fixedCount, args.length, varArgType);
        java.lang.reflect.Type[] generic      = genericParameterTypes(m);
        java.lang.reflect.Type[] genericTypes = Arrays.copyOf(generic, args.length);
        Arrays.fill(genericTypes, fixedCount, args.length,
                    generic[fixedCount] instanceof java.lang.reflect.GenericArrayType array ? array.getGenericComponentType() : varArgType);
        Object[] coerced = coerceArgs(argTypes, resolveLambdaArgs(genericTypes, args));
        System.arraycopy(coerced, 0, result, 0, fixedCount);
        Object varArgArray = java.lang.reflect.Array.newInstance(varArgType, args.length - fixedCount);
        for (int i = fixedCount; i < args.length; i++) {
            java.lang.reflect.Array.set(varArgArray, i - fixedCount, coerced[i]);
        }
        result[fixedCount] = varArgArray;
        return result;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object[] coerceMapEnumKeysIfNeeded(Executable method, Object[] args) {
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


    static Method findAccessibleMethod(Method method, Class<?> targetClass) {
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
        if (method.trySetAccessible()) {return method;}
        // An interface with type parameters declares compare(Object, Object) for a compare(String, String)
        for (Class<?> iface : getAllInterfaces(targetClass)) {
            for (Method declared : methods(iface, method.getName(), false)) {
                if (java.lang.reflect.Modifier.isPublic(iface.getModifiers()) && isBridge(declared, method, targetClass)) {
                    return declared;
                }
            }
        }
        return method;
    }

    /** Whether the class implements the method of the interface by just calling the other method. */
    private static boolean isBridge(Method ofInterface, Method method, Class<?> clazz) {
        try {
            Class<?>[] erased = ofInterface.getParameterTypes();
            Class<?>[] params = method.getParameterTypes();
            if (erased.length != params.length || !clazz.getMethod(method.getName(), erased).isBridge()) {return false;}
            for (int i = 0; i < erased.length; i++) {
                if (!erased[i].isAssignableFrom(params[i])) {return false;}
            }
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** The class and the interfaces of a value that declare a method. */
    static List<Class<?>> typesDeclaring(Method method, Class<?> targetClass) {
        List<Class<?>> result = new ArrayList<>(List.of(method.getDeclaringClass()));
        List<Class<?>> types  = new ArrayList<>(getAllInterfaces(targetClass));
        for (Class<?> c = targetClass.getSuperclass(); c != null; c = c.getSuperclass()) {
            types.add(c);
        }
        for (Class<?> type : types) {
            try {
                type.getDeclaredMethod(method.getName(), method.getParameterTypes());
                result.add(type);
            } catch (NoSuchMethodException ignored) {
            }
        }
        return result;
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


    /** The types with their type arguments. The classes, if the compiler added parameters that have none. */
    static java.lang.reflect.Type[] genericParameterTypes(Executable executable) {
        java.lang.reflect.Type[] generic = executable.getGenericParameterTypes();
        return generic.length == executable.getParameterCount() ? generic : executable.getParameterTypes();
    }

    static Object[] resolveLambdaArgs(java.lang.reflect.Type[] paramTypes, Object[] args) {
        Object[] resolved = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            resolved[i] = asFunctional(args[i], paramTypes[i]);
        }
        return resolved;
    }

    /** A lambda or method reference as an instance of the functional interface that it is assigned to. */
    static Object asFunctional(Object value, java.lang.reflect.Type type) {
        boolean isFunction = value instanceof InterpretedLambda || value instanceof InterpretedMethodReference;
        if (!isFunction || !isFunctionalInterface(FunctionalTypes.rawClass(type))) {return value;}
        return value instanceof InterpretedLambda lambda
               ? createSAMProxy(type, lambda)
               : createMethodRefProxy(type, (InterpretedMethodReference) value);
    }

    /** The result of an interpreted method, as the interface returns it. */
    private static Object result(Object value, java.lang.reflect.Type iface, Method method) {
        return Conversions.argument(asFunctional(value, FunctionalTypes.returnType(iface, method)), method.getReturnType());
    }

    private static final ClassValue<Boolean> FUNCTIONAL = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return hasOneAbstractMethod(type);
        }
    };

    static boolean isFunctionalInterface(Class<?> type) {
        return type.isInterface() && FUNCTIONAL.get(type);
    }

    private static boolean hasOneAbstractMethod(Class<?> type) {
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

    private static Object createSAMProxy(java.lang.reflect.Type type, InterpretedLambda lambda) {
        Class<?> iface = FunctionalTypes.rawClass(type);
        return java.lang.reflect.Proxy.newProxyInstance(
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
                    if (method.isDefault()) { // such as Comparator.reversed()
                        return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, invokeArgs);
                    }
                    Object[] args = invokeArgs != null ? invokeArgs : new Object[0];
                    args = resolveLambdaArgs(FunctionalTypes.parameterTypes(type, method), args);
                    return result(lambda.invoke(new Mvel3InterpreterVisitor(""), method.getParameterTypes(), args), type, method);
                }
                                                           );
    }

    private static Object createMethodRefProxy(java.lang.reflect.Type type, InterpretedMethodReference ref) {
        Class<?> iface = FunctionalTypes.rawClass(type);
        return java.lang.reflect.Proxy.newProxyInstance(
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
                    if (method.isDefault()) { // such as Comparator.reversed()
                        return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, invokeArgs);
                    }
                    Object[] args = invokeArgs != null ? invokeArgs : new Object[0];
                    args = resolveLambdaArgs(FunctionalTypes.parameterTypes(type, method), args);
                    return result(call(ref, args), type, method);
                }
                                                           );
    }

    private static Object call(InterpretedMethodReference ref, Object[] args) throws Throwable {
        if (InterpretedMethodReference.CONSTRUCTOR.equals(ref.getMethodName())) {
            return create(ref.getTargetType(), ref.withCode(args));
        }
        if (ref.getKind() == InterpretedMethodReference.Kind.BOUND) {
            return invoke(ref.getTarget(), ref.getTargetType(), ref.getMethodName(), args, method -> {});
        }
        if (Target.select(methods(ref.getTargetType(), ref.getMethodName(), true), args) != null) {
            return invokeStatic(ref.getTargetType(), ref.getMethodName(), args);
        }
        Object   receiver = args[0];
        Object[] restArgs = Arrays.copyOfRange(args, 1, args.length);
        return invoke(receiver, ref.getMethodName(), restArgs);
    }

    private static Object create(Class<?> type, Object[] args) throws Throwable {
        if (type.isArray()) {
            return java.lang.reflect.Array.newInstance(type.getComponentType(), ((Number) args[0]).intValue());
        }
        var constructor = Target.select(List.of(type.getConstructors()), args);
        if (constructor == null) {
            throw new IllegalArgumentException("No constructor of " + type.getName() + " with " + args.length + " argument(s)");
        }
        try {
            return constructor.executable().newInstance(constructor.arguments(args));
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause();
        }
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
