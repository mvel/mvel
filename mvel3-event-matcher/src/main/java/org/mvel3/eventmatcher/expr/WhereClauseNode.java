package org.mvel3.eventmatcher.expr;

import org.mvel3.Evaluator;
import org.mvel3.interpreter.InterpretedEvaluator;

import java.util.Map;
import java.util.Set;

public class WhereClauseNode<R> {

    private final Evaluator<Map<String, Object>, Void, Object> evaluator;
    private final R                                            rule;
    private final int                                          ruleIndex;

    @SuppressWarnings("unchecked")
    private WhereClauseNode(String expression, R rule, int ruleIndex) {
        this.evaluator = (Evaluator<Map<String, Object>, Void, Object>)
                                 (Evaluator<?, ?, ?>) new InterpretedEvaluator<>(expression);
        this.rule      = rule;
        this.ruleIndex = ruleIndex;
    }

    public static <R> WhereClauseNode<R> compile(String expression, R rule, int ruleIndex) {
        return new WhereClauseNode<>(expression, rule, ruleIndex);
    }

    public int getRuleIndex() {
        return ruleIndex;
    }

    public boolean matches(Map<String, Object> event) {
        try {
            Object result = evaluator.eval(event);
            return result instanceof Boolean b && b;
        } catch (Exception e) {
            return false;
        }
    }

    public Set<R> evaluate(Map<String, Object> event) {
        if (matches(event)) {
            return Set.of(rule);
        }
        return Set.of();
    }
}
