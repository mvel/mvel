package org.mvel3.trait;

import java.beans.Introspector;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class InterfaceSchemaAdapter implements SchemaAdapter<Class<?>> {

    private final boolean qualifiedNames;

    /** Names types and property types by simple name. */
    public InterfaceSchemaAdapter() {
        this(false);
    }

    /**
     * @param qualifiedNames when true, the type and its property type references are named by
     *                       class name instead of simple name, so same-named interfaces in
     *                       different packages stay distinct in a {@link MetaModel}.
     */
    public InterfaceSchemaAdapter(boolean qualifiedNames) {
        this.qualifiedNames = qualifiedNames;
    }

    @Override
    public TypeDescriptor fromSource(Class<?> source, String fqn) {
        if (!source.isInterface()) {
            throw new TraitConfigurationException("InterfaceSchemaAdapter requires an interface, got: " + source.getName());
        }

        Map<String, PropertyDescriptor> properties = new LinkedHashMap<>();
        Set<String> setters = new java.util.HashSet<>();

        for (Method m : source.getMethods()) {
            if (m.isDefault()) continue;
            if (m.isAnnotationPresent(TraitCommand.class)) continue;
            if (m.getDeclaringClass() == Object.class) continue;

            String name = m.getName();
            if (name.startsWith("set") && name.length() > 3 && m.getParameterCount() == 1) {
                setters.add(Introspector.decapitalize(name.substring(3)));
            }
        }

        for (Method m : source.getMethods()) {
            if (m.isDefault()) continue;
            if (m.isAnnotationPresent(TraitCommand.class)) continue;
            if (m.getDeclaringClass() == Object.class) continue;
            if (m.getParameterCount() != 0) continue;
            if (m.getReturnType() == void.class) continue;

            String name = m.getName();
            String propName;
            if (name.startsWith("get") && name.length() > 3) {
                propName = Introspector.decapitalize(name.substring(3));
            } else if (name.startsWith("is") && name.length() > 2
                    && (m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class)) {
                propName = Introspector.decapitalize(name.substring(2));
            } else {
                propName = name;
            }

            Type returnType = m.getGenericReturnType();
            String typeName = resolveTypeName(returnType);
            Cardinality cardinality = resolveCardinality(returnType);
            boolean writable = setters.contains(propName);

            properties.put(propName, new PropertyDescriptor(propName, typeName, cardinality, false, writable));
        }

        List<String> supertypes = List.of();
        return new TypeDescriptor(nameOf(source), source, properties, supertypes);
    }

    private String nameOf(Class<?> c) {
        return qualifiedNames ? c.getName() : c.getSimpleName();
    }

    private String resolveTypeName(Type type) {
        if (type instanceof ParameterizedType pt) {
            Type raw = pt.getRawType();
            if (raw == List.class || raw == Set.class || raw == Iterable.class) {
                Type[] args = pt.getActualTypeArguments();
                if (args.length == 1 && args[0] instanceof Class<?> c) {
                    return nameOf(c);
                }
            }
            if (raw instanceof Class<?> c) {
                return nameOf(c);
            }
        }
        if (type instanceof Class<?> c) {
            return nameOf(c);
        }
        return type.getTypeName();
    }

    private Cardinality resolveCardinality(Type type) {
        if (type instanceof ParameterizedType pt) {
            Type raw = pt.getRawType();
            if (raw == List.class) return Cardinality.LIST;
            if (raw == Set.class) return Cardinality.SET;
            if (raw == Map.class) return Cardinality.MAP;
        }
        if (type instanceof Class<?> c) {
            if (List.class.isAssignableFrom(c)) return Cardinality.LIST;
            if (Set.class.isAssignableFrom(c)) return Cardinality.SET;
            if (Map.class.isAssignableFrom(c)) return Cardinality.MAP;
        }
        return Cardinality.SINGLE;
    }
}
