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

    @SuppressWarnings("unchecked")
    private <T> T evalBlock(String block, Declaration<?>... declarations) {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(declarations).out(Type.OBJECT)
                    .block(block)
                    .imports(defaultImports())
                    .compile();
        return (T) evaluator.eval(Map.of());
    }

    @SuppressWarnings("unchecked")
    private <T> T evalBlock(String block, Map<String, Object> vars, Declaration<?>... declarations) {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(declarations).out(Type.OBJECT)
                    .block(block)
                    .imports(defaultImports())
                    .compile();
        return (T) evaluator.eval(vars);
    }

    @Test
    void destructureTuple2() {
        String result = evalBlock("var (name, age) = (\"Alice\", 42); return name;");
        assertThat(result).isEqualTo("Alice");
    }

    @Test
    void destructureWithDiscard() {
        Integer result = evalBlock("var (first, _, third) = (10, 20, 30); return third;");
        assertThat(result).isEqualTo(30);
    }

    @Test
    void destructureAndUseComponents() {
        Integer result = evalBlock("var (a, b) = (10, 20); return a + b;");
        assertThat(result).isEqualTo(30);
    }

    @Test
    void destructureFromVariable() {
        Integer result = evalBlock("var t = (1, 2, 3); var (a, b, c) = t; return a + b + c;");
        assertThat(result).isEqualTo(6);
    }

    @Test
    void nestedTupleCreationAndDestructure() {
        Integer result = evalBlock("var (a, b) = (1 + 2, 3 * 4); return a + b;");
        assertThat(result).isEqualTo(15);
    }

    @Test
    void multipleDestructuringsInSameBlock() {
        Integer result = evalBlock("var (a, b) = (1, 2); var (c, d) = (3, 4); return a + b + c + d;");
        assertThat(result).isEqualTo(10);
    }

    @Test
    void explicitTupleTypeVariable() {
        Tuple2<String, Integer> result = evalBlock(
                "(String, Integer) pair = (\"Alice\", 42); return pair;");
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
    }

    @Test
    void explicitTuple3TypeVariable() {
        Tuple3<String, Integer, Boolean> result = evalBlock(
                "(String, Integer, Boolean) triple = (\"Alice\", 42, true); return triple;");
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
        assertThat(result.component3()).isEqualTo(true);
    }

    @Test
    void nestedTupleTypeVariable() {
        Tuple2<?, ?> result = evalBlock(
                "((String, Integer), Boolean) nested = ((\"Alice\", 42), true); return nested;");
        assertThat(result.component1()).isInstanceOf(Tuple2.class);
        assertThat(result.component2()).isEqualTo(true);
        Tuple2<?, ?> inner = (Tuple2<?, ?>) result.component1();
        assertThat(inner.component1()).isEqualTo("Alice");
        assertThat(inner.component2()).isEqualTo(42);
    }

    @Test
    void explicitTupleTypeHasSignatureKey() {
        Tuple2<String, Integer> result = evalBlock(
                "(String, Integer) pair = (\"Alice\", 42); return pair;");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }

    @Test
    void implicitTupleTypeInfersSignatureKey() {
        Tuple2<String, Integer> result = eval("(\"Alice\", 42)");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }

    @Test
    void implicitTupleWithVarInfersSignatureKey() {
        Tuple2<String, Integer> result = evalBlock(
                "var pair = (\"Alice\", 42); return pair;");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }


}
