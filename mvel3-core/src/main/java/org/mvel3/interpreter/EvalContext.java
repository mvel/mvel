package org.mvel3.interpreter;

import org.mvel3.imperfect.FuzzySetProvider;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class EvalContext {

    private final Map<String, Object>    variables;
    private final Map<String, Class<?>>  variableTypes = new java.util.HashMap<>();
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
        this.classCache = new java.util.HashMap<>();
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
        this.classCache = parent.classCache;
        this.classLoader = parent.classLoader;
        this.classFilter = parent.classFilter;
        this.operators   = parent.operators;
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

    /**
     * Sets a variable where it is declared, or declares it here.
     *
     * @return the value as converted to the declared type of the variable
     */
    public Object setVariable(String name, Object value) {
        if (!variables.containsKey(name) && parent != null && parent.hasVariable(name)) {
            return parent.setVariable(name, value);
        }
        Object converted = Conversions.assign(value, variableTypes.get(name));
        variables.put(name, converted);
        return converted;
    }

    public void declareVariable(String name, Object value) {
        variables.put(name, value);
        variableTypes.remove(name);
    }

    /** Declares a variable that only takes values of the given type. */
    public Object declareVariable(String name, Class<?> type, Object value) {
        Object converted = Conversions.assign(value, type);
        variables.put(name, converted);
        variableTypes.put(name, type);
        return converted;
    }

    /** Sets the declared type of a variable whose value is already in this context. */
    void setVariableType(String name, Class<?> type) {
        variableTypes.put(name, type);
    }

    /** The declared type of a variable, or null if it is not known. */
    Class<?> getVariableType(String name) {
        if (variables.containsKey(name) || parent == null) {
            return variableTypes.get(name);
        }
        return parent.getVariableType(name);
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

    private final java.util.Map<String, Class<?>> classCache;

    private ClassLoader classLoader = EvalContext.class.getClassLoader();

    public EvalContext withClassLoader(ClassLoader classLoader) {
        this.classLoader = classLoader;
        return this;
    }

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


    private org.mvel3.ClassFilter               classFilter;
    private org.mvel3.operator.OperatorRegistry operators;

    public EvalContext withClassFilter(org.mvel3.ClassFilter classFilter) {
        this.classFilter = classFilter;
        return this;
    }

    public EvalContext withOperators(org.mvel3.operator.OperatorRegistry operators) {
        this.operators = operators;
        return this;
    }

    public org.mvel3.operator.OperatorRegistry getOperators() {
        return operators;
    }

    /**
     * Checks the use of a method or property of a value against the class filter. As the filter may only name one of
     * the types that declare the member, such as List, one accepted type is enough.
     *
     * @throws org.mvel3.ClassFilterException if the filter accepts none of the types that declare the member
     */
    void checkMember(Object target, org.antlr.v4.runtime.ParserRuleContext ctx, String... names) {
        if (classFilter == null || target == null) {return;}
        java.util.Set<String> members   = Set.of(names);
        java.util.Set<Class<?>> declaring = new java.util.LinkedHashSet<>();
        for (java.lang.reflect.Method m : target.getClass().getMethods()) {
            if (members.contains(m.getName())) {
                for (Class<?> type : MethodInvoker.typesDeclaring(m, target.getClass())) {
                    declaring.add(type);
                }
            }
        }
        for (java.lang.reflect.Field f : target.getClass().getFields()) {
            if (members.contains(f.getName())) {declaring.add(f.getDeclaringClass());}
        }
        if (!declaring.isEmpty() && declaring.stream().noneMatch(classFilter::accept)) {
            throw InterpreterValidator.rejected(declaring.iterator().next(), ctx);
        }
    }

    public Class<?> resolveClass(String simpleName) {
        Class<?> cached = classCache.get(simpleName);
        if (cached != null) return cached;
        Class<?> resolved = simpleName.endsWith("[]")
                            ? resolveClass(simpleName.substring(0, simpleName.length() - 2)).arrayType()
                            : resolveClassUncached(simpleName);
        if (classFilter != null && !resolved.isPrimitive() && !classFilter.accept(resolved)) {
            throw InterpreterValidator.rejected(resolved, null);
        }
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
        for (String imp : imports) {
            if (imp.endsWith("." + simpleName)) {
                Class<?> cls = loadClassWithInnerFallback(imp);
                if (cls != null) {return cls;}
            }
        }
        Class<?> javaLang = loadClass("java.lang." + simpleName);
        if (javaLang != null) {return javaLang;}
        for (String imp : imports) {
            if (imp.endsWith(".*")) {
                String   packagePrefix = imp.substring(0, imp.length() - 1);
                Class<?> cls           = loadClassWithInnerFallback(packagePrefix + simpleName);
                if (cls != null) {return cls;}
            }
        }
        Class<?> cls = loadClassWithInnerFallback(simpleName);
        if (cls != null) {return cls;}
        // imported by default, as in compiled mode
        Class<?> javaUtil = loadClass("java.util." + simpleName);
        if (javaUtil != null) {return javaUtil;}
        int dotIdx = simpleName.indexOf('.');
        if (dotIdx > 0) {
            String outerName = simpleName.substring(0, dotIdx);
            String innerPath = simpleName.substring(dotIdx + 1);
            try {
                Class<?> outer = resolveClass(outerName);
                Class<?> inner = loadClass(outer.getName() + "$" + innerPath.replace('.', '$'));
                if (inner != null) {return inner;}
            } catch (IllegalArgumentException ignored) {
            }
        }
        throw new IllegalArgumentException("Cannot resolve type: " + simpleName);
    }

    private Class<?> loadClass(String name) {
        try {
            return Class.forName(name, false, classLoader);
        } catch (ClassNotFoundException | NoClassDefFoundError ignored) {
            return null;
        }
    }

    private Class<?> loadClassWithInnerFallback(String fqcn) {
        Class<?> cls = loadClass(fqcn);
        if (cls != null) {return cls;}
        int idx = fqcn.length();
        while ((idx = fqcn.lastIndexOf('.', idx - 1)) > 0) {
            String attempt = fqcn.substring(0, idx) + "$" + fqcn.substring(idx + 1).replace('.', '$');
            Class<?> inner = loadClass(attempt);
            if (inner != null) {return inner;}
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
