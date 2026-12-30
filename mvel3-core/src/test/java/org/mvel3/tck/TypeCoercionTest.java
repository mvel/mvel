package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.res.Bar;
import org.mvel3.test.res.Base;
import org.mvel3.test.res.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.test.res.SampleBean;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.MyInterface2;
import org.mvel3.test.res.MyInterface3;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Type coercion and numeric widening, demonstrated with cooking measurements and recipe quantities.
 */
public class TypeCoercionTest implements DualModeTest {

    public static final List<String> STRINGS = Arrays.asList("hi", "there");

    @BeforeAll
    static void enableAntlrParser() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusIntStaysInt(ExecutionMode mode) {
        Object result = eval(mode, "cups + teaspoons", new HashMap<>(Map.of("cups", 3, "teaspoons", 4)));
        assertThat(result).isEqualTo(7);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void longPlusLongStaysLong(ExecutionMode mode) {
        Object result = eval(mode, "grams + milligrams", new HashMap<>(Map.of("grams", 3L, "milligrams", 4L)));
        assertThat(result).isEqualTo(7L);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doublePlusDoubleStaysDouble(ExecutionMode mode) {
        Object result = eval(mode, "celsius + adjustment", new HashMap<>(Map.of("celsius", 3.0, "adjustment", 4.0)));
        assertThat(result).isEqualTo(7.0);
        assertThat(result.getClass()).isEqualTo(Double.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusDoubleWidensToDouble(ExecutionMode mode) {
        Object result = eval(mode, "scoops + extra", new HashMap<>(Map.of("scoops", 3, "extra", 4.0)));
        assertThat(result).isEqualTo(7.0);
        assertThat(result.getClass()).isEqualTo(Double.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusLongWidensToLong(ExecutionMode mode) {
        Object result = eval(mode, "ounces + drops", new HashMap<>(Map.of("ounces", 3, "drops", 4L)));
        assertThat(result).isEqualTo(7L);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intTimesIntStaysInt(ExecutionMode mode) {
        Object result = eval(mode, "servings * portionSize", new HashMap<>(Map.of("servings", 3, "portionSize", 4)));
        assertThat(result).isEqualTo(12);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intDivIntStaysInt(ExecutionMode mode) {
        Object result = eval(mode, "10 / 3", new HashMap<>());
        assertThat(result).isEqualTo(3);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementPreservesIntType(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("count", 5));
        eval(mode, "count++", vars);
        assertThat(vars.get("count")).isEqualTo(6);
        assertThat(vars.get("count").getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementPreservesLongType(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("count", 5L));
        eval(mode, "count++", vars);
        assertThat(vars.get("count")).isEqualTo(6L);
        assertThat(vars.get("count").getClass()).isEqualTo(Long.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundAddPreservesIntType(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("stock", 10));
        eval(mode, "{ stock += 5; }", vars);
        assertThat(vars.get("stock")).isEqualTo(15);
        assertThat(vars.get("stock").getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigDecimalNotCreatedFromIntArithmetic(ExecutionMode mode) {
        Object result = eval(mode, "base + rate * hours",
                new HashMap<>(Map.of("base", 10, "rate", 20, "hours", 30)));
        assertThat(result).isEqualTo(610);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigDecimalPreservedWhenInputIsBigDecimal(ExecutionMode mode) {
        Object result = eval(mode, "price + tax",
                new HashMap<>(Map.of("price", new BigDecimal("1.5"), "tax", new BigDecimal("2.5"))));
        assertThat(result).isEqualTo(new BigDecimal("4.0"));
        assertThat(result.getClass()).isEqualTo(BigDecimal.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopIncrementStaysInt(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("sum", 0));
        eval(mode,
                "{ for (int i = 0; i < 100; i++) { sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(4950);
        assertThat(vars.get("sum").getClass()).isEqualTo(Integer.class);
    }

    private static Set<String> getTypesTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add("java.math.BigInteger");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        return imports;
    }

    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, getTypesTestImports(), vars);
    }

    @Test
    void typeCoercionBigIntegerPlusInt() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        String expr = "java.math.BigInteger weight = new java.math.BigInteger(\"5\"); return weight + base.intValue;";
        Number weight = (Number) executeExpression(expr, vars);
        assertThat(weight.intValue()).isEqualTo(15);
    }

    @Test
    void parameterizedTypeInStrictMode() {
        Map<String, Object> vars = new HashMap<>();
        HashMap<String, String> foo = new HashMap<>();
        foo.put("bar", "hello");
        vars.put("foo", foo);
        assertThat(executeExpression("foo.get(\"bar\").toUpperCase()", vars)).isEqualTo("HELLO");
    }

    @Test
    void bigDecimalVariableCoercion() {
        String expr   = "BigDecimal bd = new BigDecimal(5); return bd;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isInstanceOf(BigDecimal.class);
    }

    @Test
    void varTypeInference() {
        String expr = "var recipe = new Foo(); return recipe;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isInstanceOf(Foo.class);
    }

    public static class FactWithFloat {
        private final float floatValue;
        private final Float floatObjectValue;

        public FactWithFloat(float floatValue) {
            this.floatValue = floatValue;
            this.floatObjectValue = floatValue;
        }

        public float getFloatValue() { return floatValue; }

        public Float getFloatObjectValue() { return floatObjectValue; }
    }

    @Test
    void floatPrimitiveComparison() {
        Set<String> imports = new HashSet<>(getTypesTestImports());
        imports.add(FactWithFloat.class.getCanonicalName());
        Map<String, Object> vars = Collections.singletonMap("fact", new FactWithFloat(15.1f));
        assertThat(new MVEL().executeExpression("fact.floatValue == 15.1f", imports, vars)).isEqualTo(true);
    }

    @Test
    void floatObjectComparison() {
        Set<String> imports = new HashSet<>(getTypesTestImports());
        imports.add(FactWithFloat.class.getCanonicalName());
        Map<String, Object> vars = Collections.singletonMap("fact", new FactWithFloat(15.1f));
        assertThat(new MVEL().executeExpression("fact.floatObjectValue == 15.1f", imports, vars)).isEqualTo(true);
    }

    @Test
    void classLiteral() {
        assertThat(new MVEL().executeExpression("String.class")).isEqualTo(String.class);
    }

    // --- from CoreTypeCoercionAdaptedTest ---

    @Test
    void intToLong() {
        Evaluator<Map<String, Object>, Void, Long> eval = new MVEL().compileMapExpression(
                "1 + (long) quantity", Long.class, Set.of(), Map.of("quantity", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("quantity", 1))).isEqualTo(2L);
    }

    @Test
    void typeCast() {
        Evaluator<Map<String, Object>, Void, String> eval = new MVEL().compileMapExpression(
                "String.valueOf(10)", String.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo("10");
    }

    @Test
    void typeCast2() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapBlock(
                "var map = new java.util.HashMap(); map.put(\"doggie\", new java.util.ArrayList()); return ((java.util.ArrayList) map.get(\"doggie\")).size();",
                Integer.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo(0);
    }

    @Test
    // Regression: #93
    void intAutoBoxedToMethodParam() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "testClass2.addEqualAuthorizationConstraint(foo, foo.bar, 5); return null;",
                Object.class, Set.of(), Map.of("testClass2", Type.type(TestClass2.class), "foo", Type.type(Foo.class)));
        Foo foo = new Foo();
        assertThat(eval.eval(Map.of("testClass2", new TestClass2(), "foo", foo))).isNull();
    }

    @Test
    void stringToArrayCast() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapExpression(
                "\"abcd\".toCharArray()", Object.class, Set.of(), Map.of());
        assertThat((char[]) eval.eval(Map.of())).isEqualTo("abcd".toCharArray());
    }

    @Test
    void stringToArrayCast2() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "char[] _xyxy = \"abcd\".toCharArray(); return _xyxy[0] == 'a';",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void staticallyTypedArrayVar() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "char[] _c___ = new char[10]; return _c___ instanceof char[];",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }


    @Test
    // Regression: #100
    void bigDecimalAddition() {
        Evaluator<Map<String, Object>, Void, BigDecimal> eval = new MVEL().compileMapBlock(
                "BigDecimal axx = new BigDecimal(10.0); BigDecimal bxx = new BigDecimal(10.0); BigDecimal cxx = axx + bxx; return cxx;",
                BigDecimal.class, Set.of("java.math.BigDecimal"), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo(new BigDecimal(20));
    }


    @Test
    // Regression: #100
    void bigDecimalAdditionRecompiled() {
        Evaluator<Map<String, Object>, Void, BigDecimal> eval = new MVEL().compileMapBlock(
                "BigDecimal axx = new BigDecimal(10.0); BigDecimal bxx = new BigDecimal(10.0); BigDecimal cxx = axx + bxx; return cxx;",
                BigDecimal.class, Set.of("java.math.BigDecimal"), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo(new BigDecimal(20));
    }

    @Test
    void staticallyTypedLong() {
        Evaluator<Map<String, Object>, Void, Long> eval = new MVEL().compileMapExpression(
                "10L", Long.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo(10L);
    }

    @Test
    void charDeclarationAndIntAssignment() {
        Evaluator<Map<String, Object>, Void, Character> eval = new MVEL().compileMapBlock(
                "char chr; chr = 100; return chr;",
                Character.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo((char) 100);
    }


    @Test
    void bigDecimalOutput() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "BigDecimal test = new BigDecimal(\"50000\"); System.out.println(test / new BigDecimal(\"1.13\")); return null;",
                Object.class, Set.of("java.math.BigDecimal"), Map.of());
        assertThat(eval.eval(Map.of())).isNull();
    }

    @Test
    void bindingNullToPrimitiveTypes() {
        Foo foo = new Foo();
        foo.setCountTest(10);
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "foo.setCountTest(0); return null;",
                Object.class, Set.of(), Map.of("foo", Type.type(Foo.class)));
        eval.eval(Map.of("foo", foo));
        assertThat(foo.getCountTest()).isEqualTo(0);
    }

    @Test
    void bindingNullToPrimitiveTypes2() {
        Foo foo = new Foo();
        foo.setCountTest(10);
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "foo.setBoolTest(false); return null;",
                Object.class, Set.of(), Map.of("foo", Type.type(Foo.class)));
        eval.eval(Map.of("foo", foo));
        assertThat(foo.isBoolTest()).isFalse();
    }

    @Test
    void bindingNullToPrimitiveTypes3() {
        Foo foo = new Foo();
        foo.setCharTest('a');
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "foo.setCharTest((char) 0); return null;",
                Object.class, Set.of(), Map.of("foo", Type.type(Foo.class)));
        eval.eval(Map.of("foo", foo));
        assertThat(foo.getCharTest()).isEqualTo((char) 0);
    }

    @Test
    void bindingNullToPrimitiveTypes4() {
        Foo foo = new Foo();
        foo.charTestFld = 'a';
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "foo.charTestFld = (char) 0; return null;",
                Object.class, Set.of(), Map.of("foo", Type.type(Foo.class)));
        eval.eval(Map.of("foo", foo));
        assertThat(foo.charTestFld).isEqualTo((char) 0);
    }

    @Test
    void narrowToWideCompare() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "new String(\"foo\") == new Object()",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }

    @Test
    void primitiveArray() {
        Evaluator<Map<String, Object>, Void, Boolean> evalBool = new MVEL().compileMapBlock(
                "var a = true; return array[0] == a || array[1] == a;",
                Boolean.class, Set.of(), Map.of("array", Type.type(boolean[].class)));
        assertThat(evalBool.eval(Map.of("array", new boolean[]{true, false}))).isTrue();

        Evaluator<Map<String, Object>, Void, Boolean> evalInt = new MVEL().compileMapBlock(
                "var a = 2; for (int x : array) { if (x == a) return true; } return false;",
                Boolean.class, Set.of(), Map.of("array", Type.type(int[].class)));
        assertThat(evalInt.eval(Map.of("array", new int[]{1, 3, 4}))).isFalse();

        Evaluator<Map<String, Object>, Void, Boolean> evalInt2 = new MVEL().compileMapBlock(
                "var a = 3; for (int x : array) { if (x == a) return true; } return false;",
                Boolean.class, Set.of(), Map.of("array", Type.type(int[].class)));
        assertThat(evalInt2.eval(Map.of("array", new int[]{1, 3, 4}))).isTrue();

        Evaluator<Map<String, Object>, Void, Boolean> evalBool2 = new MVEL().compileMapBlock(
                "var a = false; for (boolean x : array) { if (x == a) return true; } return false;",
                Boolean.class, Set.of(), Map.of("array", Type.type(boolean[].class)));
        assertThat(evalBool2.eval(Map.of("array", new boolean[]{true, false}))).isTrue();
    }

    @Test
    void primitiveArrayWithStrongTyping() {
        Evaluator<Map<String, Object>, Void, Boolean> eval1 = new MVEL().compileMapBlock(
                "var a = true; boolean[] arr = new boolean[] { true, false }; return arr[0] == a || arr[1] == a;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval1.eval(Map.of())).isTrue();

        Evaluator<Map<String, Object>, Void, Boolean> eval2 = new MVEL().compileMapBlock(
                "var a = 2; int[] arr = new int[] { 1, 3 }; for (int x : arr) { if (x == a) return true; } return false;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval2.eval(Map.of())).isFalse();

        Evaluator<Map<String, Object>, Void, Boolean> eval3 = new MVEL().compileMapBlock(
                "var a = true; var array = new boolean[] { true, false }; return array[0] == a || array[1] == a;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval3.eval(Map.of())).isTrue();
    }

    @Test
    void arrayCreation() {
        Evaluator<Map<String, Object>, Void, Object> eval0 = new MVEL().compileMapExpression(
                "new Object[0]", Object.class, Set.of(), Map.of());
        assertThat((Object[]) eval0.eval(Map.of())).isEqualTo(new Object[0]);

        Evaluator<Map<String, Object>, Void, Object> eval1 = new MVEL().compileMapExpression(
                "new String[0]", Object.class, Set.of(), Map.of());
        assertThat((String[]) eval1.eval(Map.of())).isEqualTo(new String[0]);

        Evaluator<Map<String, Object>, Void, Object> eval2 = new MVEL().compileMapExpression(
                "new String[] { \"xyz\" }", Object.class, Set.of(), Map.of());
        assertThat((String[]) eval2.eval(Map.of())).isEqualTo(new String[]{"xyz"});

        Evaluator<Map<String, Object>, Void, Object> eval3 = new MVEL().compileMapExpression(
                "new String[] { new String(\"xyz\") }", Object.class, Set.of(), Map.of());
        assertThat((String[]) eval3.eval(Map.of())).isEqualTo(new String[]{"xyz"});

        Evaluator<Map<String, Object>, Void, Object> eval4 = new MVEL().compileMapExpression(
                "new String[] { new String(\"xyz\"), new String(\"abc\") }", Object.class, Set.of(), Map.of());
        assertThat((String[]) eval4.eval(Map.of())).isEqualTo(new String[]{"xyz", "abc"});

        Evaluator<Map<String, Object>, Void, Object> eval5 = new MVEL().compileMapExpression(
                "new TypeCoercionB[0]", Object.class, Set.of(TypeCoercionB.class.getCanonicalName()), Map.of());
        assertThat((TypeCoercionB[]) eval5.eval(Map.of())).isEqualTo(new TypeCoercionB[0]);

        Evaluator<Map<String, Object>, Void, Object> eval6 = new MVEL().compileMapExpression(
                "new TypeCoercionB[] { new TypeCoercionB(5) }", Object.class, Set.of(TypeCoercionB.class.getCanonicalName()), Map.of());
        assertThat((TypeCoercionB[]) eval6.eval(Map.of())).isEqualTo(new TypeCoercionB[]{new TypeCoercionB(5)});

        Evaluator<Map<String, Object>, Void, Object> eval7 = new MVEL().compileMapExpression(
                "new TypeCoercionB[] { new TypeCoercionB(), new TypeCoercionB(), new TypeCoercionB() }", Object.class, Set.of(TypeCoercionB.class.getCanonicalName()), Map.of());
        assertThat((TypeCoercionB[]) eval7.eval(Map.of())).isEqualTo(new TypeCoercionB[]{new TypeCoercionB(), new TypeCoercionB(), new TypeCoercionB()});
    }

    @Test
    void exponentialNotation() {
        Evaluator<Map<String, Object>, Void, Double> eval1 = new MVEL().compileMapExpression(
                "10 + 1.0E+2", Double.class, Set.of(), Map.of());
        assertThat(eval1.eval(Map.of())).isEqualTo(110.0);

        Evaluator<Map<String, Object>, Void, Double> eval2 = new MVEL().compileMapExpression(
                "1.0E+2 - 10", Double.class, Set.of(), Map.of());
        assertThat(eval2.eval(Map.of())).isEqualTo(90.0);

        Evaluator<Map<String, Object>, Void, Double> eval3 = new MVEL().compileMapExpression(
                "10 + 1.0E-2", Double.class, Set.of(), Map.of());
        assertThat(eval3.eval(Map.of())).isEqualTo(10.01);
    }

    @Test
    void primitiveNumberCoercion() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "weight > limit", Boolean.class, Set.of(), Map.of("weight", Type.type(int.class), "limit", Type.type(double.class)));
        assertThat(eval.eval(Map.of("weight", 1, "limit", 2.0))).isFalse();
    }

    @Test
    void classLiteralCompiledComparison() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "kind == String.class", Boolean.class, Set.of(), Map.of("kind", Type.type(Class.class)));
        assertThat(eval.eval(Map.of("kind", String.class))).isTrue();
    }

    @Test
    void bigIntegerWithZeroValue() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "quantity == 0I", Boolean.class, Set.of("java.math.BigInteger"), Map.of("quantity", Type.type(BigInteger.class)));
        assertThat(eval.eval(Map.of("quantity", new BigInteger("0")))).isTrue();
    }

    @Test
    void bigDecimalWithZeroValue() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "balance == 0B", Boolean.class, Set.of("java.math.BigDecimal"), Map.of("balance", Type.type(BigDecimal.class)));
        assertThat(eval.eval(Map.of("balance", new BigDecimal("0.0")))).isTrue();
    }


    @Test
    void divisionType() {
        Evaluator<Map<String, Object>, Void, BigDecimal> eval = new MVEL().compileMapExpression(
                "(total / 3).setScale(2, RoundingMode.HALF_UP)",
                BigDecimal.class, Set.of("java.math.BigDecimal", "java.math.RoundingMode"), Map.of("total", Type.type(BigDecimal.class)));
        assertThat(eval.eval(Map.of("total", new BigDecimal("3.0")))).isEqualTo(new BigDecimal("1.00"));
    }

    @Test
    void primitiveNumberCoercionDuringDivisionShouldWorkOnBothSide() {
        Evaluator<Map<String, Object>, Void, Boolean> evalLeft = new MVEL().compileMapExpression(
                "0.99 >= cups / servings", Boolean.class, Set.of(), Map.of("cups", Type.type(int.class), "servings", Type.type(int.class)));
        assertThat(evalLeft.eval(Map.of("cups", 1, "servings", 2))).isTrue();

        Evaluator<Map<String, Object>, Void, Boolean> evalRight = new MVEL().compileMapExpression(
                "cups / servings < 0.99", Boolean.class, Set.of(), Map.of("cups", Type.type(int.class), "servings", Type.type(int.class)));
        assertThat(evalRight.eval(Map.of("cups", 1, "servings", 2))).isTrue();

        Evaluator<Map<String, Object>, Void, Boolean> evalDouble = new MVEL().compileMapExpression(
                "liters / bottles > 0", Boolean.class, Set.of(), Map.of("liters", Type.type(double.class), "bottles", Type.type(double.class)));
        assertThat(evalDouble.eval(Map.of("liters", 1.0, "bottles", 2.0))).isTrue();
    }

    @Test
    void numberCoercion() {
        Evaluator<Map<String, Object>, Void, Double> eval1 = new MVEL().compileMapExpression(
                "15 * Math.round(new BigDecimal(\"49.4\").doubleValue()) / 100.0",
                Double.class, Set.of("java.math.BigDecimal"), Map.of());
        assertThat(eval1.eval(Map.of())).isEqualTo(7.35);

        Evaluator<Map<String, Object>, Void, BigDecimal> eval2 = new MVEL().compileMapExpression(
                "new BigDecimal(quantity) / new BigDecimal(\"0.5\")",
                BigDecimal.class, Set.of("java.math.BigDecimal"), Map.of("quantity", Type.type(int.class)));
        assertThat(eval2.eval(Map.of("quantity", 10)).intValue()).isEqualTo(20);

        Evaluator<Map<String, Object>, Void, Double> eval3 = new MVEL().compileMapExpression(
                "quantity / 0.5", Double.class, Set.of(), Map.of("quantity", Type.type(int.class)));
        assertThat(eval3.eval(Map.of("quantity", 10)).intValue()).isEqualTo(20);
    }


    @Test
    void regExWithCast() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "java.util.regex.Pattern.compile(\"[a-z].+\").matcher((String) foo.getBar().getName()).find()",
                Boolean.class, Set.of(), Map.of("foo", Type.type(Foo.class)));
        assertThat(eval.eval(Map.of("foo", new Foo()))).isTrue();
    }

    @Test
    void multiplyIntByDoubleCompiled() {
        Evaluator<Map<String, Object>, Void, Double> eval1 = new MVEL().compileMapExpression(
                "quantity*ratio", Double.class, Set.of(), Map.of("quantity", Type.type(Integer.class), "ratio", Type.type(Double.class)));
        assertThat(eval1.eval(Map.of("quantity", 10, "ratio", 0.3))).isEqualTo(3.0);

        Evaluator<Map<String, Object>, Void, Double> eval2 = new MVEL().compileMapExpression(
                "quantity*0.3", Double.class, Set.of(), Map.of("quantity", Type.type(Integer.class)));
        assertThat(eval2.eval(Map.of("quantity", 10))).isEqualTo(3.0);
    }

    @Test
    void charToStringCoercionForComparisonCompiled() {
        Evaluator<Map<String, Object>, Void, Boolean> evalA = new MVEL().compileMapExpression(
                "ch == \"a\"", Boolean.class, Set.of(), Map.of("ch", Type.type(Character.class)));
        assertThat(evalA.eval(Map.of("ch", 'a'))).isTrue();

        Evaluator<Map<String, Object>, Void, Boolean> evalB = new MVEL().compileMapExpression(
                "ch == \"b\"", Boolean.class, Set.of(), Map.of("ch", Type.type(Character.class)));
        assertThat(evalB.eval(Map.of("ch", 'a'))).isFalse();
    }

    @Test
    void nullBigDecimalCompiled() {
        analyzeBigDecimalOperation("price + discount", new BigDecimal("1"), new BigDecimal("2"), new BigDecimal("3"));
        analyzeBigDecimalOperation("price + discount", new BigDecimal("1"), null, null);
        analyzeBigDecimalOperation("price + discount", null, new BigDecimal("2"), null);
        analyzeBigDecimalOperation("price + discount", null, null, null);

        analyzeBigDecimalOperation("price - discount", new BigDecimal("5"), new BigDecimal("3"), new BigDecimal("2"));
        analyzeBigDecimalOperation("price - discount", new BigDecimal("5"), null, null);
        analyzeBigDecimalOperation("price - discount", null, new BigDecimal("3"), null);
        analyzeBigDecimalOperation("price - discount", null, null, null);

        analyzeBigDecimalOperation("price * discount", new BigDecimal("2"), new BigDecimal("3"), new BigDecimal("6"));
        analyzeBigDecimalOperation("price * discount", new BigDecimal("2"), null, null);
        analyzeBigDecimalOperation("price * discount", null, new BigDecimal("3"), null);
        analyzeBigDecimalOperation("price * discount", null, null, null);

        analyzeBigDecimalOperation("price / discount", new BigDecimal("6"), new BigDecimal("3"), new BigDecimal("2"));
        analyzeBigDecimalOperation("price / discount", new BigDecimal("6"), null, null);
        analyzeBigDecimalOperation("price / discount", null, new BigDecimal("3"), null);
        analyzeBigDecimalOperation("price / discount", null, null, null);
    }

    @SuppressWarnings("unchecked")
    private void analyzeBigDecimalOperation(String expression, BigDecimal price, BigDecimal discount, BigDecimal expected) {
        Evaluator<Map<String, Object>, Void, BigDecimal> eval = new MVEL().compileMapExpression(
                expression, BigDecimal.class, Set.of("java.math.BigDecimal"),
                Map.of("price", Type.type(BigDecimal.class), "discount", Type.type(BigDecimal.class)));

        Map<String, Object> vars = new HashMap<>();
        vars.put("price", price);
        vars.put("discount", discount);

        if (price == null || discount == null) {
            assertThatThrownBy(() -> eval.eval(vars)).isInstanceOf(NullPointerException.class);
        } else {
            assertThat(eval.eval(vars)).isEqualTo(expected);
        }
    }

    // --- from TypesAndInferenceAdaptedTest ---

    private static final Set<String> TYPES_INFERENCE_IMPORTS = Set.of(
            Bar.class.getCanonicalName(),
            Base.class.getCanonicalName(),
            Cheese.class.getCanonicalName(),
            Foo.class.getCanonicalName(),
            MyInterface2.class.getCanonicalName(),
            MyInterface3.class.getCanonicalName(),
            Address.class.getCanonicalName(),
            java.math.BigInteger.class.getCanonicalName());

    private static Object runTypesInference(final String expression, final Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, TYPES_INFERENCE_IMPORTS, vars);
    }

    private static Map<String, Type<?>> types(final Object... namesAndClasses) {
        final Map<String, Type<?>> types = new LinkedHashMap<>();
        for (int i = 0; i < namesAndClasses.length; i += 2) {
            types.put((String) namesAndClasses[i], Type.type((Class<?>) namesAndClasses[i + 1]));
        }
        return types;
    }

    private static Evaluator<Map<String, Object>, Void, Object> compileTypesInference(final String expression,
                                                                                       final Map<String, Type<?>> types) {
        if (expression.indexOf(';') > 0) {
            return new MVEL().compileMapBlock(expression, Object.class, TYPES_INFERENCE_IMPORTS, types);
        }
        return new MVEL().compileMapExpression(expression, Object.class, TYPES_INFERENCE_IMPORTS, types);
    }

    @Test
    void genericInference() {
        final Person p = new Person();
        p.setFootributes(new ArrayList<>());
        p.getFootributes().add(new Foo());

        final Map<String, Object> vars = new HashMap<>();
        vars.put("person", p);

        assertThat(runTypesInference("var $result = person.footributes[0].name; return $result;", vars)).isEqualTo("dog");
    }

    @Test
    void multiTypeVarDeclr3() {
        assertThat(runTypesInference("int batches = 52 * 3, trays = 8, layers = 16; return batches + \",\" + trays + \",\" + layers;", new HashMap<>()))
                .isEqualTo("156,8,16");
    }

    @Test
    void egressTypeCorrect2() {
        final SampleBean s = new SampleBean();
        s.getMap2().put("yyy", 1);

        final Map<String, Object> vars = new HashMap<>();
        vars.put("s", s);

        assertThat(runTypesInference("( s.map2[ \"yyy\" ] )", vars)).isEqualTo(1);
    }

    @Test
    void determineEgressParametricType() {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("a", new TypesA());

        assertThat(runTypesInference("a.getStrings()", vars)).isEqualTo(STRINGS);
    }

    @Test
    // Regression: #151
    void polymorphicMethodDispatch() {
        final Evaluator<Map<String, Object>, Void, Object> compiled =
                compileTypesInference("a.foo(value); return null;", types("a", TypesA.class, "value", String.class));

        for (int i = 0; i < 100; i++) {
            for (final TypesA a : new TypesA[]{new TypesB(), new TypesC()}) {
                final Map<String, Object> vars = new HashMap<>();
                vars.put("a", a);
                vars.put("value", "123");
                compiled.eval(vars);
            }
        }
    }

    @Test
    // Regression: #165
    void overloadedMethodWithDifferentParamTypes() {
        final Evaluator<Map<String, Object>, Void, Object> forB =
                compileTypesInference("a.bar(value); return null;", types("a", TypesB.class, "value", Integer.class));
        final Evaluator<Map<String, Object>, Void, Object> forA =
                compileTypesInference("a.bar(value); return null;", types("a", TypesA.class, "value", String.class));

        for (int i = 0; i < 100; i++) {
            final Map<String, Object> varsB = new HashMap<>();
            varsB.put("a", new TypesB());
            varsB.put("value", 123);
            forB.eval(varsB);

            final Map<String, Object> varsA = new HashMap<>();
            varsA.put("a", new TypesA());
            varsA.put("value", "123");
            forA.eval(varsA);
        }
    }

    @Test
    void strictTypingCompilationWithVarInsideConstructor() {
        final List<Object> results = new ArrayList<>();
        final Map<String, Object> vars = new HashMap<>();
        vars.put("$likes", "stilton");
        vars.put("results", results);

        runTypesInference("Cheese c = new Cheese( $likes, 15 );\nresults.add( c ); return null;", vars);

        assertThat(results.get(0)).isEqualTo(new Cheese("stilton", 15));
    }

    @Test
    void strongTyping3() {
        assertThatThrownBy(() -> compileTypesInference("foo.toUC(100.5", types())).isInstanceOf(Exception.class);
    }

    @Test
    void strictStaticMethodCall() {
        assertThat(runTypesInference("Bar.staticMethod()", new HashMap<>())).isEqualTo(1);
    }

    @Test
    void strictTypingCompilation3() {
        assertThat(runTypesInference("var message = \"Hello\"; var b = 7;\nSystem.out.println(message + \";\" + b);\n"
                + "System.out.println(message + \";\" + b); return b;", new HashMap<>())).isEqualTo(7);
    }

    @Test
    void strictStrongTypingCompilationErrors1() {
        assertThatThrownBy(() -> compileTypesInference("System.out.println( $ba );", types("$bar", Bar.class)))
                .isInstanceOf(Exception.class);
    }

    @Test
    void strictStrongTypingCompilationErrors2() {
        assertThatThrownBy(() -> compileTypesInference("x_a = new Foo244( $ba ); x_a.equals($ba);", types("$bar", Bar.class)))
                .isInstanceOf(Exception.class);
    }

    @Test
    void providedExternalTypes() {
        compileTypesInference("foo.bar", types("foo", Foo.class));
    }

    @Test
    // Regression: MVEL-228
    void undefinedMethodDetected() {
        assertThatThrownBy(() -> compileTypesInference("helper.methodB(2);\nperson.getName2();",
                types("helper", ScriptHelper228.class, "person", Person228.class)))
                .isInstanceOf(Exception.class);
    }

    @Test
    // Regression: MVEL-232
    void forLoopWithIntConcatToString() {
        final String script = "for(int i=0;i<2;i++) { System.out.println(i+\"\"); } return true;";
        assertThat(runTypesInference(script, new HashMap<>())).isEqualTo(true);
    }


    @Test
    // Regression: MVEL-234
    void regexAndDateFormatInIfElse() {
        final String script = "if (java.util.regex.Pattern.compile(\"^[0-9]$\").matcher(\"test\").find()) {"
                + "  return false;"
                + "} else {"
                + "  java.text.SimpleDateFormat sqf = new java.text.SimpleDateFormat(\"yyyyMMdd\");"
                + "  return true;"
                + "}";
        assertThat(runTypesInference(script, new HashMap<>())).isEqualTo(true);
    }

    @Test
    // Regression: MVEL-235
    void interfaceEqualsCompilation() {
        final String script = "if(var1.equals(var2)) { return true; } return false;";
        compileTypesInference(script, types("var1", MyInterface2.class, "var2", MyInterface2.class));
    }

    @Test
    // Regression: MVEL-236
    void interfaceCastCompilation() {
        compileTypesInference("MyInterface2 var2 = (MyInterface2)var1; return null;", types("var1", MyInterface3.class));
    }

    @Test
    void compileTimeCoercion() {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertThat(runTypesInference("foo.bar.woof == true", vars)).isEqualTo(true);
    }

    @Test
    void staticTyping2() {
        final int[] res = (int[]) runTypesInference("int width = 5; int height = 2; return new int[] { width, height };", new HashMap<>());
        assertThat(res).containsExactly(5, 2);
    }

    @Test
    // Regression: MVEL-190
    void toStringOnTypedVar() {
        compileTypesInference("label.toString()", types("label", String.class));
    }

    @Test
    void primitiveTypes() {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        assertThat(((Number) runTypesInference("int count = 5; count = count + base.intValue; return count;", vars)).intValue()).isEqualTo(15);
    }

    @Test
    void autoBoxing() {
        final List<?> list = (List<?>) runTypesInference("var list = new java.util.ArrayList(); list.add( 5 ); return list;",
                new HashMap<>());
        assertThat(list).hasSize(1);
    }

    @Test
    void autoBoxing2() {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        final List<?> list = (List<?>) runTypesInference("java.util.List list = new java.util.ArrayList(); "
                + "list.add( base.intValue ); return list;", vars);
        assertThat(list).hasSize(1);
    }

    @Test
    void typeCoercionFromTypesInference() {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        final Number weight = (Number) runTypesInference("java.math.BigInteger weight = new java.math.BigInteger( \"5\" );"
                + " return weight + base.intValue;", vars);
        assertThat(weight.intValue()).isEqualTo(15);
    }

    @Test
    void typeCoercion2FromTypesInference() {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        final Number weight = (Number) runTypesInference("java.math.BigInteger weight = new java.math.BigInteger( \"5\" );"
                + " return weight + base.intValue;", vars);
        assertThat(weight.intValue()).isEqualTo(15);
    }

    @Test
    void contextMethodCallsInStrongMode() {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("ctx", new EchoContext());
        assertThat(runTypesInference("ctx.echo( \"Mac\")", vars)).isEqualTo("Mac");
    }

    @Test
    void forLoopTypeCoercion() {
        final List<Object> list = new ArrayList<>();
        final Map<String, Object> vars = new HashMap<>();
        vars.put("$type", "pc!!");
        vars.put("l", list);
        runTypesInference("for (byte bt : $type.getBytes()) { l.add( bt ); } return null;", vars);
        final byte[] exp = "pc!!".getBytes();
        for (int i = 0; i < exp.length; i++) {
            assertThat(list.get(i)).isEqualTo(exp[i]);
        }
    }

    @Test
    void genericMethods() {
        final AGenericTestClass a = new AGenericTestClass();
        a.setMap(new HashMap<>());
        a.getMap().put("x", "10");
        final Map<String, Object> vars = new HashMap<>();
        vars.put("a", a);
        assertThat(((Number) runTypesInference("Integer.parseInt( a.getMap().get(\"x\") )", vars)).intValue()).isEqualTo(10);
    }

    @Test
    void generics1() {
        final PersonAddresses pa = new PersonAddresses();
        pa.getAddresses().add(new Address("s1"));
        final Map<String, Object> vars = new HashMap<>();
        vars.put("pa", pa);
        assertThat(runTypesInference("pa.addresses[0] == new Address(\"s1\") && pa.addresses[0].street == new Address(\"s1\").street",
                vars)).isEqualTo(true);
    }


    @Test
    void strongTyping() {
        assertThatThrownBy(() -> compileTypesInference("blah", types())).isInstanceOf(Exception.class);
    }

    @Test
    void strongTyping2() {
        assertThatThrownBy(() -> compileTypesInference("1-blah", types("blah", String.class))).isInstanceOf(Exception.class);
    }

    @Test
    void parameterizedTypeInStrictModeCompiled() {
        compileTypesInference("((String) foo.get(\"bar\")).toUpperCase()", types("foo", HashMap.class));
    }

    // --- inner classes from CoreTypeCoercionAdaptedTest ---

    public static class TestClass2 {
        public void addEqualAuthorizationConstraint(Foo foo, Bar bar, Integer i) {
        }
    }

    public static class TypeCoercionB {
        private int value;

        public TypeCoercionB() {
        }

        public TypeCoercionB(int value) {
            this.value = value;
        }

        public int getValue() {
            return value;
        }

        @Override
        public boolean equals(Object other) {
            return other != null && other instanceof TypeCoercionB && value == ((TypeCoercionB) other).value;
        }

        @Override
        public int hashCode() {
            return value;
        }
    }

    // --- inner classes from TypesAndInferenceAdaptedTest ---

    public static class Person {
        private List<Foo> footributes;

        public List<Foo> getFootributes() {
            return footributes;
        }

        public void setFootributes(List<Foo> footributes) {
            this.footributes = footributes;
        }
    }

    public static class TypesA {
        public void foo(String s) {
        }

        public void bar(String s) {
        }

        public List<String> getStrings() {
            return STRINGS;
        }
    }

    public static class TypesB extends TypesA {
        @Override
        public void foo(String s) {
            super.foo(s);
        }

        public void bar(int s) {
        }
    }

    public static class TypesC extends TypesA {
    }

    public static class ScriptHelper228 {
        public void methodA() {
        }

        public void methodB(int param1) {
        }
    }

    public static class Person228 {
        public String getName() {
            return "foo";
        }
    }

    public static class EchoContext {
        public String echo(String str) {
            return str;
        }
    }

    public static class AGenericTestClass {
        private Map<String, String> map;

        public Map<String, String> getMap() {
            return map;
        }

        public void setMap(Map<String, String> map) {
            this.map = map;
        }
    }

    public static class Address {
        private String street;

        public Address(String street) {
            this.street = street;
        }

        public String getStreet() {
            return street;
        }

        public void setStreet(String street) {
            this.street = street;
        }

        @Override
        public int hashCode() {
            return street == null ? 0 : street.hashCode();
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof Address && java.util.Objects.equals(street, ((Address) obj).street);
        }
    }

    public static class PersonAddresses {
        private List<Address> addresses = new ArrayList<>();

        public List<Address> getAddresses() {
            return addresses;
        }

        public void setAddresses(List<Address> addresses) {
            this.addresses = addresses;
        }
    }

    // A value is converted to the type of the variable, property or parameter that it is for.

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aVariable_keepsItsType(ExecutionMode mode) {
        assertThat(eval(mode, "{ long miles = 5; miles; }")).isEqualTo(5L);
        assertThat(eval(mode, "{ long miles = 5; miles = 7; miles; }")).isEqualTo(7L);
        assertThat(eval(mode, "{ double miles = 5; miles / 2; }")).isEqualTo(2.5);
        assertThat(eval(mode, "{ BigDecimal fee = 5; fee; }")).isEqualTo(new BigDecimal("5"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aNumberForABigDecimal(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("employee", Type.type(org.mvel3.test.res.Person.class));
        Map<String, Object> vars = new HashMap<>(Map.of("employee", new org.mvel3.test.res.Person("Ann")));
        assertThat(eval(mode, "{ employee.setSalary(5); employee.salary; }", types, vars)).isEqualTo(new BigDecimal("5"));
        assertThat(eval(mode, "{ employee.salary = 7; employee.salary; }", types, vars)).isEqualTo(new BigDecimal("7"));
        assertThat(eval(mode, "{ employee.name = 5; employee.name; }", types, vars)).isEqualTo("5");
        assertThat(eval(mode, "new BigDecimal(5).add(3)")).isEqualTo(new BigDecimal("8"));
    }
}
