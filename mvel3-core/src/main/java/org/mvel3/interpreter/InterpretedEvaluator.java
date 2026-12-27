package org.mvel3.interpreter;

import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.mvel3.ContextType;
import org.mvel3.Evaluator;
import org.mvel3.imperfect.FuzzySetProvider;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class InterpretedEvaluator<C, W, O> implements Evaluator<C, W, O> {

    private final ParseTree         tree;
    private final String            expression;
    private final Set<String>       imports;
    private FuzzySetProvider        fuzzySetProvider;

    public InterpretedEvaluator(String expression) {
        this(expression, Set.of());
    }

    public InterpretedEvaluator(String expression, Set<String> imports) {
        this.expression = expression;
        this.imports    = imports;
        this.tree       = Antlr4MvelParser.parseExpressionAsAntlrAST(expression);
    }

    public InterpretedEvaluator<C, W, O> withFuzzySetProvider(FuzzySetProvider provider) {
        this.fuzzySetProvider = provider;
        return this;
    }

    private org.mvel3.shadow.ShadowRegistry shadowRegistry;
    private org.mvel3.trait.MetaModel       metaModel;


    public InterpretedEvaluator<C, W, O> withShadowRegistry(org.mvel3.shadow.ShadowRegistry registry) {
        this.shadowRegistry = registry;
        return this;
    }

    public InterpretedEvaluator<C, W, O> withMetaModel(org.mvel3.trait.MetaModel metaModel) {
        this.metaModel = metaModel;
        return this;
    }

    private List<? extends Declaration<?>> variableDeclarations = List.of();

    public InterpretedEvaluator<C, W, O> withDeclarations(List<? extends Declaration<?>> declarations) {
        this.variableDeclarations = declarations;
        return this;
    }

    private ContextType contextType;
    private Set<String> usedNames;

    /** Sets how the variables are read from the context. By default it is a map. */
    public InterpretedEvaluator<C, W, O> withContextType(ContextType contextType) {
        this.contextType = contextType;
        if (contextType == ContextType.LIST || contextType == ContextType.POJO) {
            usedNames = new HashSet<>();
            collectNames(tree, usedNames);
        }
        return this;
    }

    private static void collectNames(ParseTree node, Set<String> names) {
        if (node instanceof TerminalNode) {
            names.add(node.getText());
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectNames(node.getChild(i), names);
        }
    }

    private Class<?> outType;

    public InterpretedEvaluator<C, W, O> withOutType(Class<?> outType) {
        this.outType = outType;
        return this;
    }

    private ClassLoader classLoader;

    public InterpretedEvaluator<C, W, O> withClassLoader(ClassLoader classLoader) {
        this.classLoader = classLoader;
        return this;
    }

    private org.mvel3.ClassFilter               classFilter;
    private org.mvel3.operator.OperatorRegistry operators;

    public InterpretedEvaluator<C, W, O> withClassFilter(org.mvel3.ClassFilter classFilter) {
        this.classFilter = classFilter;
        return this;
    }

    public InterpretedEvaluator<C, W, O> withOperators(org.mvel3.operator.OperatorRegistry operators) {
        this.operators = operators;
        return this;
    }

    /**
     * Checks what compiled mode checks when it compiles, once everything is configured.
     *
     * @throws org.mvel3.ClassFilterException if the script names a class that the filter rejects
     * @throws IllegalStateException          if the script uses an operator that is not registered
     */
    public InterpretedEvaluator<C, W, O> validate(Set<String> staticImports) {
        EvalContext types = new EvalContext(new HashMap<>(), List.of(), imports);
        if (classLoader != null) {types.withClassLoader(classLoader);}
        Set<String> variables = new HashSet<>();
        variableDeclarations.forEach(d -> variables.add(d.name()));
        Set<String> plainImports = new HashSet<>(imports);
        plainImports.removeAll(staticImports);
        new InterpreterValidator(types, variables, classFilter, operators).validate(tree, plainImports, staticImports);
        return this;
    }

    @Override
    @SuppressWarnings("unchecked")
    public O eval(C context) {
        if (contextType != ContextType.LIST && contextType != ContextType.POJO) {
            return evalVariables((Map<String, Object>) context);
        }
        Map<String, Object> vars = readVariables(context);
        Map<String, Object> before = new HashMap<>(vars);
        try {
            return evalVariables(vars);
        } finally {
            writeBack(context, before, vars);
        }
    }

    private boolean isUsed(Declaration<?> declaration) {
        // a provider is used without being named
        return usedNames.contains(declaration.name())
               || FuzzySetProvider.class.isAssignableFrom(declaration.type().getClazz());
    }

    private Map<String, Object> readVariables(C context) {
        Map<String, Object> vars = new HashMap<>();
        for (int i = 0; i < variableDeclarations.size(); i++) {
            Declaration<?> declaration = variableDeclarations.get(i);
            if (declaration.type().isVoid() || !isUsed(declaration)) {continue;}
            vars.put(declaration.name(), contextType == ContextType.LIST
                                         ? ((List<?>) context).get(i)
                                         : new ReflectivePropertyResolver().resolve(context, declaration.name()));
        }
        return vars;
    }

    @SuppressWarnings("unchecked")
    private void writeBack(C context, Map<String, Object> before, Map<String, Object> vars) {
        for (int i = 0; i < variableDeclarations.size(); i++) {
            String name = variableDeclarations.get(i).name();
            if (!before.containsKey(name) || before.get(name) == vars.get(name)) {continue;}
            if (contextType == ContextType.LIST) {
                ((List<Object>) context).set(i, vars.get(name));
            } else {
                String setter = "set" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
                MethodInvoker.invoke(context, setter, new Object[]{vars.get(name)});
            }
        }
    }

    @SuppressWarnings("unchecked")
    private O evalVariables(Map<String, Object> vars) {
        for (Declaration<?> decl : variableDeclarations) {
            Class<?> declaredType = decl.type().getClazz();
            if (declaredType != null && declaredType.isInterface() && !declaredType.getPackageName().startsWith("java.")) {
                Object value = vars.get(decl.name());
                if (value instanceof Map) {
                    Object proxied = org.mvel3.trait.TraitProxy.autoCast(declaredType, value);
                    if (proxied != null) {
                        vars.put(decl.name(), proxied);
                    }
                }
            }
        }
        EvalContext evalCtx = new EvalContext(vars,
                                              List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()), imports);
        for (Declaration<?> decl : variableDeclarations) {
            evalCtx.setVariableType(decl.name(), decl.type().getClazz());
        }
        if (classLoader != null) {
            evalCtx.withClassLoader(classLoader);
        }
        evalCtx.withClassFilter(classFilter).withOperators(operators);
        if (fuzzySetProvider != null) {
            evalCtx.withFuzzySetProvider(fuzzySetProvider);
        }
        if (shadowRegistry != null) {
            evalCtx.withShadowRegistry(shadowRegistry);
        }
        if (metaModel != null) {
            evalCtx.withMetaModel(metaModel);
        }
        // The variables that a script declares stay in it. Only a single expression adds a new one to the context.
        boolean isExpression = tree instanceof Mvel3Parser.MvelStartContext start && start.mvelExpression() != null;
        Object  result;
        try {
            result = new Mvel3InterpreterVisitor(expression).evaluate(tree, isExpression ? evalCtx : new EvalContext(evalCtx));
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) { // a checked exception that the script throws and does not catch
            throw new InterpreterException(e.getMessage(), 0, 0, expression, null, e);
        }
        return (O) (result instanceof Number && outType != null ? Conversions.assign(result, outType) : result);
    }
}
