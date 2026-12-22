package org.mvel3.interpreter;

import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.Evaluator;
import org.mvel3.imperfect.FuzzySetProvider;
import org.mvel3.parser.antlr4.Antlr4MvelParser;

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

    private java.util.List<org.mvel3.transpiler.context.Declaration> variableDeclarations;

    public InterpretedEvaluator<C, W, O> withDeclarations(java.util.List<org.mvel3.transpiler.context.Declaration> declarations) {
        this.variableDeclarations = declarations;
        return this;
    }


    @Override
    @SuppressWarnings("unchecked")
    public O eval(C context) {
        @SuppressWarnings("unchecked")
        Map<String, Object> vars = (Map<String, Object>) context;
        if (variableDeclarations != null) {
            for (org.mvel3.transpiler.context.Declaration<?> decl : variableDeclarations) {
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
        }
        EvalContext evalCtx = new EvalContext(vars,
                                              java.util.List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()), imports);
        if (fuzzySetProvider != null) {
            evalCtx.withFuzzySetProvider(fuzzySetProvider);
        }
        if (shadowRegistry != null) {
            evalCtx.withShadowRegistry(shadowRegistry);
        }
        if (metaModel != null) {
            evalCtx.withMetaModel(metaModel);
        }
        return (O) new Mvel3InterpreterVisitor(expression).evaluate(tree, evalCtx);
    }
}