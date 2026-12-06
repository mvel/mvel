package org.mvel3.interpreter;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class EvalContext {

    private final Map<String, Object>    variables;
    private final List<PropertyResolver> resolvers;
    private final EvalContext            parent;
    private final Set<String>            imports;

    public EvalContext(Map<String, Object> variables) {
        this(variables, List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()), Set.of());
    }

    public EvalContext(Map<String, Object> variables, List<PropertyResolver> resolvers, Set<String> imports) {
        this.variables = variables;
        this.resolvers = resolvers;
        this.parent    = null;
        this.imports   = imports;
    }

    public EvalContext(EvalContext parent) {
        this.variables = new java.util.HashMap<>();
        this.resolvers = parent.resolvers;
        this.parent    = parent;
        this.imports   = parent.imports;
    }

    public Object getVariable(String name) {
        if (variables.containsKey(name)) {
            return variables.get(name);
        }
        if (parent != null) {
            return parent.getVariable(name);
        }
        return null;
    }

    public boolean hasVariable(String name) {
        if (variables.containsKey(name)) {
            return true;
        }
        return parent != null && parent.hasVariable(name);
    }

    public void setVariable(String name, Object value) {
        variables.put(name, value);
    }

    public Map<String, Object> getVariables() {
        return variables;
    }

    public List<PropertyResolver> getResolvers() {
        return resolvers;
    }

    public Set<String> getImports() {
        return imports;
    }

    public Class<?> resolveClass(String simpleName) {
        Class<?> primitive = resolvePrimitive(simpleName);
        if (primitive != null) {return primitive;}
        try {
            return Class.forName("java.lang." + simpleName);
        } catch (ClassNotFoundException ignored) {
        }
        for (String imp : imports) {
            if (imp.endsWith("." + simpleName)) {
                try {
                    return Class.forName(imp);
                } catch (ClassNotFoundException ignored) {
                }
            }
            if (imp.endsWith(".*")) {
                String packagePrefix = imp.substring(0, imp.length() - 1);
                try {
                    return Class.forName(packagePrefix + simpleName);
                } catch (ClassNotFoundException ignored) {
                }
            }
        }
        try {
            return Class.forName(simpleName);
        } catch (ClassNotFoundException e) {
            throw new IllegalArgumentException("Cannot resolve type: " + simpleName);
        }
    }

    private static Class<?> resolvePrimitive(String name) {
        return switch (name) {
            case "int" -> int.class;
            case "long" -> long.class;
            case "double" -> double.class;
            case "float" -> float.class;
            case "boolean" -> boolean.class;
            case "char" -> char.class;
            case "byte" -> byte.class;
            case "short" -> short.class;
            default -> null;
        };
    }

}
