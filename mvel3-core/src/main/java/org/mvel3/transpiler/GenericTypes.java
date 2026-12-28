package org.mvel3.transpiler;

import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * The types of properties, methods and elements, with their type arguments: that of <code>names.get(0)</code> is
 * String if <code>names</code> is a <code>List&lt;String&gt;</code>. In each method null stands for a type that is not
 * known.
 */
final class GenericTypes {

    /** A class with type arguments, which are null where they are not known. */
    private record Generic(Class<?> raw, Type[] arguments) implements ParameterizedType {
        @Override
        public Type[] getActualTypeArguments() {
            return arguments;
        }

        @Override
        public Type getRawType() {
            return raw;
        }

        @Override
        public Type getOwnerType() {
            return null;
        }
    }

    private GenericTypes() {}

    static Type of(Class<?> raw, Type... arguments) {
        return new Generic(raw, arguments);
    }

    static Class<?> classOf(Type type) {
        if (type instanceof Class<?> known) {return known;}
        if (type instanceof ParameterizedType generic) {return (Class<?>) generic.getRawType();}
        if (type instanceof WildcardType wildcard) {return classOf(wildcard.getUpperBounds()[0]);}
        if (type instanceof GenericArrayType array) {
            Class<?> component = classOf(array.getGenericComponentType());
            return component == null ? null : component.arrayType();
        }
        return null;
    }

    /** The type of <code>object.name</code>. */
    static Type property(Type owner, String name) {
        Class<?> type = classOf(owner);
        if (type == null) {return null;}
        if (type.isArray()) {return name.equals("length") ? int.class : null;}
        if (Map.class.isAssignableFrom(type)) {return argument(owner, Map.class, 1);}
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        for (String getter : List.of("get" + capitalized, "is" + capitalized, name)) {
            for (Method method : type.getMethods()) {
                if (method.getName().equals(getter) && method.getParameterCount() == 0 && !method.isBridge()) {
                    return ofMember(owner, method.getDeclaringClass(), method.getGenericReturnType());
                }
            }
        }
        return field(owner, name);
    }

    static Type field(Type owner, String name) {
        if (owner == null) {return null;}
        try {
            Field field = classOf(owner).getField(name);
            return ofMember(owner, field.getDeclaringClass(), field.getGenericType());
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    /** The type of <code>object.name(...)</code>, if it is the same for each method that may be called. */
    static Type method(Type owner, String name, int argumentCount) {
        Class<?> type = classOf(owner);
        if (type == null || type.isPrimitive() || type.isArray()) {return null;}
        Type result = null;
        List<Method> methods = Arrays.stream(type.getMethods()).filter(method -> method.getName().equals(name) && !method.isBridge()).toList();
        if (methods.isEmpty() && type.isInterface()) {
            methods = Arrays.stream(Object.class.getMethods()).filter(method -> method.getName().equals(name)).toList();
        }
        for (Method method : methods) {
            if (method.isVarArgs()) {return null;}
            if (method.getParameterCount() != argumentCount) {continue;}
            Type returned = method.getName().equals("getClass") ? null : ofMember(owner, method.getDeclaringClass(), method.getGenericReturnType());
            if (returned == null || result != null && classOf(result) != classOf(returned)) {return null;}
            result = returned;
        }
        return result;
    }

    /** The type of a parameter of the lambda that is an argument of <code>object.name(...)</code>. */
    static Type lambdaParameter(Type owner, String name, int argumentCount, int argument, int parameterCount, int parameter) {
        Class<?> type = classOf(owner);
        if (type == null) {return null;}
        Type result = null;
        for (Method method : type.getMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != argumentCount || method.isBridge()) {continue;}
            Type     function = method.getGenericParameterTypes()[argument];
            Class<?> declared = method.getParameterTypes()[argument];
            Method   called   = Arrays.stream(declared.getMethods()).filter(m -> Modifier.isAbstract(m.getModifiers()) && !isMethodOfObject(m))
                                      .findFirst().orElse(null);
            if (called == null || called.getParameterCount() != parameterCount) {continue;}
            Type found = ofMember(ofMember(owner, method.getDeclaringClass(), function), called.getDeclaringClass(),
                                  called.getGenericParameterTypes()[parameter]);
            if (found == null || result != null && classOf(result) != classOf(found)) {return null;}
            result = found;
        }
        return result;
    }

    private static boolean isMethodOfObject(Method method) {
        return Arrays.stream(Object.class.getMethods()).anyMatch(
                other -> other.getName().equals(method.getName()) && Arrays.equals(other.getParameterTypes(), method.getParameterTypes()));
    }

    /** The type of <code>object[index]</code>. */
    static Type element(Type owner) {
        Class<?> type = classOf(owner);
        if (type == null) {return null;}
        if (type.isArray()) {
            return owner instanceof GenericArrayType array ? array.getGenericComponentType() : type.getComponentType();
        }
        return Map.class.isAssignableFrom(type) ? argument(owner, Map.class, 1)
               : List.class.isAssignableFrom(type) ? argument(owner, List.class, 0) : null;
    }

    /** The type of the values that a loop over the object gets. */
    static Type looped(Type owner) {
        Class<?> type = classOf(owner);
        return type != null && Iterable.class.isAssignableFrom(type) ? argument(owner, Iterable.class, 0)
               : type != null && type.isArray() ? element(owner) : null;
    }

    private static Type argument(Type owner, Class<?> declaring, int index) {
        return ofMember(owner, declaring, declaring.getTypeParameters()[index]);
    }

    /** The type that a member of the declaring class has in the owner, which is of that class or a subclass. */
    private static Type ofMember(Type owner, Class<?> declaring, Type type) {
        if (type instanceof Class<?>) {return type;}
        Type view = viewAs(owner, declaring);
        if (view instanceof Class<?>) { // without type arguments
            return type instanceof TypeVariable<?> variable && variable.getGenericDeclaration() != declaring ? null : withoutArguments(type);
        }
        return view == null ? null : resolve(type, (ParameterizedType) view, declaring);
    }

    /** The type in a class that is used without type arguments, as in <code>List list</code>. */
    private static Class<?> withoutArguments(Type type) {
        Class<?> bound = boundOf(type);
        return bound == Object.class ? OperandRules.Any.class : bound;
    }

    private static Class<?> boundOf(Type type) {
        return type instanceof TypeVariable<?> variable ? boundOf(variable.getBounds()[0]) : classOf(type);
    }

    private static Type resolve(Type type, ParameterizedType view, Class<?> declaring) {
        if (type instanceof TypeVariable<?> variable) {
            int index = Arrays.asList(declaring.getTypeParameters()).indexOf(variable);
            Type argument = index < 0 ? null : view.getActualTypeArguments()[index];
            return argument instanceof WildcardType wildcard ? wildcard.getUpperBounds()[0] : argument;
        }
        if (type instanceof WildcardType wildcard) { // the argument of a Predicate<? super T> is a T
            return resolve(wildcard.getLowerBounds().length > 0 ? wildcard.getLowerBounds()[0] : wildcard.getUpperBounds()[0], view, declaring);
        }
        if (type instanceof ParameterizedType generic) {
            return of((Class<?>) generic.getRawType(),
                      Arrays.stream(generic.getActualTypeArguments()).map(argument -> resolve(argument, view, declaring)).toArray(Type[]::new));
        }
        if (type instanceof GenericArrayType array) {
            Class<?> component = classOf(resolve(array.getGenericComponentType(), view, declaring));
            return component == null ? null : component.arrayType();
        }
        return type;
    }

    /** The type with which the owner extends or implements the declaring class. */
    private static Type viewAs(Type owner, Class<?> declaring) {
        Class<?> type = classOf(owner);
        if (type == null || type == declaring) {return owner;}
        if (type.getTypeParameters().length > 0 && owner instanceof Class<?>) {return declaring;} // everything it extends is without arguments too
        for (Type parent : parentsOf(type)) {
            if (!declaring.isAssignableFrom(classOf(parent))) {continue;}
            return viewAs(owner instanceof ParameterizedType generic ? resolve(parent, generic, type) : parent, declaring);
        }
        return null;
    }

    private static List<Type> parentsOf(Class<?> type) {
        List<Type> parents = new java.util.ArrayList<>(Arrays.asList(type.getGenericInterfaces()));
        if (type.getGenericSuperclass() != null) {parents.add(0, type.getGenericSuperclass());}
        return parents;
    }

    /** The type of the result of a calculation with two numbers. */
    static Class<?> calculated(Class<?> left, Class<?> right, boolean isShift) {
        if (left == OperandRules.Any.class && right != null || right == OperandRules.Any.class && left != null) {return OperandRules.Any.class;}
        if (!isNumber(left) || !isNumber(right)) {return null;}
        if (isShift) {return left == BigInteger.class || unboxed(left) == long.class ? left : int.class;}
        List<Class<?>> both = List.of(unboxed(left), unboxed(right));
        boolean isFraction = both.contains(double.class) || both.contains(float.class);
        if (both.contains(BigDecimal.class) || both.contains(BigInteger.class) && isFraction) {return BigDecimal.class;}
        return both.contains(BigInteger.class) ? BigInteger.class : both.contains(double.class) ? double.class
               : both.contains(float.class) ? float.class : both.contains(long.class) ? long.class : int.class;
    }

    private static boolean isNumber(Class<?> type) {
        return type == BigDecimal.class || type == BigInteger.class
               || type != null && unboxed(type).isPrimitive() && unboxed(type) != boolean.class && type != void.class && type != Void.class;
    }

    private static Class<?> unboxed(Class<?> type) {
        return type == BigDecimal.class || type.isPrimitive() ? type : java.lang.invoke.MethodType.methodType(type).unwrap().returnType();
    }
}
