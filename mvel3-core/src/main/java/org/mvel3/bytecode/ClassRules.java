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

import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

import static org.mvel3.bytecode.JvmTypes.erase;
import static org.mvel3.bytecode.JvmTypes.internalName;
import static org.mvel3.bytecode.JvmTypes.isReference;

/**
 * What a class has to do with the classes and interfaces it extends: which of its methods override which, so that the
 * JVM can be given the bridges it needs; and whether it does so by the rules of Java. The JVM knows few of them, and
 * would run a class that javac refuses.
 */
final class ClassRules {

    /** A method that is needed because one that is overridden has another descriptor. */
    record Bridge(Ir.MethodDef target, String descriptor) { }

    private static final int ACCESS = Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE;

    private final ClassHierarchy hierarchy;
    private final BiPredicate<Type, Type> isAssignable;
    private final Ir.ClassDef cls;
    private final String packageName;

    ClassRules(ClassHierarchy hierarchy, BiPredicate<Type, Type> isAssignable, Ir.ClassDef cls, String packageName) {
        this.hierarchy = hierarchy;
        this.isAssignable = isAssignable;
        this.cls = cls;
        this.packageName = packageName;
    }

    private static UnsupportedConstructException broken(String detail) {
        return new UnsupportedConstructException("class that breaks a rule", detail);
    }

    // ----------------------------------------------------------------------------------------- overriding

    /**
     * The bridges the class needs: {@code Double eval(Map)} does not override {@code Object eval(Object)} for the JVM
     * until a bridge says so.
     *
     * @param written   the methods as they stand in the source, for those of the class that do
     * @param ancestors all that the class extends and implements, with their type arguments
     */
    List<Bridge> bridges(Map<Ir.MethodDef, MethodDeclaration> written, List<ResolvedReferenceType> ancestors, boolean isChecked) {
        Map<String, Ir.MethodDef> existing = new HashMap<>();
        for (Ir.MethodDef m : cls.methods) {
            existing.put(m.name + m.descriptor, m);
        }
        List<Bridge> bridges = new ArrayList<>();
        for (Ir.MethodDef m : cls.methods) {
            if (m.name.startsWith("<") || (!isChecked && (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0)) {
                continue;
            }
            Type[] params = Type.getArgumentTypes(m.descriptor);
            boolean overridesAny = false;
            for (ResolvedReferenceType ancestor : ancestors) {
                ResolvedReferenceTypeDeclaration declaration = ancestor.getTypeDeclaration().orElse(null);
                for (ResolvedMethodDeclaration inherited : declaration == null ? Set.<ResolvedMethodDeclaration>of() : declaration.getDeclaredMethods()) {
                    if (!inherited.getName().equals(m.name) || inherited.getNumberOfParams() != params.length || (!isChecked && inherited.isStatic())) {
                        continue;
                    }
                    String descriptor = JvmTypes.descriptor(inherited, erase(inherited.getReturnType()));
                    boolean overrides = true;
                    for (int i = 0; i < params.length && overrides; i++) {
                        Type seen = erase(ancestor.useThisTypeParametersOnTheGivenType(inherited.getParam(i).getType()));
                        overrides = seen.equals(params[i]);
                    }
                    if (isChecked) {
                        Executable found = hierarchy.load(internalName(declaration)) == null ? null
                                           : Overloads.find(hierarchy.load(internalName(declaration)), m.name, descriptor);
                        if (found == null) {
                            throw broken("cannot find " + inherited.getName() + " of " + declaration.getQualifiedName());
                        }
                        if (!isInherited(found)) {
                            continue;
                        }
                        if (!overrides) {
                            if (Arrays.equals(Type.getArgumentTypes(descriptor), params)) {
                                throw broken(m.name + " has the erasure of an inherited method that it does not override");
                            }
                            continue;
                        }
                        if (java.lang.reflect.Modifier.isStatic(found.getModifiers()) && found.getDeclaringClass().isInterface()) {
                            continue; // is not inherited
                        }
                        mayOverride(m, written.get(m), found, inherited, ancestor);
                        if ((m.access & Opcodes.ACC_STATIC) != 0) {
                            continue; // it hides the other one
                        }
                    }
                    if (!overrides) {
                        continue;
                    }
                    overridesAny = true;
                    Ir.MethodDef same = existing.putIfAbsent(m.name + descriptor, m);
                    if (same == null) {
                        bridges.add(new Bridge(m, descriptor));
                    } else if (isChecked && same != m) {
                        throw broken("two methods for " + m.name + descriptor);
                    }
                }
            }
            if (isChecked && written.get(m) != null && !overridesAny
                && written.get(m).getAnnotations().stream().anyMatch(a -> isOverride(a))) {
                throw broken(m.name + " overrides nothing");
            }
        }
        return bridges;
    }

    private boolean isInherited(Executable m) {
        int modifiers = m.getModifiers();
        return java.lang.reflect.Modifier.isPublic(modifiers) || java.lang.reflect.Modifier.isProtected(modifiers)
               || (!java.lang.reflect.Modifier.isPrivate(modifiers) && m.getDeclaringClass().getPackageName().equals(packageName));
    }

    /** Refuses what JLS 8.4.8.3 does. */
    private void mayOverride(Ir.MethodDef m, MethodDeclaration source, Executable found, ResolvedMethodDeclaration inherited, ResolvedReferenceType ancestor) {
        int modifiers = found.getModifiers();
        if (java.lang.reflect.Modifier.isFinal(modifiers) || java.lang.reflect.Modifier.isStatic(modifiers) != ((m.access & Opcodes.ACC_STATIC) != 0)) {
            throw broken(m.name + " cannot replace a method that is final, or static where the other one is not");
        }
        if (strength(m.access) < strength(modifiers)) {
            throw broken(m.name + " is less visible than the method it overrides");
        }
        int variables = inherited.getTypeParameters().size();
        if (variables > 0 || (source != null && !source.getTypeParameters().isEmpty())) {
            throw broken(m.name + " overrides a method with type variables");
        }
        Type own = Type.getReturnType(m.descriptor);
        ResolvedType declared = inherited.getReturnType();
        ResolvedType wanted = declared.isVoid() ? declared : ancestor.useThisTypeParametersOnTheGivenType(declared);
        Type result = erase(wanted);
        if (isReference(own) && isReference(result) ? !isAssignable.test(own, result) : !own.equals(result)) {
            throw broken(m.name + " returns " + own.getClassName() + ", not " + result.getClassName());
        }
        if (source != null && isReference(own) && wanted.isReferenceType() && !IrBuilder.mentionsTypeVariable(wanted)) {
            ResolvedType returned = source.getType().resolve();
            if (IrBuilder.mentionsOwnVariable(returned)) {
                throw broken(m.name + " returns " + returned.describe() + ", not " + wanted.describe());
            }
            if (!new TypeArguments(JvmTypes::erase, isAssignable).haveSame(wanted, returned)) {
                throw broken(m.name + " returns other type arguments than the method it overrides");
            }
        }
        if (source != null && IrBuilder.mentionsOwnVariable(wanted) && !IrBuilder.isSameWithVariables(wanted, source.getType().resolve())) {
            throw broken(m.name + " returns something else than " + wanted.describe());
        }
        for (int i = 0; source != null && i < source.getParameters().size(); i++) {
            ResolvedType seen = ancestor.useThisTypeParametersOnTheGivenType(inherited.getParam(i).getType());
            Parameter parameter = source.getParameter(i);
            boolean hasArguments = parameter.getType().isClassOrInterfaceType() && parameter.getType().asClassOrInterfaceType().getTypeArguments().isPresent();
            if (hasArguments && !IrBuilder.isSameWithVariables(seen, parameter.getType().resolve())) {
                throw broken(m.name + " takes other type arguments than the method it overrides");
            }
        }
        for (String thrown : m.exceptions) {
            if (hierarchy.isChecked(thrown)
                && Arrays.stream(found.getExceptionTypes()).noneMatch(allowed -> hierarchy.isSubtype(thrown, Type.getInternalName(allowed)))) {
                throw broken(m.name + " throws " + thrown + ", which the method it overrides does not");
            }
        }
    }

    private static int strength(int access) {
        return (access & Opcodes.ACC_PUBLIC) != 0 ? 3 : (access & Opcodes.ACC_PROTECTED) != 0 ? 2 : (access & Opcodes.ACC_PRIVATE) != 0 ? 0 : 1;
    }

    // ------------------------------------------------------------------------------------ what is left open

    /**
     * Refuses a class that is not abstract and does not have all the methods that it should, and one that gets the same
     * method from two interfaces. To be called when the class has its bridges.
     */
    void checkIsComplete() {
        Set<Class<?>> all = new LinkedHashSet<>();
        collect(cls.superName, all);
        cls.interfaces.forEach(i -> collect(i, all));
        boolean isAbstract = (cls.access & Opcodes.ACC_ABSTRACT) != 0;
        Set<String> own = new HashSet<>();
        for (Ir.MethodDef m : cls.methods) {
            if ((m.access & Opcodes.ACC_ABSTRACT) == 0) {
                own.add(m.name + m.descriptor);
            } else if (!isAbstract) {
                throw broken(m.name + " is abstract in a class that is not");
            }
        }
        Map<String, List<Method>> ofInterfaces = new LinkedHashMap<>();
        for (Class<?> c : all) {
            for (Method m : c.getDeclaredMethods()) {
                int modifiers = m.getModifiers();
                String key = m.getName() + Type.getMethodDescriptor(m);
                if (java.lang.reflect.Modifier.isStatic(modifiers) || java.lang.reflect.Modifier.isPrivate(modifiers) || own.contains(key)) {
                    continue;
                }
                Method ofClass = methodOfClass(m);
                if (c.isInterface() && ofClass == null) {
                    ofInterfaces.computeIfAbsent(m.getName() + Arrays.toString(m.getParameterTypes()), k -> new ArrayList<>()).add(m);
                }
                if (!isAbstract && java.lang.reflect.Modifier.isAbstract(modifiers)
                    && (ofClass != null ? java.lang.reflect.Modifier.isAbstract(ofClass.getModifiers()) || !isAsVisible(ofClass, m)
                                        : all.stream().noneMatch(i -> isDefaultFor(i, m)))) {
                    throw broken("it does not have " + m);
                }
            }
        }
        for (List<Method> same : ofInterfaces.values()) {
            List<Method> last = same.stream().filter(m -> same.stream().noneMatch(
                    other -> other.getDeclaringClass() != m.getDeclaringClass() && m.getDeclaringClass().isAssignableFrom(other.getDeclaringClass()))).toList();
            if (last.stream().map(Method::getDeclaringClass).distinct().count() > 1
                && last.stream().anyMatch(m -> !java.lang.reflect.Modifier.isAbstract(m.getModifiers()))) {
                throw broken("it gets " + last.get(0).getName() + " from more than one interface");
            }
        }
    }

    private void collect(String type, Set<Class<?>> into) {
        Class<?> c = hierarchy.load(type);
        if (c == null) {
            throw broken("extends the unknown class " + type);
        }
        collect(c, into);
    }

    private static void collect(Class<?> c, Set<Class<?>> into) {
        if (c != null && into.add(c)) {
            collect(c.getSuperclass(), into);
            for (Class<?> i : c.getInterfaces()) {
                collect(i, into);
            }
        }
    }

    /** The method that an object of the class gets from the classes it extends, for one that it should have. */
    private Method methodOfClass(Method wanted) {
        for (Class<?> c = hierarchy.load(cls.superName); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(wanted.getName()) && Type.getMethodDescriptor(m).equals(Type.getMethodDescriptor(wanted)) && isInherited(m)
                    && !java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                    return m;
                }
            }
        }
        return null;
    }

    private static boolean isAsVisible(Method m, Method wanted) {
        return strength(m.getModifiers()) >= strength(wanted.getModifiers());
    }

    private static boolean isDefaultFor(Class<?> i, Method wanted) {
        return i.isInterface() && wanted.getDeclaringClass().isAssignableFrom(i)
               && Arrays.stream(i.getDeclaredMethods()).anyMatch(m -> m.isDefault() && m.getName().equals(wanted.getName())
                                                                      && Type.getMethodDescriptor(m).equals(Type.getMethodDescriptor(wanted)));
    }

    // ------------------------------------------------------------------------------------------ the text of it

    /** Refuses two fields of one name, and two methods or constructors with the same parameters. */
    void checkNames() {
        Set<String> names = new HashSet<>();
        for (Ir.FieldDef f : cls.fields) {
            if (!names.add(f.name)) {
                throw broken("two fields " + f.name);
            }
        }
        for (Ir.MethodDef m : cls.methods) {
            if (!names.add(m.name + m.descriptor.substring(0, m.descriptor.indexOf(')') + 1))) {
                throw broken("two methods " + m.name);
            }
        }
    }

    /**
     * Refuses modifiers that Java does not have there, or not together.
     *
     * @param allowed the ones that can stand there
     */
    static int modifiers(NodeList<Modifier> modifiers, Modifier.Keyword... allowed) {
        int flags = 0;
        for (Modifier m : modifiers) {
            if (m.getKeyword() == Modifier.Keyword.SEALED || m.getKeyword() == Modifier.Keyword.NON_SEALED || m.getKeyword() == Modifier.Keyword.DEFAULT) {
                continue;
            }
            int flag = Arrays.asList(allowed).contains(m.getKeyword()) ? IrBuilder.accessFlag(m) : 0;
            if (flag == 0 || (flags & flag) != 0) {
                throw broken("modifier " + m.getKeyword().asString());
            }
            flags |= flag;
        }
        int access          = flags & ACCESS;
        int notWithAbstract = Opcodes.ACC_FINAL | Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNCHRONIZED;
        if (Integer.bitCount(access) > 1
            || (flags & Opcodes.ACC_ABSTRACT) != 0 && (flags & notWithAbstract) != 0
            || (flags & Opcodes.ACC_FINAL) != 0 && (flags & Opcodes.ACC_VOLATILE) != 0) {
            throw broken("modifiers " + modifiers);
        }
        return flags;
    }

    private static boolean isOverride(AnnotationExpr a) {
        return a.getNameAsString().equals("Override") || a.getNameAsString().equals("java.lang.Override");
    }

    /** Refuses annotations other than a single {@code @Override} of a method: reflection may want to see them. */
    static void annotations(NodeList<AnnotationExpr> annotations, boolean isMethod) {
        for (AnnotationExpr a : annotations) {
            if (!isMethod || !isOverride(a) || annotations.size() > 1) {
                throw new UnsupportedConstructException("annotation", a.getNameAsString());
            }
        }
    }
}
