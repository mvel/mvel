package org.mvel3.eventmatcher.expr;

import org.mvel3.Evaluator;
import org.mvel3.eventmatcher.alpha.AlphaNode;
import org.mvel3.interpreter.InterpretedEvaluator;

import java.util.Map;
import java.util.Set;

public class ExpressionNode<R> implements AlphaNode<R> {

    private final Evaluator<Map<String, Object>, Void, Object> evaluator;
    private final R                                            rule;
    private final int                                          ruleIndex;

    @SuppressWarnings("unchecked")
    private ExpressionNode(String expression, R rule, int ruleIndex) {
        this.evaluator = (Evaluator<Map<String, Object>, Void, Object>)
                                 (Evaluator<?, ?, ?>) new InterpretedEvaluator<>(expression);
        this.rule      = rule;
        this.ruleIndex = ruleIndex;
    }

    public static <R> ExpressionNode<R> compile(String expression, R rule, int ruleIndex) {
        return new ExpressionNode<>(expression, rule, ruleIndex);
    }

    @Override
    public Set<R> evaluate(Object value) {
        try {
            if (value == null) {return Set.of();}
            Map<String, Object> context = Map.of("value", value);
            Object              result  = evaluator.eval(context);
            if (result instanceof Boolean b && b) {
                return Set.of(rule);
            }
            return Set.of();
        } catch (Exception e) {
            return Set.of();
        }
    }

    @Override
    public R getRule() {
        return rule;
    }

    @Override
    public int getRuleIndex() {
        return ruleIndex;
    }

    @Override
    public boolean test(Object value) {
        try {
            if (value == null) {return false;}
            Map<String, Object> context = Map.of("value", value);
            Object              result  = evaluator.eval(context);
            return result instanceof Boolean b && b;
        } catch (Exception e) {
            return false;
        }
    }

}
