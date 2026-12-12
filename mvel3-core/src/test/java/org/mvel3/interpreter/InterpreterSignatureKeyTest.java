package org.mvel3.interpreter;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Reifiable;
import org.mvel3.units.Tuple2;
import org.mvel3.units.Tuple3;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InterpreterSignatureKeyTest {

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression) {
        return (T) new InterpretedEvaluator<>(expression,
                                              Set.of("org.mvel3.units.Tuple2", "org.mvel3.units.Tuple3")).eval(Map.of());
    }

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expression,
                                              Set.of("org.mvel3.units.Tuple2", "org.mvel3.units.Tuple3")).eval(vars);
    }

    @Test
    void dynamicSignatureKeyFromComponentTypes() {
        Tuple2<?, ?> result = eval("(\"Alice\", 42)");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }

    @Test
    void dynamicSignatureKeyTuple3() {
        Tuple3<?, ?, ?> result = eval("(\"Alice\", 42, true)");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer, Boolean)");
    }

    @Test
    void dynamicSignatureKeyWithVariables() {
        Tuple2<?, ?> result = eval("(name, age)", Map.of("name", "Alice", "age", 42));
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }

    @Test
    void dynamicSignatureKeyDeduplication() {
        Tuple2<?, ?> r1 = eval("(\"Alice\", 42)");
        Tuple2<?, ?> r2 = eval("(\"Bob\", 99)");
        assertThat(r1.signatureKey()).isEqualTo(r2.signatureKey());
    }

    @Test
    void tupleIsReifiable() {
        Object result = eval("(\"a\", 1)");
        assertThat(result).isInstanceOf(Reifiable.class);
        assertThat(((Reifiable) result).signatureKey()).isEqualTo("(String, Integer)");
    }
}
