package org.mvel3.pattern;

import org.mvel3.Evaluator;
import org.mvel3.interpreter.InterpretedEvaluator;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public class StructuralPatternEvaluator {

    @SuppressWarnings("unchecked")
    public static boolean evaluate(StructuralPattern pattern, Map<String, Object> event) {
        Map<String, Object> flat = flatten(event);

        for (FieldPredicate pred : pattern.fieldPredicates()) {
            Object value = flat.get(pred.fieldPath());
            if (value == null) return false;
            if (!evaluatePredicate(pred, value)) return false;
        }

        if (pattern.whereGuard().isPresent()) {
            return evaluateWhereGuard(pattern.whereGuard().get(), event);
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static boolean evaluatePredicate(FieldPredicate pred, Object value) {
        return switch (pred.type()) {
            case EXACT -> String.valueOf(value).equals(pred.value());
            case EXACT_OR -> ((List<String>) pred.value()).contains(String.valueOf(value));
            case PREFIX -> String.valueOf(value).startsWith((String) pred.value());
            case REGEX -> Pattern.matches((String) pred.value(), String.valueOf(value));
            case EXPRESSION, NUMERIC_RANGE -> evaluateExpression((String) pred.value(), value);
        };
    }

    @SuppressWarnings("unchecked")
    private static boolean evaluateExpression(String expression, Object value) {
        Evaluator<Map<String, Object>, Void, Object> eval =
            (Evaluator<Map<String, Object>, Void, Object>)
                (Evaluator<?, ?, ?>) new InterpretedEvaluator<>(expression);
        Object result = eval.eval(Map.of("value", value));
        return result instanceof Boolean b && b;
    }

    @SuppressWarnings("unchecked")
    private static boolean evaluateWhereGuard(WhereGuard guard, Map<String, Object> event) {
        Evaluator<Map<String, Object>, Void, Object> eval =
            (Evaluator<Map<String, Object>, Void, Object>)
                (Evaluator<?, ?, ?>) new InterpretedEvaluator<>(guard.expression());
        Object result = eval.eval(event);
        return result instanceof Boolean b && b;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> flatten(Map<String, Object> nested) {
        Map<String, Object> result = new LinkedHashMap<>();
        flattenRecursive("", nested, result);
        return result;
    }

    @SuppressWarnings("unchecked")
    private static void flattenRecursive(String prefix, Map<String, Object> map,
                                         Map<String, Object> result) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Map) {
                flattenRecursive(key, (Map<String, Object>) value, result);
            } else {
                result.put(key, value);
            }
        }
    }
}
