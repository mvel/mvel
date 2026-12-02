package org.mvel3.interpreter;

import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.Evaluator;
import org.mvel3.parser.antlr4.Antlr4MvelParser;

import java.util.Map;

public class InterpretedEvaluator<C, W, O> implements Evaluator<C, W, O> {

    private final ParseTree tree;
    private final String expression;

    public InterpretedEvaluator(String expression) {
        this.expression = expression;
        this.tree = Antlr4MvelParser.parseExpressionAsAntlrAST(expression);
    }

    @Override
    @SuppressWarnings("unchecked")
    public O eval(C context) {
        EvalContext evalCtx = new EvalContext((Map<String, Object>) context);
        return (O) new Mvel3InterpreterVisitor(expression).evaluate(tree, evalCtx);
    }
}