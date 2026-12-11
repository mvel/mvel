package org.mvel3;

import org.junit.jupiter.api.Test;
import org.mvel3.transpiler.context.Declaration;
import org.mvel3.units.Tuple2;
import org.mvel3.units.Tuple3;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TupleIntegrationTest {

    private static Set<String> defaultImports() {
        Set<String> imports = new HashSet<>();
        imports.add(java.util.List.class.getCanonicalName());
        imports.add(java.util.Map.class.getCanonicalName());
        return imports;
    }

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Declaration<?>... declarations) {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(declarations).out(Type.OBJECT)
                    .expression(expression)
                    .imports(defaultImports())
                    .compile();
        return (T) evaluator.eval(Map.of());
    }

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Map<String, Object> vars, Declaration<?>... declarations) {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(declarations).out(Type.OBJECT)
                    .expression(expression)
                    .imports(defaultImports())
                    .compile();
        return (T) evaluator.eval(vars);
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
    void tupleWithVariables() {
        Tuple2<String, Integer> result = eval("(name, age)",
                Map.of("name", "Alice", "age", 42),
                Declaration.of("name", String.class),
                Declaration.of("age", Integer.class));
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
    }

    @Test
    void tupleWithExpressions() {
        Tuple2<Integer, Integer> result = eval("(1 + 2, 3 * 4)");
        assertThat(result.component1()).isEqualTo(3);
        assertThat(result.component2()).isEqualTo(12);
    }
}
