package org.mvel3.interpreter;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Tuple;
import org.mvel3.units.Tuple2;
import org.mvel3.units.Tuple3;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class InterpreterTupleTest {

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression) {
        return (T) new InterpretedEvaluator<>(expression).eval(new HashMap<>());
    }

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expression).eval(vars);
    }

    @Test
    void tuple2Creation() {
        Tuple2<String, Integer> result = eval("(\"Alice\", 42)");
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
    }

    @Test
    void tuple3Creation() {
        Tuple3<Integer, Integer, Integer> result = eval("(1, 2, 3)");
        assertThat(result.component1()).isEqualTo(1);
        assertThat(result.component2()).isEqualTo(2);
        assertThat(result.component3()).isEqualTo(3);
    }

    @Test
    void tupleWithExpressions() {
        Tuple2<Integer, Integer> result = eval("(1 + 2, 3 * 4)");
        assertThat(result.component1()).isEqualTo(3);
        assertThat(result.component2()).isEqualTo(12);
    }

    @Test
    void tupleWithVariables() {
        Tuple2<String, Integer> result = eval("(name, age)",
                Map.of("name", "Alice", "age", 42));
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
    }

    @Test
    void tupleIsTupleInstance() {
        Object result = eval("(\"a\", \"b\")");
        assertThat(result).isInstanceOf(Tuple.class);
        assertThat(result).isInstanceOf(Tuple2.class);
    }

    @Test
    void tupleArity() {
        Tuple result = eval("(1, 2, 3)");
        assertThat(result.arity()).isEqualTo(3);
    }

    @Test
    void tupleComponentAccess() {
        Tuple result = eval("(\"x\", 42)");
        assertThat(result.component(0)).isEqualTo("x");
        assertThat(result.component(1)).isEqualTo(42);
    }

    @Test
    void tupleTypeDeclaration() {
        Tuple2<String, Integer> result = eval("(String, Integer) pair = (\"Alice\", 42); pair;");
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
    }
}
