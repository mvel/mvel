package org.mvel3.sandbox;

import org.mvel3.sandbox.MemberDescription.Flag;
import org.mvel3.sandbox.MemberDescription.Kind;

import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Turns types and members into descriptions, without initialising any class. */
final class Describer {

    private final TypeNames names;
    /** A supertype is what it is: {@code OrderLines extends ArrayList} is not described as if it extended {@code List}. */
    private final TypeNames supertypeNames;

    /** @see TypeNames#TypeNames(boolean, Consumer) */
    Describer(boolean hostView, Consumer<Class<?>> mentioned) {
        this.names          = new TypeNames(hostView, mentioned);
        this.supertypeNames = new TypeNames(false, mentioned);
    }

    MemberDescription member(Kind kind, String name, Class<?> owner, Member member, boolean mutable, Charge charge) {
        Set<Flag> flags = EnumSet.noneOf(Flag.class);
        if (Modifier.isStatic(member.getModifiers())) {flags.add(Flag.STATIC);}
        if (mutable) {flags.add(Flag.MUTABLE);}
        String declaredBy = member.getDeclaringClass().getName();
        if (member instanceof Field field) {
            flags.add(Flag.FIELD);
            String       type    = names.erased(field.getType());
            String       generic = names.generic(field.getGenericType());
            boolean      write   = kind == Kind.WRITE;
            return new MemberDescription(kind, name, field.getName(), owner.getName(), declaredBy,
                                         write ? List.of(type) : List.of(), write ? "void" : type, field.getType().descriptorString(),
                                         write ? List.of(generic) : List.of(), write ? "void" : generic,
                                         List.of(), List.of(), flags, charge);
        }
        Executable executable = (Executable) member;
        if (executable.isVarArgs()) {flags.add(Flag.VARARGS);}
        if (Modifier.isAbstract(member.getModifiers())) {flags.add(Flag.ABSTRACT);}
        if (Modifier.isProtected(member.getModifiers())) {flags.add(Flag.PROTECTED);}
        Class<?> result        = owner;
        Type     genericResult = owner;
        if (member instanceof Method method) {
            if (method.isDefault()) {flags.add(Flag.DEFAULT);}
            result        = method.getReturnType();
            genericResult = method.getGenericReturnType();
        }
        return new MemberDescription(kind, name, member instanceof Constructor ? "new" : member.getName(), owner.getName(), declaredBy,
                                     erased(executable.getParameterTypes()), names.erased(result), descriptor(executable),
                                     generic(genericParameterTypes(executable)), names.generic(genericResult),
                                     names.typeParameters(executable.getTypeParameters()), generic(executable.getGenericExceptionTypes()),
                                     flags, charge);
    }

    private static String descriptor(Executable executable) {
        Class<?> result = executable instanceof Method method ? method.getReturnType() : void.class;
        return MethodType.methodType(result, executable.getParameterTypes()).toMethodDescriptorString();
    }

    /** The generic types leave out parameters that the compiler added. Then the erased ones are the right ones. */
    private static Type[] genericParameterTypes(Executable executable) {
        Type[] generic = executable.getGenericParameterTypes();
        return generic.length == executable.getParameterCount() ? generic : executable.getParameterTypes();
    }

    TypeDescription type(Class<?> type, Set<TypeDescription.Flag> given, Charge abstractCharge, Collection<MemberDescription> members) {
        Set<TypeDescription.Flag> flags = EnumSet.noneOf(TypeDescription.Flag.class);
        flags.addAll(given);
        if (Modifier.isAbstract(type.getModifiers())) {flags.add(TypeDescription.Flag.ABSTRACT);}
        if (Modifier.isFinal(type.getModifiers())) {flags.add(TypeDescription.Flag.FINAL);}
        if (type.isSealed()) {flags.add(TypeDescription.Flag.SEALED);}

        boolean      nameable          = flags.contains(TypeDescription.Flag.NAMEABLE);
        boolean      implementable     = flags.contains(TypeDescription.Flag.IMPLEMENTABLE);
        List<String> supertypes        = new ArrayList<>();
        List<String> genericSupertypes = new ArrayList<>();
        if (type.getSuperclass() != null) {
            supertypes.add(supertypeNames.erased(type.getSuperclass()));
            genericSupertypes.add(supertypeNames.generic(type.getGenericSuperclass()));
        }
        Arrays.stream(type.getInterfaces()).map(supertypeNames::erased).forEach(supertypes::add);
        Arrays.stream(type.getGenericInterfaces()).map(supertypeNames::generic).forEach(genericSupertypes::add);

        // What a script cannot use anyway is left out: it would tell about types that are only mentioned
        HostMembers             all         = implementable ? new HostMembers(type) : null;
        Method                  functional  = implementable ? all.functionalMethod() : null;
        List<MemberDescription> toImplement = !implementable ? List.of() : all.methodsToImplement().stream().map(m -> method(type, m, abstractCharge)).toList();
        return new TypeDescription(type.getName(), kindOf(type), flags, names.typeParameters(type.getTypeParameters()), supertypes, genericSupertypes,
                                   functional == null ? null : method(type, functional, abstractCharge),
                                   Arrays.stream(nameable && type.isEnum() ? type.getDeclaredFields() : new Field[0]).filter(Field::isEnumConstant).map(Field::getName).toList(),
                                   Arrays.stream(nameable && type.isRecord() ? type.getRecordComponents() : new RecordComponent[0]).map(RecordComponent::getName).toList(),
                                   toImplement, List.copyOf(members));
    }

    /** A type that a member or type mentions. It has no members and cannot be named, but the solver needs its supertypes. */
    TypeDescription mentioned(Class<?> type) {
        return type(type, Set.of(), Charge.HOST, List.of());
    }

    private MemberDescription method(Class<?> owner, Method method, Charge charge) {
        return member(Kind.METHOD, method.getName(), owner, method, false, charge);
    }

    private static TypeDescription.Kind kindOf(Class<?> type) {
        if (type.isInterface()) {return TypeDescription.Kind.INTERFACE;}
        if (type.isEnum()) {return TypeDescription.Kind.ENUM;}
        return type.isRecord() ? TypeDescription.Kind.RECORD : TypeDescription.Kind.CLASS;
    }

    private List<String> erased(Class<?>[] types) {
        return Arrays.stream(types).map(names::erased).toList();
    }

    private List<String> generic(Type[] types) {
        return Arrays.stream(types).map(names::generic).toList();
    }
}
