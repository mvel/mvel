package org.mvel3.interpreter;

import org.mvel3.imperfect.FuzzySetProvider;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class EvalContext {

    private final Map<String, Object>    variables;
    private final List<PropertyResolver> resolvers;
    private final EvalContext            parent;
    private final Set<String>            imports;
    private Object                       indexTarget;
    private FuzzySetProvider             fuzzySetProvider;

    public EvalContext(Map<String, Object> variables) {
        this(variables, new java.util.ArrayList<>(List.of(new MapPropertyResolver(), new ReflectivePropertyResolver())), Set.of());
    }

    public EvalContext(Map<String, Object> variables, List<PropertyResolver> resolvers, Set<String> imports) {
        this.variables = variables;
        this.resolvers = new java.util.ArrayList<>(resolvers);
        this.parent    = null;
        this.imports   = imports;
        discoverProviders();
    }

    private void discoverProviders() {
        for (Object v : variables.values()) {
            if (v instanceof FuzzySetProvider fsp && this.fuzzySetProvider == null) {
                this.fuzzySetProvider = fsp;
            }
        }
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
        if (parent != null && parent.hasVariable(name)) {
            parent.setVariable(name, value);
        } else {
            variables.put(name, value);
        }
    }

    public void declareVariable(String name, Object value) {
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

    public void setIndexTarget(Object target) {
        this.indexTarget = target;
    }

    public Object getIndexTarget() {
        if (indexTarget != null) return indexTarget;
        if (parent != null) return parent.getIndexTarget();
        return null;
    }

    public void clearIndexTarget() {
        this.indexTarget = null;
    }

    public EvalContext withFuzzySetProvider(FuzzySetProvider provider) {
        this.fuzzySetProvider = provider;
        return this;
    }

    public FuzzySetProvider getFuzzySetProvider() {
        if (fuzzySetProvider != null) return fuzzySetProvider;
        return parent != null ? parent.getFuzzySetProvider() : null;
    }

    private org.mvel3.shadow.ShadowRegistry shadowRegistry;

    public EvalContext withShadowRegistry(org.mvel3.shadow.ShadowRegistry registry) {
        this.shadowRegistry = registry;
        return this;
    }

    public org.mvel3.shadow.ShadowRegistry getShadowRegistry() {
        if (shadowRegistry != null) {return shadowRegistry;}
        return parent != null ? parent.getShadowRegistry() : null;
    }

    private final java.util.Map<String, Class<?>> classCache = new java.util.HashMap<>();

    private org.mvel3.trait.MetaModel metaModel;

    public EvalContext withMetaModel(org.mvel3.trait.MetaModel metaModel) {
        this.metaModel = metaModel;
        if (metaModel != null) {
            resolvers.add(new org.mvel3.trait.TraitViewPropertyResolver(metaModel));
        }
        return this;
    }

    public org.mvel3.trait.MetaModel getMetaModel() {
        if (metaModel != null) {return metaModel;}
        return parent != null ? parent.getMetaModel() : null;
    }


    public Class<?> resolveClass(String simpleName) {
        Class<?> cached = classCache.get(simpleName);
        if (cached != null) return cached;
        Class<?> resolved = resolveClassUncached(simpleName);
        classCache.put(simpleName, resolved);
        return resolved;
    }

    private Class<?> resolveClassUncached(String simpleName) {
        int genericIdx = simpleName.indexOf('<');
        if (genericIdx > 0) {
            simpleName = simpleName.substring(0, genericIdx);
        }
        Class<?> primitive = resolvePrimitive(simpleName);
        if (primitive != null) {return primitive;}
        try {
            return Class.forName("java.lang." + simpleName);
        } catch (ClassNotFoundException ignored) {
        }
        for (String imp : imports) {
            if (imp.endsWith("." + simpleName)) {
                Class<?> cls = loadClassWithInnerFallback(imp);
                if (cls != null) {return cls;}
            }
            if (imp.endsWith(".*")) {
                String   packagePrefix = imp.substring(0, imp.length() - 1);
                Class<?> cls           = loadClassWithInnerFallback(packagePrefix + simpleName);
                if (cls != null) {return cls;}
            }
        }
        Class<?> cls = loadClassWithInnerFallback(simpleName);
        if (cls != null) {return cls;}
        int dotIdx = simpleName.indexOf('.');
        if (dotIdx > 0) {
            String outerName = simpleName.substring(0, dotIdx);
            String innerPath = simpleName.substring(dotIdx + 1);
            try {
                Class<?> outer = resolveClass(outerName);
                return Class.forName(outer.getName() + "$" + innerPath.replace('.', '$'));
            } catch (IllegalArgumentException | ClassNotFoundException ignored) {
            }
        }
        throw new IllegalArgumentException("Cannot resolve type: " + simpleName);
    }

    private static Class<?> loadClassWithInnerFallback(String fqcn) {
        try {
            return Class.forName(fqcn);
        } catch (ClassNotFoundException ignored) {
        }
        int idx = fqcn.length();
        while ((idx = fqcn.lastIndexOf('.', idx - 1)) > 0) {
            String attempt = fqcn.substring(0, idx) + "$" + fqcn.substring(idx + 1).replace('.', '$');
            try {
                return Class.forName(attempt);
            } catch (ClassNotFoundException ignored) {
            }
        }
        return null;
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
