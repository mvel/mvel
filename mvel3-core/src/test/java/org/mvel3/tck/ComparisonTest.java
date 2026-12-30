package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mvel3.test.res.Bar;
import org.mvel3.test.res.Base;
import org.mvel3.test.res.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.test.res.ArgCollector;
import org.mvel3.test.res.Order;
import org.mvel3.test.res.TestInterface;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.transpiler.context.Declaration;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Comparison and logical operators, themed around employee and HR scenarios — salaries, bonuses,
 * performance thresholds, headcount, and department lookups.
 */
public class ComparisonTest implements DualModeTest {


    @BeforeAll
    static void enableAntlrParser() {
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void booleanTrue(ExecutionMode mode) {
        assertEval(mode, "true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void booleanFalse(ExecutionMode mode) {
        assertEval(mode, "false", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullLiteral(ExecutionMode mode) {
        assertEval(mode, "null", null);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void salaryEqualsBonus(ExecutionMode mode) {
        Map<String, Object> vars = Map.of("salary", 10, "bonus", 20);
        assertEval(mode, "salary == bonus", vars, false);
        assertEval(mode, "salary != bonus", vars, true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void salaryComparedToThreshold(ExecutionMode mode) {
        Map<String, Object> vars = Map.of("salary", 10, "threshold", 20);
        assertEval(mode, "salary < threshold", vars, true);
        assertEval(mode, "salary > threshold", vars, false);
        assertEval(mode, "salary <= threshold", vars, true);
        assertEval(mode, "salary >= threshold", vars, false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullDepartmentCheck(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("department", null);
        assertEval(mode, "department == null", vars, true);
        assertEval(mode, "department != null", vars, false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void logicalAnd(ExecutionMode mode) {
        assertEval(mode, "true && true", true);
        assertEval(mode, "true && false", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void logicalOr(ExecutionMode mode) {
        assertEval(mode, "false || true", true);
        assertEval(mode, "false || false", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullManagerShortCircuits(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("manager", null);
        assertEval(mode, "manager == null || manager.toString() != null", vars, true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unaryNot(ExecutionMode mode) {
        assertEval(mode, "!true", false);
        assertEval(mode, "!false", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void employeeNameIsString(ExecutionMode mode) {
        assertThat(eval(mode, "employeeName instanceof String",
                                                  new HashMap<>(Map.of("employeeName", "Alice"))))
                .isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void headcountIsNotString(ExecutionMode mode) {
        assertThat(eval(mode, "headcount instanceof String",
                                                  new HashMap<>(Map.of("headcount", 42))))
                .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullDepartmentIsNotInstanceOfString(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("department", null);
        assertThat(eval(mode, "department instanceof String", vars))
                .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void headcountIsInteger(ExecutionMode mode) {
        assertThat(eval(mode, "headcount instanceof Integer",
                                                  new HashMap<>(Map.of("headcount", 42))))
                .isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void yearsOfServiceComparisonStaysBoolean(ExecutionMode mode) {
        Object result = eval(mode, "yearsOfService < requiredYears", new HashMap<>(Map.of("yearsOfService", 3, "requiredYears", 5)));
        assertThat(result).isEqualTo(true);
        assertThat(result.getClass()).isEqualTo(Boolean.class);
    }



    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, Set.of(), vars);
    }


    private static Evaluator<Map<String, Object>, Void, Object> compileBlock(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).block(expression).imports(Set.of()).compile();
    }


    private static Evaluator<Map<String, Object>, Void, Object> compileExpression(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).expression(expression).imports(Set.of()).compile();
    }


    @Test
    void zeroDaysOffEqualsZero() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("daysOff", 0L);
        assertThat(executeExpression("daysOff == 0", vars)).isEqualTo(true);
    }


    @Test
    void matchingSalariesAreEqual() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("salary", 1000);
        vars.put("targetSalary", 1000);
        assertThat(executeExpression("salary == targetSalary", vars)).isEqualTo(true);
        assertThat(executeExpression("salary != targetSalary", vars)).isEqualTo(false);
    }


    @Test
    void booleanExpressionType() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertThat(executeExpression("foo != null", vars)).isEqualTo(true);
        assertThat(executeExpression("foo != null", vars)).isInstanceOf(Boolean.class);
    }


    @Test
    void undefinedVariableThrows() {
        assertThatThrownBy(() -> executeExpression("blah", Collections.emptyMap()));
    }


    @Test
    void subtractFromStringThrows() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("blah", "Engineering");
        assertThatThrownBy(() -> executeExpression("1-blah", vars));
    }


    @Test
    void strongTyping3CompilationError() {
        assertThatThrownBy(() -> compileExpression("foo.toUC(100.5",
                                                   Declaration.of("foo", Foo.class)));
    }


    @Test
    void strictStrongTypingCompilationErrors1() {
        assertThatThrownBy(() -> compileBlock("System.out.println($ba); return true;",
                                              Declaration.of("$bar", Bar.class)));
    }


    @Test
    void strictStrongTypingCompilationErrors2() {
        assertThatThrownBy(() -> compileBlock("var x_a = new Foo244($ba); return x_a;",
                                              Declaration.of("$bar", Bar.class)));
    }



    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void andOpLiteral(ExecutionMode mode) {
        assertEval(mode, "true && true", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void literalUnionWithComparison(ExecutionMode mode) {
        assertEval(mode, "1 == 1 && (\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\"))", true);
    }
// --- Logical operators with variables ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void andOperator(ExecutionMode mode) {
        assertEvalOp(mode, "c != null && foo.bar.name == \"dog\" && foo.bar.woof", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void andOperatorNoSpaces(ExecutionMode mode) {
        assertEvalOp(mode, "c!=null&&foo.bar.name==\"dog\"&&foo.bar.woof", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void complexAnd(ExecutionMode mode) {
        assertEvalOp(mode, "(pi#double# * hour) > 0 && foo.happy() == \"happyBar\"", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shortPathOrTrue(ExecutionMode mode) {
        assertEvalOp(mode, "4 > 3 || foo.toUC(\"test\").isEmpty()", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shortPathOrTrueNoSpaces(ExecutionMode mode) {
        assertEvalOp(mode, "4>3||foo.toUC(\"test\").isEmpty()", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void orOperator(ExecutionMode mode) {
        assertEvalOp(mode, "fun || true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void orOperatorBothTrue(ExecutionMode mode) {
        assertEvalOp(mode, "true||true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void orOperatorComparison(ExecutionMode mode) {
        assertEvalOp(mode, "2 > 3 || 3 > 2", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void orOperatorMultiple(ExecutionMode mode) {
        assertEvalOp(mode, "pi#double# > 5 || pi#double# > 6 || pi#double# > 3", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void precedenceOrder(ExecutionMode mode) {
        assertEvalOp(mode, "50 > 60 && 20 < 10 || 100 > 90", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shortPathAndFalse(ExecutionMode mode) {
        assertThat(evalOp(mode, "var r = 3 > 4 && foo.toUC(\"test\").isEmpty(); return foo.register;")).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shortPathNullCheck(ExecutionMode mode) {
        assertEvalOp(mode, "String defnull = null; return defnull != null && defnull.length() > 0;", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiStatement(ExecutionMode mode) {
        assertEvalOp(mode, "base.populate(); return base.barfoo == \"sarah\";", true);
    }


    // --- from ComparisonAdaptedTest ---

    private static Set<String> getComparisonTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        imports.add(org.mvel3.operators.Operators.class.getCanonicalName());
        return imports;
    }


    private static Map<String, Object> createComparisonTestMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("foo", new Foo());
        map.put("a", null);
        map.put("b", null);
        map.put("c", "cat");
        map.put("BWAH", "");
        map.put("misc", new ArgCollector());
        map.put("pi", "3.14");
        map.put("hour", 60);
        map.put("zero", 0);
        map.put("array", new String[]{"", "blip"});
        map.put("order", new Order());
        map.put("$id", 20);
        map.put("five", 5);
        map.put("testImpl", new TestInterface() {
            public String getName() {return "FOOBAR!";}

            public boolean isFoo()  {return true;}
        });
        map.put("ipaddr", "10.1.1.2");
        map.put("dt1", new Date(System.currentTimeMillis() - 100000));
        map.put("dt2", new Date(System.currentTimeMillis()));
        map.put("list", new ArrayList<>(List.of("Happy!")));
        map.put("sentence", "The quick brown fox jumps over the lazy dog");
        Base base = new Base();
        map.put("base", base);
        map.put("fun", base.fun);
        map.put("funMap", base.funMap);
        map.put("fooMap", base.fooMap);
        map.put("data", base.data);
        map.put("things", base.things);
        map.put("this", base);
        map.put("ctx", map);
        return map;
    }


    private static Object evalWithComparisonTestMap(String expression) {
        return new MVEL().executeExpression(expression, getComparisonTestImports(), createComparisonTestMap());
    }

    private Object evalOp(ExecutionMode mode, String expr, Map<String, Object> vars) {
        return mode.eval(expr, getComparisonTestImports(), vars);
    }

    private Object evalOp(ExecutionMode mode, String expr) {
        return evalOp(mode, expr, createComparisonTestMap());
    }

    private void assertEvalOp(ExecutionMode mode, String expr, Map<String, Object> vars, Object expected) {
        Object result = evalOp(mode, expr, vars);
        assertThat(result).as("[%s] %s", mode, expr).isEqualTo(expected);
    }

    private void assertEvalOp(ExecutionMode mode, String expr, Object expected) {
        assertEvalOp(mode, expr, createComparisonTestMap(), expected);
    }


    @Test
    void barWoofIsTrue() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof == true")).isEqualTo(true);
    }


    @Test
    void barWoofIsNotFalse() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof == false")).isEqualTo(false);
    }


    @Test
    void booleanOperatorNoSpaceBefore() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof== true")).isEqualTo(true);
    }


    @Test
    void booleanOperatorNoSpaceAfter() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof ==false")).isEqualTo(false);
    }


    @Test
    void booleanOperatorSpaced() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof == true")).isEqualTo(true);
    }


    @Test
    void booleanOperatorNoSpaces() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof==false")).isEqualTo(false);
    }


    @Test
    void textComparison() {
        assertThat(evalWithComparisonTestMap("foo.bar.name == \"dog\"")).isEqualTo(true);
    }


    @Test
    void neTextComparison() {
        assertThat(evalWithComparisonTestMap("foo.bar.name != \"foo\"")).isEqualTo(true);
    }


    @Test
    void nullCompare() {
        assertThat(evalWithComparisonTestMap("c != null")).isEqualTo(true);
    }


    @Test
    void lessThanWithTypeHint() {
        assertThat(evalWithComparisonTestMap("pi#double# < 3.15")).isEqualTo(true);
        assertThat(evalWithComparisonTestMap("pi#double# <= 3.14")).isEqualTo(true);
        assertThat(evalWithComparisonTestMap("pi#double# > 3.14")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("pi#double# >= 3.14")).isEqualTo(true);
    }


    @Test
    void negationWithVariable() {
        assertThat(evalWithComparisonTestMap("!fun && !fun")).isEqualTo(true);
    }


    @Test
    void negationMixed() {
        assertThat(evalWithComparisonTestMap("fun && !fun")).isEqualTo(false);
    }


    @Test
    void negationGrouped() {
        assertThat(evalWithComparisonTestMap("!(fun && fun)")).isEqualTo(true);
    }


    @Test
    void negationGroupedNoNegate() {
        assertThat(evalWithComparisonTestMap("(fun && fun)")).isEqualTo(false);
    }


    @Test
    void negatedBooleanInBlock() {
        assertThat(evalWithComparisonTestMap("var isTerminated = false; var isActive = !isTerminated; return isActive;")).isEqualTo(true);
    }


    @Test
    void instanceCheckString() {
        assertThat(evalWithComparisonTestMap("c instanceof java.lang.String")).isEqualTo(true);
    }


    @Test
    void instanceCheckStringNotInteger() {
        assertThat(evalWithComparisonTestMap("pi instanceof java.lang.Integer")).isEqualTo(false);
    }


    @Test
    void instanceCheckFoo() {
        assertThat(evalWithComparisonTestMap("foo instanceof " + Foo.class.getName())).isEqualTo(true);
    }



    @Test
    void funMapInstanceOfMap() {
        assertThat(evalWithComparisonTestMap("funMap instanceof java.util.Map")).isEqualTo(true);
    }


    @Test
    void dataEqualsCat() {
        assertThat(evalWithComparisonTestMap("data == \"cat\"")).isEqualTo(true);
    }


    @Test
    void dateComparison() {
        assertThat(evalWithComparisonTestMap("dt1.before(dt2)")).isEqualTo(true);
    }


    @Test
    void convertableTo() {
        assertThat(evalWithComparisonTestMap("Operators.convertableTo(42, String.class)")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("Operators.convertableTo(42, Long.class)")).isEqualTo(true);
        assertThat(evalWithComparisonTestMap("Operators.convertableTo(42, Integer.class)")).isEqualTo(true);
    }


    @Test
    void stringEquals() {
        assertThat(evalWithComparisonTestMap("ipaddr == \"10.1.1.2\"")).isEqualTo(true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void charComparisonGreaterThan(ExecutionMode mode) {
        assertEval(mode, "'z' > 'a'", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void charComparisonLessThan(ExecutionMode mode) {
        assertEval(mode, "'z' < 'a'", false);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void integerDivisionComparisonPrecedence(ExecutionMode mode) {
        assertEval(mode, "(8 / 10) * 100 <= 80", (8 / 10) * 100 <= 80);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void equalsDoubleNegation(ExecutionMode mode) {
        assertEval(mode, "1== -(-1)", true);
    }


    @Test
    void intEqualsByteCast() {
        assertThat(new MVEL().executeExpression("1 == ((byte) 1)")).isEqualTo(true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void zeroLessThanNegativeNoSpace(ExecutionMode mode) {
        assertEval(mode, "0<-1", false);
    }


    @Test
    void stringCoercionForComparison() {
        assertThat(evalWithComparisonTestMap("36 > 242")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("\"36\"#int# > 242")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("36 > \"242\"#int#")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("\"36\".compareTo(\"242\") > 0")).isEqualTo(true);
    }


    // --- from LiteralBooleanPrecedenceAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void booleanLiteralPrecedenceAndOrTrue(ExecutionMode mode) {
        assertEval(mode, "true && false && false || true", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void trueOrTrueAndFalse(ExecutionMode mode) {
        assertEval(mode, "true || true && false", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void trueOrFalseAndFalse(ExecutionMode mode) {
        assertEval(mode, "true || false && false", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void falseOrTrueAndTrue(ExecutionMode mode) {
        assertEval(mode, "false || true && true", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void falseAndTrueOrTrue(ExecutionMode mode) {
        assertEval(mode, "false && true || true", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void falseOrFalseAndFalseOrTrue(ExecutionMode mode) {
        assertEval(mode, "false || false && false || true", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void trueAndTrueOrFalseAndFalse(ExecutionMode mode) {
        assertEval(mode, "true && true || false && false", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void falseAndFalseOrFalseAndFalse(ExecutionMode mode) {
        assertEval(mode, "false && false || false && false", false);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void allAndShouldBeTrue(ExecutionMode mode) {
        assertEval(mode, "true && true && true", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void allOrShouldBeFalse(ExecutionMode mode) {
        assertEval(mode, "false || false || false", false);
    }


    @Test
    void booleanLiteralConsistency() {
        String[] expressions = {
            "true && false && false || true",
            "true || true && false",
            "true || false && false",
            "false || true && true",
            "false && true || true",
            "false || false && false || true",
            "true && true || false && false",
            "false && false || false && false"
        };
        for (String expr : expressions) {
            Object first = new MVEL().executeExpression(expr);
            Object second = new MVEL().executeExpression(expr);
            assertThat(second).as("Inconsistent result for: " + expr).isEqualTo(first);
        }
    }


    @Test
    void booleanLiteralsMatchVariables() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("T", true);
        vars.put("F", false);
        String[][] pairs = {
            {"true && false && false || true",    "T && F && F || T"},
            {"true || true && false",             "T || T && F"},
            {"true || false && false",            "T || F && F"},
            {"false || true && true",             "F || T && T"},
            {"false && true || true",             "F && T || T"},
            {"true && true || false && false",    "T && T || F && F"},
        };
        MVEL mvel = new MVEL();
        for (String[] pair : pairs) {
            Object literal = mvel.executeExpression(pair[0]);
            Object variable = mvel.executeExpression(pair[1], Set.of(), vars);
            assertThat(variable).as("Mismatch for: " + pair[0]).isEqualTo(literal);
        }
    }


    // --- from EqualityComparisonAdaptedTest ---

    private static final Class<?>[] EQUALITY_PRIMITIVE_WRAPPER_TYPES = new Class<?>[]{
            Integer.class, Long.class, Byte.class, Short.class, Float.class, Double.class
    };


    private static final String[] EQUALITY_OPERATORS = new String[]{"==", "!="};

    private static final boolean[] EQUALITY_NULL_ON_LEFT = new boolean[]{true, false};


    private static final Set<String> EQUALITY_IMPORTS = Set.of(
            BigInteger.class.getCanonicalName(),
            BigDecimal.class.getCanonicalName());


    static Collection<Object[]> equalityRuleParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : EQUALITY_PRIMITIVE_WRAPPER_TYPES) {
            for (String operator : EQUALITY_OPERATORS) {
                for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                    parameterData.add(new Object[]{type, operator, nullOnLeft});
                }
            }
        }
        return parameterData;
    }


    private static String getPropertyName(Class<?> clazz) {
        String name = clazz.getSimpleName();
        return Character.toLowerCase(name.charAt(0)) + name.substring(1) + "Value";
    }


    static Collection<Object[]> equalityCharacterParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (String operator : EQUALITY_OPERATORS) {
            for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                parameterData.add(new Object[]{operator, nullOnLeft});
            }
        }
        return parameterData;
    }


    static Collection<Object[]> equalityBigNumberParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : new Class<?>[]{BigInteger.class, BigDecimal.class}) {
            for (String op : EQUALITY_OPERATORS) {
                for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                    parameterData.add(new Object[]{type, op, nullOnLeft});
                }
            }
        }
        return parameterData;
    }


    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("equalityRuleParams")
    void equalityCompareWithNullPrimitiveWrappers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
        String propertyName = getPropertyName(type);
        String instanceValueString = "new " + type.getSimpleName() + "(\"0\")";
        String expression = nullPropertyOnLeft
                ? propertyName + " " + operator + " " + instanceValueString
                : instanceValueString + " " + operator + " " + propertyName;
        Map<String, Object> vars = new HashMap<>();
        vars.put(propertyName, null);
        Object result = new MVEL().executeExpression(expression, EQUALITY_IMPORTS, vars);
        boolean expected = "!=".equals(operator);
        assertThat(result).isEqualTo(expected);
    }


    @ParameterizedTest(name = "Character {0} nullPropertyOnLeft={1}")
    @MethodSource("equalityCharacterParams")
    void equalityCompareWithNullCharacter(String operator, boolean nullPropertyOnLeft) {
        String expression = nullPropertyOnLeft
                ? "charValue " + operator + " 'a'"
                : "'a' " + operator + " charValue";
        Map<String, Object> vars = new HashMap<>();
        vars.put("charValue", null);
        Object result = new MVEL().executeExpression(expression, Collections.emptySet(), vars);
        boolean expected = "!=".equals(operator);
        assertThat(result).isEqualTo(expected);
    }


    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("equalityBigNumberParams")
    void equalityCompareWithNullBigNumbers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
        String propertyName        = getPropertyName(type);
        String instanceValueString = "new " + type.getSimpleName() + "(\"0\")";
        String expression = nullPropertyOnLeft
                            ? propertyName + " " + operator + " " + instanceValueString
                            : instanceValueString + " " + operator + " " + propertyName;
        Map<String, Object> vars = new HashMap<>();
        vars.put(propertyName, null);
        Object  result   = new MVEL().executeExpression(expression, EQUALITY_IMPORTS, vars);
        boolean expected = "!=".equals(operator);
        assertThat(result).isEqualTo(expected);
    }


    // --- from RelationalComparisonAdaptedTest ---

    private static final Class<?>[] RELATIONAL_BIG_NUMBER_TYPES = new Class<?>[]{
            BigInteger.class, BigDecimal.class
    };


    private static final String[] RELATIONAL_OPERATORS = new String[]{">", ">=", "<", "<="};


    private static final Set<String> RELATIONAL_IMPORTS = Set.of(
            BigInteger.class.getCanonicalName(),
            BigDecimal.class.getCanonicalName());


    static Collection<Object[]> relationalPrimitiveParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : EQUALITY_PRIMITIVE_WRAPPER_TYPES) {
            for (String operator : RELATIONAL_OPERATORS) {
                parameterData.add(new Object[]{type, operator});
            }
        }
        return parameterData;
    }


    static Collection<Object[]> relationalBigNumberParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : RELATIONAL_BIG_NUMBER_TYPES) {
            for (String operator : RELATIONAL_OPERATORS) {
                parameterData.add(new Object[]{type, operator});
            }
        }
        return parameterData;
    }


    static Collection<Object[]> relationalCharacterParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (String operator : RELATIONAL_OPERATORS) {
            parameterData.add(new Object[]{operator});
        }
        return parameterData;
    }


    static Collection<Object[]> relationalNullPrimitiveParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : EQUALITY_PRIMITIVE_WRAPPER_TYPES) {
            for (String operator : RELATIONAL_OPERATORS) {
                for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                    parameterData.add(new Object[]{type, operator, nullOnLeft});
                }
            }
        }
        return parameterData;
    }


    static Collection<Object[]> relationalNullCharacterParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (String operator : RELATIONAL_OPERATORS) {
            for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                parameterData.add(new Object[]{operator, nullOnLeft});
            }
        }
        return parameterData;
    }


    static Collection<Object[]> relationalNullBigNumberParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : RELATIONAL_BIG_NUMBER_TYPES) {
            for (String operator : RELATIONAL_OPERATORS) {
                for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                    parameterData.add(new Object[]{type, operator, nullOnLeft});
                }
            }
        }
        return parameterData;
    }


    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("relationalPrimitiveParams")
    void relationalCompareNonNullPrimitives(Class<?> type, String operator) {
        String lowValue = "new " + type.getSimpleName() + "(\"1\")";
        String highValue = "new " + type.getSimpleName() + "(\"2\")";
        executeRelationalComparisons(operator, lowValue, highValue, Set.of());
    }


    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("relationalBigNumberParams")
    void relationalCompareNonNullBigNumbers(Class<?> type, String operator) {
        String lowValue = "new " + type.getSimpleName() + "(\"1\")";
        String highValue = "new " + type.getSimpleName() + "(\"2\")";
        executeRelationalComparisons(operator, lowValue, highValue, RELATIONAL_IMPORTS);
    }


    @ParameterizedTest(name = "Character {0}")
    @MethodSource("relationalCharacterParams")
    void relationalCompareNonNullCharacter(String operator) {
        executeRelationalComparisons(operator, "'1'", "'2'", Set.of());
    }


    private void executeRelationalComparisons(String operator, String lowValue, String highValue, Set<String> imports) {
        boolean expectedLowVsHigh;
        boolean expectedHighVsLow;
        boolean expectedAtEquality;
        if (">".equals(operator)) {
            expectedLowVsHigh = false; expectedHighVsLow = true; expectedAtEquality = false;
        } else if (">=".equals(operator)) {
            expectedLowVsHigh = false; expectedHighVsLow = true; expectedAtEquality = true;
        } else if ("<".equals(operator)) {
            expectedLowVsHigh = true; expectedHighVsLow = false; expectedAtEquality = false;
        } else if ("<=".equals(operator)) {
            expectedLowVsHigh = true; expectedHighVsLow = false; expectedAtEquality = true;
        } else {
            throw new IllegalStateException("Unexpected operator: " + operator);
        }
        assertRelationalResult(expectedLowVsHigh, lowValue + " " + operator + " " + highValue, imports);
        assertRelationalResult(expectedHighVsLow, highValue + " " + operator + " " + lowValue, imports);
        assertRelationalResult(expectedAtEquality, lowValue + " " + operator + " " + lowValue, imports);
    }


    private void assertRelationalResult(boolean expected, String expression, Set<String> imports) {
        Object result = new MVEL().executeExpression(expression, imports, Map.of());
        assertThat(result).as(expression).isEqualTo(expected);
    }


    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("relationalNullPrimitiveParams")
    void relationalCompareWithNullPrimitiveWrappers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
        String propertyName        = getPropertyName(type);
        String instanceValueString = "new " + type.getSimpleName() + "(\"1\")";
        String expression = nullPropertyOnLeft
                            ? propertyName + " " + operator + " " + instanceValueString
                            : instanceValueString + " " + operator + " " + propertyName;
        Map<String, Object> vars = new HashMap<>();
        vars.put(propertyName, null);
        Object result = new MVEL().executeExpression(expression, Set.of(), vars);
        assertThat(result).as(expression).isEqualTo(false);
    }


    @ParameterizedTest(name = "Character {0} nullPropertyOnLeft={1}")
    @MethodSource("relationalNullCharacterParams")
    void relationalCompareWithNullCharacter(String operator, boolean nullPropertyOnLeft) {
        String expression = nullPropertyOnLeft
                            ? "charValue " + operator + " 'a'"
                            : "'a' " + operator + " charValue";
        Map<String, Object> vars = new HashMap<>();
        vars.put("charValue", null);
        Object result = new MVEL().executeExpression(expression, Collections.emptySet(), vars);
        assertThat(result).as(expression).isEqualTo(false);
    }


    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("relationalNullBigNumberParams")
    void relationalCompareWithNullBigNumbers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
        String propertyName        = getPropertyName(type);
        String instanceValueString = "new " + type.getSimpleName() + "(\"1\")";
        String expression = nullPropertyOnLeft
                            ? propertyName + " " + operator + " " + instanceValueString
                            : instanceValueString + " " + operator + " " + propertyName;
        Map<String, Object> vars = new HashMap<>();
        vars.put(propertyName, null);
        Object result = new MVEL().executeExpression(expression, RELATIONAL_IMPORTS, vars);
        assertThat(result).as(expression).isEqualTo(false);
    }



    // --- shared test map for adapted tests ---

    static Map<String, Object> createTestMap() {
        return org.mvel3.test.res.TestFixtures.createTestMap();
    }





    // --- from CoreOperatorsAdaptedTest ---

    @Test
    void booleanModeOnly4() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "hour == (hour + 0)", Boolean.class, Set.of(), Map.of("hour", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("hour", 60))).isTrue();
    }


    @Test
    void evalToBoolean() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "true", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }


    @Test
    void subtractNoSpace1() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
                "hour - 1", Integer.class, Set.of(), Map.of("hour", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("hour", 60))).isEqualTo(59);
    }


    @Test
    void equalityRegression() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "price == (5 + 5)", Boolean.class, Set.of(), Map.of("price", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("price", 10))).isTrue();
    }


    @Test
    void assignmentRegression() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapBlock(
                "var total = 0; total = total + cheese.price; return total;",
                Integer.class, Set.of(), Map.of("cheese", Type.type(Cheese.class)));
        Cheese cheese = new Cheese("cheddar", 25);
        assertThat(eval.eval(Map.of("cheese", cheese))).isEqualTo(25);
    }


    @Test
    void precedenceOrder() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "5 > 6 && 2 < 1 || 10 > 9", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }


    @Test
    void cachedBarReferenceEquality() {
        Evaluator<Map<String, Object>, Void, String> eval = new MVEL().compileMapBlock(
                "var x15 = foo.bar; if (x15 == foo.bar && x15 == foo.bar) { return \"HelloWorld\"; } else { return \"GoodbyeWorld\"; }",
                String.class, Set.of(), Map.of("foo", Type.type(Foo.class)));
        assertThat(eval.eval(Map.of("foo", new Foo()))).isEqualTo("HelloWorld");
    }


    @Test
    void hashCodesDifferAfterIncrement() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var _abc = \"someString\".hashCode(); var _xyz = _abc + 1; return _abc == _xyz;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }


    @Test
    void incrementedHashCodeDiffers() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var _xyz = \"someString\".hashCode(); var _abc = _xyz + 1; return _abc == _xyz;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }


    @Test
    void booleanEvaluation() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "true || false || false", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }


    @Test
    void booleanEvaluation2() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "base.equalityCheck(1, 1) || fun || ackbar", Boolean.class, Set.of(),
                Map.of("base", Type.type(Base.class), "fun", Type.type(Boolean.class), "ackbar", Type.type(Boolean.class)));
        assertThat(eval.eval(Map.of("base", new Base(), "fun", false, "ackbar", false))).isTrue();
    }


    @Test
    void employeeValueNotNull() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "employee.value != null", Boolean.class, Set.of(), Map.of("employee", Type.type(PojoStatic.class)));
        assertThat(eval.eval(Map.of("employee", new PojoStatic("10")))).isTrue();
    }


    @Test
    void incrementInBooleanStatement() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var old = hour; hour = hour + 1; return old < 61 && hour == 61;",
                Boolean.class, Set.of(), Map.of("hour", Type.type(Integer.class)));
        Map<String, Object> vars = new HashMap<>();
        vars.put("hour", 60);
        assertThat(eval.eval(vars)).isTrue();
    }


    @Test
    void incrementInBooleanStatement2() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "hour = hour + 1; return hour == 61;",
                Boolean.class, Set.of(), Map.of("hour", Type.type(Integer.class)));
        Map<String, Object> vars = new HashMap<>();
        vars.put("hour", 60);
        assertThat(eval.eval(vars)).isTrue();
    }


    @Test
    void instanceofCheckInIfBlock() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var label = \"str\"; if (label instanceof String) { return true; } else { return false; }",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }


    @Test
    void operatorPrecedenceOrder() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "bean1.successful && bean2.failed || bean1.failed && bean2.successful",
                Boolean.class, Set.of(),
                Map.of("bean1", Type.type(BeanB.class), "bean2", Type.type(BeanB.class)));
        BeanB bean1 = new BeanB(true);
        BeanB bean2 = new BeanB(false);
        assertThat(eval.eval(Map.of("bean1", bean1, "bean2", bean2))).isTrue();
    }


    @Test
    void emptyList() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var list = new java.util.ArrayList(); return list.isEmpty();",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }


    @Test
    void returnBoolean() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var list = new java.util.ArrayList(); return list != null;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }


    @Test
    void unaryOpNegation1() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "!Boolean.valueOf(true)", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }


    @Test
    void registryDoesNotContainKey() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "return !registry.containsKey(\"_foozy_\");",
                Boolean.class, Set.of(), Map.of("registry", Type.type(Map.class)));
        assertThat(eval.eval(Map.of("registry", new HashMap<>()))).isTrue();
    }


    @Test
    void negatedTrueInParens() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "!(true)", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }


    @Test
    void multipleNegations() {
        Evaluator<Map<String, Object>, Void, Boolean> eval1 = new MVEL().compileMapExpression("!false", Boolean.class, Set.of(), Map.of());
        Evaluator<Map<String, Object>, Void, Boolean> eval2 = new MVEL().compileMapExpression("!!false", Boolean.class, Set.of(), Map.of());
        Evaluator<Map<String, Object>, Void, Boolean> eval3 = new MVEL().compileMapExpression("!!!false", Boolean.class, Set.of(), Map.of());
        Evaluator<Map<String, Object>, Void, Boolean> eval4 = new MVEL().compileMapExpression("!!!!false", Boolean.class, Set.of(), Map.of());
        assertThat(eval1.eval(Map.of())).isTrue();
        assertThat(eval2.eval(Map.of())).isFalse();
        assertThat(eval3.eval(Map.of())).isTrue();
        assertThat(eval4.eval(Map.of())).isFalse();
    }


    @Test
    void stringLabelCannotEqualTriangleObject() {
        assertThatThrownBy(() -> new MVEL().compileMapExpression("shape.strLabel == shape", Boolean.class, Set.of(),
                                                                 Map.of("shape", Type.type(OperatorTriangle.class))))
                .hasMessageContaining("Incomparable types: String and OperatorTriangle");
    }


    @Test
    void columnLengthMinusOneWithoutSpace() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "current.length == previous.length - 1", Boolean.class, Set.of(),
                Map.of("current", Type.type(OperatorColumn.class), "previous", Type.type(OperatorColumn.class)));
        OperatorColumn current = new OperatorColumn("headcount", 0);
        OperatorColumn previous = new OperatorColumn("headcount", 0);
        assertThat(eval.eval(Map.of("current", current, "previous", previous))).isFalse();
    }


    @Test
    void negatedRating() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
                "-rating", Integer.class, Set.of(), Map.of("rating", Type.type(int.class)));
        assertThat(eval.eval(Map.of("rating", 42))).isEqualTo(-42);
    }


    @Test
    void negatedRatingWithSpace() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
                "- rating", Integer.class, Set.of(), Map.of("rating", Type.type(int.class)));
        assertThat(eval.eval(Map.of("rating", 42))).isEqualTo(-42);
    }


    @Test
    void atomicCounterInArithmeticExpressions() {
        checkArithmeticOperation("3 + 4 * counter.get()", 43);
        checkArithmeticOperation("2 * 3 + 4 * counter.get()", 46);
        checkArithmeticOperation("1 + 2 * 3 + counter.get()", 17);
        checkArithmeticOperation("2 * 3 + 4 * counter.get()", 46);
        checkArithmeticOperation("1 + 2 * 3 + 4 * counter.get()", 47);
        checkArithmeticOperation("1 + 2 * 3 + counter.get() * 4", 47);
        checkArithmeticOperation("1 + 2 * 3 + counter.get() + 4", 21);
        checkArithmeticOperation("4 * counter.get() + 5", 45);
        checkArithmeticOperation("3 + 4 * counter.get() + 5", 48);
        checkArithmeticOperation("2 * 3 + 4 * counter.get() + 5", 51);
        checkArithmeticOperation("1 + 2 * 3 + 4 * counter.get() + 5", 52);
        checkArithmeticOperation("1 + 2 * 3 + 4 * counter.get() * 5", 207);
        checkArithmeticOperation("counter.get() + 1 + 2 * 3 + 4 * counter.get()", 57);
    }


    private void checkArithmeticOperation(String expression, int expectedResult) {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
                expression, Integer.class, Set.of(), Map.of("counter", Type.type(AtomicInteger.class)));
        AtomicInteger counter = new AtomicInteger(10);
        assertThat(eval.eval(Map.of("counter", counter))).isEqualTo(expectedResult);
    }


    public static class BeanB {
        private boolean successful;

        public BeanB(boolean successful) {
            this.successful = successful;
        }

        public boolean isSuccessful() {
            return successful;
        }

        public boolean isFailed() {
            return !successful;
        }
    }


    public static class OperatorTriangle {
        private String strLabel = "Triangle";

        public String getStrLabel() {
            return strLabel;
        }

        public void setStrLabel(String strLabel) {
            this.strLabel = strLabel;
        }
    }


    public static class PojoStatic {
        private String value;

        public PojoStatic(String value) {
            this.value = value;
        }

        public PojoStatic() {
        }

        public String getValue() {
            return value;
        }

        public void setValue(String string) {
            this.value = string;
        }
    }


    public static class OperatorColumn {
        private String name;
        private int length;

        public OperatorColumn(String name, int length) {
            this.name = name;
            this.length = length;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public int getLength() {
            return length;
        }

        public void setLength(int length) {
            this.length = length;
        }
    }



// --- from CoreMiscAdaptedTest ---

    @Test
    void orderNumberMatchesIdOrComputed() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "order.number == 1 || order.number == (1 + 1) || order.number == $id",
                Boolean.class, Set.of(),
                Map.of("order", Type.type(MiscOrder.class), "$id", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("order", new MiscOrder(), "$id", 20))).isTrue();
    }


    @Test
    void instanceofOnInnerClass() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "record instanceof MiscARef", Boolean.class,
                Set.of(MiscARef.class.getCanonicalName()),
                Map.of("record", Type.type(Object.class)));
        assertThat(eval.eval(Map.of("record", new MiscARef()))).isTrue();
    }


    @Test
    void instanceofWithPackageImport() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "record instanceof ComparisonTest", Boolean.class,
                Set.of(ComparisonTest.class.getCanonicalName()),
                Map.of("record", Type.type(Object.class)));
        assertThat(eval.eval(Map.of("record", new ComparisonTest()))).isTrue();
    }


    @Test
    void instanceofWithPackageImportAndInnerClass() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "record instanceof MiscARef", Boolean.class,
                Set.of(MiscARef.class.getCanonicalName()),
                Map.of("record", Type.type(Object.class)));
        assertThat(eval.eval(Map.of("record", new MiscARef()))).isTrue();
    }


    @Test
    void compilerExceptionFormatting() {
        assertThatThrownBy(() -> new MVEL().executeExpression("\n2x * 3\n", Set.of(), Map.of()))
                .isInstanceOf(Exception.class);
    }


// --- from CoreRegressionAdaptedTest ---

    @Test
    void nullTernaryWithPropertyAccess() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapExpression(
                "bean.property1 == null ? bean.isProperty2() : bean.isProperty3()",
                Object.class, Set.of(), Map.of("bean", Type.type(Beano.class)));
        assertThat(eval.eval(Map.of("bean", new Beano()))).isEqualTo(true);
    }


    @Test
    void nullParentTernaryFallback() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapExpression(
                "current.parent == null ? node.isServer() : (node.toString() == current.parent)",
                Object.class, Set.of(),
                Map.of("current", Type.type(JIRA167Step.class), "node", Type.type(JIRA167Node.class)));
        assertThat(eval.eval(Map.of("current", new JIRA167Step(), "node", new JIRA167Node()))).isEqualTo(true);
    }


    @Test
    void ternaryWithParenthesizedFalse() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "true ? true : (false)", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }


    @Test
    void bigDecimalBalanceLogicalComparisons() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("balance", new BigDecimal("999.99"));

        String[][] testCases = {
                {"balance > 200 || balance < 100", "true"},
                {"balance < 100 && balance > 200", "false"},
                {"balance > 200 && balance < 100", "false"},
                };

        for (String[] tc : testCases) {
            String  expr     = tc[0];
            boolean expected = Boolean.parseBoolean(tc[1]);
            Evaluator<Map<String, Object>, Void, Boolean> e = new MVEL().compileMapExpression(
                    expr, Boolean.class, Set.of("java.math.BigDecimal"),
                    Map.of("balance", Type.type(BigDecimal.class)));
            assertThat(e.eval(vars))
                    .as("expression did not evaluate correctly: " + expr)
                    .isEqualTo(expected);
        }
    }


    @Test
    void parenthesizedBadgeNumberEquality() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "(badgeNumber == 1)", Boolean.class, Set.of(), Map.of("badgeNumber", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("badgeNumber", 1))).isTrue();
    }


// --- from FailureAdaptedTest ---

    @Test
    void garbageAfterComparisonThrows() {
        assertThatThrownBy(() -> new MVEL().executeExpression("i = 0; i < 99 dksadlka", Set.of(), new HashMap<>()))
                .isInstanceOf(Exception.class);
    }


    @Test
    void garbageAfterComparisonInBlockThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapBlock("i = 0; i < 99 dksadlka", Object.class, Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }


    @Test
    void trailingGarbageAfterVariableThrows() {
        assertThatThrownBy(() -> new MVEL().executeExpression("hour zzz", Set.of(), Map.of("hour", 60)))
                .isInstanceOf(Exception.class);
    }


    @Test
    void malformedInputThrowsCleanly() {
        assertThatThrownBy(() -> new MVEL().executeExpression("6:f-\t\n" +
                                                              "r:wsGbL%X5&wb<C.8n(\n" +
                                                              "1X-;zUX-L<%<TG)S#z1fh69:tn`#eH9XneL8XFIB94-z*XzQ-RPhX{&bbp{fLDe@`3<-\tZp9_k*Xo\tDy36t15XX>-75EArR]6`**<kw}P<FpD-+XA-<+K!\n" +
                                                              "Rb9n)zA-<L9pIIbHb?!b-bO%n<zLFqzbmm-n#~-zL`5Fq_PYD+9`NPt4Tnt\tvT-L[d\n" +
                                                              "<b<9l9XV9-9 X9h7#9Ln?FnnLXLkg5<V-Z%bb-n&Et<B-X[n\"jbvg&@b{X0?*9eC{%zU\n" +
                                                              "L\t{RPX\tbwhY&L`z<`Oh`<8pH\n" +
                                                              "b:y:#H-;&,PzXw\ttHicFbs", Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }


// --- inner classes from CoreMiscAdaptedTest ---

    public static class MiscOrder {
        private int number = 20;

        public int getNumber()            {return number;}

        public void setNumber(int number) {this.number = number;}
    }


    public static class MiscARef {
        public static int getSize(String s) {return 0;}
    }


// --- inner classes from CoreRegressionAdaptedTest ---

    public static class Beano {
        public String getProperty1() {return null;}

        public boolean isProperty2() {return true;}

        public boolean isProperty3() {return false;}
    }


    public static class JIRA167Step {
        public String getParent() {return null;}
    }


    public static class JIRA167Node {
        public boolean isServer() {return true;}
    }

}
