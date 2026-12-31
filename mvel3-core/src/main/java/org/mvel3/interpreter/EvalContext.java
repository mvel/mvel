package org.mvel3.interpreter;

import org.mvel3.imperfect.fuzzy.FuzzySetProvider;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class EvalContext {

    private final Map<String, Object>    variables;
    private final Map<String, java.lang.reflect.Type> variableTypes = new java.util.HashMap<>();
    private Map<String, String>          typeTexts;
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
        this.staticImports = new java.util.HashMap<>();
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
        this.staticImports = parent.staticImports;
        this.classLoader = parent.classLoader;
        this.classFilter = parent.classFilter;
        this.operators   = parent.operators;
        this.textAdditions = parent.textAdditions;
    }

    private Set<Object> textAdditions = Set.of();

    EvalContext withTextAdditions(Set<Object> textAdditions) {
        this.textAdditions = textAdditions;
        return this;
    }

    /** Whether one of the operands is declared as a String, which cannot be seen if its value is null. */
    boolean addsTexts(Object addition) {
        return textAdditions.contains(addition);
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

    private Map<org.antlr.v4.runtime.ParserRuleContext, Class<?>> classes;
    private Map<String, InterpretedClass>                         localClasses;

    /** Sets where the classes that the script declares are kept, so that each is made only once. */
    EvalContext withClasses(Map<org.antlr.v4.runtime.ParserRuleContext, Class<?>> classes) {
        this.classes = classes;
        return this;
    }

    Map<org.antlr.v4.runtime.ParserRuleContext, Class<?>> getClasses() {
        if (classes != null) {return classes;}
        return parent != null ? parent.getClasses() : (classes = new java.util.IdentityHashMap<>());
    }

    ClassLoader getClassLoader() {
        return classLoader;
    }

    /** Whether a variable that is assigned without a declaration goes to the parent. */
    private boolean isTransparent;

    public static EvalContext transparent(EvalContext parent) {
        EvalContext context = new EvalContext(parent);
        context.isTransparent = true;
        return context;
    }

    /** The types of variables that can hold any value, but have a type for the selection of a method. */
    private Map<String, Class<?>> staticTypes;

    void setStaticType(String name, Class<?> type) {
        if (type == null) {return;}
        if (!variables.containsKey(name)) {
            if (parent != null) {parent.setStaticType(name, type);}
            return;
        }
        if (staticTypes == null) {staticTypes = new java.util.HashMap<>();}
        staticTypes.put(name, type);
    }

    /** The type by which Java selects a method for the variable as an argument, or null if it is not known. */
    Class<?> getStaticType(String name) {
        if (!variables.containsKey(name)) {return parent == null ? null : parent.getStaticType(name);}
        Class<?> type = FunctionalTypes.rawClass(variableTypes.get(name));
        return type != null || staticTypes == null ? type : staticTypes.get(name);
    }

    /** The declared type of a variable with its type arguments, or null if it is not known. */
    java.lang.reflect.Type getDeclaredType(String name) {
        if (!variables.containsKey(name)) {return parent == null ? null : parent.getDeclaredType(name);}
        Class<?> type = FunctionalTypes.rawClass(variableTypes.get(name));
        String   text = typeTexts == null ? null : typeTexts.get(name);
        return type == null || text == null ? type : withTypeArguments(type, text, this::resolveGenericType);
    }

    /** The names of the variables whose value the compiler knows. */
    private Set<String> constants;

    void setConstant(String name) {
        if (constants == null) {constants = new java.util.HashSet<>();}
        constants.add(name);
    }

    /** Whether the name stands for a constant, which is final and has a constant expression as its value. */
    boolean isConstant(String name) {
        if (variables.containsKey(name)) {return constants != null && constants.contains(name);}
        if (parent != null) {return parent.isConstant(name);}
        java.lang.reflect.Field imported = findImportedConstant(name);
        return imported != null && Constants.isConstant(imported);
    }

    private Map<org.antlr.v4.runtime.ParserRuleContext, java.util.Optional<java.lang.reflect.Type>> expressionTypes;

    /** The types of the expressions of the script that are known so far. Lambdas may look them up in other threads. */
    Map<org.antlr.v4.runtime.ParserRuleContext, java.util.Optional<java.lang.reflect.Type>> getExpressionTypes() {
        if (parent != null) {return parent.getExpressionTypes();}
        synchronized (variableTypes) {
            if (expressionTypes == null) {expressionTypes = new java.util.concurrent.ConcurrentHashMap<>();}
            return expressionTypes;
        }
    }

    /** Declares a variable that is assigned without a declaration. */
    Object addVariable(String name, Class<?> type, Object value) {
        return isTransparent ? parent.addVariable(name, type, value) : declareVariable(name, type, value);
    }

    void declareClass(InterpretedClass type) {
        if (localClasses == null) {localClasses = new java.util.HashMap<>();}
        localClasses.put(type.getSimpleName(), type);
    }

    /** All local classes that can be seen here. */
    java.util.stream.Stream<InterpretedClass> localClasses() {
        java.util.stream.Stream<InterpretedClass> here = localClasses == null ? java.util.stream.Stream.empty() : localClasses.values().stream();
        return parent == null ? here : java.util.stream.Stream.concat(here, parent.localClasses());
    }

    /**
     * The class of the script with that name, or null. It can be a type inside a class, as in <code>Order.Line</code>, and
     * the name can start with the package.
     */
    InterpretedClass findLocal(String name) {
        String[]         parts = name.split("\\.");
        InterpretedClass found = null;
        for (EvalContext context = this; context != null && found == null; context = context.parent) {
            found = context.localType(parts[0]);
        }
        for (int i = 1; i < parts.length && found != null; i++) {
            found = found.member(parts[i], null);
        }
        if (found == null && parts.length > 1) {
            InterpretedClass outer = localClasses().filter(local -> (name + ".").startsWith(local.getName() + ".")).findFirst().orElse(null);
            if (outer == null) {return null;}
            found = outer;
            for (int i = outer.getName().split("\\.").length; i < parts.length && found != null; i++) {
                found = found.member(parts[i], null);
            }
        }
        return found;
    }

    /** The class with that simple name that is declared here. */
    InterpretedClass localType(String name) {
        return localClasses == null ? null : localClasses.get(name);
    }

    private Map<String, Class<?>> typeVariables;

    /** What the type parameter of that name, which is declared here, is when the code runs, or null. */
    Class<?> typeVariable(String name) {
        return typeVariables == null ? null : typeVariables.get(name);
    }

    /** Says what the type parameters of a class or method are when the code runs: their bounds. */
    void declareTypeVariables(Map<String, Class<?>> typeVariables) {
        this.typeVariables = typeVariables;
    }

    /**
     * The class that a type stands for where Java allows a type variable, as it does in a cast. It does not
     * after {@code new} or {@code instanceof}, which use {@link #resolveClass}.
     */
    Class<?> resolveClassOrVariable(String name) {
        if (name.endsWith("[]")) {
            return resolveClassOrVariable(name.substring(0, name.length() - 2)).arrayType();
        }
        for (EvalContext context = this; context != null; context = context.parent) {
            if (context.localType(name) != null) {break;}
            Class<?> bound = context.typeVariable(name);
            if (bound != null) {return bound;}
        }
        return resolveClass(name);
    }

    /** The innermost class whose code this is, or null outside of one. */
    InterpretedClass.ClassScope getClassScope() {
        return parent == null ? null : parent.getClassScope();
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
        if (constants != null) {constants.remove(name);}
        if (typeTexts != null) {typeTexts.remove(name);}
    }

    /** Declares a variable that only takes values of the given type. */
    public Object declareVariable(String name, java.lang.reflect.Type type, Object value) {
        Object converted = Conversions.assign(value, type);
        variables.put(name, converted);
        variableTypes.put(name, type);
        if (constants != null) {constants.remove(name);}
        return converted;
    }

    /** Sets the declared type of a variable whose value is already in this context. */
    void setVariableType(String name, java.lang.reflect.Type type) {
        variableTypes.put(name, type);
    }

    /** Sets the type of the variable as it is written, whose type arguments tell what a list or map may hold. */
    void setTypeText(String name, String text) {
        if (text != null && text.indexOf('<') >= 0) {
            if (typeTexts == null) {typeTexts = new java.util.HashMap<>();}
            typeTexts.put(name, text);
        }
    }

    /** The class of the values in the list or map that is in the variable, or null if it is not known. */
    Class<?> getElementType(String name) {
        if (!variables.containsKey(name) && parent != null) {
            return parent.getElementType(name);
        }
        return elementTypeOf(typeTexts == null ? null : typeTexts.get(name));
    }

    Class<?> elementTypeOf(String text) {
        if (text == null || text.indexOf('<') < 0) {return null;}
        int start = text.indexOf('<') + 1;
        int depth = 0;
        for (int i = start; i < text.length() - 1; i++) { // the value is the last argument, as in Map<String, Long>
            char c = text.charAt(i);
            if (c == '<') {depth++;} else if (c == '>') {depth--;} else if (c == ',' && depth == 0) {start = i + 1;}
        }
        try {
            return resolveClass(text.substring(start, text.lastIndexOf('>')).trim());
        } catch (IllegalArgumentException e) {
            return null; // such as a wildcard
        }
    }

    /** The declared type of a variable, or null if it is not known. */
    Class<?> getVariableType(String name) {
        if (variables.containsKey(name) || parent == null) {
            return FunctionalTypes.rawClass(variableTypes.get(name));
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
    private final java.util.Map<String, java.util.List<Class<?>>> staticImports;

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
        if (declaring.stream().anyMatch(InterpretedObject.class::isAssignableFrom)) {return;} // the script's own code
        if (!declaring.isEmpty() && declaring.stream().noneMatch(classFilter::accept)) {
            throw InterpreterValidator.rejected(declaring.iterator().next(), ctx);
        }
    }

    /** The classes from which a static import takes the member, as in <code>java.lang.Math.max</code> or <code>java.lang.Math.*</code>. */
    java.util.List<Class<?>> getStaticImportsOf(String member) {
        java.util.List<Class<?>> known = staticImports.get(member);
        if (known == null) {
            known = findStaticImportsOf(member);
            staticImports.put(member, known);
        }
        return known;
    }

    private java.util.List<Class<?>> findStaticImportsOf(String member) {
        java.util.List<Class<?>> owners = new java.util.ArrayList<>();
        for (String imported : imports) {
            int    dot  = imported.lastIndexOf('.');
            String name = imported.substring(dot + 1);
            if (dot > 0 && (name.equals(member) || name.equals("*"))) {
                try {
                    owners.add(resolveClass(imported.substring(0, dot)));
                } catch (IllegalArgumentException e) {
                    // the import of a class or a package
                }
            }
        }
        return owners;
    }

    /** The constant that a static import makes known by that name, or null. */
    java.lang.reflect.Field findImportedConstant(String name) {
        for (Class<?> owner : getStaticImportsOf(name)) {
            try {
                java.lang.reflect.Field field = owner.getField(name);
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {return field;}
            } catch (NoSuchFieldException e) {
                // of another class
            }
        }
        return null;
    }

    public Class<?> resolveClass(String simpleName) {
        String plain      = InterpreterValidator.withoutGenerics(simpleName);
        int    dimensions = 0;
        for (; plain.endsWith("[]"); plain = plain.substring(0, plain.length() - 2)) {dimensions++;}
        InterpretedClass local = findLocal(plain);
        if (local != null) {
            Class<?> type = local.getType();
            for (int i = 0; i < dimensions; i++) {type = type.arrayType();}
            return type;
        }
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

    /**
     * Resolves the name of a type. If it is a functional interface, the type has its type arguments: a lambda that it
     * takes or returns may stand for another functional interface.
     */
    public java.lang.reflect.Type resolveType(String name) {
        Class<?> raw = resolveClass(name);
        return MethodInvoker.isFunctionalInterface(raw) ? withTypeArguments(raw, name, this::resolveType) : raw;
    }

    /** Resolves the name of any type with its type arguments. A type variable stands for its bound. */
    java.lang.reflect.Type resolveGenericType(String name) {
        return withTypeArguments(resolveClassOrVariable(InterpreterValidator.withoutGenerics(name)), name, this::resolveGenericType);
    }

    /** @param name the type as it is written, or only its type arguments */
    static java.lang.reflect.Type withTypeArguments(Class<?> raw, String name, java.util.function.Function<String, java.lang.reflect.Type> resolver) {
        int start = name.indexOf('<');
        if (start < 0 || !name.endsWith(">") || name.endsWith("<>")) {return raw;}
        List<java.lang.reflect.Type> arguments = new java.util.ArrayList<>();
        int depth = 0;
        int from  = start + 1;
        for (int i = from; i < name.length(); i++) {
            char c = name.charAt(i);
            if (depth == 0 && (c == ',' || i == name.length() - 1)) {
                arguments.add(resolveTypeArgument(name.substring(from, i).trim(), resolver));
                from = i + 1;
            }
            depth += c == '<' ? 1 : c == '>' ? -1 : 0;
        }
        return new FunctionalTypes.Parameterized(raw, arguments);
    }

    /** A type argument, or Object if it is not known. A wildcard stands for its bound. */
    private static java.lang.reflect.Type resolveTypeArgument(String name, java.util.function.Function<String, java.lang.reflect.Type> resolver) {
        try {
            return resolver.apply(name.replaceFirst("^\\?\\s*(extends|super)", "").trim());
        } catch (RuntimeException e) {
            return Object.class;
        }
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
