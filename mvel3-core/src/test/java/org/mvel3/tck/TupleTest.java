package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.units.Tuple;
import org.mvel3.units.Tuple2;
import org.mvel3.units.Tuple3;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TupleTest implements DualModeTest {

    // --- Tuple creation ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tuple2Creation(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(\"Alice\", 42)");
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tuple3Creation(ExecutionMode mode) {
        Tuple3<?, ?, ?> result = (Tuple3<?, ?, ?>) eval(mode, "(1, 2, 3)");
        assertThat(result.component1()).isEqualTo(1);
        assertThat(result.component2()).isEqualTo(2);
        assertThat(result.component3()).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleWithExpressions(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(1 + 2, 3 * 4)");
        assertThat(result.component1()).isEqualTo(3);
        assertThat(result.component2()).isEqualTo(12);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleWithVariables(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(name, age)",
                Map.of("name", "Alice", "age", 42));
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
    }

    // --- Component access ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleIsTupleInstance(ExecutionMode mode) {
        Object result = eval(mode, "(\"a\", \"b\")");
        assertThat(result).isInstanceOf(Tuple.class);
        assertThat(result).isInstanceOf(Tuple2.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleArity(ExecutionMode mode) {
        Tuple result = (Tuple) eval(mode, "(1, 2, 3)");
        assertThat(result.arity()).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleComponentAccess(ExecutionMode mode) {
        Tuple result = (Tuple) eval(mode, "(\"x\", 42)");
        assertThat(result.component(0)).isEqualTo("x");
        assertThat(result.component(1)).isEqualTo(42);
    }

    // --- Destructuring ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void destructureTuple2(ExecutionMode mode) {
        assertEval(mode, "var (name, age) = (\"Alice\", 42); return name;", "Alice");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void destructureWithDiscard(ExecutionMode mode) {
        assertEval(mode, "var (first, _, third) = (10, 20, 30); return third;", 30);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void destructureAndUseComponents(ExecutionMode mode) {
        assertEval(mode, "var (a, b) = (10, 20); return a + b;", 30);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void destructureFromVariable(ExecutionMode mode) {
        assertEval(mode, "var t = (1, 2, 3); var (a, b, c) = t; return a + b + c;", 6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multipleDestructuringsInSameBlock(ExecutionMode mode) {
        assertEval(mode, "var (a, b) = (1, 2); var (c, d) = (3, 4); return a + b + c + d;", 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedTupleCreationAndDestructure(ExecutionMode mode) {
        assertEval(mode, "var (a, b) = (1 + 2, 3 * 4); return a + b;", 15);
    }

    // --- Type declarations ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void explicitTuple2TypeVariable(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(String, Integer) pair = (\"Alice\", 42); pair;");
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void explicitTuple3TypeVariable(ExecutionMode mode) {
        Tuple3<?, ?, ?> result = (Tuple3<?, ?, ?>) eval(mode, "(String, Integer, Boolean) triple = (\"Alice\", 42, true); triple;");
        assertThat(result.component1()).isEqualTo("Alice");
        assertThat(result.component2()).isEqualTo(42);
        assertThat(result.component3()).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedTupleTypeVariable(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "((String, Integer), Boolean) nested = ((\"Alice\", 42), true); nested;");
        assertThat(result.component1()).isInstanceOf(Tuple2.class);
        assertThat(result.component2()).isEqualTo(true);
        Tuple2<?, ?> inner = (Tuple2<?, ?>) result.component1();
        assertThat(inner.component1()).isEqualTo("Alice");
        assertThat(inner.component2()).isEqualTo(42);
    }

    // --- Signature keys ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void explicitTupleTypeHasSignatureKey(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(String, Integer) pair = (\"Alice\", 42); pair;");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void implicitTupleTypeInfersSignatureKey(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(\"Alice\", 42)");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void implicitTupleWithVarInfersSignatureKey(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "var pair = (\"Alice\", 42); pair;");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tuple3InfersSignatureKey(ExecutionMode mode) {
        Tuple3<?, ?, ?> result = (Tuple3<?, ?, ?>) eval(mode, "(\"Alice\", 42, true)");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer, Boolean)");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleWithVariablesInfersSignatureKey(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode == ExecutionMode.INTERPRETED,
                                                     "Compiled mode does not infer signature keys from variable types (see #702)");
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(name, age)", Map.of("name", "Alice", "age", 42));
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void signatureKeyDeduplication(ExecutionMode mode) {
        Tuple2<?, ?> r1 = (Tuple2<?, ?>) eval(mode, "(\"Alice\", 42)");
        Tuple2<?, ?> r2 = (Tuple2<?, ?>) eval(mode, "(\"Bob\", 99)");
        assertThat(r1.signatureKey()).isEqualTo(r2.signatureKey());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleIsReifiable(ExecutionMode mode) {
        Object result = eval(mode, "(\"a\", 1)");
        assertThat(result).isInstanceOf(org.mvel3.units.Reifiable.class);
        assertThat(((org.mvel3.units.Reifiable) result).signatureKey()).isEqualTo("(String, Integer)");
    }

}
