package org.mvel3.sandbox;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Finds the members of one type of the host that its grants name. It never picks one of several: that is a mistake of the policy. */
final class HostMembers {

    /** A grant that cannot be given. The message is for the author of the policy. */
    static final class Mistake extends Exception {
        private static final long serialVersionUID = 1L;

        Mistake(String message) {
            super(message, null, false, false);
        }
    }

    private final Class<?>     type;
    private final List<Method> methods;

    HostMembers(Class<?> type) {
        this.type    = type;
        this.methods = methodsOf(type);
    }

    /** The public methods of the type, without bridges that lead to another one. */
    List<Method> methods() {
        return methods;
    }

    /** The property that the method reads as a getter or {@code is} method, or null. */
    static String propertyOf(Method method) {
        if (method.getParameterCount() > 0 || method.getReturnType() == void.class || Modifier.isStatic(method.getModifiers())) {return null;}
        String  name     = method.getName();
        boolean isMethod = method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class;
        int     prefix   = name.startsWith("get") ? 3 : name.startsWith("is") && isMethod ? 2 : 0;
        if (prefix == 0 || name.length() == prefix || !Character.isUpperCase(name.charAt(prefix))) {return null;}
        return Character.toLowerCase(name.charAt(prefix)) + name.substring(prefix + 1);
    }

    Member find(Grant grant) throws Mistake {
        return switch (grant.op()) {
            case READ, READ_MUTABLE -> accessible(reader(grant));
            case WRITE              -> accessible(writer(grant));
            case CALL               -> accessible(method(grant));
            case CONSTRUCT          -> constructor(grant);
            case CONSTANT           -> accessible(constant(grant));
            case IMPLEMENT          -> throw new IllegalArgumentException("not a member");
        };
    }

    // -- properties

    private Member reader(Grant grant) throws Mistake {
        String property = grant.name();
        if (grant.javaName() != null) {return named(property, grant.javaName(), getters(plain(grant.javaName())), true);}
        return single(property, readers(property), "readFrom");
    }

    private List<Member> readers(String property) {
        Set<Member> found = new LinkedHashSet<>();
        if (type.isRecord() && Arrays.stream(type.getRecordComponents()).anyMatch(c -> c.getName().equals(property))) {
            found.addAll(getters(property));
        }
        found.addAll(getters("get" + capitalized(property)));
        for (Method method : getters("is" + capitalized(property))) {
            if (method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class) {found.add(method);}
        }
        Field field = field(property);
        if (field != null && !Modifier.isStatic(field.getModifiers())) {found.add(field);}
        return List.copyOf(found);
    }

    private List<Method> getters(String name) {
        return methods.stream()
                      .filter(m -> m.getName().equals(name) && m.getParameterCount() == 0)
                      .filter(m -> m.getReturnType() != void.class && !Modifier.isStatic(m.getModifiers()))
                      .toList();
    }

    private Member writer(Grant grant) throws Mistake {
        String property = grant.name();
        if (grant.javaName() != null) {
            return named(property, grant.javaName(), matching(property, setters(plain(grant.javaName()))), false);
        }
        List<Method> setters = matching(property, setters("set" + capitalized(property)));
        List<Member> found   = new ArrayList<>(setters);
        Field        field   = field(property);
        if (field != null && !Modifier.isStatic(field.getModifiers())) {
            if (!Modifier.isFinal(field.getModifiers())) {
                found.add(field);
            } else if (found.isEmpty()) {
                throw new Mistake("property '" + property + "' cannot be written, as the field is final");
            }
        }
        return single(property, found, "writeTo");
    }

    private List<Method> setters(String name) {
        return methods.stream()
                      .filter(m -> m.getName().equals(name) && m.getParameterCount() == 1 && !Modifier.isStatic(m.getModifiers()))
                      .toList();
    }

    /** Of several setters the one that takes what the property gives when it is read. */
    private List<Method> matching(String property, List<Method> setters) {
        if (setters.size() < 2) {return setters;}
        Set<Class<?>> types = readers(property).stream().map(HostMembers::valueType).collect(Collectors.toSet());
        List<Method>  same  = setters.stream().filter(m -> types.contains(m.getParameterTypes()[0])).toList();
        return same.size() == 1 ? same : setters;
    }

    /** The member that the author named, which is a method or a public field. */
    private Member named(String property, String member, List<Method> candidates, boolean read) throws Mistake {
        List<Member> found = new ArrayList<>(candidates);
        Field        field = member.endsWith("()") ? null : field(member);
        if (field != null && !Modifier.isStatic(field.getModifiers())) {
            if (read || !Modifier.isFinal(field.getModifiers())) {found.add(field);}
        }
        if (found.isEmpty()) {
            throw new Mistake("property '" + property + "': there is no public field or " + (read ? "getter" : "setter") + " '" + member + "'");
        }
        if (found.size() > 1) {
            throw new Mistake("property '" + property + "': '" + member + "' can be " + listed(found) + (field == null ? "" : ". Write '" + member + "()' for the method"));
        }
        return found.get(0);
    }

    private static String plain(String member) {
        return member.endsWith("()") ? member.substring(0, member.length() - 2) : member;
    }

    private static Member single(String property, List<Member> found, String explicit) throws Mistake {
        if (found.isEmpty()) {throw new Mistake("there is no property '" + property + "'");}
        if (found.size() > 1) {
            throw new Mistake("property '" + property + "' can be " + listed(found) + ". Say which with " + explicit + "(\"" + property + "\", ..)");
        }
        return found.get(0);
    }

    // -- methods, constructors, constants

    private Method method(Grant grant) throws Mistake {
        List<Method> named = methods.stream().filter(m -> m.getName().equals(grant.name())).toList();
        for (Method method : named) {
            if (List.of(method.getParameterTypes()).equals(grant.parameterTypes())) {return method;}
        }
        throw new Mistake("there is no method " + signature(grant.name(), grant.parameterTypes()) + available(named));
    }

    private Constructor<?> constructor(Grant grant) throws Mistake {
        if (Modifier.isAbstract(type.getModifiers())) {throw new Mistake("an abstract type has no constructor to call");}
        if (type.isMemberClass() && !Modifier.isStatic(type.getModifiers())) {
            throw new Mistake("an inner class cannot be constructed without its outer object. Grant a method that does it");
        }
        List<Constructor<?>> all = List.of(type.getConstructors());
        for (Constructor<?> constructor : all) {
            if (List.of(constructor.getParameterTypes()).equals(grant.parameterTypes())) {return constructor;}
        }
        throw new Mistake("there is no constructor " + signature("new", grant.parameterTypes()) + available(all));
    }

    private Field constant(Grant grant) throws Mistake {
        Field field = field(grant.name());
        if (field == null) {throw new Mistake("there is no constant '" + grant.name() + "'");}
        if (!Modifier.isStatic(field.getModifiers()) || !Modifier.isFinal(field.getModifiers())) {
            throw new Mistake("'" + grant.name() + "' is not a constant, as it is not static and final");
        }
        return field;
    }

    /** The public field that {@code object.name} means, or null. */
    private Field field(String name) {
        try {
            Field field = type.getField(name);
            for (Class<?> c = type; c != null && c != field.getDeclaringClass(); c = c.getSuperclass()) {
                // A field that is not public hides the inherited one
                if (Arrays.stream(c.getDeclaredFields()).anyMatch(f -> f.getName().equals(name))) {return null;}
            }
            return field;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static <M extends Member> M accessible(M member) throws Mistake {
        if (member instanceof Method method && Forbidden.isForbidden(method)) {
            throw new Mistake(signature(method.getName(), List.of(method.getParameterTypes())) + " can never be granted");
        }
        Class<?> declaring = member.getDeclaringClass();
        if (!isAccessible(declaring)) {
            throw new Mistake("'" + member.getName() + "' cannot be called, as " + declaring.getName() + ", which declares it, is not public");
        }
        return member;
    }

    /** Whether code outside its package and module can use the type. */
    static boolean isAccessible(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getEnclosingClass()) {
            if (!Modifier.isPublic(c.getModifiers())) {return false;}
        }
        return type.getModule().isExported(type.getPackageName(), HostMembers.class.getModule());
    }

    // -- which methods a type has

    /** The public methods, one for each signature. */
    private static List<Method> methodsOf(Class<?> type) {
        Map<String, Method> bySignature = new LinkedHashMap<>();
        Stream<Method>      all         = Arrays.stream(type.getMethods());
        if (type.isInterface()) {
            // getMethods() of an interface leaves out what each object has
            all = Stream.concat(all, Arrays.stream(Object.class.getMethods()));
        }
        all.filter(m -> !isGenericBridge(m))
           .sorted((a, b) -> order(a).compareTo(order(b)))
           .forEach(m -> bySignature.merge(signature(m.getName(), List.of(m.getParameterTypes())), m, HostMembers::moreSpecific));
        return List.copyOf(bySignature.values());
    }

    /** The order of getMethods() is not defined. */
    private static String order(Method method) {
        return method.getName() + Arrays.toString(method.getParameterTypes()) + method.getDeclaringClass().getName() + method.getReturnType().getName();
    }

    /**
     * Whether the compiler made this method only to lead to another one of the same class, with more specific types. There is another kind of bridge:
     * a public class has one for each public method that it inherits from a class that is not public. Only that bridge can be called from outside.
     */
    private static boolean isGenericBridge(Method bridge) {
        return bridge.isBridge() && Arrays.stream(bridge.getDeclaringClass().getDeclaredMethods()).anyMatch(m -> !m.isBridge() && leadsTo(bridge, m));
    }

    private static boolean leadsTo(Method bridge, Method method) {
        if (!bridge.getName().equals(method.getName()) || bridge.getParameterCount() != method.getParameterCount()) {return false;}
        Class<?>[] general  = bridge.getParameterTypes();
        Class<?>[] specific = method.getParameterTypes();
        for (int i = 0; i < general.length; i++) {
            if (!general[i].isAssignableFrom(specific[i])) {return false;}
            // put(String) overrides put(T), but only stands beside put(Object)
            if (general[i] != specific[i] && !isTypeVariable(bridge, i)) {return false;}
        }
        return bridge.getReturnType().isAssignableFrom(method.getReturnType());
    }

    /** Whether the parameter is a type variable where the method of the bridge was first declared. */
    private static boolean isTypeVariable(Method bridge, int parameter) {
        return hierarchy(bridge.getDeclaringClass()).stream()
                       .flatMap(t -> Arrays.stream(t.getDeclaredMethods()))
                       .filter(m -> !m.isBridge() && m.getName().equals(bridge.getName()))
                       .filter(m -> Arrays.equals(m.getParameterTypes(), bridge.getParameterTypes()))
                       .anyMatch(m -> isTypeVariable(m.getGenericParameterTypes()[parameter]));
    }

    private static boolean isTypeVariable(Type type) {
        return type instanceof TypeVariable || type instanceof GenericArrayType array && isTypeVariable(array.getGenericComponentType());
    }

    /** The type and all its supertypes, the nearest first. Interfaces have {@code Object} as well, as they have its methods. */
    static Set<Class<?>> hierarchy(Class<?> start) {
        Set<Class<?>>   result = new LinkedHashSet<>();
        Deque<Class<?>> queue  = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            Class<?> type = queue.remove();
            if (!result.add(type)) {continue;}
            if (type.getSuperclass() != null) {queue.add(type.getSuperclass());}
            queue.addAll(List.of(type.getInterfaces()));
        }
        result.remove(Object.class);
        result.add(Object.class);
        return result;
    }

    private static Method moreSpecific(Method a, Method b) {
        if (a.getReturnType() != b.getReturnType()) {return a.getReturnType().isAssignableFrom(b.getReturnType()) ? b : a;}
        if (a.getDeclaringClass().isAssignableFrom(b.getDeclaringClass())) {return b;}
        if (b.getDeclaringClass().isAssignableFrom(a.getDeclaringClass())) {return a;}
        return !isAccessible(a.getDeclaringClass()) || a.getDeclaringClass().isInterface() && !b.getDeclaringClass().isInterface() ? b : a;
    }

    /** The abstract methods, also protected ones, which a script has to implement. */
    List<Method> methodsToImplement() {
        Map<String, Method> result = new LinkedHashMap<>();
        Stream.concat(methods.stream(), hiddenAbstractMethods().stream())
              .filter(m -> Modifier.isAbstract(m.getModifiers()) && !isObjectMethod(m))
              // An interface may repeat on(T) of its supertype as on(String), which is one method
              .forEach(m -> result.merge(boundSignature(m), m, (a, b) -> a.getDeclaringClass().isAssignableFrom(b.getDeclaringClass()) ? b : a));
        return List.copyOf(result.values());
    }

    /** The one abstract method of a functional interface, or null. */
    Method functionalMethod() {
        List<Method> all = methodsToImplement();
        return type.isInterface() && all.size() == 1 ? all.get(0) : null;
    }

    /** The abstract methods that are not public and have no body in a nearer class. */
    List<Method> hiddenAbstractMethods() {
        List<Method> result = new ArrayList<>();
        Set<String>  nearer = new HashSet<>();
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Method method : c.getDeclaredMethods()) {
                int modifiers = method.getModifiers();
                if (Modifier.isPrivate(modifiers) || Modifier.isStatic(modifiers)) {continue;}
                boolean first = nearer.add(method.getName() + Arrays.toString(method.getParameterTypes()));
                if (first && Modifier.isAbstract(modifiers) && !Modifier.isPublic(modifiers)) {result.add(method);}
            }
        }
        result.sort((a, b) -> order(a).compareTo(order(b)));
        return result;
    }

    /** The name and erased parameter types, with the type arguments that the type gives to its supertypes. */
    private String boundSignature(Method method) {
        Map<TypeVariable<?>, Type> bindings = new HashMap<>();
        for (Class<?> c : hierarchy(type)) {
            Stream.concat(Stream.ofNullable(c.getGenericSuperclass()), Arrays.stream(c.getGenericInterfaces())).forEach(parent -> {
                if (parent instanceof ParameterizedType p) {
                    TypeVariable<?>[] variables = ((Class<?>) p.getRawType()).getTypeParameters();
                    for (int i = 0; i < variables.length; i++) {bindings.putIfAbsent(variables[i], p.getActualTypeArguments()[i]);}
                }
            });
        }
        return method.getName() + Arrays.stream(method.getGenericParameterTypes()).map(t -> erasure(t, bindings).getName()).toList();
    }

    private static Class<?> erasure(Type type, Map<TypeVariable<?>, Type> bindings) {
        if (type instanceof Class<?> c) {return c;}
        if (type instanceof ParameterizedType p) {return (Class<?>) p.getRawType();}
        if (type instanceof GenericArrayType a) {return erasure(a.getGenericComponentType(), bindings).arrayType();}
        if (type instanceof WildcardType w) {return erasure(w.getUpperBounds()[0], bindings);}
        TypeVariable<?> variable = (TypeVariable<?>) type;
        Type            bound    = bindings.get(variable);
        return erasure(bound == null || bound == variable ? variable.getBounds()[0] : bound, bindings);
    }

    private static boolean isObjectMethod(Method method) {
        return switch (method.getName()) {
            case "toString", "hashCode" -> method.getParameterCount() == 0;
            case "equals"               -> method.getParameterCount() == 1 && method.getParameterTypes()[0] == Object.class;
            default                     -> false;
        };
    }

    // -- messages

    static Class<?> valueType(Member member) {
        return member instanceof Field field ? field.getType() : ((Method) member).getReturnType();
    }

    static String signature(String name, Collection<Class<?>> parameterTypes) {
        return name + parameterTypes.stream().map(Class::getSimpleName).collect(Collectors.joining(", ", "(", ")"));
    }

    static String shown(Member member) {
        return member instanceof Executable e ? signature(e instanceof Constructor ? "new" : e.getName(), List.of(e.getParameterTypes()))
                                              : "the field " + member.getName();
    }

    private static String listed(List<? extends Member> members) {
        return members.stream().map(HostMembers::shown).sorted().collect(Collectors.joining(" or "));
    }

    private static String available(List<? extends Member> members) {
        return members.isEmpty() ? "" : ", only " + members.stream().map(HostMembers::shown).sorted().collect(Collectors.joining(", "));
    }

    private static String capitalized(String property) {
        return property.isEmpty() ? property : Character.toUpperCase(property.charAt(0)) + property.substring(1);
    }
}
