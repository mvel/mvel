package org.mvel3.tck;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;

class AssignmentTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentReturnsValue(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 0);
        Object result = eval(mode, "x = 5", vars);
        assertThat(result).isEqualTo(5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentMutatesMap(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 0);
        eval(mode, "x = 5", vars);
        assertThat(vars.get("x")).isEqualTo(5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentCreatesNewVariable(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "in-expression variable assignment");
        Map<String, Object> vars   = new HashMap<>();
        Object              result = eval(mode, "x = 10", vars);
        assertThat(result).isEqualTo(10);
        assertThat(vars.get("x")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentWithExpression(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "in-expression variable assignment");
        Map<String, Object> vars   = new HashMap<>(Map.of("a", 3, "b", 4));
        Object              result = eval(mode, "x = a + b", vars);
        assertThat(result).isEqualTo(7);
        assertThat(vars.get("x")).isEqualTo(7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundAddAssignment(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        assertThat(eval(mode, "{ x += 5; x; }", vars)).isEqualTo(15);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundSubtractAssignment(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        assertThat(eval(mode, "{ x -= 3; x; }", vars)).isEqualTo(7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundMultiplyAssignment(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 4));
        assertThat(eval(mode, "{ x *= 3; x; }", vars)).isEqualTo(12);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundStringConcatAssignment(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("s", "hello"));
        assertThat(eval(mode, "{ s += \" world\"; s; }", vars)).isEqualTo("hello world");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preIncrement(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(eval(mode, "++x", vars)).isEqualTo(6);
        assertThat(vars.get("x")).isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preDecrement(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(eval(mode, "--x", vars)).isEqualTo(4);
        assertThat(vars.get("x")).isEqualTo(4);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postIncrementReturnsOldValue(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(eval(mode, "x++", vars)).isEqualTo(5);
        assertThat(vars.get("x")).isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postDecrementReturnsOldValue(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(eval(mode, "x--", vars)).isEqualTo(5);
        assertThat(vars.get("x")).isEqualTo(4);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementInExpression(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(eval(mode, "{ y = x++; y + x; }", vars)).isEqualTo(11);
    }
}
