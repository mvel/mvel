package org.mvel3.interpreter;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Bar;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.parser.MvelParser;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class Mvel3InterpreterTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    enum ExecutionMode {
        COMPILED {
            @Override
            Object eval(String expr, Map<String, Object> vars) {
                return MVEL.COMPILED.executeExpression(expr, getImports(), vars);
            }
        },
        INTERPRETED {
            @Override
            Object eval(String expr, Map<String, Object> vars) {
                return MVEL.INTERPRETED.executeExpression(expr, getImports(), vars);
            }
        };

        abstract Object eval(String expr, Map<String, Object> vars);
    }

    private void assertEval(ExecutionMode mode, String expr, Map<String, Object> vars, Object expected) {
        Object result = mode.eval(expr, new HashMap<>(vars));
        assertThat(result)
                .as("[%s] %s → expected %s but got %s", mode, expr, expected, result)
                .isEqualTo(expected);
    }

    private void assertEval(ExecutionMode mode, String expr, Object expected) {
        assertEval(mode, expr, new HashMap<>(), expected);
    }

    // TODO: compiled path needs type hints for lambda params in map context (#481)
    private void assertEvalLambda(ExecutionMode mode, String expr, Map<String, Object> vars, Object expected) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED,
                                                     "Compiled path cannot resolve lambda param types in map context yet");
        assertEval(mode, expr, vars, expected);
    }


    static Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        return imports;
    }

    // === Literals ===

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
    void stringLiteral(ExecutionMode mode) {
        assertEval(mode, "\"hello world\"", "hello world");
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

    // === Variable access ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intVariableAccess(ExecutionMode mode) {
        assertEval(mode, "x", Map.of("x", 42), 42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringVariableAccess(ExecutionMode mode) {
        assertEval(mode, "name", Map.of("name", "hello"), "hello");
    }

    // === Arithmetic ===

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

    // === String concatenation ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringConcatenation(ExecutionMode mode) {
        assertEval(mode, "\"hello\" + \" \" + \"world\"", "hello world");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringConcatWithVariable(ExecutionMode mode) {
        assertEval(mode, "\"hello \" + name", Map.of("name", "world"), "hello world");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringConcatWithNumber(ExecutionMode mode) {
        assertEval(mode, "\"value: \" + 42", "value: 42");
    }

    // === Comparison ===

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

    // === Logical ===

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

    // === Unary ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unaryNegation(ExecutionMode mode) {
        assertEval(mode, "-5", -5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unaryNot(ExecutionMode mode) {
        assertEval(mode, "!true", false);
        assertEval(mode, "!false", true);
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

    // === Ternary ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ternaryTrue(ExecutionMode mode) {
        assertEval(mode, "true ? 1 : 2", 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ternaryFalse(ExecutionMode mode) {
        assertEval(mode, "false ? 1 : 2", 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ternaryWithExpression(ExecutionMode mode) {
        assertEval(mode, "x > 5 ? \"big\" : \"small\"", Map.of("x", 10), "big");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedTernary(ExecutionMode mode) {
        assertEval(mode, "false ? true ? 9 : 5 : 1", 1);
    }

    // === Property access ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void propertyAccessViaGetter(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("test");
        assertEval(mode, "foo.name", Map.of("foo", foo), "test");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deepPropertyAccess(ExecutionMode mode) {
        Foo foo = new Foo();
        assertEval(mode, "foo.bar.name", Map.of("foo", foo), "dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void booleanPropertyAccess(ExecutionMode mode) {
        Foo foo = new Foo();
        assertEval(mode, "foo.bar.woof", Map.of("foo", foo), true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPropertyAccess(ExecutionMode mode) {
        Bar bar = new Bar();
        assertEval(mode, "bar.age", Map.of("bar", bar), 14);
    }

    // === Method calls ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodCallNoArgs(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("test");
        assertEval(mode, "foo.getName()", Map.of("foo", foo), "test");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodCallWithArg(ExecutionMode mode) {
        Foo foo = new Foo();
        assertEval(mode, "foo.toUC(\"hello\")", Map.of("foo", foo), "HELLO");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedMethodAndConcat(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("xxx");
        Bar bar = new Bar();
        bar.setName("yyy");
        assertEval(mode, "foo.getName() + bar.getName()", Map.of("foo", foo, "bar", bar), "xxxyyy");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodOnStringVariable(ExecutionMode mode) {
        assertEval(mode, "name.length()", Map.of("name", "hello"), 5);
        assertEval(mode, "name.toUpperCase()", Map.of("name", "hello"), "HELLO");
    }

    // === Complex expressions ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void complexPropertyTernary(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("test");
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("threshold", 3);
        assertEval(mode, "foo.name.length() > threshold ? \"long\" : \"short\"", vars, "long");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedPropertyAndArithmetic(ExecutionMode mode) {
        Bar bar = new Bar();
        assertEval(mode, "bar.age + 1", Map.of("bar", bar), 15);
        assertEval(mode, "bar.age * 2", Map.of("bar", bar), 28);
    }

    // === MVEL.eval() public API ===

    @Test
    void mvelEvalSimpleExpression() {
        assertThat(MVEL.eval("x + y", Map.of("x", 10, "y", 20))).isEqualTo(30);
    }

    @Test
    void mvelEvalPropertyAccess() {
        Foo foo = new Foo();
        foo.setName("test");
        assertThat(MVEL.eval("foo.name", Map.of("foo", foo))).isEqualTo("test");
    }

    @Test
    void mvelEvalTernary() {
        assertThat(MVEL.eval("x > 5 ? \"big\" : \"small\"", Map.of("x", 10))).isEqualTo("big");
    }

    @Test
    void mvelEvalStringConcat() {
        assertThat(MVEL.eval("\"Hello \" + name", Map.of("name", "world"))).isEqualTo("Hello world");
    }
// === Variable assignment ===

    @Test
    void variableAssignmentReturnsValue() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 0);
        Object result = ExecutionMode.INTERPRETED.eval("x = 5", vars);
        assertThat(result).isEqualTo(5);
    }

    @Test
    void variableAssignmentMutatesMap() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 0);
        ExecutionMode.INTERPRETED.eval("x = 5", vars);
        assertThat(vars.get("x")).isEqualTo(5);
    }

    @Test
    void variableAssignmentCreatesNewVariable() {
        Map<String, Object> vars   = new HashMap<>();
        Object              result = ExecutionMode.INTERPRETED.eval("x = 10", vars);
        assertThat(result).isEqualTo(10);
        assertThat(vars.get("x")).isEqualTo(10);
    }

    @Test
    void variableAssignmentWithExpression() {
        Map<String, Object> vars   = new HashMap<>(Map.of("a", 3, "b", 4));
        Object              result = ExecutionMode.INTERPRETED.eval("x = a + b", vars);
        assertThat(result).isEqualTo(7);
        assertThat(vars.get("x")).isEqualTo(7);
    }
// === Lambda expressions ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaStreamMap(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().map(x -> x.toUpperCase()).toList()",
                   Map.of("list", List.of("hello", "world")),
                   List.of("HELLO", "WORLD"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaWithParenthesizedParam(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().map((x) -> x.toUpperCase()).toList()",
                   Map.of("list", List.of("hello", "world")),
                   List.of("HELLO", "WORLD"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaCapturingOuterVariable(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().map(x -> prefix + x).toList()",
                   Map.of("list", List.of("a", "b", "c"), "prefix", "item_"),
                   List.of("item_a", "item_b", "item_c"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaStreamFilter(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().filter(x -> x > 3).toList()",
                   Map.of("list", List.of(1, 2, 3, 4, 5)),
                   List.of(4, 5));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaStreamFilterAndMap(ExecutionMode mode) {
        assertEvalLambda(mode, "names.stream().filter(n -> n.length() > 3).map(n -> n.toUpperCase()).toList()",
                   Map.of("names", List.of("alice", "bob", "charlie")),
                   List.of("ALICE", "CHARLIE"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaMultiParamReduce(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().reduce(0, (a, b) -> a + b)",
                   Map.of("list", List.of(1, 2, 3, 4, 5)),
                   15);
    }

    @Test
    void lambdaForEachSideEffect() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        ExecutionMode.INTERPRETED.eval(
                "list.forEach(x -> result.add(x.toUpperCase()))", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("A", "B", "C"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaShadowsOuterVariable(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().map(x -> x.toUpperCase()).toList()",
                   Map.of("x", "outer", "list", List.of("inner")),
                   List.of("INNER"));
    }


}
