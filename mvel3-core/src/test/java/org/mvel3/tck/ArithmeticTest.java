package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Address;
import org.mvel3.Bar;
import org.mvel3.Base;
import org.mvel3.Cheese;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.Person;
import org.mvel3.SampleBean;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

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

    private static Set<String> getTypesTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add("java.math.BigInteger");
        imports.add("java.text.SimpleDateFormat");
        imports.add(Address.class.getCanonicalName());
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        imports.add(Cheese.class.getCanonicalName());
        imports.add(Person.class.getCanonicalName());
        imports.add(SampleBean.class.getCanonicalName());
        return imports;
    }

    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, getTypesTestImports(), vars);
    }

    @Test
    void arithmeticTypePromotion() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 5);
        vars.put("y", 2.0);
        Object result = executeExpression("x + y", vars);
        assertThat(result).isInstanceOf(Double.class);
        assertThat((Double) result).isEqualTo(7.0);
    }

    @Test
    void staticTyping2IntArray() {
        String expr = "int x = 5; int y = 2; return new int[] { x, y };";
        int[]  res  = (int[]) executeExpression(expr, Collections.emptyMap());
        assertThat(res[0]).isEqualTo(5);
        assertThat(res[1]).isEqualTo(2);
    }

    @Test
    void arrayCreationFromVars() {
        String expr   = "int x = 10; int y = 20; return new int[] { x, y };";
        int[]  result = (int[]) executeExpression(expr, Collections.emptyMap());
        assertThat(result).containsExactly(10, 20);
    }

    @Test
    void multiTypeVarDeclr3() {
        String expr = "int a = 52 * 3; int b = 8; int c = 16; return a;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo(52 * 3);
    }

    @Test
    void primitiveTypes() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        String expr = "int x = 5; x = x + base.intValue; return x;";
        Number x    = (Number) executeExpression(expr, vars);
        assertThat(x.intValue()).isEqualTo(15);
    }

    @Test
    void strictTypingForLoop() {
        String expr = "int sum = 0; for (int i = 0; i < 5; i++) { sum = sum + i; } return sum;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void hexLiteral(ExecutionMode mode) {
        assertEval(mode, "0x0A", 0x0A);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void scientificNotationFloat(ExecutionMode mode) {
        assertEval(mode, "1e1f", 1e1f);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void trailingDotFloat(ExecutionMode mode) {
        assertEval(mode, "2.f", 2.f);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void leadingDotFloat(ExecutionMode mode) {
        assertEval(mode, ".3f", .3f);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void piFloat(ExecutionMode mode) {
        assertEval(mode, "3.14f", 3.14f);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void scientificNotationDouble(ExecutionMode mode) {
        assertEval(mode, "1e1", 1e1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void trailingDotDouble(ExecutionMode mode) {
        assertEval(mode, "2.", 2.);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void leadingDotDouble(ExecutionMode mode) {
        assertEval(mode, ".3", .3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void scientificNotationNegativeExponent(ExecutionMode mode) {
        assertEval(mode, "1e-9d", 1e-9d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void hexLongLiteral(ExecutionMode mode) {
        assertEval(mode, "0x400921FB54442D18L", 0x400921FB54442D18L);
    }

    public static class Bag {
        public int bar = 7;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void literalPlusTwoLiteralMulsThenIdentifier(ExecutionMode mode) {
        assertEval(mode, "1 + 1 * 1 * D", Map.of("D", 10), 11);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void literalPlusTwoNonOneLiteralMulsThenIdentifier(ExecutionMode mode) {
        assertEval(mode, "1 + 2 * 3 * D", Map.of("D", 10), 61);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void literalPlusThreeLiteralMulsThenIdentifier(ExecutionMode mode) {
        assertEval(mode, "1 + 1 * 1 * 1 * D", Map.of("D", 10), 11);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void previouslyWorkingVariants(ExecutionMode mode) {
        assertEval(mode, "1 * 1 * D", Map.of("D", 10), 10);
        assertEval(mode, "1 + 1 * D", Map.of("D", 10), 11);
        assertEval(mode, "1 + D * 1 * 1", Map.of("D", 10), 11);
        assertEval(mode, "1 + 1 + 1 * D", Map.of("D", 10), 12);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deferredIdentifierWithLowerPrecedenceOp(ExecutionMode mode) {
        assertEval(mode, "1 + 2 * 3 * D + 4", Map.of("D", 10), 65);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deferredIdentifierWithSamePrecedenceOp(ExecutionMode mode) {
        assertEval(mode, "1 + 2 * 3 * D * 4", Map.of("D", 10), 241);
    }

    @Test
    void deferredPropertyAccessor() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Bag());
        assertThat(executeExpression("1 + 2 * 3 * foo.bar", vars)).isEqualTo(43);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unboundIdentifierThrows(ExecutionMode mode) {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                   () -> eval(mode, "1 + 1 * 1 * D", new HashMap<>()))
                                       .isInstanceOf(Exception.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void literalOnlyConstantFolding(ExecutionMode mode) {
        assertEval(mode, "1 + 1 * 1 * 1", 2);
        assertEval(mode, "1 + 2 * 3", 7);
        assertEval(mode, "1 + 2 * 2 * 3", 13);
    }
}
