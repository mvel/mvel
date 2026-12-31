package org.mvel3;

import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MVELBuilder<C, W, O> {

    public static class TypesBuilder {
        List<Declaration> types;

        public static TypesBuilderCollector add(String identifier, Class cls) {
            return add(identifier, cls, null);
        }

        public static TypesBuilderCollector add(String identifier, Class cls, String generics) {
            return new TypesBuilderCollector(identifier, cls, generics);
        }
    }

    public static class TypesBuilderCollector {
        List<Declaration> types;

        public TypesBuilderCollector(String identifier, Class cls, String generics) {
            types = new ArrayList<>();
            types.add(new Declaration(identifier, cls, generics));
        }

        public TypesBuilderCollector add(String identifier, Class cls) {
            add(identifier, cls, null);
            return this;
        }

        public TypesBuilderCollector add(String identifier, Class cls, String generics) {
            types.add(new Declaration(identifier, cls, generics));
            return this;
        }

        public <V> Declaration<V>[] toArray() {
            return types.toArray(new Declaration[types.size()]);
        }
    }

    public static class WithBuilder<C> {
        private ContextType contextType;
        private Declaration<C> contextDeclaration;
        private Declaration<?>[] vars;

        public WithBuilder(ContextType contextType, Declaration<C> contextDeclaration, Declaration<?>[] vars) {
            this.contextType = contextType;
            this.contextDeclaration = contextDeclaration;
            this.vars = vars;
        }

        public WithBuilder<C> var(String name, Class<?> type) {
            return var(name, type, "");
        }

        public WithBuilder<C> var(String name, Class<?> type, String generics) {
            Declaration<?> decl = Declaration.of(name, Type.type(type, generics));
            if (vars == null) {
                vars = new Declaration<?>[]{decl};
            } else {
                Declaration<?>[] newVars = java.util.Arrays.copyOf(vars, vars.length + 1);
                newVars[vars.length] = decl;
                                       vars = newVars;
            }
            return this;
        }


        public <W> OutBuilder<C, W> with(Class<W> cls) {
            return new OutBuilder<>(contextType, contextDeclaration, vars, new Declaration<>(WITH_NAME, Type.type(cls)));
        }

        public <O> ContentBuilder<C, Void, O> out(Class<O> cls) {
            return out(Type.type(cls));
        }

        public <O> ContentBuilder<C, Void, O> out(Type<O> outType) {
            return new ContentBuilder<>(contextType, contextDeclaration, vars, VOID_DECLARATION, outType);
        }

        public MVELBuilder<C, Void, Void> expression(String expression) {
            ContentBuilder<C, Void, Void> builder = new ContentBuilder<>(contextType, contextDeclaration, vars, VOID_DECLARATION, Type.VOID);
            return builder.expression(expression);
        }

        public MVELBuilder<C, Void, Void> block(String block) {
            ContentBuilder<C, Void, Void> builder = new ContentBuilder<>(contextType, contextDeclaration, vars, VOID_DECLARATION, Type.VOID);
            return builder.block(block);
        }
    }

    public static class OutBuilder<C, W> {
        private ContextType contextType;
        private Declaration<C> contextDeclaration;
        private Declaration<?>[] vars;
        private Declaration<W>   withDeclaration;

        public OutBuilder(ContextType contextType, Declaration<W> withDeclaration) {
            this.contextType     = contextType;
            this.withDeclaration = withDeclaration;
        }

        public OutBuilder(ContextType contextType, Declaration<C> contextDeclaration, Declaration<?>[] vars, Declaration<W> withDeclaration) {
            this.contextType        = contextType;
            this.contextDeclaration = contextDeclaration;
            this.vars               = vars;
            this.withDeclaration    = withDeclaration;
        }

        public <O> ContentBuilder<C, W, O> out(Class<O> cls) {
            return new ContentBuilder<>(contextType, contextDeclaration, vars, withDeclaration, Type.type(cls));
        }
    }

    public static class ContentBuilder<C, W, O> {
        private ContextType contextType;
        private Declaration<C> contextDeclaration;
        private Declaration<?>[] vars;
        private Declaration<W>   withDeclaration;
        private Type<O>          outType;


        public ContentBuilder(ContextType contextType, Declaration<C> contextDeclaration, Declaration<?>[] vars,
                              Declaration<W> withDeclaration, Type<O> outType) {
            this.contextType        = contextType;
            this.contextDeclaration = contextDeclaration;
            this.vars               = vars;
            this.withDeclaration    = withDeclaration;
            this.outType            = outType;
        }

        public MVELBuilder<C, W, O> expression(String expression) {
            MVELBuilder<C, W, O> builder = new MVELBuilder<>();
            builder.contextType = contextType;
            builder.contextDeclaration = contextDeclaration;

            builder.contentType = ContentType.EXPRESSION;
            builder.content = expression;
            if (vars != null) {
                Arrays.stream(vars).forEach(builder::addDeclaration);
            }

            builder.withDeclaration(withDeclaration);
            builder.outType(outType);

            return builder;
        }

        public MVELBuilder<C, W, O> block(String block) {
            MVELBuilder<C, W, O> builder = new MVELBuilder<>();
            builder.contextType = contextType;
            builder.contextDeclaration = contextDeclaration;

            builder.contentType = ContentType.BLOCK;
            builder.content = block;
            if (vars != null) {
                Arrays.stream(vars).forEach(builder::addDeclaration);
            }

            builder.withDeclaration(withDeclaration);
            builder.outType(outType);

            return builder;
        }
    }

    private static final Declaration[] EMPTY_VARS  = new Declaration[0];

    public static final String       CONTEXT_NAME = "__context";

    public static final String       WITH_NAME = "__with";

    private ContextType contextType;

    private Declaration<C> contextDeclaration;

    private ContentType contentType;

    private List<Declaration> variableDeclarations = Collections.emptyList();

    private              ClassLoader classLoader;

    private        ClassManager  classManager;

    private        Set<String>   imports       = Collections.emptySet();

    private        Set<String>   staticImports = Collections.emptySet();

    public static Declaration VOID_DECLARATION = Declaration.of("__void", Void.class);

    private Declaration withDeclaration = VOID_DECLARATION;

    private Type<O> outType;

    private String content;

    private String[] outVars = new String[0];

    private String generatedClassName = "GeneratorEvaluator__";

    private String generatedMethodName = "eval";

    private String generatedSuperName;

    private ClassFilter classFilter;
    private Set<Class<?>> operatorClasses;
    private org.mvel3.operator.OperatorRegistry operatorRegistry;
    private org.mvel3.shadow.ShadowRegistry     shadowRegistry;
    private org.mvel3.trait.MetaModel           metaModel;


    private boolean     interpreted = false;


    public static <C, W, O> MVELBuilder<C, W, O> create() {
        MVELBuilder builder = new MVELBuilder<>();
        builder.outType = Type.type(Void.class); // default no return
        return builder;
    }

    public static <C, W, O> MVELBuilder create(MVELBuilder<C, W, O> template) {
        MVELBuilder<C, W, O> builder = create();
        builder.classLoader   = template.classLoader;
        builder.classManager  = template.classManager;
        builder.imports       = new HashSet<>(template.imports);
        builder.staticImports = new HashSet<>(template.staticImports);
        builder.withDeclaration = template.withDeclaration;
        builder.outType         = template.outType;
        builder.generatedClassName = template.generatedClassName;
        builder.generatedMethodName = template.generatedMethodName;
        builder.classFilter = template.classFilter;

        return builder;
    }

    public MVELBuilder() {
        classLoader(MVELBuilder.class.getClassLoader());
    }

    public MVELBuilder<C, W, O> contextType(ContextType contextType) {
        this.contextType = contextType;
        return this;
    }

    public MVELBuilder<C, W, O> contentType(ContentType contentType) {
        this.contentType = contentType;
        return this;
    }

    public MVELBuilder<C, W, O> classLoader(ClassLoader classLoader) {
        this.classLoader = classLoader;
        return this;
    }

    public MVELBuilder<C, W, O> classManager(ClassManager classManager) {
        this.classManager = classManager;
        return this;
    }

    public MVELBuilder<C, W, O> imports(Set<String> imports) {
        this.imports = imports;
        return this;
    }

    public void addImport(String importName) {
        if (imports == Collections.<String>emptySet()) {
            imports = new HashSet<>();
        }
        imports.add(importName);
    }

    public void addStaticImport(String importName) {
        if (staticImports == Collections.<String>emptySet()) {
            staticImports = new HashSet<>();
        }
        staticImports.add(importName);
    }

    public MVELBuilder<C, W, O> staticImports(Set<String> staticImports) {
        this.staticImports = staticImports;
        return this;
    }

    private MVELBuilder<C, W, O> outType(Type<O> outType) {
        if (outType.getClazz().isPrimitive()) {
            throw new IllegalArgumentException("Output type cannot be a primitive — use the boxed type instead (e.g., Integer.class instead of int.class). Got: " + outType.getClazz().getName());
        }
        this.outType = outType;
        return this;
    }

    private MVELBuilder expression(String expression) {
        this.content = expression;
        return this;
    }

    @SuppressWarnings("unchecked")
    public MVELBuilder<C, W, O> withDeclaration(Declaration<?> withDeclaration) {
        this.withDeclaration = withDeclaration;
        addDeclaration(withDeclaration);
        return this;
    }

    private MVELBuilder<C, W, O> withDeclaration(Type type) {
        withDeclaration(Declaration.of(CONTEXT_NAME, type));
        return this;
    }

    public MVELBuilder<C, W, O> outVars(String... outVars) {
        this.outVars = outVars;
        return this;
    }

    public ContextType getContextType() {
        return contextType;
    }

    public MVELBuilder<C, W, O>  addDeclaration(String name, Class clazz) {
        addDeclaration(Declaration.of(name, clazz));
        return this;
    }

    public MVELBuilder<C, W, O>  addDeclaration(String name, Class clazz, String generics) {
        addDeclaration(Declaration.of(name, clazz, generics));
        return this;
    }

    private void addDeclaration(Declaration<?> declaration) {
        if (variableDeclarations == Collections.<Declaration>emptyList()) {
            variableDeclarations = new ArrayList<>();
        }
        variableDeclarations.add(declaration);
    }

    public MVELBuilder<C, W, O> generatedClassName(String generatedClassName) {
        this.generatedClassName = generatedClassName;
        return this;
    }

    public MVELBuilder<C, W, O> generatedMethodName(String generatedMethodName) {
        this.generatedMethodName = generatedMethodName;
        return this;
    }

    public MVELBuilder<C, W, O> generatedSuperName(String generatedSuperName) {
        this.generatedSuperName = generatedSuperName;
        return this;
    }

    /**
     * Restricts which classes may be referenced by the compiled expression.
     * When {@code null} (the default), no class filtering is applied. See
     * {@link ClassFilter} for factory methods and the {@code SAFE_PRESET}
     * baseline.
     */
    public MVELBuilder<C, W, O> classFilter(ClassFilter classFilter) {
        this.classFilter = classFilter;
        return this;
    }

    public MVELBuilder<C, W, O> addOperator(Class<?> operatorClass) {
        if (operatorClasses == null) {
            operatorClasses = new java.util.LinkedHashSet<>();
        }
        operatorClasses.add(operatorClass);
        return this;
    }

    public MVELBuilder<C, W, O> operatorRegistry(org.mvel3.operator.OperatorRegistry operatorRegistry) {
        this.operatorRegistry = operatorRegistry;
        return this;
    }

    public MVELBuilder<C, W, O> shadowRegistry(org.mvel3.shadow.ShadowRegistry shadowRegistry) {
        this.shadowRegistry = shadowRegistry;
        return this;
    }

    public MVELBuilder<C, W, O> metaModel(org.mvel3.trait.MetaModel metaModel) {
        this.metaModel = metaModel;
        return this;
    }

    public MVELBuilder<C, W, O> importing(Class<?>... classes) {
        for (Class<?> cls : classes) {
            String name = cls.getCanonicalName();
            if (name != null) {
                addImport(name);
            } else {
                addImport(cls.getName());
            }
        }
        return this;
    }


    @Deprecated(forRemoval = true)
    public MVELBuilder<C, W, O> interpreted() {
        this.interpreted = true;
        return this;
    }

    public Evaluator<C, W, O> compile(Mode mode) {
        if (mode == Mode.INTERPRETED) {
            return buildInterpretedEvaluator();
        }
        if (mode == Mode.BYTECODE) {
            org.mvel3.bytecode.DirectBytecode.Mode prev = org.mvel3.bytecode.DirectBytecode.mode();
            org.mvel3.bytecode.DirectBytecode.setMode(org.mvel3.bytecode.DirectBytecode.Mode.REQUIRE);
            org.mvel3.lambdaextractor.LambdaRuntime.getInstance().resetAndRemoveAllPersistedFiles();
            try {
                return compile(build());
            } finally {
                org.mvel3.bytecode.DirectBytecode.setMode(prev);
            }
        }
        return compile(build());
    }


    public Evaluator<C, W, O> compile() {
        if (interpreted) {
            return buildInterpretedEvaluator();
        }
        return compile(build());
    }

    private Evaluator<C, W, O> buildInterpretedEvaluator() {
        Set<String> allImports = new java.util.HashSet<>();
        if (imports != null) {allImports.addAll(imports);}
        if (staticImports != null) {allImports.addAll(staticImports);}
        org.mvel3.interpreter.InterpretedEvaluator<C, W, O> eval = new org.mvel3.interpreter.InterpretedEvaluator<>(content, allImports);
        if (shadowRegistry != null) {eval.withShadowRegistry(shadowRegistry);}
        if (metaModel != null) {eval.withMetaModel(metaModel);}
        if (variableDeclarations != null && !variableDeclarations.isEmpty()) {
            eval.withDeclarations((List) variableDeclarations);
        }
        eval.withContextType(contextType);
        eval.withClassLoader(classLoader);
        if (outType != null && !outType.isVoid()) {eval.withOutType(outType.getClazz());}
        org.mvel3.operator.OperatorRegistry operators = operatorRegistry;
        if (operators == null && operatorClasses != null) {
            operators = new org.mvel3.operator.OperatorRegistry();
            operatorClasses.forEach(operators::register);
        }
        eval.withOperators(operators);
        eval.withClassFilter(classFilter);
        eval.validate(staticImports != null ? staticImports : Set.of(), !withDeclaration.type().isVoid(),
                      outType == null || !outType.isVoid());
        try {
            eval.withCompilerParameters(build());
        } catch (Exception ignored) {
            // If build() fails (e.g., missing context declaration), IR path is not available — old interpreter handles it
        }
        return eval;
    }

    public Evaluator<C, W, O>  compile(CompilerParameters<C, W, O> parameters) {
        MVELCompiler compiler = new MVELCompiler();
        return compiler.compile(parameters);
    }

    public CompilerParameters<C, W, O> build() {
        // Either the root and context vars are the same, and no context variables.
        // Or the root variable must be a
        if ( variableDeclarations.isEmpty() && contextDeclaration == null) {
            throw new IllegalStateException("No context type configured. Use MVEL.map(), MVEL.list(), or MVEL.pojo() to create a builder with a context type.");
        }

        if (withDeclaration != VOID_DECLARATION &&
            (!withDeclaration.equals(contextDeclaration)) &&
            !variableDeclarations.contains(withDeclaration)) {
            throw new IllegalStateException("The 'with' root object declaration must match the context declaration or be declared as a context variable. Got with=" + withDeclaration + ", context variables=" + variableDeclarations);
        }

        if (classManager == null) {
            classManager = new ClassManager();
        }

        if (classLoader == null) {
            classLoader = getClass().getClassLoader();
        }

        if (imports == null) {
            imports = new java.util.HashSet<>();
        } else {
            imports = new java.util.HashSet<>(imports);
        }
        imports.add("java.util.*");
        imports.add("java.lang.*");

        CompilerParameters<C, W, O> info = new CompilerParameters<>(contextType, classLoader, classManager, imports, staticImports, outType,
                                                                    contextDeclaration, variableDeclarations, withDeclaration, contentType, content,
                                                                    generatedClassName, generatedMethodName, generatedSuperName, classFilter,
                                                                    operatorClasses != null ? operatorClasses : Set.of(),
                                                                    operatorRegistry,
                                                                    shadowRegistry,
                                                                    metaModel);

        return info;
    }

}
