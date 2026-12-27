package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.res.Address;
import org.mvel3.test.res.Bar;
import org.mvel3.test.res.Base;
import org.mvel3.test.res.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.test.res.Person;
import org.mvel3.test.res.SampleBean;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.transpiler.context.Declaration;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

public class ArithmeticTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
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
        imports.add("java.lang.Math");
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
        // '2.' is no longer a valid float literal — the FLOAT_LITERAL rule requires
        // digits after the dot (or a suffix/exponent) so that '2..10' tokenizes
        // as DECIMAL_LITERAL(2) RANGE(..) DECIMAL_LITERAL(10) for range syntax.
        assertEval(mode, "2.0", 2.0);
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

    // --- from ArithmeticAdaptedTest ---

    static Map<String, Object> createTestMap() {
        return org.mvel3.test.res.TestFixtures.createTestMap();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void piTimesHourWithHashCast(ExecutionMode mode) {

        assertEval(mode, "pi#double# * hour", createTestMap(), 188.4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void propertySubtractionNoSpaces(ExecutionMode mode) {
        assertEval(mode, "foo.number-1", createTestMap(), 3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mulDivIntChainWithParens(ExecutionMode mode) {
        assertEval(mode, "(10 * 5) * 2 / 3", (10 * 5) * 2 / 3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void moduloMulSubDivAddCombined(ExecutionMode mode) {
        assertEval(mode, "(100 % 3) * 2 - 1 / 1 + 8 + (5 * 2)", (100 % 3) * 2 - 1 / 1 + 8 + (5 * 2));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void moduloMulSubDivAddLargeNumbers(ExecutionMode mode) {
        assertEval(mode, "(100 % 90) * 20 - 15 / 16 + 80 + (50 * 21)", (100 % 90) * 20 - 15 / 16 + 80 + (50 * 21));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedDoubleDivision(ExecutionMode mode) {
        assertEval(mode, "300.5 / 5.3 / 2.1 / 1.5", 300.5 / 5.3 / 2.1 / 1.5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mulAddWithVariableInParens(ExecutionMode mode) {
        assertEval(mode, "(300 * five + 1) + (100 / 2 * 2)", createTestMap(), 300 * 5 + 1 + 100 / 2 * 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void moduloMulSubDivAddCombinedAlt(ExecutionMode mode) {
        assertEval(mode, "(100 % 3) * 2 - 1 / 1 + 8 + (5 * 2)", (100 % 3) * 2 - 1 / 1 + 8 + (5 * 2));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mulNestedDoubleParens(ExecutionMode mode) {
        assertEval(mode, "5 * (100.56 * 30.1)", 5d * (100.56d * 30.1d));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void powerOf(ExecutionMode mode) {

        assertEval(mode, "5 ** 2", Math.pow(5, 2));
    }

    @Test
    void signOperator() {
        assertThat(executeExpression("int x = 15; return -x;", Collections.emptyMap())).isEqualTo(-15);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mulSubAddPrecedenceNoParens(ExecutionMode mode) {
        assertEval(mode, "10-5*2 + 5*8-4", 10 - 5 * 2 + 5 * 8 - 4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mulSubAddPrecedenceLargeNumbers(ExecutionMode mode) {
        assertEval(mode, "100-500*200 + 500*800-400", 100 - 500 * 200 + 500 * 800 - 400);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tripleMulSubAddPrecedence(ExecutionMode mode) {
        assertEval(mode, "100-500*200*150 + 500*800-400", 100 - 500 * 200 * 150 + 500 * 800 - 400);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleSuffixMulDivChain(ExecutionMode mode) {
        assertEval(mode, "(100d * 50d) * 20d / 30d * 2d", (100d * 50d) * 20d / 30d * 2d);
    }

    @Test
    void doubleSuffixMulDivVars() {
        assertThat(executeExpression("var a = 100d; var b = 50d; var c = 20d; var d = 30d; var e = 2d; return (a * b) * c / d * e;", Collections.emptyMap())).isEqualTo((100d * 50d) * 20d / 30d * 2d);
    }

    @Test
    void intMulSubAddVarsLarge() {
        assertThat(executeExpression("var a = 100; var b = 500; var c = 200; var d = 150; var e = 500; var f = 800; var g = 400; return a-b*c*d + e*f-g;", Collections.emptyMap())).isEqualTo(100 - 500 * 200 * 150 + 500 * 800 - 400);
    }

    @Test
    void subtractLeftToRight() {
        assertThat(executeExpression("var x = 20; var y = 10; var z = 5; return x-y-z;", Collections.emptyMap())).isEqualTo(20 - 10 - 5);
    }

    @Test
    void divideLeftToRight() {
        assertThat(executeExpression("var x = 20; var y = 2; var z = 2; return x/y/z;", Collections.emptyMap())).isEqualTo(20 / 2 / 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiMulSubPrecedence(ExecutionMode mode) {
        assertEval(mode, "10-5*7-3*8-6", 10 - 5 * 7 - 3 * 8 - 6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiMulSubPrecedenceLarge(ExecutionMode mode) {
        assertEval(mode, "100-50*70-30*80-60", 100 - 50 * 70 - 30 * 80 - 60);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void parensSubtractAndPower(ExecutionMode mode) {

        assertEval(mode, "(100-50)*70-30*(20-9)**3", (100 - 50) * 70 - 30 * Math.pow(20 - 9, 3));
    }

    @Test
    void parensSubtractAndPowerWithVars() {
        assertThat(executeExpression("var a = 100; var b = 50; var c = 70; var d = 30; var e = 20; var f = 9; var g = 3; return (a-b)*c-d*(e-f)**g;", Collections.emptyMap())).isEqualTo((100 - 50) * 70 - 30 * Math.pow(20 - 9, 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void powerThenMultiplyChain(ExecutionMode mode) {

        assertEval(mode, "10 ** (3)*10**3", Math.pow(10, 3) * Math.pow(10, 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mulDivAddLargeChain(ExecutionMode mode) {
        assertEval(mode, "51 * 52 * 33 / 24 / 15 + 45 * 66 * 47 * 28 + 19", 51 * 52 * 33 / 24 / 15 + 45 * 66 * 47 * 28 + 19);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mulAddSubDivWithDeepNesting(ExecutionMode mode) {
        assertEval(mode, "51 * (40 - 1000 * 50) + 100 + 50 * 20 / 10 + 11 + 12 - 80", 51 * (40 - 1000 * 50) + 100 + 50 * 20 / 10 + 11 + 12 - 80);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void addMulPowerPrecedence(ExecutionMode mode) {

        assertEval(mode, "5 + 3 * 8 * 2 ** 2", 5d + 3d * 8d * Math.pow(2, 2));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void addMulPowerLargeExponent(ExecutionMode mode) {

        assertEval(mode, "50 + 30 * 80 * 20 ** 3 * 51", 50 + 30 * 80 * Math.pow(20, 3) * 51);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedPowerThenMultiply(ExecutionMode mode) {

        assertEval(mode, "50 + 30 + 80 + 11 ** 2 ** 2 * 51", 50 + 30 + 80 + Math.pow(Math.pow(11, 2), 2) * 51);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void addDivChained(ExecutionMode mode) {
        assertEval(mode, "10 + 20 / 4 / 4", 10 + 20 / 4 / 4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void divAddDivChained(ExecutionMode mode) {
        assertEval(mode, "40 / 20 + 10 + 60 / 21", 40 / 20 + 10 + 60 / 21);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void divSubMulPowerCombined(ExecutionMode mode) {

        assertEval(mode, "40 / 20 + 5 - 4 + 8 / 2 * 2 * 6 ** 2 + 6 - 8", 40f / 20f + 5f - 4f + 8f / 2f * 2f * Math.pow(6, 2) + 6f - 8f);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void powerOfRightAssociative(ExecutionMode mode) {

        assertEval(mode, "2 ** 3 ** 2", Math.pow(2, Math.pow(3, 2)));
    }

    @Test
    void outputTypeDouble() {
        Double result = MVEL.map(new Declaration[0])
                .<Double>out(Double.class)
                .expression("228 - 338 % 375 - 103 + 260 + 412 * 177 + 121")
                .imports(getImports())
                .compile()
                .eval(new LinkedHashMap<>());
        assertThat(result).isEqualTo(228d - 338d % 375d - 103d + 260d + 412d * 177d + 121d);
    }

    @Test
    void outputTypeLong() {
        Long result = MVEL.map(new Declaration[0])
                .<Long>out(Long.class)
                .expression("10 + 5")
                .imports(getImports())
                .compile()
                .eval(new LinkedHashMap<>());
        assertThat(result).isEqualTo(15L);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiVarMixedOpsInt(ExecutionMode mode) {
        Map<String, Object> map = new HashMap<>();
        map.put("a", 200);
        map.put("b", 100);
        map.put("c", 150);
        map.put("d", 2);
        map.put("x", 400);
        map.put("y", 300);
        map.put("z", 75);
        assertEval(mode, "a+b-c*d*x/y-z+10", map, 200 + 100 - 150 * 2 * 400 / 300 - 75 + 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiVarMixedOpsIntNoMultiply(ExecutionMode mode) {
        Map<String, Object> map = new HashMap<>();
        map.put("a", 200);
        map.put("b", 100);
        map.put("c", 150);
        map.put("x", 400);
        map.put("y", 300);
        map.put("z", 75);
        assertEval(mode, "a+b-c*x/y-z", map, (int) 200 + 100 - 150 * 400 / 300 - 75);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiVarDivMulAddDouble(ExecutionMode mode) {
        Map<String, Object> map = new HashMap<>();
        map.put("a", 10d);
        map.put("b", 20d);
        map.put("c", 30d);
        map.put("x", 40d);
        map.put("y", 50d);
        map.put("z", 60d);
        assertEval(mode, "b/x/b/b*y+a", map, 20d / 40d / 20d / 20d * 50d + 10d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiVarDivMulSubAddDouble(ExecutionMode mode) {
        Map<String, Object> map = new HashMap<>();
        map.put("a", 10d);
        map.put("b", 20d);
        map.put("c", 30d);
        map.put("x", 40d);
        map.put("y", 50d);
        map.put("z", 60d);
        assertEval(mode, "b/x*z/a+x-b+x-b/z+y", map, 20d / 40d * 60d / 10d + 40d - 20d + 40d - 20d / 60d + 50d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiVarAllOpsDouble(ExecutionMode mode) {
        Map<String, Object> map = new HashMap<>();
        map.put("a", 10d);
        map.put("b", 20d);
        map.put("c", 30d);
        map.put("x", 2d);
        map.put("y", 2d);
        map.put("z", 60d);
        assertEval(mode, "x+a*a*c/x*b*z+x/y-b", map, 2d + 10d * 10d * 30d / 2d * 20d * 60d + 2d / 2d - 20d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleLiteralLongExpression(ExecutionMode mode) {
        assertEval(mode, "100d + 200d - 300d + 400d - 500d + 105d / 205d - 405d + 305d * 206d", 100d + 200d - 300d + 400d - 500d + 105d / 205d - 405d + 305d * 206d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleModuloDivMulChain(ExecutionMode mode) {
        assertEval(mode, "147d + 60d / 167d % 448d + 36d * 23d / 166d", 147d + 60d / 167d % 448d + 36d * 23d / 166d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intDoubleMixedModuloMul(ExecutionMode mode) {
        assertEval(mode, "228 - 338d % 375d - 103d + 260d + 412d * 177d + 121d", 228d - 338d % 375d - 103d + 260d + 412d * 177d + 121d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleDivModuloDivMulModulo(ExecutionMode mode) {
        assertEval(mode, "304d - 246d / 242d % 235d / 425d - 326d + 355d * 264d % 308d", 304d - 246d / 242d % 235d / 425d - 326d + 355d * 264d % 308d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleSevenTermExpression(ExecutionMode mode) {
        assertEval(mode, "11d - 7d / 3d * 18d % 14d * 8d * 11d - 2d - 11d / 13d + 14d", 11d - 7d / 3d * 18d % 14d * 8d * 11d - 2d - 11d / 13d + 14d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleDivModMulAddChain(ExecutionMode mode) {
        assertEval(mode, "4d/3d*6d%8d*5d*8d+7d+9d*1d", 4d / 3d * 6d % 8d * 5d * 8d + 7d + 9d * 1d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleDivMulModSubChain(ExecutionMode mode) {
        assertEval(mode, "6d+8d/9d*1d*9d*10d%4d*4d-4d*6d*3d", 6d + 8d / 9d * 1d * 9d * 10d % 4d * 4d - 4d * 6d * 3d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doubleDivMulModSubChainWithVars(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", 6d);
        vars.put("b", 8d);
        vars.put("c", 9d);
        vars.put("d", 1d);
        vars.put("e", 9d);
        vars.put("f", 10d);
        vars.put("g", 4d);
        vars.put("h", 4d);
        vars.put("i", 4d);
        vars.put("j", 6d);
        vars.put("k", 3d);
        assertEval(mode, "a+b/c*d*e*f%g*h-i*j*k", vars, 6d + 8d / 9d * 1d * 9d * 10d % 4d * 4d - 4d * 6d * 3d);
    }

    @Test
    void operatorPrecedenceOrEquals() {
        assertThat(executeExpression("var _x_001 = 500.2; var _x_002 = 200.8; var _r_001 = 701; return _r_001 == _x_001 + _x_002 || _x_001 == 500 + 0.1;", Collections.emptyMap())).isEqualTo(true);
    }

    @Test
    void operatorPrecedenceAndEquals() {
        assertThat(executeExpression("var _x_001 = 500.2; var _x_002 = 200.8; var _r_001 = 701; return _r_001 == _x_001 + _x_002 && _x_001 == 500 + 0.2;", Collections.emptyMap())).isEqualTo(true);
    }

    @Test
    void operatorPrecedenceAndNotEquals() {
        assertThat(executeExpression("var _x_001 = 500.2; var _x_002 = 200.9; var _r_001 = 701; return _r_001 == _x_001 + _x_002 && _x_001 == 500 + 0.2;", Collections.emptyMap())).isEqualTo(false);
    }

    @Test
    void operatorPrecedenceOrTrue() {
        assertThat(executeExpression("var _x_001 = 500.2; var _x_002 = 200.9; var _r_001 = 701; return _r_001 == _x_001 + _x_002 || _x_001 == 500 + 0.2;", Collections.emptyMap())).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void operatorPrecedenceWithVars(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("_x_001", 500.2);
        vars.put("_x_002", 200.9);
        vars.put("_r_001", 701);
        assertEval(mode, "_x_001 == _x_001 / 2 - _x_001 + _x_001 + _x_001 / 2 && _x_002 / 2 == _x_002 / 2", vars, true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void modulus(ExecutionMode mode) {
        assertEval(mode, "38392 % 2", 38392 % 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deepPropertyAdd(ExecutionMode mode) {
        assertEval(mode, "foo.countTest+ 10", createTestMap(), 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void negationDoubleNeg(ExecutionMode mode) {
        assertEval(mode, "-(-1)", 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void strongTypingModeComparison(ExecutionMode mode) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("a", 0L);
        eval(mode, "a==0", variables);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #158
    void floatCastDivisionAndSin(ExecutionMode mode) {

        assertEval(mode, "(float) (4/2 + Math.sin(1))", (float) (4 / 2 + Math.sin(1)));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #162
    void doubleArithmeticWithVarAndParens(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", 1d);
        assertEval(mode, "1d - 2d + (3d * var1) * var1", vars, 1 - 2 + (3 * 1d) * 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #161
    void equalsDoubleNegation(ExecutionMode mode) {
        assertEval(mode, "1==-(-1)", 1 == -(-1));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #163
    void doubleArithmeticWithLiteralsAndVar(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", 1d);
        assertEval(mode, "1d - 2d + (3d * 4d) * var1", vars, 1 - 2 + (3 * 4) * 1d);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #164
    void divisionInParensThenMultiply(ExecutionMode mode) {
        double var1 = 1d;
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", var1);
        assertEval(mode, "1 / (var1 + var1) * var1", vars, 1 / (var1 + var1) * var1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #164
    void addDivInParensMultiply(ExecutionMode mode) {
        double var1 = 1d;
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", var1);
        assertEval(mode, "1 + 1 / (var1 + var1) * var1", vars, 1 + 1 / (var1 + var1) * var1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #164
    void addDivInParensWithExtraTerms(ExecutionMode mode) {
        double var1 = 1d;
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", var1);
        assertEval(mode, "1 + 1 / (var1 + var1 + 2 + 3) * var1", vars, 1 + 1 / (var1 + var1 + 2 + 3) * var1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #164
    void addAddDivInParensMultiply(ExecutionMode mode) {
        double var1 = 1d;
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", var1);
        assertEval(mode, "1 + 1 + 1 / (var1 + var1) * var1", vars, 1 + 1 + 1 / (var1 + var1) * var1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #164
    void complexParensDivMultiplyApprox(ExecutionMode mode) {
        double var1 = 1d;
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", var1);
        assertThat(((Double) mode.eval("10 + 11 + 12 / (var1 + var1 + 51 + 71) * var1 + 13 + 14", getImports(), new HashMap<>(vars))).floatValue())
                .isCloseTo((float) (10 + 11 + 12 / (var1 + var1 + 51 + 71) * var1 + 13 + 14), within(0.01f));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #164
    void complexParensDivMultiplyApproxVariant(ExecutionMode mode) {
        double var1 = 1d;
        float result = (float) (10 + 11 + 12 / (var1 + 1 + var1 + 51 + 71) * var1 + 13 + 14);
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", var1);
        assertThat(((Double) mode.eval("10 + 11 + 12 / (var1 + 1 + var1 + 51 + 71) * var1 + 13 + 14", getImports(), new HashMap<>(vars))).floatValue())
                .isCloseTo(result, within(0.01f));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #164
    void subAddMulMulApprox(ExecutionMode mode) {
        double var1 = 1d;
        float result = (float) (1 - 2 + (3 * var1) * var1);
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", var1);
        assertThat(((Double) mode.eval("1 - 2 + (3 * var1) * var1", getImports(), new HashMap<>(vars))).floatValue())
                .isCloseTo(result, within(0.01f));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #164
    void nestedMulPowerApprox(ExecutionMode mode) {
        double var1 = 2d;
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", var1);
        assertThat(((Double) mode.eval("1 - var1 * (var1 * var1 * (var1 * var1) * var1) * var1", getImports(), new HashMap<>(vars))).floatValue())
                .isCloseTo((float) (1 - var1 * (var1 * var1 * (var1 * var1) * var1) * var1), within(0.01f));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #180
    void negatedMathSin(ExecutionMode mode) {

        mode.eval("-Math.sin(0)", getImports(), new HashMap<>());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #208
    void subtractChainConsistency(ExecutionMode mode) {
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("bal", 999);
        String[] testCases = {"bal - 80 - 90 - 30", "bal-80-90-30", "100 + 80 == 180", "100+80==180"};
        for (String expr : testCases) {
            Object val1 = mode.eval(expr, getImports(), new HashMap<>(vars));
            assertThat(val1).isNotNull();
            Object val2 = mode.eval(expr, getImports(), new HashMap<>(vars));
            assertThat(val2).as("expression did not evaluate correctly: " + expr).isEqualTo(val1);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #208
    void subtractChainResult(ExecutionMode mode) {
        Map<String, Object> bal = new HashMap<>();
        bal.put("bal", 999);
        assertEval(mode, "bal - 80 - 90 - 30", bal, 799);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #208
    void addSubMulDivChainConsistency(ExecutionMode mode) {
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("bal", 999);
        String[] testCases = {"bal + 80 - 80", "bal - 80 + 80", "bal * 80 / 80", "bal / 80 * 80"};
        for (String expr : testCases) {
            Object val1 = mode.eval(expr, getImports(), new HashMap<>(vars));
            assertThat(val1).isNotNull();
            Object val2 = mode.eval(expr, getImports(), new HashMap<>(vars));
            assertThat(val2).as("expression did not evaluate correctly: " + expr).isEqualTo(val1);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #210
    void bigDecimalSubtractThenConcat(ExecutionMode mode) {
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("bal", new BigDecimal("999.99"));
        Object val1 = mode.eval("bal - 1 + \"abc\"", getImports(), new HashMap<>(vars));
        assertThat(val1).isNotNull();
        Object val2 = mode.eval("bal - 1 + \"abc\"", getImports(), new HashMap<>(vars));
        assertThat(val2).as("expression did not evaluate correctly").isEqualTo(val1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void hashCastIntInArithmetic(ExecutionMode mode) {

        Map<String, Object> params = new HashMap<>();
        params.put("value", 10);
        Map<String, Object> vars = new HashMap<>();
        vars.put("param", params);
        vars.put("param2", 10);
        assertEval(mode, "1 + 2 * param.value#int#", vars, 1 + 2 * 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    // Regression: #99
    void subtractChainWithVars(ExecutionMode mode) {
        Map<String, Object> map = new HashMap<>();
        map.put("x", 20);
        map.put("y", 10);
        map.put("z", 5);
        assertEval(mode, "x - y - z", map, 20 - 10 - 5);
    }

    @Test
    void modExprLeapYear() {
        String str = "$y % 4 == 0 && $y % 100 != 0 || $y % 400 == 0 ";
        Evaluator<Map<String, Object>, Void, Boolean> evaluator = new MVEL().compileMapExpression(
                str, Boolean.class, getImports(), Map.of("$y", Type.type(int.class)));
        Map<String, Object> vars = new HashMap<>();
        for (int i = 0; i < 500; i++) {
            boolean expected = i % 4 == 0 && i % 100 != 0 || i % 400 == 0;
            vars.put("$y", i);
            assertThat(evaluator.eval(vars)).isEqualTo(expected);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intsWithDivision(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 50);
        vars.put("y", 100);
        assertEval(mode, "0 == x - (y/2)", vars, true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mathCeil(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 4);
        assertEval(mode, "Math.ceil( x/3 ) == 1", vars, true);
    }


    @Test
    void staticMathCeil() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 4);
        assertThat(executeExpression("int m = (int) java.lang.Math.ceil( x/3 ); return m;", vars)).isEqualTo(Integer.valueOf(1));
    }


    @Test
    void staticMathCeilWithJavaClassStyleLiterals() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 4);
        assertThat(executeExpression("java.lang.Math.ceil((double) x/3 )", vars)).isEqualTo(Math.ceil((double) 4 / 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mathCeilWithDoubleCast(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 4);
        assertEval(mode, "Math.ceil( (double) x / 3 )", vars, Math.ceil((double) 4 / 3));
    }

    @Test
    void bigDecimalAssignmentIncrement() {
        assertThat(executeExpression("var s1=0B;s1+=1;s1+=1; return s1;", Collections.emptyMap())).isEqualTo(new BigDecimal(2));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void issue249MixedIntDouble(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x1", 128.33);
        assertThat(((Number) mode.eval("70 + 30 *  x1", getImports(), new HashMap<>(vars))).doubleValue())
                .isCloseTo(3919.9, within(0.01));
    }


// --- from CoreMiscAdaptedTest ---

    @Test
    void multiplyIntByDouble() {
        Evaluator<Map<String, Object>, Void, Double> eval = new MVEL().compileMapExpression(
                "i * d", Double.class, Set.of(),
                Map.of("i", Type.type(Integer.class), "d", Type.type(Double.class)));
        assertThat(eval.eval(Map.of("i", 10, "d", 0.3))).isEqualTo(3.0);

        Evaluator<Map<String, Object>, Void, Double> eval2 = new MVEL().compileMapExpression(
                "i * 0.3", Double.class, Set.of(), Map.of("i", Type.type(Integer.class)));
        assertThat(eval2.eval(Map.of("i", 10))).isEqualTo(3.0);
    }

    @Test
    void nullBigDecimal() {
        checkBigDecimalOpMisc("a + b", new BigDecimal("1"), new BigDecimal("2"), new BigDecimal("3"));
        checkBigDecimalOpMisc("a - b", new BigDecimal("5"), new BigDecimal("3"), new BigDecimal("2"));
        checkBigDecimalOpMisc("a * b", new BigDecimal("2"), new BigDecimal("3"), new BigDecimal("6"));
        checkBigDecimalOpMisc("a / b", new BigDecimal("6"), new BigDecimal("3"), new BigDecimal("2"));

        checkBigDecimalOpNullMisc("a + b");
        checkBigDecimalOpNullMisc("a - b");
        checkBigDecimalOpNullMisc("a * b");
        checkBigDecimalOpNullMisc("a / b");
    }

    private void checkBigDecimalOpMisc(String expr, BigDecimal a, BigDecimal b, BigDecimal expected) {
        Evaluator<Map<String, Object>, Void, BigDecimal> eval = new MVEL().compileMapExpression(
                expr, BigDecimal.class,
                Set.of("java.math.BigDecimal"),
                Map.of("a", Type.type(BigDecimal.class), "b", Type.type(BigDecimal.class)));
        assertThat(eval.eval(Map.of("a", a, "b", b))).isEqualByComparingTo(expected);
    }

    @SuppressWarnings("unchecked")
    private void checkBigDecimalOpNullMisc(String expr) {
        Evaluator<Map<String, Object>, Void, ?> eval = new MVEL().compileMapExpression(
                expr, BigDecimal.class,
                Set.of("java.math.BigDecimal"),
                Map.of("a", Type.type(BigDecimal.class), "b", Type.type(BigDecimal.class)));

        Map<String, Object> varsANull = new HashMap<>();
        varsANull.put("a", null);
        varsANull.put("b", new BigDecimal("2"));
        assertThatThrownBy(() -> ((Evaluator<Map<String, Object>, Void, ?>) eval).eval(varsANull));

        Map<String, Object> varsBNull = new HashMap<>();
        varsBNull.put("a", new BigDecimal("1"));
        varsBNull.put("b", null);
        assertThatThrownBy(() -> ((Evaluator<Map<String, Object>, Void, ?>) eval).eval(varsBNull));
    }

    // A sum of more than two parts, where only some of them are BigDecimal or BigInteger: every int in it
    // takes the type of what it is added to.

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anInvoiceTotal_mixesBigDecimalAndInt(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("price", Type.type(BigDecimal.class), "quantity", Type.type(int.class));
        Map<String, Object> vars = Map.of("price", new BigDecimal("2.5"), "quantity", 4);

        assertThat(eval(mode, "price * 2 + 3", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("8.0"));
        assertThat(eval(mode, "price * quantity + 3", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("13.0"));
        assertThat(eval(mode, "3 + price * quantity", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("13.0"));
        assertThat(eval(mode, "price + quantity + 3", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("9.5"));
        assertThat(eval(mode, "(price + 1) * (price - 1) - 2", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("3.25"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anInvoiceTotal_isComparedWithAnInt(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("price", Type.type(BigDecimal.class));
        Map<String, Object> vars = Map.of("price", new BigDecimal("2.5"));

        assertThat(eval(mode, "price * 2 + 3 > 7", types, new HashMap<>(vars))).isEqualTo(true);
        assertThat(eval(mode, "price * 2 + 3 == 8", types, new HashMap<>(vars))).isEqualTo(true);
        assertThat(eval(mode, "price * 2 + 3 < 7 || price * 4 - 1 > 8", types, new HashMap<>(vars))).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigDecimalLiterals_inALongerSum(ExecutionMode mode) {
        assertThat(eval(mode, "1.5B * 2 + 3")).isEqualTo(new BigDecimal("6.0"));
        assertThat(eval(mode, "{ var total = 1.5B * 2; total = total * 2 + 3; total; }")).isEqualTo(new BigDecimal("9.0"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aRefund_isTheNegatedBigDecimal(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("price", Type.type(BigDecimal.class));
        Map<String, Object>  vars  = Map.of("price", new BigDecimal("2.5"));
        assertThat(eval(mode, "-price", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("-2.5"));
        assertThat(eval(mode, "-(price + 1) * 2", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("-7.0"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigIntegerLiterals_needNoImport(ExecutionMode mode) {
        assertThat(eval(mode, "2I * 3 + 4")).isEqualTo(BigInteger.valueOf(10));
    }

    // Numbers of different types. A BigDecimal keeps its decimals, whatever it is calculated with.

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aBigDecimalWithAnyOtherNumber_staysExact(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("price", Type.type(BigDecimal.class));
        Map<String, Object>  vars  = Map.of("price", new BigDecimal("2.5"));
        assertThat(eval(mode, "price + 3L", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("5.5"));
        assertThat(eval(mode, "3L * price", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("7.5"));
        assertThat(eval(mode, "price % 2L", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("0.5"));
        assertThat(eval(mode, "price + 0.5", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("3.0"));
        assertThat(eval(mode, "price + 2I", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("4.5"));
        assertThat(eval(mode, "{ price += 3L; price; }", types, new HashMap<>(vars))).isEqualTo(new BigDecimal("5.5"));
        assertThat(eval(mode, "price ** 2", types, new HashMap<>(vars))).isEqualTo(6.25);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aBigIntegerWithAnyOtherNumber(ExecutionMode mode) {
        assertThat(eval(mode, "12345678901234567890I + 3L")).isEqualTo(new BigInteger("12345678901234567893"));
        assertThat(eval(mode, "5I + 0.5")).isEqualTo(new BigDecimal("5.5"));
        assertThat(eval(mode, "0.5 * 5I")).isEqualTo(new BigDecimal("2.5"));
        assertThat(eval(mode, "5000000000B + 1")).isEqualTo(new BigDecimal("5000000001"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigNumbers_areComparedExactly(ExecutionMode mode) {
        assertThat(eval(mode, "12345678901234567890.1B < 12345678901234567890.2B")).isEqualTo(true);
        assertThat(eval(mode, "12345678901234567891I == 12345678901234567892I")).isEqualTo(false);
        assertThat(eval(mode, "5I < 5.5")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void floats_stayFloats(ExecutionMode mode) {
        assertThat(eval(mode, "1.5f + 1.5f")).isEqualTo(3.0f);
        assertThat(eval(mode, "{ float speed = 1.5f; speed * 2; }")).isEqualTo(3.0f);
        assertThat(eval(mode, "1.5f + 0.5")).isEqualTo(2.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aCharacter_isANumber(ExecutionMode mode) {
        assertThat(eval(mode, "{ char grade = 'a'; grade + 1; }")).isEqualTo(98);
        assertThat(eval(mode, "{ char grade = 'a'; grade < 98; }")).isEqualTo(true);
        assertThat(eval(mode, "{ char grade = 'a'; grade == 97; }")).isEqualTo(true);
        assertThat(eval(mode, "{ char grade = 'a'; -grade; }")).isEqualTo(-97);
    }
}
