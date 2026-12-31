package org.mvel3.bytecode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.interpreter.InterpretedEvaluator;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class IrMethodExecutorIntegrationTest {

    @BeforeEach
    void resetCounters() {
        InterpretedEvaluator.resetCountersForTests();
    }

    @SuppressWarnings("unchecked")
    private Evaluator<Map<String, Object>, Void, Object> interpreted(String expression) {
        return (Evaluator<Map<String, Object>, Void, Object>)
                (Evaluator<?, ?, ?>) MVEL.map().out(Object.class).expression(expression).interpreted().compile();
    }

    @SuppressWarnings("unchecked")
    private Evaluator<Map<String, Object>, Void, Object> interpreted(String expression, String varName, Class<?> varType) {
        return (Evaluator<Map<String, Object>, Void, Object>)
                (Evaluator<?, ?, ?>) MVEL.map().var(varName, varType).out(Object.class).expression(expression).interpreted().compile();
    }

    @Test void simpleArithmetic() {
        var eval = interpreted("2 + 3");
        Object result = eval.eval(Map.of());
        assertThat(result).isEqualTo(5);
        assertThat(InterpretedEvaluator.irEvalCount() + InterpretedEvaluator.irFallbackCount()).isGreaterThan(0);
    }

    @Test void variableAccess() {
        var eval = interpreted("x + 1", "x", Integer.class);
        Object result = eval.eval(Map.of("x", 5));
        assertThat(result).isEqualTo(6);
    }

    @Test void stringConcatenation() {
        var eval = interpreted("\"hello\" + \" \" + \"world\"");
        assertThat(eval.eval(Map.of())).isEqualTo("hello world");
    }

    @Test void methodCall() {
        var eval = interpreted("s.length()", "s", String.class);
        assertThat(eval.eval(Map.of("s", "hello"))).isEqualTo(5);
    }

    @Test void conditionalExpression() {
        var eval = interpreted("x > 0 ? \"positive\" : \"non-positive\"", "x", Integer.class);
        assertThat(eval.eval(Map.of("x", 5))).isEqualTo("positive");
        assertThat(eval.eval(Map.of("x", -1))).isEqualTo("non-positive");
    }
}
