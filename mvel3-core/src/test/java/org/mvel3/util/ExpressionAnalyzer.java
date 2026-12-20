package org.mvel3.util;

import org.mvel3.Evaluator;

import java.lang.reflect.Method;
import java.util.Set;

/**
 * Test-only utility for extracting expression metadata from compiled evaluators.
 * <p>
 * The generated evaluator classes include metadata methods (getExpressionInputs,
 * getDeclaredVariables, getReturnType) that are NOT part of the Evaluator interface.
 * This helper accesses them via reflection, keeping the public API surface clean.
 */
public class ExpressionAnalyzer {

    public static Set<String> getInputs(Evaluator<?, ?, ?> evaluator) {
        return Set.of(invokeStringArray(evaluator, "getExpressionInputs"));
    }

    public static Set<String> getDeclaredVariables(Evaluator<?, ?, ?> evaluator) {
        return Set.of(invokeStringArray(evaluator, "getDeclaredVariables"));
    }

    public static Class<?> getReturnType(Evaluator<?, ?, ?> evaluator) {
        try {
            Method m = evaluator.getClass().getMethod("getReturnType");
            return (Class<?>) m.invoke(evaluator);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke getReturnType() on " + evaluator.getClass().getName(), e);
        }
    }

    private static String[] invokeStringArray(Evaluator<?, ?, ?> evaluator, String methodName) {
        try {
            Method m = evaluator.getClass().getMethod(methodName);
            return (String[]) m.invoke(evaluator);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke " + methodName + "() on " + evaluator.getClass().getName(), e);
        }
    }
}
