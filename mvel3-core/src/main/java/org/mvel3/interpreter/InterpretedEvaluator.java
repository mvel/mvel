package org.mvel3.interpreter;

import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.Evaluator;
import org.mvel3.imperfect.FuzzySetProvider;
import org.mvel3.parser.antlr4.Antlr4MvelParser;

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

    public InterpretedEvaluator<C, W, O> withShadowRegistry(org.mvel3.shadow.ShadowRegistry registry) {
        this.shadowRegistry = registry;
        return this;
    }


    @Override
    @SuppressWarnings("unchecked")
    public O eval(C context) {
        EvalContext evalCtx = new EvalContext((Map<String, Object>) context,
                                              List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()), imports);
        if (fuzzySetProvider != null) {
            evalCtx.withFuzzySetProvider(fuzzySetProvider);
        }
        if (shadowRegistry != null) {
            evalCtx.withShadowRegistry(shadowRegistry);
        }
        return (O) new Mvel3InterpreterVisitor(expression).evaluate(tree, evalCtx);
    }
}