package org.mvel3.interpreter;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out what the method of a functional interface takes and returns for given type arguments. With
 * <code>Function&lt;Integer, Runnable&gt;</code>, a lambda that the function returns is a Runnable.
 */
final class FunctionalTypes {

    private FunctionalTypes() {
    }

    /** A class with type arguments. */
    record Parameterized(Class<?> rawType, List<Type> arguments) implements ParameterizedType {

        @Override
        public Type[] getActualTypeArguments() {
            return arguments.toArray(new Type[0]);
        }

        @Override
        public Type getRawType() {
            return rawType;
        }

        @Override
        public Type getOwnerType() {
            return rawType.getDeclaringClass();
        }
    }

    static Class<?> rawClass(Type type) {
        if (type == null || type instanceof Class<?>) {return (Class<?>) type;}
        if (type instanceof ParameterizedType parameterized) {return (Class<?>) parameterized.getRawType();}
        if (type instanceof GenericArrayType array) {return rawClass(array.getGenericComponentType()).arrayType();}
        if (type instanceof WildcardType wildcard) {return rawClass(bound(wildcard));}
        return type instanceof TypeVariable<?> variable ? rawClass(variable.getBounds()[0]) : Object.class;
    }

    static Type returnType(Type functional, Method method) {
        return resolve(method.getGenericReturnType(), typeArguments(functional));
    }

    static Type[] parameterTypes(Type functional, Method method) {
        Map<TypeVariable<?>, Type> known      = typeArguments(functional);
        Type[]                     parameters = method.getGenericParameterTypes();
        for (int i = 0; i < parameters.length; i++) {
            parameters[i] = resolve(parameters[i], known);
        }
        return parameters;
    }

    private static Map<TypeVariable<?>, Type> typeArguments(Type type) {
        Map<TypeVariable<?>, Type> known = new HashMap<>();
        addTypeArguments(type, known);
        return known;
    }

    /** Adds the type arguments of a type and those that it gives to the interfaces it extends. */
    private static void addTypeArguments(Type type, Map<TypeVariable<?>, Type> known) {
        Class<?> raw = rawClass(type);
        if (type instanceof ParameterizedType parameterized) {
            TypeVariable<?>[] variables = raw.getTypeParameters();
            Type[]            arguments = parameterized.getActualTypeArguments();
            for (int i = 0; i < Math.min(variables.length, arguments.length); i++) {
                known.put(variables[i], resolve(arguments[i], known));
            }
        }
        for (Type parent : raw.getGenericInterfaces()) {
            addTypeArguments(parent, known);
        }
        if (raw.getGenericSuperclass() != null) {addTypeArguments(raw.getGenericSuperclass(), known);}
    }

    /** The type of a member with the type arguments of the type that has it. A type variable that has none stays one. */
    static Type resolve(Type type, Type owner) {
        return type == null || type instanceof Class<?> ? type : resolve(type, typeArguments(owner));
    }

    static Type resolve(Type type, Map<TypeVariable<?>, Type> known) {
        if (type instanceof TypeVariable<?>) {return known.getOrDefault(type, type);}
        if (type instanceof WildcardType wildcard) {return resolve(bound(wildcard), known);}
        if (type instanceof ParameterizedType parameterized) {
            return new Parameterized(rawClass(type), java.util.Arrays.stream(parameterized.getActualTypeArguments())
                                                                     .map(argument -> resolve(argument, known)).toList());
        }
        if (type instanceof GenericArrayType array) {
            Type component = resolve(array.getGenericComponentType(), known);
            return component instanceof TypeVariable<?> ? type : rawClass(component).arrayType();
        }
        return type;
    }

    /** What a wildcard stands for in the type of a lambda (JLS 9.9). */
    static Type bound(WildcardType wildcard) {
        return wildcard.getLowerBounds().length > 0 ? wildcard.getLowerBounds()[0] : wildcard.getUpperBounds()[0];
    }
}
