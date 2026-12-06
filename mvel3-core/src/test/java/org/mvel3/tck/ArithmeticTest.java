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
import static org.assertj.core.api.Assertions.catchThrowable;

class ArithmeticTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void integerLiteral(ExecutionMode mode) {
        assertEval(mode, "42", 42);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void longLiteral(ExecutionMode mode) {
        assertEval(mode, "42L", 42L);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleLiteral(ExecutionMode mode) {
        assertEval(mode, "3.14", 3.14);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void floatLiteral(ExecutionMode mode) {
        assertEval(mode, "3.14f", 3.14f);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void integerAddition(ExecutionMode mode) {
        assertEval(mode, "1 + 2", 3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void integerSubtraction(ExecutionMode mode) {
        assertEval(mode, "10 - 3", 7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void integerMultiplication(ExecutionMode mode) {
        assertEval(mode, "4 * 5", 20);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void integerDivision(ExecutionMode mode) {
        assertEval(mode, "10 / 3", 3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void integerModulo(ExecutionMode mode) {
        assertEval(mode, "10 % 3", 1);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleArithmetic(ExecutionMode mode) {
        assertEval(mode, "3.14 + 2.0", 5.140000000000001);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedIntDoubleArithmetic(ExecutionMode mode) {
        assertEval(mode, "10 + 3.5", 13.5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void parenthesisedArithmetic(ExecutionMode mode) {
        assertEval(mode, "(2 + 3) * 4", 20);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arithmeticWithVariables(ExecutionMode mode) {
        Map<String, Object> vars = Map.of("a", 10, "b", 3);
        assertEval(mode, "a + b", vars, 13);
        assertEval(mode, "a * b", vars, 30);
        assertEval(mode, "a - b", vars, 7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void complexArithmetic(ExecutionMode mode) {
        assertEval(mode, "(10 * 5) * 2 / 3", 33);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arithmeticPrecedence(ExecutionMode mode) {
        assertEval(mode, "2 + 3 * 4", 14);
        assertEval(mode, "(2 + 3) * 4", 20);
        assertEval(mode, "10 - 2 * 3 + 1", 5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intDivisionByZeroThrows(ExecutionMode mode) {
        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                () -> eval(mode, "10 / 0", new HashMap<>())))
                .isInstanceOf(RuntimeException.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unaryNegation(ExecutionMode mode) {
        assertEval(mode, "-5", -5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unaryPlus(ExecutionMode mode) {
        assertEval(mode, "+5", 5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unaryNegationWithVariable(ExecutionMode mode) {
        assertEval(mode, "-x", Map.of("x", 10), -10);
    }
}
