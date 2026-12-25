package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.units.BaseTuple;
import org.mvel3.units.BaseTuple.Tuple2;
import org.mvel3.units.BaseTuple.Tuple3;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TupleTest implements DualModeTest {

    // --- Tuple creation ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tuple2Creation(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(\"Alice\", 42)");
        assertThat(result.getA()).isEqualTo("Alice");
        assertThat(result.getB()).isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tuple3Creation(ExecutionMode mode) {
        Tuple3<?, ?, ?> result = (Tuple3<?, ?, ?>) eval(mode, "(1, 2, 3)");
        assertThat(result.getA()).isEqualTo(1);
        assertThat(result.getB()).isEqualTo(2);
        assertThat(result.getC()).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleWithExpressions(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(1 + 2, 3 * 4)");
        assertThat(result.getA()).isEqualTo(3);
        assertThat(result.getB()).isEqualTo(12);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleWithVariables(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "(name, age)",
                Map.of("name", "Alice", "age", 42));
        assertThat(result.getA()).isEqualTo("Alice");
        assertThat(result.getB()).isEqualTo(42);
    }

    // --- Component access ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleIsTupleInstance(ExecutionMode mode) {
        Object result = eval(mode, "(\"a\", \"b\")");
        assertThat(result).isInstanceOf(BaseTuple.class);
        assertThat(result).isInstanceOf(Tuple2.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleArity(ExecutionMode mode) {
        BaseTuple result = (BaseTuple) eval(mode, "(1, 2, 3)");
        assertThat(result.size()).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleComponentAccess(ExecutionMode mode) {
        BaseTuple result = (BaseTuple) eval(mode, "(\"x\", 42)");
        assertThat((Object) result.get(0)).isEqualTo("x");
        assertThat((Object) result.get(1)).isEqualTo(42);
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
        assertThat(result.getA()).isEqualTo("Alice");
        assertThat(result.getB()).isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void explicitTuple3TypeVariable(ExecutionMode mode) {
        Tuple3<?, ?, ?> result = (Tuple3<?, ?, ?>) eval(mode, "(String, Integer, Boolean) triple = (\"Alice\", 42, true); triple;");
        assertThat(result.getA()).isEqualTo("Alice");
        assertThat(result.getB()).isEqualTo(42);
        assertThat(result.getC()).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedTupleTypeVariable(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "((String, Integer), Boolean) nested = ((\"Alice\", 42), true); nested;");
        assertThat(result.getA()).isInstanceOf(Tuple2.class);
        assertThat(result.getB()).isEqualTo(true);
        Tuple2<?, ?> inner = (Tuple2<?, ?>) result.getA();
        assertThat(inner.getA()).isEqualTo("Alice");
        assertThat(inner.getB()).isEqualTo(42);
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
    void tupleWithPrimitiveAndListVariablesInfersSignatureKey(ExecutionMode mode) {
        Tuple3<?, ?, ?> result = (Tuple3<?, ?, ?>) eval(mode, "(flag, items, 1)",
                                                        Map.of("flag", true, "items", new java.util.ArrayList<>()));
        assertThat(result.signatureKey()).isEqualTo("(Boolean, ArrayList, Integer)");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleWithDeclaredLocalsInfersSignatureKey(ExecutionMode mode) {
        Tuple2<?, ?> result = (Tuple2<?, ?>) eval(mode, "int seats = 4; String room = \"Atlas\"; (room, seats);");
        assertThat(result.signatureKey()).isEqualTo("(String, Integer)");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tupleIsReifiable(ExecutionMode mode) {
        Object result = eval(mode, "(\"a\", 1)");
        assertThat(result).isInstanceOf(org.mvel3.units.Reifiable.class);
        assertThat(((org.mvel3.units.Reifiable) result).signatureKey()).isEqualTo("(String, Integer)");
    }

}
