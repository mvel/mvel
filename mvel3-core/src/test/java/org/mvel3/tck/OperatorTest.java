package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mvel3.Bar;
import org.mvel3.Base;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.MiscTestClass;
import org.mvel3.Order;
import org.mvel3.TestInterface;
import org.mvel3.Type;
import org.mvel3.parser.MvelParser;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

class OperatorTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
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
    void bitwiseAndInt(ExecutionMode mode) {
        Object result = eval(mode, "a & b", new HashMap<>(Map.of("a", 0xFF, "b", 0x0F)));
        assertThat(result).isEqualTo(0x0F);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOrInt(ExecutionMode mode) {
        Object result = eval(mode, "a | b", new HashMap<>(Map.of("a", 0xF0, "b", 0x0F)));
        assertThat(result).isEqualTo(0xFF);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseXorInt(ExecutionMode mode) {
        Object result = eval(mode, "a ^ b", new HashMap<>(Map.of("a", 0xFF, "b", 0x0F)));
        assertThat(result).isEqualTo(0xF0);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndLongWidens(ExecutionMode mode) {
        Object result = eval(mode, "a & b", new HashMap<>(Map.of("a", 0xFFL, "b", 0x0F)));
        assertThat(result).isEqualTo(0x0FL);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void equalityOperators(ExecutionMode mode) {
        Map<String, Object> vars = Map.of("a", 10, "b", 20);
        assertEval(mode, "a == b", vars, false);
        assertEval(mode, "a != b", vars, true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void relationalOperators(ExecutionMode mode) {
        Map<String, Object> vars = Map.of("a", 10, "b", 20);
        assertEval(mode, "a < b", vars, true);
        assertEval(mode, "a > b", vars, false);
        assertEval(mode, "a <= b", vars, true);
        assertEval(mode, "a >= b", vars, false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullComparison(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        assertEval(mode, "x == null", vars, true);
        assertEval(mode, "x != null", vars, false);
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
    void logicalShortCircuit(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        assertEval(mode, "x == null || x.toString() != null", vars, true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unaryNot(ExecutionMode mode) {
        assertEval(mode, "!true", false);
        assertEval(mode, "!false", true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfTrue(ExecutionMode mode) {
        assertThat(eval(mode, "x instanceof String",
                                                  new HashMap<>(Map.of("x", "hello"))))
                .isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfFalse(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "instanceof type checking");
        assertThat(eval(mode, "x instanceof String",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        assertThat(eval(mode, "x instanceof String", vars))
                .isEqualTo(false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfImportedType(ExecutionMode mode) {
        assertThat(eval(mode, "x instanceof Integer",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intComparisonDoesNotWidenToDouble(ExecutionMode mode) {
        Object result = eval(mode, "a < b", new HashMap<>(Map.of("a", 3, "b", 5)));
        assertThat(result).isEqualTo(true);
        assertThat(result.getClass()).isEqualTo(Boolean.class);
    }

    private static Set<String> getOperatorTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(org.mvel3.Address.class.getCanonicalName());
        imports.add(org.mvel3.Foo.class.getCanonicalName());
        imports.add(org.mvel3.Person.class.getCanonicalName());
        return imports;
    }

    @Test
    void infixContainsOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("list", Type.type(List.class, "<String>"));
        types.put("item", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("list contains item")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestContainsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "b"))).isTrue();
        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "z"))).isFalse();
    }

    @Test
    void unregisteredOperatorError() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        try {
            MVEL.<Object>map(Declaration.from(types))
                .<Boolean>out(Boolean.class)
                .expression("a foo b")
                .imports(getOperatorTestImports())
                .compile();
            fail("Expected exception for unregistered operator");
        } catch (Exception e) {
            assertThat(e.getMessage()).contains("Unknown operator 'foo'");
        }
    }

    @Test
    void parameterizedInfixOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a strsim(0.5) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world"))).isEqualTo(0.0);
    }

    @Test
    void multiArgInfixOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a multisim(0.5, \"exact\") b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestMultiArgStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(0.0);
    }

    @Test
    void instanceOperatorPerCall() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a isim(0.5) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestInstanceStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world"))).isEqualTo(0.0);
    }


    @Test
    void instanceOperatorWithVariableArg() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));
        types.put("threshold", Type.type(double.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a isim(threshold) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestInstanceStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO", "threshold", 0.5))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world", "threshold", 0.5))).isEqualTo(0.0);
    }

    @Test
    void imperfectNamedOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("list", Type.type(List.class, "<String>"));
        types.put("item", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("list ~contains item")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestContainsOperator.class)
                    .addOperator(org.mvel3.operator.TestFuzzyContainsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "b"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "z"))).isEqualTo(0.0);
    }


    @Test
    void imperfectSymbolicOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a ~==(0.5) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestFuzzyEqualsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world"))).isEqualTo(0.0);
    }

    @Test
    void managedOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        org.mvel3.operator.OperatorRegistry registry = new org.mvel3.operator.OperatorRegistry();
        registry.register(org.mvel3.operator.TestManagedStrsimOperator.class);
        registry.registerInstance("msim", new org.mvel3.operator.TestManagedStrsimOperator("exact"));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a msim(0.5) b")
                    .imports(getOperatorTestImports())
                    .operatorRegistry(registry)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(0.0);
    }

    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, getOperatorTestImports(), vars);
    }

    private static Evaluator<Map<String, Object>, Void, Object> compileBlock(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).block(expression).imports(getOperatorTestImports()).compile();
    }

    private static Evaluator<Map<String, Object>, Void, Object> compileExpression(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).expression(expression).imports(getOperatorTestImports()).compile();
    }

    @Test
    void comparableOperations() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", 0L);
        assertThat(executeExpression("a == 0", vars)).isEqualTo(true);
    }

    @Test
    void boxedNumericEqualityComparesValues() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", 1000);
        vars.put("b", 1000);
        assertThat(executeExpression("a == b", vars)).isEqualTo(true);
        assertThat(executeExpression("a != b", vars)).isEqualTo(false);
    }

    @Test
    void booleanExpressionType() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertThat(executeExpression("foo != null", vars)).isEqualTo(true);
        assertThat(executeExpression("foo != null", vars)).isInstanceOf(Boolean.class);
    }

    @Disabled("mvel3 may not detect undefined variables at compile time for simple expressions")
    @Test
    void strongTypingUndefinedVar() {
        assertThatThrownBy(() -> executeExpression("blah", Collections.emptyMap()));
    }

    @Disabled("mvel3 may not detect type mismatch for arithmetic on String")
    @Test
    void strongTypingTypeMismatch() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("blah", "hello");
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
        return imports;
    }

    private static Map<String, Object> createComparisonTestMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("foo", new Foo());
        map.put("a", null);
        map.put("b", null);
        map.put("c", "cat");
        map.put("BWAH", "");
        map.put("misc", new MiscTestClass());
        map.put("pi", "3.14");
        map.put("hour", 60);
        map.put("zero", 0);
        map.put("array", new String[]{"", "blip"});
        map.put("order", new Order());
        map.put("$id", 20);
        map.put("five", 5);
        map.put("testImpl", new TestInterface() {
            public String getName() { return "FOOBAR!"; }
            public boolean isFoo() { return true; }
        });
        map.put("ipaddr", "10.1.1.2");
        map.put("dt1", new Date(System.currentTimeMillis() - 100000));
        map.put("dt2", new Date(System.currentTimeMillis()));
        map.put("list", new ArrayList<>(List.of("Happy!")));
        map.put("sentence", "The quick brown fox jumps over the lazy dog");
        Base base = new Base();
        map.put("fun", base.fun);
        map.put("funMap", base.funMap);
        map.put("fooMap", base.fooMap);
        map.put("data", base.data);
        map.put("things", base.things);
        map.put("this", base);
        return map;
    }

    private static Object evalWithComparisonTestMap(String expression) {
        return new MVEL().executeExpression(expression, getComparisonTestImports(), createComparisonTestMap());
    }

    @Test
    void booleanOperator() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof == true")).isEqualTo(true);
    }

    @Test
    void booleanOperator2() {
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
    void chor() {
        assertThat(evalWithComparisonTestMap("a != null ? a : (b != null ? b : c)")).isEqualTo("cat");
    }

    @Test
    void chorWithLiteral() {
        assertThat(evalWithComparisonTestMap("a != null ? a : \"fubar\"")).isEqualTo("fubar");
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
    void negationBlockSyntax() {
        assertThat(evalWithComparisonTestMap("var s = false; var t = !s; return t;")).isEqualTo(true);
    }

    @Test
    void regEx() {
        assertThat(evalWithComparisonTestMap("foo.bar.name.matches(\"[a-z].+\")")).isEqualTo(true);
    }

    @Test
    void regExNegate() {
        assertThat(evalWithComparisonTestMap("!(foo.bar.name.matches(\"[a-z].+\"))")).isEqualTo(false);
    }

    @Test
    void regExWithAnd() {
        assertThat(evalWithComparisonTestMap("foo.bar.name.matches(\"[a-z].+\") && foo.bar.name != null")).isEqualTo(true);
    }

    @Test
    void regExWithAndNoSpaces() {
        assertThat(evalWithComparisonTestMap("foo.bar.name.matches(\"[a-z].+\")&&foo.bar.name!=null")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blankStringIsEmpty(ExecutionMode mode) {
        assertEval(mode, "\"\".isEmpty()", true);
    }

    @Test
    void blankVariableIsEmpty() {
        assertThat(evalWithComparisonTestMap("BWAH.isEmpty()")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newArrayListIsEmpty(ExecutionMode mode) {
        assertEval(mode, "new java.util.ArrayList().isEmpty()", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleElementListNotEmpty(ExecutionMode mode) {
        assertEval(mode, "![\"a\"].isEmpty()", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newArrayListNotEmptyIsFalse(ExecutionMode mode) {
        assertEval(mode, "!new java.util.ArrayList().isEmpty()", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleElementListIsEmptyFalse(ExecutionMode mode) {
        assertEval(mode, "[\"a\"].isEmpty()", false);
    }

    @Test
    void instanceCheckString() {
        assertThat(evalWithComparisonTestMap("c instanceof java.lang.String")).isEqualTo(true);
    }

    @Disabled("Mvel3 adheres to Java semantics; String cannot be instanceof Integer at compile time")
    @Test
    void instanceCheckStringNotInteger() {
        assertThat(evalWithComparisonTestMap("pi instanceof java.lang.Integer")).isEqualTo(false);
    }

    @Test
    void instanceCheckFoo() {
        assertThat(evalWithComparisonTestMap("foo instanceof org.mvel3.Foo")).isEqualTo(true);
    }

    @Test
    void containsHappy() {
        assertThat(evalWithComparisonTestMap("list.contains(\"Happy!\")")).isEqualTo(true);
    }

    @Test
    void containsFoobie() {
        assertThat(evalWithComparisonTestMap("list.contains(\"Foobie\")")).isEqualTo(false);
    }

    @Test
    void containsFox() {
        assertThat(evalWithComparisonTestMap("sentence.contains(\"fox\")")).isEqualTo(true);
    }

    @Test
    void containsMike() {
        assertThat(evalWithComparisonTestMap("sentence.contains(\"mike\")")).isEqualTo(false);
    }

    @Test
    void containsMikeNegated() {
        assertThat(evalWithComparisonTestMap("!(sentence.contains(\"mike\"))")).isEqualTo(true);
    }

    @Test
    void containsWithBlockVar() {
        assertThat(evalWithComparisonTestMap("var bwahbwah = \"mikebrock\"; var testVar10 = \"mike\"; return bwahbwah.contains(testVar10);")).isEqualTo(true);
    }

    @Test
    void containsFoxDuplicate() {
        assertThat(evalWithComparisonTestMap("sentence.contains(\"fox\")")).isEqualTo(true);
    }

    @Disabled("Mvel3 doesn't support soundslike operator")
    @Test
    void soundex() {
    }

    @Disabled("Mvel3 doesn't support soundslike operator")
    @Test
    void soundex2() {
    }

    @Disabled("Mvel3 doesn't support soundslike operator")
    @Test
    void soundex3() {
    }

    @Disabled("Mvel3 doesn't support strsim operator")
    @Test
    void similarity1() {
    }

    @Disabled("Mvel3 doesn't support soundslike operator")
    @Test
    void soundex4() {
    }

    @Disabled("Mvel3 doesn't support soundslike operator")
    @Test
    void soundex5() {
    }

    @Disabled("In MVEL3 'this' refers to Evaluator instance, not root context")
    @Test
    void thisReference3() {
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

    @Disabled("Mvel3 doesn't support convertable_to operator")
    @Test
    void convertableTo() {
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
    void jira100b(ExecutionMode mode) {
        assertEval(mode, "(8 / 10) * 100 <= 80", (8 / 10) * 100 <= 80);
    }

    @Disabled("Java doesn't support > operator on null")
    @Test
    void jira92() {
    }

    @Disabled("Mvel3 doesn't support isdef operator")
    @Test
    void isDefOperator() {
    }

    @Disabled("Mvel3 doesn't support isdef operator")
    @Test
    void isDefOperator2() {
    }

    @Disabled("Mvel3 doesn't support isdef operator")
    @Test
    void isDefOperator3() {
    }

    @Disabled("Mvel3 doesn't support isdef operator")
    @Test
    void isDefOperator4() {
    }

    @Disabled("Mvel3 doesn't support isdef operator")
    @Test
    void isDefOperator5() {
    }

    @Disabled("Mvel3 doesn't support isdef operator")
    @Test
    void isDefOperator6() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira152(ExecutionMode mode) {
        assertEval(mode, "1== -(-1)", true);
    }

    @Test
    void jira157() {
        assertThat(new MVEL().executeExpression("1 == ((byte) 1)")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira181(ExecutionMode mode) {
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

    @Disabled("big-number-null-comparison: MVEL3 transpiles == on BigDecimal/BigInteger to .compareTo() == 0, which throws NPE when null")
    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("equalityBigNumberParams")
    void equalityCompareWithNullBigNumbers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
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

    @Disabled("null-relational-comparison: MVEL3/Java throws NPE when comparing null with relational operators")
    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("relationalNullPrimitiveParams")
    void relationalCompareWithNullPrimitiveWrappers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
    }

    @Disabled("null-relational-comparison: MVEL3/Java throws NPE when comparing null with relational operators")
    @ParameterizedTest(name = "Character {0} nullPropertyOnLeft={1}")
    @MethodSource("relationalNullCharacterParams")
    void relationalCompareWithNullCharacter(String operator, boolean nullPropertyOnLeft) {
    }

    @Disabled("null-relational-comparison: MVEL3/Java throws NPE when comparing null with relational operators")
    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("relationalNullBigNumberParams")
    void relationalCompareWithNullBigNumbers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
    }


    // --- shared test map for adapted tests ---

    static Map<String, Object> createTestMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("foo", new Foo());
        map.put("a", null);
        map.put("b", null);
        map.put("c", "cat");
        map.put("BWAH", "");
        map.put("misc", new org.mvel3.MiscTestClass());
        map.put("pi", "3.14");
        map.put("hour", 60);
        map.put("zero", 0);
        map.put("array", new String[]{"", "blip"});
        map.put("order", new org.mvel3.Order());
        map.put("$id", 20);
        map.put("five", 5);
        map.put("testImpl", new org.mvel3.TestInterface() {
            public String getName() { return "FOOBAR!"; }
            public boolean isFoo() { return true; }
        });
        map.put("ipaddr", "10.1.1.2");
        map.put("dt1", new java.util.Date(System.currentTimeMillis() - 100000));
        map.put("dt2", new java.util.Date(System.currentTimeMillis()));
        return map;
    }


    // --- bitwise from ArithmeticAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOr1(ExecutionMode mode) {
        assertEval(mode, "2|4", 6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOr2(ExecutionMode mode) {
        assertEval(mode, "(2 | 1) > 0", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOr3(ExecutionMode mode) {
        assertEval(mode, "(2|1) == 3", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOrWithVar(ExecutionMode mode) {
        assertEval(mode, "2|five", createTestMap(), 2 | 5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAnd1(ExecutionMode mode) {
        assertEval(mode, "2 & 3", 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndWithVar(ExecutionMode mode) {
        assertEval(mode, "five & 3", createTestMap(), 5 & 3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftLeft(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "shift operators not supported in interpreted mode");
        assertEval(mode, "2 << 1", 4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftLeftWithVar(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "shift operators not supported in interpreted mode");
        assertEval(mode, "five << 1", createTestMap(), 5 << 1);
    }

    @Disabled("Mvel3 doesn't support Unsigned Shift Left <<<")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unsignedShiftLeft(ExecutionMode mode) {
        assertEval(mode, "-2 <<< 0", 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftRight(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "shift operators not supported in interpreted mode");
        assertEval(mode, "256 >> 1", 128);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftRightWithVar(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "shift operators not supported in interpreted mode");
        assertEval(mode, "five >> 1", createTestMap(), 5 >> 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unsignedShiftRight(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "shift operators not supported in interpreted mode");
        assertEval(mode, "-5 >>> 1", -5 >>> 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unsignedShiftRightWithVar(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "shift operators not supported in interpreted mode");
        assertEval(mode, "(five - 10) >>> 1", createTestMap(), -5 >>> 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void xor(ExecutionMode mode) {
        assertEval(mode, "1 ^ 2", 3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void xorWithVar(ExecutionMode mode) {
        assertEval(mode, "five ^ 2", createTestMap(), 5 ^ 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseInvert(ExecutionMode mode) {
        assertEval(mode, "~10", ~10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseInvertParens(ExecutionMode mode) {
        assertEval(mode, "~(10 + 1)", ~(10 + 1));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseInvertComplex(ExecutionMode mode) {
        assertEval(mode, "~10 + (1 + ~50)", ~10 + (1 + ~50));
    }


}
