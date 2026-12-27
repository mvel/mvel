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

import org.objectweb.asm.Type;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiPredicate;

import static org.mvel3.bytecode.JvmTypes.isPrimitive;
import static org.mvel3.bytecode.JvmTypes.isReference;
import static org.mvel3.bytecode.JvmTypes.unboxed;
import static org.mvel3.bytecode.JvmTypes.wrapper;

/**
 * Chooses the method or constructor that a call refers to, from the classes as the JVM has them and the
 * erased types of the arguments. The builder asks here when the symbol solver cannot say.
 *
 * <p>The choice follows the three phases of the Java Language Specification (15.12.2): first without boxing,
 * then with it, then with variable arguments; in the first phase that finds a method, the most specific one.
 * Only erased types are known here, so a generic method is judged by the bounds of its type variables. That
 * can find a method applicable where javac, which knows the type arguments, would not. An answer of "none"
 * or "more than one" is always safe: the unit then goes to javac.
 */
final class Overloads {

    /** What is known of one argument before the method is chosen. */
    static final class Argument {
        /** The erased type; null for a lambda or a method reference, which get their type from the method. */
        final Type type;
        /** A bare {@code null}, which fits every reference type. */
        final boolean isNull;
        /** For a lambda, how many parameters it has; otherwise -1. */
        final int lambdaParameters;

        private Argument(Type type, boolean isNull, int lambdaParameters) {
            this.type = type;
            this.isNull = isNull;
            this.lambdaParameters = lambdaParameters;
        }

        static Argument of(Type type) {
            return new Argument(type, false, -1);
        }

        static Argument ofNull() {
            return new Argument(null, true, -1);
        }

        static Argument lambda(int parameters) {
            return new Argument(null, false, parameters);
        }

        static Argument methodReference() {
            return new Argument(null, false, -1);
        }

        boolean needsTarget() {
            return type == null && !isNull;
        }
    }

    private final BiPredicate<Type, Type> isSubtype;

    /** @param isSubtype whether a value of the first reference type can be used as the second */
    Overloads(BiPredicate<Type, Type> isSubtype) {
        this.isSubtype = isSubtype;
    }

    /** The public methods of a class with the given name, without the bridges javac never sees. */
    static List<Method> methods(Class<?> owner, String name, boolean wantStatic) {
        List<Method> result = new ArrayList<>();
        addMethods(owner.getMethods(), name, wantStatic, result);
        if (owner.isInterface() && !wantStatic) {
            // every interface has the public methods of Object
            addMethods(Object.class.getMethods(), name, false, result);
        }
        // Within the classes being compiled every method can be called.
        for (Class<?> c = owner; c != null && ClassHierarchy.isStub(c); c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                boolean isNew = !Modifier.isPublic(m.getModifiers()) && (c == owner || !Modifier.isPrivate(m.getModifiers()))
                                && result.stream().noneMatch(known -> Arrays.equals(known.getParameterTypes(), m.getParameterTypes()));
                if (isNew) {
                    addMethods(new Method[] {m}, name, wantStatic, result);
                }
            }
        }
        return result;
    }

    private static void addMethods(Method[] methods, String name, boolean wantStatic, List<Method> into) {
        for (Method m : methods) {
            if (m.getName().equals(name) && !m.isBridge() && !m.isSynthetic() && Modifier.isStatic(m.getModifiers()) == wantStatic) {
                into.add(m);
            }
        }
    }

    /** All public methods of a class with the given name, static or not. */
    static List<Method> named(Class<?> owner, String name) {
        List<Method> result = methods(owner, name, false);
        result.addAll(methods(owner, name, true));
        return result;
    }

    /**
     * Whether the type of one argument has a say in which method is called: some of those that take that many
     * arguments differ in the parameter it goes to.
     */
    static boolean dependsOn(List<? extends Executable> candidates, int argumentCount, int argument) {
        Class<?> seen = null;
        for (Executable candidate : candidates) {
            Class<?>[] parameters = candidate.getParameterTypes();
            boolean fixed = parameters.length == argumentCount;
            if (!fixed && !(candidate.isVarArgs() && argumentCount >= parameters.length - 1)) {
                continue;
            }
            Class<?> parameter;
            if (candidate.isVarArgs() && argument >= parameters.length - 1) {
                if (fixed) {
                    return true; // the array itself, or its only element
                }
                parameter = parameters[parameters.length - 1].getComponentType();
            } else {
                parameter = parameters[argument];
            }
            if (seen != null && seen != parameter) {
                return true;
            }
            seen = parameter;
        }
        return false;
    }

    /**
     * Those of the candidates that take the arguments whose types are known.
     *
     * @param known the type of each argument, null where it is not known
     */
    List<Executable> possible(List<? extends Executable> candidates, List<Type> known) {
        List<Executable> result = new ArrayList<>();
        for (Executable candidate : candidates) {
            Class<?>[] parameters = candidate.getParameterTypes();
            boolean takesAll = parameters.length == known.size() || (candidate.isVarArgs() && known.size() >= parameters.length - 1);
            for (int i = 0; takesAll && i < known.size(); i++) {
                Type type = known.get(i);
                takesAll = type == null
                           || (parameters.length == known.size() && converts(type, Type.getType(parameters[i]), true))
                           || (candidate.isVarArgs() && converts(type, Type.getType(parameterAt(parameters, i, true)), true));
            }
            if (takesAll) {
                result.add(candidate);
            }
        }
        return result;
    }

    /**
     * The method or constructor with the given erased parameters, as the class has it; of several, declared in
     * the class and in what it extends, the one furthest down. Null if there is none.
     */
    static Executable find(Class<?> owner, String name, String descriptor) {
        Type[] wanted = Type.getArgumentTypes(descriptor);
        List<Executable> all = new ArrayList<>();
        if (name.equals("<init>")) {
            all.addAll(Arrays.asList(owner.getDeclaredConstructors()));
        } else {
            all.addAll(Arrays.asList(owner.getMethods()));
            for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
                all.addAll(Arrays.asList(c.getDeclaredMethods()));
            }
            if (owner.isInterface()) {
                all.addAll(Arrays.asList(Object.class.getMethods()));
            }
        }
        Executable found = null;
        for (Executable e : all) {
            Class<?>[] parameters = e.getParameterTypes();
            boolean same = !e.isSynthetic() && (e instanceof Constructor || e.getName().equals(name)) && parameters.length == wanted.length;
            for (int i = 0; same && i < wanted.length; i++) {
                same = Type.getType(parameters[i]).equals(wanted[i]);
            }
            if (same && (found == null || found.getDeclaringClass().isAssignableFrom(e.getDeclaringClass()))) {
                found = e;
            }
        }
        return found;
    }

    static List<Constructor<?>> constructors(Class<?> owner) {
        return Arrays.asList(ClassHierarchy.isStub(owner) ? owner.getDeclaredConstructors() : owner.getConstructors());
    }

    /**
     * The one method of a functional interface, or null if the class is not one or it cannot be told here.
     */
    static Method functionalMethod(Class<?> type) {
        if (!type.isInterface()) {
            return null;
        }
        Method found = null;
        for (Method m : type.getMethods()) {
            if (!Modifier.isAbstract(m.getModifiers()) || isMethodOfObject(m)) {
                continue;
            }
            if (found == null) {
                found = m;
            } else if (!found.getName().equals(m.getName()) || !Arrays.equals(found.getParameterTypes(), m.getParameterTypes())) {
                return null;
            } else if (found.getReturnType().isAssignableFrom(m.getReturnType())) {
                found = m;
            }
        }
        return found;
    }

    private static boolean isMethodOfObject(Method m) {
        try {
            return Modifier.isPublic(Object.class.getMethod(m.getName(), m.getParameterTypes()).getModifiers());
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /**
     * @return the method or constructor the arguments select, or null if none is applicable or more than one
     *         is and none of them is the most specific
     */
    <E extends Executable> E choose(List<E> candidates, List<Argument> arguments) {
        for (int phase = 1; phase <= 3; phase++) {
            List<E> applicable = new ArrayList<>();
            for (E candidate : candidates) {
                if (isApplicable(candidate, arguments, phase)) {
                    applicable.add(candidate);
                }
            }
            if (!applicable.isEmpty()) {
                return mostSpecific(applicable, arguments.size(), phase == 3);
            }
        }
        return null;
    }

    private boolean isApplicable(Executable candidate, List<Argument> arguments, int phase) {
        Class<?>[] parameters = candidate.getParameterTypes();
        boolean spread = phase == 3;
        if (spread ? !candidate.isVarArgs() || arguments.size() < parameters.length - 1 : arguments.size() != parameters.length) {
            return false;
        }
        for (int i = 0; i < arguments.size(); i++) {
            if (!accepts(parameterAt(parameters, i, spread), arguments.get(i), phase > 1)) {
                return false;
            }
        }
        return true;
    }

    /** The type of the parameter an argument goes to; with variable arguments, the last ones go to the element. */
    private static Class<?> parameterAt(Class<?>[] parameters, int i, boolean spread) {
        if (spread && i >= parameters.length - 1) {
            return parameters[parameters.length - 1].getComponentType();
        }
        return parameters[i];
    }

    private boolean accepts(Class<?> parameter, Argument argument, boolean boxing) {
        if (argument.needsTarget()) {
            Method method = functionalMethod(parameter);
            return method != null && (argument.lambdaParameters < 0 || argument.lambdaParameters == method.getParameterCount());
        }
        Type to = Type.getType(parameter);
        if (argument.isNull) {
            return isReference(to);
        }
        return converts(argument.type, to, boxing);
    }

    /** Whether a value of one type can be passed where the other is expected (JLS 5.3). */
    boolean converts(Type from, Type to, boolean boxing) {
        if (from.equals(to)) {
            return true;
        }
        if (isPrimitive(from) && isPrimitive(to)) {
            return IrBuilder.widens(from, to);
        }
        if (isReference(from) && isReference(to)) {
            return isSubtype.test(from, to);
        }
        if (!boxing) {
            return false;
        }
        if (isPrimitive(from) && isReference(to)) {
            return isSubtype.test(wrapper(from), to);
        }
        if (isReference(from) && isPrimitive(to)) {
            Type primitive = unboxed(from);
            return primitive != null && (primitive.equals(to) || IrBuilder.widens(primitive, to));
        }
        return false;
    }

    private <E extends Executable> E mostSpecific(List<E> applicable, int argumentCount, boolean spread) {
        E best = null;
        for (E candidate : applicable) {
            boolean beatsAll = true;
            for (E other : applicable) {
                if (other != candidate && !isAsSpecific(candidate, other, argumentCount, spread)) {
                    beatsAll = false;
                    break;
                }
            }
            if (!beatsAll) {
                continue;
            }
            if (best == null) {
                best = candidate;
            } else if (!sameParameters(best, candidate)) {
                return null;
            } else if (overrides(candidate, best)) {
                best = candidate;
            }
        }
        return best;
    }

    private boolean isAsSpecific(Executable a, Executable b, int argumentCount, boolean spread) {
        Class<?>[] pa = a.getParameterTypes();
        Class<?>[] pb = b.getParameterTypes();
        for (int i = 0; i < argumentCount; i++) {
            Type ta = Type.getType(parameterAt(pa, i, spread));
            Type tb = Type.getType(parameterAt(pb, i, spread));
            if (!converts(ta, tb, false)) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameParameters(Executable a, Executable b) {
        return Arrays.equals(a.getParameterTypes(), b.getParameterTypes());
    }

    /** Of two methods with the same parameters, inherited along different ways: whether the first is the one to call. */
    private static boolean overrides(Executable a, Executable b) {
        if (a instanceof Method && b instanceof Method) {
            Class<?> ra = ((Method) a).getReturnType();
            Class<?> rb = ((Method) b).getReturnType();
            if (ra != rb) {
                return rb.isAssignableFrom(ra);
            }
        }
        return b.getDeclaringClass().isAssignableFrom(a.getDeclaringClass()) && a.getDeclaringClass() != b.getDeclaringClass();
    }
}
