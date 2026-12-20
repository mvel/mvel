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
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.NumberHolder;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssignmentTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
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
        Map<String, Object> vars   = new HashMap<>();
        Object              result = eval(mode, "x = 10", vars);
        assertThat(result).isEqualTo(10);
        assertThat(vars.get("x")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentWithExpression(ExecutionMode mode) {
        Map<String, Object> vars   = new HashMap<>(Map.of("a", 3, "b", 4));
        Object              result = eval(mode, "x = a + b", vars);
        assertThat(result).isEqualTo(7);
        assertThat(vars.get("x")).isEqualTo(7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundAddAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        assertThat(eval(mode, "{ x += 5; x; }", vars)).isEqualTo(15);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundSubtractAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        assertThat(eval(mode, "{ x -= 3; x; }", vars)).isEqualTo(7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundMultiplyAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("x", 4));
        assertThat(eval(mode, "{ x *= 3; x; }", vars)).isEqualTo(12);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundBitwiseAndAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("x", 0xFF));
        assertThat(eval(mode, "{ x &= 0x0F; x; }", vars)).isEqualTo(0x0F);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundBitwiseOrAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("x", 0x0F));
        assertThat(eval(mode, "{ x |= 0xF0; x; }", vars)).isEqualTo(0xFF);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundBitwiseXorAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("x", 0xFF));
        assertThat(eval(mode, "{ x ^= 0x0F; x; }", vars)).isEqualTo(0xF0);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundStringConcatAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("s", "hello"));
        assertThat(eval(mode, "{ s += \" world\"; s; }", vars)).isEqualTo("hello world");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundDivideAssignment(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 20));
        assertThat(eval(mode, "{ x /= 4; x; }", vars)).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundModuloAssignment(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        assertThat(eval(mode, "{ x %= 3; x; }", vars)).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundBitwiseAndAssignment(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0xFF));
        assertThat(eval(mode, "{ x &= 0x0F; x; }", vars)).isEqualTo(0x0F);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundBitwiseOrAssignment(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0x0F));
        assertThat(eval(mode, "{ x |= 0xF0; x; }", vars)).isEqualTo(0xFF);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundBitwiseXorAssignment(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0xFF));
        assertThat(eval(mode, "{ x ^= 0x0F; x; }", vars)).isEqualTo(0xF0);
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
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(eval(mode, "{ int y = x++; y + x; }", vars)).isEqualTo(11);
    }
// --- Increment/decrement mutation (from PropertyAccessTest) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postIncrementMutatesVariable(ExecutionMode mode) {
        assertEval(mode, "var x = 1; x++; return x;", 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postDecrementMutatesVariable(ExecutionMode mode) {
        assertEval(mode, "var x = 2; x--; return x;", 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preIncrementLocalVarReturn(ExecutionMode mode) {
        assertEval(mode, "var x = 1; return ++x;", 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preDecrementLocalVarReturn(ExecutionMode mode) {
        assertEval(mode, "var x = 2; return --x;", 1);
    }


// --- Deep assignment (from PropertyAccessTest) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deepPropertyAssignment(ExecutionMode mode) {
        Map<String, Object> vars   = new HashMap<>(Map.of("foo", new Foo()));
        Object              result = eval(mode, "foo.bar.assignTest = \"crap\"; return foo.bar.assignTest;", vars);
        assertThat(result).isEqualTo("crap");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deepPropertyAssignmentInt(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("foo", new Foo()));
        eval(mode, "foo.bar.age = 21; return null;", vars);
        assertThat(((Foo) vars.get("foo")).getBar().getAge()).isEqualTo(21);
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
    void multiVarDeclarationWithReturn() {
        String expr = "var message = \"Hello\"; int b = 7; return b;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo(7);
    }

    @Test
    void fieldCoercion1() {
        Map<String, Object> vars = new HashMap<>();
        Foo                 foo  = new Foo();
        vars.put("foo", foo);
        executeExpression("foo.bar.assignTest = \"12\"; return foo.bar.assignTest;", vars);
        assertThat(foo.getBar().getAssignTest()).isEqualTo("12");
    }

    @Test
    void setCoercion() {
        Map<String, Object> vars = new HashMap<>();
        Foo                 foo  = new Foo();
        vars.put("foo", foo);
        executeExpression("foo.name = \"12\"; return foo.name;", vars);
        assertThat(foo.getName()).isEqualTo("12");
    }

    @Test
    void setAccessorOverloadedEqualsStrictMode2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        executeExpression("foo.aValue = \"bar\"; return foo.aValue;", vars);
    }

    @Test
    void bigDecimalAssignment() {
        String expr   = "BigDecimal bd = new BigDecimal(\"5\"); return bd;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isEqualTo(new BigDecimal("5"));
        assertThat(result).isInstanceOf(BigDecimal.class);
    }

    @Test
    void collectionVariableAssignment() {
        String expr   = "java.util.Collection c = new ArrayList(); c = new java.util.HashSet(); return c;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isInstanceOf(java.util.HashSet.class);
    }

    private static final Set<String> COMPOUND_ASSIGN_IMPORTS = Set.of(
            BigDecimal.class.getCanonicalName(),
            NumberHolder.class.getCanonicalName());

    private Map<String, Object> createCompoundAssignVarMap() {
        Map<String, Object> varMap = new HashMap<>();
        NumberHolder        holder = new NumberHolder();
        holder.setIntPrimitive(120);
        holder.setBigDecimal(new BigDecimal("120"));
        varMap.put("holder", holder);
        varMap.put("myIntValue", 10);
        varMap.put("myBigDecimalValue", 10);
        return varMap;
    }

    private static Object runCompoundAssign(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, COMPOUND_ASSIGN_IMPORTS, vars);
    }

    private void assertCompoundInt(String op, String operand, int expected) {
        Map<String, Object> varMap = createCompoundAssignVarMap();
        Object              result = runCompoundAssign("holder.intPrimitive " + op + " " + operand + "; return holder.intPrimitive;", varMap);
        assertThat(result).isEqualTo(expected);
        assertThat(((NumberHolder) varMap.get("holder")).getIntPrimitive()).isEqualTo(expected);
    }

    private void assertCompoundBigDecimal(String op, String operand, String expected) {
        Map<String, Object> varMap = createCompoundAssignVarMap();
        Object              result = runCompoundAssign("holder.bigDecimal " + op + " " + operand + "; return holder.bigDecimal;", varMap);
        assertThat((BigDecimal) result).isEqualByComparingTo(new BigDecimal(expected));
        assertThat(((NumberHolder) varMap.get("holder")).getBigDecimal()).isEqualByComparingTo(new BigDecimal(expected));
    }

    @Test
    void simpleIntAddNum() {
        Map<String, Object> varMap = new HashMap<>();
        varMap.put("simpleInteger", Integer.valueOf(120));
        Object result = runCompoundAssign("simpleInteger += 10", varMap);
        assertThat(result).isEqualTo(130);
        assertThat(varMap.get("simpleInteger")).isEqualTo(130);
    }

    @Test
    void intAddNum() {assertCompoundInt("+=", "10", 130);}

    @Test
    void intSubNum() {assertCompoundInt("-=", "10", 110);}

    @Test
    void intMultNum() {assertCompoundInt("*=", "10", 1200);}

    @Test
    void intDivNum() {assertCompoundInt("/=", "10", 12);}

    @Test
    void intAddVar() {assertCompoundInt("+=", "myIntValue", 130);}

    @Test
    void intSubVar() {assertCompoundInt("-=", "myIntValue", 110);}

    @Test
    void intMultVar() {assertCompoundInt("*=", "myIntValue", 1200);}

    @Test
    void intDivVar() {assertCompoundInt("/=", "myIntValue", 12);}

    @Test
    void bigDecimalAddNum() {assertCompoundBigDecimal("+=", "10", "130");}

    @Test
    void bigDecimalSubNum() {assertCompoundBigDecimal("-=", "10", "110");}

    @Test
    void bigDecimalMultNum() {assertCompoundBigDecimal("*=", "10", "1200");}

    @Test
    void bigDecimalDivNum() {assertCompoundBigDecimal("/=", "10", "12");}

    @Test
    void bigDecimalAddVar() {assertCompoundBigDecimal("+=", "myBigDecimalValue", "130");}

    @Test
    void bigDecimalSubVar() {assertCompoundBigDecimal("-=", "myBigDecimalValue", "110");}

    @Test
    void bigDecimalMultVar() {assertCompoundBigDecimal("*=", "myBigDecimalValue", "1200");}

    @Test
    void bigDecimalDivVar() {assertCompoundBigDecimal("/=", "myBigDecimalValue", "12");}

    @Test
    void bigDecimalAddNumStrictType() {assertCompoundBigDecimal("+=", "10", "130");}

    @Test
    void bigDecimalAddVarStrictType() {assertCompoundBigDecimal("+=", "myBigDecimalValue", "130");}

    // --- from ArithmeticAdaptedTest ---

    static Map<String, Object> createTestMap() {
        return org.mvel3.test.res.TestFixtures.createTestMap();
    }

    @Test
    void shiftRightAssign() {
        assertThat(executeExpression("var _zZz = 5; return _zZz >>= 2;", Collections.emptyMap())).isEqualTo(5 >> 2);
    }

    @Test
    void shiftLeftAssign() {
        assertThat(executeExpression("var _yYy = 10; return _yYy <<= 2;", Collections.emptyMap())).isEqualTo(10 << 2);
    }

    @Test
    void unsignedShiftRightAssign() {
        assertThat(executeExpression("var _xXx = -5; return _xXx >>>= 2;", Collections.emptyMap())).isEqualTo(-5 >>> 2);
    }

    @Test
    void deepAssignmentIncrement() {
        assertThat(executeExpression("foo.countTest += 5; if (foo.countTest == 5) { foo.countTest = 0; return true; } else { foo.countTest = 0; return false; }", createTestMap())).isEqualTo(true);
    }

    @Test
    void operativeAssignMod() {
        assertThat(executeExpression("int val = 5; val %= 2; return val;", Collections.emptyMap())).isEqualTo(1);
    }

    @Test
    void operativeAssignDiv() {
        assertThat(executeExpression("int val = 10; val /= 2; return val;", Collections.emptyMap())).isEqualTo(5);
    }

    @Test
    void operativeAssignShiftLeft() {
        assertThat(executeExpression("int val = 5; val <<= 2; return val;", Collections.emptyMap())).isEqualTo(20);
    }

    @Test
    void operativeAssignShiftRight() {
        assertThat(executeExpression("int val = 5; val >>= 2; return val;", Collections.emptyMap())).isEqualTo(1);
    }

    @Test
    void operativeAssignUnsignedShiftRight() {
        assertThat(executeExpression("int val = -5; val >>>= 2; return val;", Collections.emptyMap())).isEqualTo(-5 >>> 2);
    }

    @Test
    void assignPlus() {
        assertThat(executeExpression("var xx0 = 5; xx0 += 4; return xx0 + 1;", Collections.emptyMap())).isEqualTo(10);
    }

    @Test
    void assignPlusCompound() {
        assertThat(executeExpression("var xx0 = 5; xx0 += 4; return xx0 += 1;", Collections.emptyMap())).isEqualTo(10);
    }

    @Test
    void assignDiv() {
        assertThat(executeExpression("var xx0 = 20; return (xx0 /= 10);", Collections.emptyMap())).isEqualTo(2);
    }

    @Test
    void assignMult() {
        assertThat(executeExpression("var xx0 = 6; xx0 *= 6; return xx0;", Collections.emptyMap())).isEqualTo(36);
    }

    @Test
    void assignSub() {
        assertThat(executeExpression("var xx0 = 15; xx0 -= 4; return xx0;", Collections.emptyMap())).isEqualTo(11);
    }

    @Test
    void assignSubNeg() {
        assertThat(executeExpression("var xx0 = 5; return xx0 =- 100;", Collections.emptyMap())).isEqualTo(-100);
    }


// --- from CoreMiscAdaptedTest ---

    @Test
    void useOfVarKeyword() {
        Evaluator<Map<String, Object>, Void, String> eval = new MVEL().compileMapBlock(
                "var barfoo = \"FOO_BAR\"; return barfoo;",
                String.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo("FOO_BAR");
    }

    @Test
    void assignExpressionWithParens() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapBlock(
                "var x = (10) + (5); return x;",
                Integer.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo(15);
    }

    @Test
    void duplicateVariableDeclaration() {
        assertThatThrownBy(() -> new MVEL().compileMapBlock(
                "String x = \"abc\"; Integer x = new Integer(10); return x;",
                Object.class, Set.of(), Map.of()))
                .isInstanceOf(Exception.class);
    }

// --- from FailureAdaptedTest ---

    @Test
    void invalidCompoundOperatorThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapBlock("a = 0; a =+++ 5;", Object.class, Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void emptyAssignmentThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapExpression("foo = ", Object.class, Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void undefinedVarsInListLiteralThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapExpression("foo = [1,1,qq,zz]", Object.class, Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

}
