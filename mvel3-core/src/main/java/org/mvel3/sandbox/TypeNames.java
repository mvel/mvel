package org.mvel3.sandbox;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Writes types as text, and tells which classes the text mentions. */
final class TypeNames {

    private static final List<Class<?>> COLLECTIONS = List.of(List.class, Set.class, Deque.class, Map.class);

    private final boolean            hostView;
    private final Consumer<Class<?>> mentioned;

    /**
     * @param hostView  whether {@code ArrayList}, {@code HashMap} and the like are written as {@code List} and {@code Map}. A script gets a view of
     *                  a collection of the host, and a view is not an {@code ArrayList}
     * @param mentioned gets each class that is written, without arrays and primitives
     */
    TypeNames(boolean hostView, Consumer<Class<?>> mentioned) {
        this.hostView  = hostView;
        this.mentioned = mentioned;
    }

    /** The interface of the JDK as which a collection class of the JDK is described, or the class itself. */
    static Class<?> view(Class<?> type) {
        if (!type.getName().startsWith("java.")) {return type;}
        for (Class<?> collection : COLLECTIONS) {
            if (collection.isAssignableFrom(type)) {return collection;}
        }
        return type;
    }

    String erased(Class<?> type) {
        if (type.isArray()) {return erased(type.getComponentType()) + "[]";}
        Class<?> shown = hostView ? view(type) : type;
        if (!shown.isPrimitive()) {mentioned.accept(shown);}
        return shown.getName();
    }

    String generic(Type type) {
        if (type instanceof Class<?> c) {return erased(c);}
        if (type instanceof ParameterizedType p) {
            Class<?> raw   = (Class<?>) p.getRawType();
            Class<?> shown = hostView ? view(raw) : raw;
            String   name  = erased(raw);
            Type[]   args  = p.getActualTypeArguments();
            if (p.getOwnerType() instanceof ParameterizedType outer) {name = generic(outer) + "$" + raw.getSimpleName();}
            // A class such as Properties has other type parameters than the interface as which it is shown
            return args.length == 0 || args.length != shown.getTypeParameters().length ? name : name + genericAll(args, ", ", "<", ">");
        }
        if (type instanceof GenericArrayType a) {return generic(a.getGenericComponentType()) + "[]";}
        if (type instanceof WildcardType w) {
            if (w.getLowerBounds().length > 0) {return "? super " + genericAll(w.getLowerBounds(), " & ", "", "");}
            return isObject(w.getUpperBounds()) ? "?" : "? extends " + genericAll(w.getUpperBounds(), " & ", "", "");
        }
        return ((TypeVariable<?>) type).getName();
    }

    List<String> typeParameters(TypeVariable<?>[] variables) {
        List<String> result = new ArrayList<>();
        for (TypeVariable<?> variable : variables) {
            Type[] bounds = variable.getBounds();
            result.add(isObject(bounds) ? variable.getName() : variable.getName() + " extends " + genericAll(bounds, " & ", "", ""));
        }
        return result;
    }

    private String genericAll(Type[] types, String separator, String prefix, String suffix) {
        return Stream.of(types).map(this::generic).collect(Collectors.joining(separator, prefix, suffix));
    }

    private static boolean isObject(Type[] bounds) {
        return bounds.length == 0 || bounds.length == 1 && bounds[0] == Object.class;
    }
}
