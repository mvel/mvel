/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.bytecode;

import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;
import org.objectweb.asm.Type;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Whether a call or a method reference fits the type arguments written where it is used: {@code List.of(1)} is a
 * {@code List<Integer>} and not a {@code List<String>}. The JVM would not notice, since erased both are a List.
 *
 * <p>This is a small part of type inference (JLS 18): each type variable of the method is given the type of the
 * argument for it, and the result is then compared with the type that is wanted. Where that
 * does not settle it the answer is yes, so this finds mistakes and does not prove that there are none.
 */
final class TypeArguments {

    /** What a type variable stands for. */
    private static final class Binding {
        /** The one type that it is, or else types that all have to fit in it. */
        final List<ResolvedType> types;
        final boolean isExact;

        Binding(List<ResolvedType> types, boolean isExact) {
            this.types = types;
            this.isExact = isExact;
        }
    }

    private final Function<ResolvedType, Type> erase;
    private final BiPredicate<Type, Type> isAssignable;
    private final Map<TypeVariable<?>, Binding> bindings = new HashMap<>();

    TypeArguments(Function<ResolvedType, Type> erase, BiPredicate<Type, Type> isAssignable) {
        this.erase = erase;
        this.isAssignable = isAssignable;
    }

    /** Says what the type variables of a class are, from a type of that class. */
    void ofClass(Class<?> declaring, ResolvedType type) {
        List<ResolvedType> arguments = viewedAs(type, declaring);
        TypeVariable<?>[] variables = declaring.getTypeParameters();
        for (int i = 0; arguments != null && i < variables.length && i < arguments.size(); i++) {
            if (isKnown(arguments.get(i)) && !arguments.get(i).isWildcard()) {
                bindings.put(variables[i], new Binding(List.of(arguments.get(i)), true));
            }
        }
    }

    /**
     * @param passed   the types of the arguments, without a receiver; null for one that is not known
     * @param returned what the result has to be, or null if that does not matter
     */
    boolean fit(Executable m, List<ResolvedType> passed, ResolvedType returned) {
        if (!takesAll(m, passed) || !takesAll(m, passed)) { // the second time with what the later arguments say
            return false;
        }
        if (returned == null || !isKnown(returned)) {
            return true;
        }
        if (m instanceof Constructor) {
            Class<?> type = m.getDeclaringClass();
            return givesArguments(superArguments(type, Arrays.asList(type.getTypeParameters()), nameOf(returned)), returned);
        }
        return gives(((Method) m).getGenericReturnType(), returned);
    }

    /** Like {@link #fit}, for a method whose result is iterated over; each element has to be of the given type. */
    boolean fitElements(Method m, List<ResolvedType> passed, ResolvedType element) {
        if (!takesAll(m, passed)) {
            return false;
        }
        if (!(m.getGenericReturnType() instanceof ParameterizedType)) {
            return true;
        }
        ParameterizedType declared = (ParameterizedType) m.getGenericReturnType();
        List<java.lang.reflect.Type> of = superArguments((Class<?>) declared.getRawType(), Arrays.asList(declared.getActualTypeArguments()), "java.lang.Iterable");
        return of == null || of.isEmpty() || gives(of.get(0), element);
    }

    /**
     * The type of the first value that a function gets which is passed to a method, such as the Integer that the function
     * for {@code Comparator.comparing} gets if the result is to be a {@code Comparator<Integer>}. Only what the wanted
     * result says is used. Null if that does not settle it.
     */
    ResolvedType firstParameterOf(java.lang.reflect.Type function, Method m, ResolvedType returned) {
        if (!(function instanceof ParameterizedType) || !(m.getGenericReturnType() instanceof ParameterizedType)
            || returned == null || !returned.isReferenceType()) {
            return null;
        }
        Method functional = Overloads.functionalMethod(raw(function));
        if (functional == null || functional.getParameterCount() == 0) {
            return null;
        }
        int own = Arrays.asList(functional.getDeclaringClass().getTypeParameters()).indexOf(functional.getGenericParameterTypes()[0]);
        if (own < 0 || functional.getDeclaringClass() != raw(function)) {
            return null;
        }
        java.lang.reflect.Type parameter = ((ParameterizedType) function).getActualTypeArguments()[own];
        if (parameter instanceof WildcardType && ((WildcardType) parameter).getLowerBounds().length > 0) {
            parameter = ((WildcardType) parameter).getLowerBounds()[0];
        }
        ParameterizedType result = (ParameterizedType) m.getGenericReturnType();
        List<java.lang.reflect.Type> given = superArguments((Class<?>) result.getRawType(), Arrays.asList(result.getActualTypeArguments()), nameOf(returned));
        int index = given == null || !(parameter instanceof TypeVariable) ? -1 : given.indexOf(parameter);
        List<ResolvedType> wanted = returned.asReferenceType().typeParametersValues();
        return index < 0 || index >= wanted.size() || wanted.get(index).isWildcard() || !isKnown(wanted.get(index)) ? null : wanted.get(index);
    }

    private boolean takesAll(Executable m, List<ResolvedType> passed) {
        java.lang.reflect.Type[] parameters = m.getGenericParameterTypes();
        for (int i = 0; i < passed.size(); i++) {
            java.lang.reflect.Type parameter;
            if (m.isVarArgs() && i >= parameters.length - 1) {
                java.lang.reflect.Type array = parameters[parameters.length - 1];
                if (passed.get(i) == null || passed.get(i).isArray()) {
                    continue;
                }
                parameter = array instanceof java.lang.reflect.GenericArrayType ? ((java.lang.reflect.GenericArrayType) array).getGenericComponentType()
                                                                                : ((Class<?>) array).getComponentType();
            } else if (i < parameters.length) {
                parameter = parameters[i];
            } else {
                return true; // the caller has counted them
            }
            if (!takes(parameter, passed.get(i))) {
                return false;
            }
        }
        return true;
    }

    // -------------------------------------------------------------------------------------- parameters

    /** An argument of the type goes to a parameter declared like this. */
    private boolean takes(java.lang.reflect.Type parameter, ResolvedType argument) {
        argument = argument == null ? null : bound(argument);
        if (argument == null || !isKnown(argument)) {
            return true;
        }
        if (parameter instanceof TypeVariable) {
            return atLeast((TypeVariable<?>) parameter, argument);
        }
        if (parameter instanceof ParameterizedType) {
            List<ResolvedType> given = viewedAs(argument, (Class<?>) ((ParameterizedType) parameter).getRawType());
            java.lang.reflect.Type[] wanted = ((ParameterizedType) parameter).getActualTypeArguments();
            for (int i = 0; given != null && i < given.size() && i < wanted.length; i++) {
                if (!takesArgument(wanted[i], given.get(i))) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean takesArgument(java.lang.reflect.Type wanted, ResolvedType given) {
        if (!isKnown(given) || given.isWildcard()) {
            return true;
        }
        if (wanted instanceof TypeVariable) {
            Binding before = bindings.get(wanted);
            if (before != null && !before.types.stream().allMatch(t -> before.isExact ? erase(t).equals(erase(given))
                                                                                      : isAssignable.test(erase(t), erase(given)))) {
                return false;
            }
            bindings.put((TypeVariable<?>) wanted, new Binding(List.of(given), true));
            return true;
        }
        if (wanted instanceof WildcardType) {
            java.lang.reflect.Type[] lower = ((WildcardType) wanted).getLowerBounds();
            if (lower.length > 0) {
                return reaches(given, lower[0]);
            }
            return takes(((WildcardType) wanted).getUpperBounds()[0], given)
                   && isErasedSubtype(given, ((WildcardType) wanted).getUpperBounds()[0]);
        }
        return isSame(wanted, given);
    }

    /** A type is this one or wider: a {@code Comparator<Object>} can sort strings, a {@code Comparator<Integer>} can not. */
    private boolean reaches(ResolvedType type, java.lang.reflect.Type lower) {
        if (lower instanceof TypeVariable) {
            Binding b = bindings.get(lower);
            return b == null || b.types.stream().allMatch(t -> isAssignable.test(erase(t), erase(type)));
        }
        Class<?> raw = raw(lower);
        return raw == null || isAssignable.test(Type.getType(raw), erase(type));
    }

    private boolean isErasedSubtype(ResolvedType type, java.lang.reflect.Type bound) {
        Class<?> raw = raw(bound);
        return raw == null || isAssignable.test(erase(type), Type.getType(raw));
    }

    private boolean isSame(java.lang.reflect.Type wanted, ResolvedType given) {
        Class<?> raw = raw(wanted);
        if (raw == null) {
            return true;
        }
        if (!Type.getType(raw).equals(erase(given))) {
            return false;
        }
        if (wanted instanceof ParameterizedType) {
            List<ResolvedType> inside = viewedAs(given, raw);
            java.lang.reflect.Type[] arguments = ((ParameterizedType) wanted).getActualTypeArguments();
            for (int i = 0; inside != null && i < arguments.length && i < inside.size(); i++) {
                if (!takesArgument(arguments[i], inside.get(i))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** The variable is this type or a wider one. */
    private boolean atLeast(TypeVariable<?> variable, ResolvedType type) {
        Binding before = bindings.get(variable);
        if (before != null && before.isExact) {
            return isAssignable.test(erase(type), erase(before.types.get(0)));
        }
        List<ResolvedType> all = before == null ? new ArrayList<>() : new ArrayList<>(before.types);
        all.add(type);
        bindings.put(variable, new Binding(all, false));
        return true;
    }

    // ------------------------------------------------------------------------------------------ result

    /** A result declared like this can be used as the type. */
    private boolean gives(java.lang.reflect.Type declared, ResolvedType wanted) {
        wanted = bound(wanted);
        if (!isKnown(wanted) || wanted.isPrimitive()) {
            return true;
        }
        if (declared instanceof TypeVariable) {
            Binding b = bindings.get(declared);
            ResolvedType result = wanted;
            return b == null || b.types.stream().allMatch(t -> isAssignable.test(erase(t), erase(result)) && haveSame(result, t));
        }
        if (declared instanceof ParameterizedType) {
            ParameterizedType p = (ParameterizedType) declared;
            return givesArguments(superArguments((Class<?>) p.getRawType(), Arrays.asList(p.getActualTypeArguments()), nameOf(wanted)), wanted);
        }
        return true; // without type arguments the erased types say it all
    }

    private boolean givesArguments(List<java.lang.reflect.Type> given, ResolvedType wanted) {
        if (given == null || !wanted.isReferenceType()) {
            return true;
        }
        List<ResolvedType> arguments = wanted.asReferenceType().typeParametersValues();
        for (int i = 0; i < given.size() && i < arguments.size(); i++) {
            if (!givesArgument(given.get(i), arguments.get(i))) {
                return false;
            }
        }
        return true;
    }

    private boolean givesArgument(java.lang.reflect.Type declared, ResolvedType wanted) {
        if (declared == null || !isKnown(wanted)) {
            return true;
        }
        if (declared instanceof TypeVariable) {
            Binding b = bindings.get(declared);
            if (b == null) {
                return true;
            }
            if (b.isExact || (wanted.isWildcard() && wanted.asWildcard().isBounded() && wanted.asWildcard().isExtends())) {
                return b.types.stream().allMatch(t -> contains(wanted, t));
            }
            return wanted.isWildcard() || b.types.stream().allMatch(t -> isAssignable.test(erase(t), erase(wanted)));
        }
        Class<?> raw = raw(declared);
        if (raw == null || declared instanceof WildcardType || wanted.isWildcard()) {
            return true;
        }
        if (!Type.getType(raw).equals(erase(wanted))) {
            return false;
        }
        return !(declared instanceof ParameterizedType)
               || givesArguments(Arrays.asList(((ParameterizedType) declared).getActualTypeArguments()), wanted);
    }

    /** Whether a type has the type arguments that another has, for as far as the two have the same class. */
    boolean haveSame(ResolvedType wanted, ResolvedType given) {
        List<ResolvedType> own = wanted.isReferenceType() ? viewedAs(given, wanted.asReferenceType().getQualifiedName()) : null;
        List<ResolvedType> arguments = own == null ? List.of() : wanted.asReferenceType().typeParametersValues();
        for (int i = 0; i < arguments.size() && i < own.size(); i++) {
            if (!contains(arguments.get(i), own.get(i))) {
                return false;
            }
        }
        return true;
    }

    /** Whether a type argument allows another (JLS 4.5.1). */
    private boolean contains(ResolvedType wanted, ResolvedType given) {
        if (!isKnown(wanted) || !isKnown(given) || given.isWildcard()) {
            return true;
        }
        if (!wanted.isWildcard()) {
            return erase(wanted).equals(erase(given)) && haveSame(wanted, given);
        }
        if (!wanted.asWildcard().isBounded()) {
            return true;
        }
        Type limit = erase(wanted.asWildcard().getBoundedType());
        return wanted.asWildcard().isExtends() ? isAssignable.test(erase(given), limit) : isAssignable.test(limit, erase(given));
    }

    // ----------------------------------------------------------------------------------- types and classes

    /**
     * The type arguments that a class has as another one it extends or implements: an {@code ArrayList<E>} is a
     * {@code Collection<E>}. Null if it is not one; an argument that is not worked out is null.
     */
    private static List<java.lang.reflect.Type> superArguments(Class<?> from, List<? extends java.lang.reflect.Type> arguments, String name) {
        if (name == null) {
            return null;
        }
        if (name.equals(from.getCanonicalName())) {
            return new ArrayList<>(arguments);
        }
        List<java.lang.reflect.Type> parents = new ArrayList<>(Arrays.asList(from.getGenericInterfaces()));
        if (from.getGenericSuperclass() != null) {
            parents.add(from.getGenericSuperclass());
        }
        List<TypeVariable<?>> variables = Arrays.asList(from.getTypeParameters());
        for (java.lang.reflect.Type parent : parents) {
            List<java.lang.reflect.Type> own = new ArrayList<>();
            if (parent instanceof ParameterizedType) {
                for (java.lang.reflect.Type a : ((ParameterizedType) parent).getActualTypeArguments()) {
                    int index = variables.indexOf(a);
                    own.add(a instanceof Class ? a : index >= 0 && index < arguments.size() ? arguments.get(index) : null);
                }
            }
            List<java.lang.reflect.Type> found = superArguments(raw(parent), own, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static String nameOf(ResolvedType t) {
        return t.isReferenceType() ? t.asReferenceType().getQualifiedName() : null;
    }

    private static Class<?> raw(java.lang.reflect.Type t) {
        return t instanceof Class ? (Class<?>) t : t instanceof ParameterizedType ? (Class<?>) ((ParameterizedType) t).getRawType() : null;
    }

    private static List<ResolvedType> viewedAs(ResolvedType type, Class<?> as) {
        return viewedAs(type, String.valueOf(as.getCanonicalName()));
    }

    /** The type arguments of a type as one it extends or implements, or null. */
    private static List<ResolvedType> viewedAs(ResolvedType type, String qualifiedName) {
        if (!type.isReferenceType()) {
            return null;
        }
        ResolvedReferenceType view = IrBuilder.viewedAs(type.asReferenceType(), qualifiedName);
        return view.getQualifiedName().equals(qualifiedName) ? view.typeParametersValues() : null;
    }

    private static ResolvedType bound(ResolvedType t) {
        return t.isWildcard() && t.asWildcard().isBounded() ? t.asWildcard().getBoundedType() : t;
    }

    /** Whether it is a type, and not something the solver has yet to infer. */
    private static boolean isKnown(ResolvedType t) {
        return !IrBuilder.mentionsTypeVariable(t) && !t.isNull();
    }

    private Type erase(ResolvedType t) {
        Type erased = erase.apply(t);
        return JvmTypes.isPrimitive(erased) ? JvmTypes.wrapper(erased) : erased;
    }
}
