package org.mvel3.interpreter;

import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.Evaluator;
import org.mvel3.parser.antlr4.Antlr4MvelParser;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class InterpretedEvaluator<C, W, O> implements Evaluator<C, W, O> {

    private final ParseTree   tree;
    private final String      expression;
    private final Set<String> imports;

    public InterpretedEvaluator(String expression) {
        this(expression, Set.of());
    }

    public InterpretedEvaluator(String expression, Set<String> imports) {
        this.expression = expression;
        this.imports    = imports;
        this.tree       = Antlr4MvelParser.parseExpressionAsAntlrAST(expression);
    }

    @Override
    @SuppressWarnings("unchecked")
    public O eval(C context) {
        EvalContext evalCtx = new EvalContext((Map<String, Object>) context,
                                              List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()), imports);
        return (O) new Mvel3InterpreterVisitor(expression).evaluate(tree, evalCtx);
    }
}