package org.mvel3.eventmatcher.expr;

import org.mvel3.Evaluator;
import org.mvel3.interpreter.InterpretedEvaluator;

import java.util.Map;
import java.util.Set;

public class WhereClauseNode<R> {

    private final Evaluator<Map<String, Object>, Void, Object> evaluator;
    private final R rule;

    @SuppressWarnings("unchecked")
    private WhereClauseNode(String expression, R rule) {
        this.evaluator = (Evaluator<Map<String, Object>, Void, Object>)
            (Evaluator<?, ?, ?>) new InterpretedEvaluator<>(expression);
        this.rule = rule;
    }

    public static <R> WhereClauseNode<R> compile(String expression, R rule) {
        return new WhereClauseNode<>(expression, rule);
    }

    public Set<R> evaluate(Map<String, Object> event) {
        try {
            Object result = evaluator.eval(event);
            if (result instanceof Boolean b && b) {
                return Set.of(rule);
            }
            return Set.of();
        } catch (Exception e) {
            return Set.of();
        }
    }
}
