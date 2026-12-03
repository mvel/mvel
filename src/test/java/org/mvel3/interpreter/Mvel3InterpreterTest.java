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

    // === List literals ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyListLiteral(ExecutionMode mode) {
        assertEval(mode, "[]", List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intListLiteral(ExecutionMode mode) {
        assertEval(mode, "[1, 2, 3]", List.of(1, 2, 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringListLiteral(ExecutionMode mode) {
        assertEval(mode, "[\"a\", \"b\", \"c\"]", List.of("a", "b", "c"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedTypeListLiteral(ExecutionMode mode) {
        assertEval(mode, "[1, \"two\", 3.0]", List.of(1, "two", 3.0));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedListLiteral(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED,
                "Compiled path cannot handle nested list literals yet");
        assertEval(mode, "[[1, 2], [3, 4]]", List.of(List.of(1, 2), List.of(3, 4)));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralWithExpressions(ExecutionMode mode) {
        assertEval(mode, "[1 + 2, 3 * 4]", List.of(3, 12));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralWithVariables(ExecutionMode mode) {
        assertEval(mode, "[x, y]", Map.of("x", 10, "y", 20), List.of(10, 20));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleElementListLiteral(ExecutionMode mode) {
        assertEval(mode, "[42]", List.of(42));
    }

    @Test
    void listLiteralReturnsMutableList() {
        Object result = ExecutionMode.INTERPRETED.eval("[1, 2, 3]", new HashMap<>());
        assertThat(result).isInstanceOf(java.util.ArrayList.class);
    }

    @Test
    void listLiteralWithNullElement() {
        Object result = ExecutionMode.INTERPRETED.eval("[1, null, 3]", new HashMap<>());
        assertThat(result).isEqualTo(java.util.Arrays.asList(1, null, 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralIndexedImmediately(ExecutionMode mode) {
        assertEval(mode, "[10, 20, 30][1]", 20);
    }

    // === Map literals ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[:]", Map.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringKeyMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[\"a\": 1, \"b\": 2]", Map.of("a", 1, "b", 2));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intKeyMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[1: \"one\", 2: \"two\"]", Map.of(1, "one", 2, "two"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapLiteralWithExpressions(ExecutionMode mode) {
        assertEval(mode, "[\"sum\": 1 + 2]", Map.of("sum", 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapLiteralWithVariableKeys(ExecutionMode mode) {
        assertEval(mode, "[k: 42]", Map.of("k", "key"), Map.of("key", 42));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleEntryMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[\"x\": 1]", Map.of("x", 1));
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

    // === Bitwise operators ===

    @Test
    void bitwiseAndInt() {
        Object result = ExecutionMode.INTERPRETED.eval("a & b", new HashMap<>(Map.of("a", 0xFF, "b", 0x0F)));
        assertThat(result).isEqualTo(0x0F);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @Test
    void bitwiseOrInt() {
        Object result = ExecutionMode.INTERPRETED.eval("a | b", new HashMap<>(Map.of("a", 0xF0, "b", 0x0F)));
        assertThat(result).isEqualTo(0xFF);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @Test
    void bitwiseXorInt() {
        Object result = ExecutionMode.INTERPRETED.eval("a ^ b", new HashMap<>(Map.of("a", 0xFF, "b", 0x0F)));
        assertThat(result).isEqualTo(0xF0);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @Test
    void bitwiseAndLongWidens() {
        Object result = ExecutionMode.INTERPRETED.eval("a & b", new HashMap<>(Map.of("a", 0xFFL, "b", 0x0F)));
        assertThat(result).isEqualTo(0x0FL);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }

    // === Division by zero ===

    @Test
    void intDivisionByZeroThrows() {
        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                () -> ExecutionMode.INTERPRETED.eval("10 / 0", new HashMap<>())))
                .isInstanceOf(RuntimeException.class);
    }

    // === String escape sequences ===

    @Test
    void stringLiteralWithNewline() {
        Object result = ExecutionMode.INTERPRETED.eval("\"hello\\nworld\"", new HashMap<>());
        assertThat(result).isEqualTo("hello\nworld");
    }

    @Test
    void stringLiteralWithTab() {
        Object result = ExecutionMode.INTERPRETED.eval("\"a\\tb\"", new HashMap<>());
        assertThat(result).isEqualTo("a\tb");
    }

    @Test
    void stringLiteralWithEscapedQuote() {
        Object result = ExecutionMode.INTERPRETED.eval("\"say \\\"hi\\\"\"", new HashMap<>());
        assertThat(result).isEqualTo("say \"hi\"");
    }

    @Test
    void stringLiteralWithBackslash() {
        Object result = ExecutionMode.INTERPRETED.eval("\"a\\\\b\"", new HashMap<>());
        assertThat(result).isEqualTo("a\\b");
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
// === Block-body lambdas and control flow ===

    @Test
    void blockBodyLambdaWithReturn() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { return x + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(2, 3, 4));
    }

    @Test
    void blockBodyLambdaIfElseReturn() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { if (x > 0) { return x; } else { return -x; } }).toList()",
                new HashMap<>(Map.of("list", List.of(-3, -1, 2, 5)))))
                .isEqualTo(List.of(3, 1, 2, 5));
    }

    @Test
    void blockBodyLambdaIfWithoutElseFallThrough() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { if (x > 0) { return x; } return -x; }).toList()",
                new HashMap<>(Map.of("list", List.of(-3, 2)))))
                .isEqualTo(List.of(3, 2));
    }

    @Test
    void returnDoesNotLeakFromInnerLambda() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { return x * 2; }).map(x -> { return x + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }

    @Test
    void blockBodyLambdaMultipleStatements() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { y = x * 2; return y + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }

    @Test
    void blockBodyLambdaLocalVarDeclaration() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { int y = x * 2; return y + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }

    @Test
    void blockBodyLambdaReturnVoid() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        ExecutionMode.INTERPRETED.eval(
                "list.forEach(x -> { result.add(x.toUpperCase()); return; })", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("A", "B", "C"));
    }

    @Test
    void blockBodyLambdaNestedIfReturn() {
        Map<String, Object> vars1 = new HashMap<>(Map.of("a", true, "b", true));
        assertThat(ExecutionMode.INTERPRETED.eval(
                "{ if (a) { if (b) { return 1; } return 2; } return 3; }", vars1))
                .isEqualTo(1);

        Map<String, Object> vars2 = new HashMap<>(Map.of("a", true, "b", false));
        assertThat(ExecutionMode.INTERPRETED.eval(
                "{ if (a) { if (b) { return 1; } return 2; } return 3; }", vars2))
                .isEqualTo(2);

        Map<String, Object> vars3 = new HashMap<>(Map.of("a", false, "b", true));
        assertThat(ExecutionMode.INTERPRETED.eval(
                "{ if (a) { if (b) { return 1; } return 2; } return 3; }", vars3))
                .isEqualTo(3);
    }

    @Test
    void topLevelBlockCompletionValue() {
        assertThat(ExecutionMode.INTERPRETED.eval("{ x = 1; x + 2; }", new HashMap<>()))
                .isEqualTo(3);
    }

    @Test
    void topLevelBlockWithLocalVar() {
        assertThat(ExecutionMode.INTERPRETED.eval("{ int x = 5; x + 1; }", new HashMap<>()))
                .isEqualTo(6);
    }

    @Test
    void topLevelBlockWithReturn() {
        assertThat(ExecutionMode.INTERPRETED.eval("{ return 42; }", new HashMap<>()))
                .isEqualTo(42);
    }

    @Test
    void topLevelBlockReturnShortCircuits() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("result", new java.util.ArrayList<>());
        assertThat(ExecutionMode.INTERPRETED.eval(
                "{ result.add(1); return 99; result.add(2); }", vars))
                .isEqualTo(99);
        assertThat(vars.get("result")).isEqualTo(List.of(1));
    }

    @Test
    void blockBodyLambdaWithFilterAndReturn() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().filter(x -> { return x > 2; }).map(x -> { return x * 10; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4)))))
                .isEqualTo(List.of(30, 40));
    }

    @Test
    void blockBodyLambdaMultiParamReduce() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().reduce(0, (a, b) -> { return a + b; })",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5)))))
                .isEqualTo(15);
    }

    @Test
    void blockBodyLambdaParamMutation() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { x = x + 10; return x; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(11, 12, 13));
    }

    @Test
    void mixedExpressionAndBlockBodyLambdas() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().filter(x -> x > 1).map(x -> { return x * 10; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(20, 30));
    }

    @Test
    void blockBodySideEffectsThenReturn() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b"));
        vars.put("log", new java.util.ArrayList<>());
        ExecutionMode.INTERPRETED.eval(
                "list.forEach(x -> { log.add(x); log.add(x.toUpperCase()); })", vars);
        assertThat(vars.get("log")).isEqualTo(List.of("a", "A", "b", "B"));
    }

    @Test
    void varDeclarationInBlock() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "{ var x = 10; var y = 20; x + y; }", new HashMap<>()))
                .isEqualTo(30);
    }

    @Test
    void multipleVarDeclarationsInOneStatement() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "{ int x = 3, y = 4; x + y; }", new HashMap<>()))
                .isEqualTo(7);
    }
// === Method references ===

    @Test
    void unboundMethodReference() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(String::toUpperCase).toList()",
                new HashMap<>(Map.of("list", List.of("hello", "world")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @Test
    void boundMethodReference() {
        Foo foo = new Foo();
        foo.setName("test");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("foo", foo);
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(foo::toUC).toList()", vars))
                .isEqualTo(List.of("A", "B", "C"));
    }

    @Test
    void staticMethodReference() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(Integer::parseInt).toList()",
                new HashMap<>(Map.of("list", List.of("1", "2", "3")))))
                .isEqualTo(List.of(1, 2, 3));
    }

    @Test
    void methodReferenceWithFilter() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("hello", "", "world", ""));
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().filter(s -> s.length() > 0).map(String::toUpperCase).toList()", vars))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @Test
    void methodReferenceChained() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(String::trim).map(String::toUpperCase).toList()",
                new HashMap<>(Map.of("list", List.of(" hello ", " world ")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @Test
    void methodReferenceForEach() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        ExecutionMode.INTERPRETED.eval("list.forEach(result::add)", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("a", "b", "c"));
    }
// === Edge cases: captures, scoping, nesting ===

    @Test
    void capturedVariableLiveReference() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 10);
        vars.put("list", List.of(1, 2, 3));
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(n -> n + x).toList()", vars))
                .isEqualTo(List.of(11, 12, 13));
    }

    @Test
    void nestedBlockLambdasWithCapture() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { int doubled = x * 2; return doubled + offset; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3), "offset", 100))))
                .isEqualTo(List.of(102, 104, 106));
    }

    @Test
    void blockBodyLambdaWithMethodRefInChain() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { return x + suffix; }).map(String::toUpperCase).toList()",
                new HashMap<>(Map.of("list", List.of("hello", "world"), "suffix", "!"))))
                .isEqualTo(List.of("HELLO!", "WORLD!"));
    }

    @Test
    void deeplyNestedIfElseInLambda() {
        Map<String, Object> vars = new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5, 6)));
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { " +
                "  if (x < 2) { return \"tiny\"; } " +
                "  else { if (x < 4) { return \"small\"; } " +
                "  else { return \"big\"; } } " +
                "}).toList()", vars))
                .isEqualTo(List.of("tiny", "small", "small", "big", "big", "big"));
    }

    @Test
    void blockBodyLambdaMultipleLocalVars() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map(x -> { int a = x + 1; int b = a * 2; return b; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(4, 6, 8));
    }

    @Test
    void returnFromOuterBlockDoesNotAffectLambda() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "{ result = list.stream().map(x -> { return x * 2; }).toList(); return result; }",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(2, 4, 6));
    }

    @Test
    void emptyBlockReturnsNull() {
        assertThat(ExecutionMode.INTERPRETED.eval("{ }", new HashMap<>()))
                .isNull();
    }

    @Test
    void blockWithOnlyLocalVarDeclaration() {
        assertThat(ExecutionMode.INTERPRETED.eval("{ int x = 42; }", new HashMap<>()))
                .isEqualTo(42);
    }

    @Test
    void ifWithoutElseReturnsFalsePathNull() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "{ if (false) { return 42; } }", new HashMap<>()))
                .isNull();
    }
// === Hardest edge cases: scope boundary integrity ===

    @Test
    void returnInFilterBlockDoesNotLeakToMap() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream()" +
                "    .filter(x -> { if (x > 2) { return true; } return false; })" +
                "    .map(x -> { return x * 10; })" +
                "    .toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5)))))
                .isEqualTo(List.of(30, 40, 50));
    }

    @Test
    void lambdaCaptureMutatedBySiblingLambda() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("counter", new java.util.concurrent.atomic.AtomicInteger(0));
        ExecutionMode.INTERPRETED.eval(
                "list.forEach(x -> counter.incrementAndGet())", vars);
        assertThat(((java.util.concurrent.atomic.AtomicInteger) vars.get("counter")).get())
                .isEqualTo(3);
    }

    @Test
    void methodReferenceAndBlockBodyMixed() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream()" +
                "    .map(String::trim)" +
                "    .filter(s -> { return s.length() > 0; })" +
                "    .map(String::toUpperCase)" +
                "    .toList()",
                new HashMap<>(Map.of("list", List.of(" hello ", "  ", " world ", "")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @Test
    void blockBodyReduceWithAccumulator() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().reduce(\"\", (acc, x) -> { " +
                "  if (acc.length() > 0) { return acc + \",\" + x; } " +
                "  return x; " +
                "})",
                new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("a,b,c");
    }
// === Compound assignment ===

    @Test
    void compoundAddAssignment() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        assertThat(ExecutionMode.INTERPRETED.eval("{ x += 5; x; }", vars)).isEqualTo(15);
    }

    @Test
    void compoundSubtractAssignment() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        assertThat(ExecutionMode.INTERPRETED.eval("{ x -= 3; x; }", vars)).isEqualTo(7);
    }

    @Test
    void compoundMultiplyAssignment() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 4));
        assertThat(ExecutionMode.INTERPRETED.eval("{ x *= 3; x; }", vars)).isEqualTo(12);
    }

    @Test
    void compoundStringConcatAssignment() {
        Map<String, Object> vars = new HashMap<>(Map.of("s", "hello"));
        assertThat(ExecutionMode.INTERPRETED.eval("{ s += \" world\"; s; }", vars)).isEqualTo("hello world");
    }

// === Pre/post increment/decrement ===

    @Test
    void preIncrement() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(ExecutionMode.INTERPRETED.eval("++x", vars)).isEqualTo(6);
        assertThat(vars.get("x")).isEqualTo(6);
    }

    @Test
    void preDecrement() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(ExecutionMode.INTERPRETED.eval("--x", vars)).isEqualTo(4);
        assertThat(vars.get("x")).isEqualTo(4);
    }

    @Test
    void postIncrementReturnsOldValue() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(ExecutionMode.INTERPRETED.eval("x++", vars)).isEqualTo(5);
        assertThat(vars.get("x")).isEqualTo(6);
    }

    @Test
    void postDecrementReturnsOldValue() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(ExecutionMode.INTERPRETED.eval("x--", vars)).isEqualTo(5);
        assertThat(vars.get("x")).isEqualTo(4);
    }

    @Test
    void incrementInExpression() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(ExecutionMode.INTERPRETED.eval("{ y = x++; y + x; }", vars)).isEqualTo(11);
    }

// === For loops ===

    @Test
    void classicForLoop() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        ExecutionMode.INTERPRETED.eval("{ for (int i = 0; i < 5; i++) { sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @Test
    void forLoopWithBreak() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        ExecutionMode.INTERPRETED.eval(
                "{ for (int i = 0; i < 100; i++) { if (i >= 5) { break; } sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @Test
    void forLoopWithContinue() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        ExecutionMode.INTERPRETED.eval(
                "{ for (int i = 0; i < 10; i++) { if (i % 2 == 0) { continue; } sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(25);
    }

    @Test
    void enhancedForLoop() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(1, 2, 3, 4, 5));
        vars.put("sum", 0);
        ExecutionMode.INTERPRETED.eval("{ for (int x : list) { sum += x; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(15);
    }

    @Test
    void enhancedForWithBreak() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(1, 2, 3, 4, 5));
        vars.put("sum", 0);
        ExecutionMode.INTERPRETED.eval(
                "{ for (int x : list) { if (x > 3) { break; } sum += x; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(6);
    }

    @Test
    void enhancedForWithVar() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        ExecutionMode.INTERPRETED.eval(
                "{ for (var x : list) { result.add(x.toUpperCase()); } }", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("A", "B", "C"));
    }

    @Test
    void enhancedForOverPrimitiveArray() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        vars.put("sum", 0);
        ExecutionMode.INTERPRETED.eval(
                "{ for (int x : arr) { sum += x; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(60);
    }

    @Test
    void nestedForLoops() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        ExecutionMode.INTERPRETED.eval(
                "{ for (int i = 0; i < 3; i++) { for (int j = 0; j < 3; j++) { sum += 1; } } }", vars);
        assertThat(vars.get("sum")).isEqualTo(9);
    }

    @Test
    void nestedForBreakOnlyInner() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("count", 0);
        ExecutionMode.INTERPRETED.eval(
                "{ for (int i = 0; i < 3; i++) { for (int j = 0; j < 10; j++) { if (j >= 2) { break; } count += 1; } } }", vars);
        assertThat(vars.get("count")).isEqualTo(6);
    }

// === While loops ===

    @Test
    void whileLoop() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0, "sum", 0));
        ExecutionMode.INTERPRETED.eval("{ while (x < 5) { sum += x; x++; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @Test
    void whileWithBreak() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0, "sum", 0));
        ExecutionMode.INTERPRETED.eval(
                "{ while (true) { if (x >= 5) { break; } sum += x; x++; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @Test
    void doWhileLoop() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0, "sum", 0));
        ExecutionMode.INTERPRETED.eval("{ do { sum += x; x++; } while (x < 5); }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @Test
    void doWhileExecutesAtLeastOnce() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0));
        ExecutionMode.INTERPRETED.eval("{ do { x = 42; } while (false); }", vars);
        assertThat(vars.get("x")).isEqualTo(42);
    }

// === Object creation ===

    @Test
    void newArrayList() {
        Object result = ExecutionMode.INTERPRETED.eval("new ArrayList()", new HashMap<>());
        assertThat(result).isInstanceOf(java.util.ArrayList.class);
        assertThat(result).isEqualTo(new java.util.ArrayList<>());
    }

    @Test
    void newHashMap() {
        assertThat(ExecutionMode.INTERPRETED.eval("new HashMap()", new HashMap<>()))
                .isInstanceOf(java.util.HashMap.class);
    }

    @Test
    void newObjectCreationAndMethodCall() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", new java.util.ArrayList<>());
        ExecutionMode.INTERPRETED.eval("{ list.add(new ArrayList()); list.add(new HashMap()); }", vars);
        @SuppressWarnings("unchecked")
        java.util.List<Object> list = (java.util.List<Object>) vars.get("list");
        assertThat(list).hasSize(2);
        assertThat(list.get(0)).isInstanceOf(java.util.ArrayList.class);
        assertThat(list.get(1)).isInstanceOf(java.util.HashMap.class);
    }

    @Test
    void newWithConstructorArgs() {
        Foo                 foo  = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(ExecutionMode.INTERPRETED.eval("new String(\"hello\")", vars))
                .isEqualTo("hello");
    }

// === MVEL-specific syntax ===

    @Test
    void compactWithReturnsSameObject() {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        Object result = ExecutionMode.INTERPRETED.eval("foo{name = \"alice\"}", vars);
        assertThat(result).isSameAs(foo);
        assertThat(foo.getName()).isEqualTo("alice");
    }

    @Test
    void compactWithMultipleProperties() {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        Object result = ExecutionMode.INTERPRETED.eval("foo{name = \"bob\", countTest = 42}", vars);
        assertThat(foo.getName()).isEqualTo("bob");
        assertThat(foo.getCountTest()).isEqualTo(42);
        assertThat(result).isSameAs(foo);
    }

    @Test
    void modifyExecutesBodyStatements() {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        ExecutionMode.INTERPRETED.eval(
                "{ modify (foo) { foo.setName(\"carol\"); foo.setCountTest(99); } }", vars);
        assertThat(foo.getName()).isEqualTo("carol");
        assertThat(foo.getCountTest()).isEqualTo(99);
    }

    @Test
    void withExecutesBodyStatements() {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        ExecutionMode.INTERPRETED.eval(
                "{ with (foo) { foo.setName(\"dave\"); foo.setCountTest(77); } }", vars);
        assertThat(foo.getName()).isEqualTo("dave");
        assertThat(foo.getCountTest()).isEqualTo(77);
    }

// === Multi-dot type resolution ===

    @Test
    void fullyQualifiedStaticMethodCall() {
        Object result = ExecutionMode.INTERPRETED.eval("java.util.List.of(1, 2, 3)", new HashMap<>());
        assertThat(result).isEqualTo(List.of(1, 2, 3));
        assertThat(result).isInstanceOf(List.class);
    }

    @Test
    void fullyQualifiedStaticField() {
        assertThat(ExecutionMode.INTERPRETED.eval("java.lang.Integer.MAX_VALUE", new HashMap<>()))
                .isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void fullyQualifiedChainedMethodCall() {
        Object result = ExecutionMode.INTERPRETED.eval("java.util.List.of(1, 2, 3).size()", new HashMap<>());
        assertThat(result).isEqualTo(3);
    }

    @Test
    void unresolvedFqcnThrows() {
        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                () -> ExecutionMode.INTERPRETED.eval("com.nonexistent.Foo", new HashMap<>())))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Cannot resolve type");
    }

// === Switch/case ===

    @Test
    void switchMatchesCorrectCase() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 2, "result", ""));
        ExecutionMode.INTERPRETED.eval(
                "{ switch (x) { case 1: result = \"one\"; break; case 2: result = \"two\"; break; case 3: result = \"three\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("two");
    }

    @Test
    void switchDefaultWhenNoMatch() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 99, "result", ""));
        ExecutionMode.INTERPRETED.eval(
                "{ switch (x) { case 1: result = \"one\"; break; default: result = \"other\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("other");
    }

    @Test
    void switchEmptyLabelFallThrough() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 1, "result", ""));
        ExecutionMode.INTERPRETED.eval(
                "{ switch (x) { case 1: case 2: result = \"one or two\"; break; case 3: result = \"three\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("one or two");
    }

    @Test
    void switchFallThroughExecutesBothBlocks() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 1, "count", 0));
        ExecutionMode.INTERPRETED.eval(
                "{ switch (x) { case 1: count = count + 10; case 2: count = count + 1; break; case 3: count = count + 100; break; } }", vars);
        assertThat(vars.get("count")).isEqualTo(11);
    }

    @Test
    void switchWithStringSelector() {
        Map<String, Object> vars = new HashMap<>(Map.of("s", "hello", "result", 0));
        ExecutionMode.INTERPRETED.eval(
                "{ switch (s) { case \"hello\": result = 1; break; case \"world\": result = 2; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo(1);
    }

    @Test
    void switchNoMatchLeavesUnchanged() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5, "result", "none"));
        ExecutionMode.INTERPRETED.eval(
                "{ switch (x) { case 1: result = \"one\"; break; case 2: result = \"two\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("none");
    }

// === Try/catch/finally ===

    @Test
    void tryCatchNoException() {
        Map<String, Object> vars = new HashMap<>(Map.of("result", ""));
        ExecutionMode.INTERPRETED.eval(
                "{ try { result = \"tried\"; } catch (Exception e) { result = \"caught\"; } }", vars);
        assertThat(vars.get("result")).isEqualTo("tried");
    }

    @Test
    void tryCatchCatchesException() {
        Map<String, Object> vars = new HashMap<>(Map.of("result", ""));
        vars.put("obj", null);
        ExecutionMode.INTERPRETED.eval(
                "{ try { obj.toString(); result = \"not reached\"; } catch (Exception e) { result = \"caught\"; } }", vars);
        assertThat(vars.get("result")).isEqualTo("caught");
    }

    @Test
    void tryFinallyAlwaysRuns() {
        Map<String, Object> vars = new HashMap<>(Map.of("result", "", "cleanup", false));
        ExecutionMode.INTERPRETED.eval(
                "{ try { result = \"tried\"; } finally { cleanup = true; } }", vars);
        assertThat(vars.get("result")).isEqualTo("tried");
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }

    @Test
    void tryCatchFinallyAllExecute() {
        Map<String, Object> vars = new HashMap<>(Map.of("result", "", "cleanup", false));
        vars.put("obj", null);
        ExecutionMode.INTERPRETED.eval(
                "{ try { obj.toString(); } catch (Exception e) { result = \"caught\"; } finally { cleanup = true; } }", vars);
        assertThat(vars.get("result")).isEqualTo("caught");
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }

    @Test
    void tryCatchExceptionVariableAccessible() {
        Map<String, Object> vars = new HashMap<>(Map.of("msg", ""));
        ExecutionMode.INTERPRETED.eval(
                "{ try { throw \"boom\"; } catch (Exception e) { msg = e.getMessage(); } }", vars);
        assertThat(vars.get("msg")).isEqualTo("boom");
    }

    @Test
    void finallyRunsWhenExceptionPropagates() {
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false, "caught", false));
        vars.put("obj", null);
        ExecutionMode.INTERPRETED.eval(
                "{ try { try { obj.toString(); } finally { cleanup = true; } } catch (Exception e) { caught = true; } }", vars);
        assertThat(vars.get("cleanup")).isEqualTo(true);
        assertThat(vars.get("caught")).isEqualTo(true);
    }

    @Test
    void finallyRunsWhenCatchBodyReturns() {
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false));
        vars.put("obj", null);
        Object result = ExecutionMode.INTERPRETED.eval(
                "{ try { obj.toString(); } catch (Exception e) { cleanup = true; return 42; } finally { cleanup = cleanup; } }", vars);
        assertThat(result).isEqualTo(42);
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }

    @Test
    void finallyRunsWhenCatchBodyThrows() {
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false, "outerCaught", false));
        vars.put("obj", null);
        ExecutionMode.INTERPRETED.eval(
                "{ try { try { obj.toString(); } catch (Exception e) { throw \"rethrown\"; } finally { cleanup = true; } } catch (Exception e) { outerCaught = true; } }", vars);
        assertThat(vars.get("cleanup")).isEqualTo(true);
        assertThat(vars.get("outerCaught")).isEqualTo(true);
    }

    @Test
    void returnInsideTryPropagatesValue() {
        Object result = ExecutionMode.INTERPRETED.eval(
                "{ try { return 42; } finally { } }", new HashMap<>());
        assertThat(result).isEqualTo(42);
    }

    @Test
    void finallyRunsOnReturn() {
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false));
        ExecutionMode.INTERPRETED.eval(
                "{ try { return 42; } finally { cleanup = true; } }", vars);
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }

// === Array creation ===

    @Test
    void newSizedIntArray() {
        Object result = ExecutionMode.INTERPRETED.eval("new int[3]", new HashMap<>());
        assertThat(result).isInstanceOf(int[].class);
        assertThat(((int[]) result).length).isEqualTo(3);
    }

    @Test
    void newSizedStringArray() {
        Object result = ExecutionMode.INTERPRETED.eval("new String[2]", new HashMap<>());
        assertThat(result).isInstanceOf(String[].class);
        assertThat(((String[]) result).length).isEqualTo(2);
    }

    @Test
    void newInitializedStringArray() {
        Object result = ExecutionMode.INTERPRETED.eval("new String[]{\"a\", \"b\", \"c\"}", new HashMap<>());
        assertThat(result).isEqualTo(new String[]{"a", "b", "c"});
    }

    @Test
    void newInitializedIntArray() {
        Object result = ExecutionMode.INTERPRETED.eval("new int[]{1, 2, 3}", new HashMap<>());
        assertThat(result).isEqualTo(new int[]{1, 2, 3});
    }

    @Test
    void newSizedArrayWithExpression() {
        Object result = ExecutionMode.INTERPRETED.eval("new int[2 + 3]", new HashMap<>());
        assertThat(result).isInstanceOf(int[].class);
        assertThat(((int[]) result).length).isEqualTo(5);
    }

    @Test
    void newObjectArrayWithMixedTypes() {
        Object result = ExecutionMode.INTERPRETED.eval("new Object[]{1, \"two\", 3.0}", new HashMap<>());
        assertThat(result).isEqualTo(new Object[]{1, "two", 3.0});
    }

    @Test
    void arrayElementAccessAfterCreation() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        assertThat(ExecutionMode.INTERPRETED.eval("arr[1]", vars)).isEqualTo(20);
    }

// === Loops + lambdas combined ===

    @Test
    void forLoopBuildingListWithLambda() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("names", List.of("alice", "bob", "charlie"));
        vars.put("result", new java.util.ArrayList<>());
        ExecutionMode.INTERPRETED.eval(
                "{ for (var name : names) { " +
                "    result.add(name.toUpperCase()); " +
                "} }", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("ALICE", "BOB", "CHARLIE"));
    }

    @Test
    void returnFromInsideForLoop() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "{ for (int i = 0; i < 100; i++) { if (i == 42) { return i; } } return -1; }",
                new HashMap<>()))
                .isEqualTo(42);
    }
// === Array/List/Map indexing ===

    @Test
    void listIndexAccess() {
        assertThat(ExecutionMode.INTERPRETED.eval("list[0]",
                                                  new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("a");
    }

    @Test
    void listIndexAccessLastElement() {
        assertThat(ExecutionMode.INTERPRETED.eval("list[2]",
                                                  new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("c");
    }

    @Test
    void mapKeyAccess() {
        assertThat(ExecutionMode.INTERPRETED.eval("map[\"key\"]",
                                                  new HashMap<>(Map.of("map", Map.of("key", "value")))))
                .isEqualTo("value");
    }

    @Test
    void mapKeyAccessWithVariable() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("map", Map.of("name", "alice"));
        vars.put("k", "name");
        assertThat(ExecutionMode.INTERPRETED.eval("map[k]", vars))
                .isEqualTo("alice");
    }

    @Test
    void stringCharAccess() {
        assertThat(ExecutionMode.INTERPRETED.eval("s[0]",
                                                  new HashMap<>(Map.of("s", "hello"))))
                .isEqualTo('h');
    }

    @Test
    void arrayAccess() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        assertThat(ExecutionMode.INTERPRETED.eval("arr[1]", vars))
                .isEqualTo(20);
    }

    @Test
    void nestedIndexAccess() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("matrix", List.of(List.of(1, 2), List.of(3, 4)));
        assertThat(ExecutionMode.INTERPRETED.eval("matrix[1][0]", vars))
                .isEqualTo(3);
    }

    @Test
    void indexAccessInLoop() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(10, 20, 30));
        vars.put("sum", 0);
        ExecutionMode.INTERPRETED.eval(
                "{ for (int i = 0; i < 3; i++) { sum += list[i]; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(60);
    }

// === instanceof ===

    @Test
    void instanceOfTrue() {
        assertThat(ExecutionMode.INTERPRETED.eval("x instanceof String",
                                                  new HashMap<>(Map.of("x", "hello"))))
                .isEqualTo(true);
    }

    @Test
    void instanceOfFalse() {
        assertThat(ExecutionMode.INTERPRETED.eval("x instanceof String",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(false);
    }

    @Test
    void instanceOfNull() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        assertThat(ExecutionMode.INTERPRETED.eval("x instanceof String", vars))
                .isEqualTo(false);
    }

    @Test
    void instanceOfImportedType() {
        assertThat(ExecutionMode.INTERPRETED.eval("x instanceof Integer",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(true);
    }

// === Cast ===

    @Test
    void castIntToDouble() {
        assertThat(ExecutionMode.INTERPRETED.eval("(double) x",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(42.0);
    }

    @Test
    void castDoubleToInt() {
        assertThat(ExecutionMode.INTERPRETED.eval("(int) x",
                                                  new HashMap<>(Map.of("x", 3.14))))
                .isEqualTo(3);
    }

    @Test
    void castToString() {
        assertThat(ExecutionMode.INTERPRETED.eval("(String) x",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo("42");
    }
// === Static method calls ===

    @Test
    void staticMethodCallListOf() {
        assertThat(ExecutionMode.INTERPRETED.eval("List.of(1, 2, 3)", new HashMap<>()))
                .isEqualTo(List.of(1, 2, 3));
    }

    @Test
    void staticMethodCallMathMax() {
        assertThat(ExecutionMode.INTERPRETED.eval("Math.max(a, b)",
                                                  new HashMap<>(Map.of("a", 10, "b", 20))))
                .isEqualTo(20);
    }

    @Test
    void staticMethodCallMathMin() {
        assertThat(ExecutionMode.INTERPRETED.eval("Math.min(3, 7)", new HashMap<>()))
                .isEqualTo(3);
    }

    @Test
    void staticMethodCallChained() {
        assertThat(ExecutionMode.INTERPRETED.eval("String.valueOf(42).length()", new HashMap<>()))
                .isEqualTo(2);
    }

    @Test
    void staticFieldAccess() {
        assertThat(ExecutionMode.INTERPRETED.eval("Integer.MAX_VALUE", new HashMap<>()))
                .isEqualTo(Integer.MAX_VALUE);
    }

// === Typed lambda parameters ===

    @Test
    void typedLambdaParameter() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map((String x) -> x.toUpperCase()).toList()",
                new HashMap<>(Map.of("list", List.of("hello", "world")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @Test
    void typedLambdaMultipleParams() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().reduce(0, (Integer a, Integer b) -> a + b)",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(6);
    }

    @Test
    void typedLambdaWithBlockBody() {
        assertThat(ExecutionMode.INTERPRETED.eval(
                "list.stream().map((String x) -> { return x.length(); }).toList()",
                new HashMap<>(Map.of("list", List.of("hi", "hello", "!")))))
                .isEqualTo(List.of(2, 5, 1));
    }
// === Type parity — arithmetic must preserve types ===

    @Test
    void intPlusIntStaysInt() {
        Object result = ExecutionMode.INTERPRETED.eval("a + b", new HashMap<>(Map.of("a", 3, "b", 4)));
        assertThat(result).isEqualTo(7);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @Test
    void longPlusLongStaysLong() {
        Object result = ExecutionMode.INTERPRETED.eval("a + b", new HashMap<>(Map.of("a", 3L, "b", 4L)));
        assertThat(result).isEqualTo(7L);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }

    @Test
    void doublePlusDoubleStaysDouble() {
        Object result = ExecutionMode.INTERPRETED.eval("a + b", new HashMap<>(Map.of("a", 3.0, "b", 4.0)));
        assertThat(result).isEqualTo(7.0);
        assertThat(result.getClass()).isEqualTo(Double.class);
    }

    @Test
    void intPlusDoubleWidensToDouble() {
        Object result = ExecutionMode.INTERPRETED.eval("a + b", new HashMap<>(Map.of("a", 3, "b", 4.0)));
        assertThat(result).isEqualTo(7.0);
        assertThat(result.getClass()).isEqualTo(Double.class);
    }

    @Test
    void intPlusLongWidensToLong() {
        Object result = ExecutionMode.INTERPRETED.eval("a + b", new HashMap<>(Map.of("a", 3, "b", 4L)));
        assertThat(result).isEqualTo(7L);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }

    @Test
    void intTimesIntStaysInt() {
        Object result = ExecutionMode.INTERPRETED.eval("a * b", new HashMap<>(Map.of("a", 3, "b", 4)));
        assertThat(result).isEqualTo(12);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @Test
    void intDivIntStaysInt() {
        Object result = ExecutionMode.INTERPRETED.eval("10 / 3", new HashMap<>());
        assertThat(result).isEqualTo(3);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @Test
    void incrementPreservesIntType() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        ExecutionMode.INTERPRETED.eval("x++", vars);
        assertThat(vars.get("x")).isEqualTo(6);
        assertThat(vars.get("x").getClass()).isEqualTo(Integer.class);
    }

    @Test
    void incrementPreservesLongType() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5L));
        ExecutionMode.INTERPRETED.eval("x++", vars);
        assertThat(vars.get("x")).isEqualTo(6L);
        assertThat(vars.get("x").getClass()).isEqualTo(Long.class);
    }

    @Test
    void compoundAddPreservesIntType() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        ExecutionMode.INTERPRETED.eval("{ x += 5; }", vars);
        assertThat(vars.get("x")).isEqualTo(15);
        assertThat(vars.get("x").getClass()).isEqualTo(Integer.class);
    }

    @Test
    void bigDecimalNotCreatedFromIntArithmetic() {
        Object result = ExecutionMode.INTERPRETED.eval("a + b * c",
                                                       new HashMap<>(Map.of("a", 10, "b", 20, "c", 30)));
        assertThat(result).isEqualTo(610);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @Test
    void bigDecimalPreservedWhenInputIsBigDecimal() {
        Object result = ExecutionMode.INTERPRETED.eval("a + b",
                                                       new HashMap<>(Map.of("a", new java.math.BigDecimal("1.5"), "b", new java.math.BigDecimal("2.5"))));
        assertThat(result).isEqualTo(new java.math.BigDecimal("4.0"));
        assertThat(result.getClass()).isEqualTo(java.math.BigDecimal.class);
    }

    @Test
    void forLoopIncrementStaysInt() {
        Map<String, Object> vars = new HashMap<>(Map.of("sum", 0));
        ExecutionMode.INTERPRETED.eval(
                "{ for (int i = 0; i < 100; i++) { sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(4950);
        assertThat(vars.get("sum").getClass()).isEqualTo(Integer.class);
    }

// === Semicolon in string literal (not a block) ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void semicolonInStringLiteralIsNotBlock(ExecutionMode mode) {
        assertEval(mode, "\"hello; world\"", "hello; world");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void semicolonInStringConcatenation(ExecutionMode mode) {
        assertEval(mode, "\"a; b\" + \"c; d\"", "a; bc; d");
    }

// === Null-safe navigation ===

    @Test
    void nullSafePropertyOnNull() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        assertThat(ExecutionMode.INTERPRETED.eval("foo!.bar", vars)).isNull();
    }

    @Test
    void nullSafePropertyOnNonNull() {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(ExecutionMode.INTERPRETED.eval("foo!.name", vars)).isEqualTo("dog");
    }

    @Test
    void nullSafeMethodOnNull() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("str", null);
        assertThat(ExecutionMode.INTERPRETED.eval("str!.length()", vars)).isNull();
    }

    @Test
    void nullSafeMethodOnNonNull() {
        Map<String, Object> vars = new HashMap<>(Map.of("str", "hello"));
        assertThat(ExecutionMode.INTERPRETED.eval("str!.length()", vars)).isEqualTo(5);
    }

    @Test
    void chainedNullSafeAllNull() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        assertThat(ExecutionMode.INTERPRETED.eval("foo!.bar!.name", vars)).isNull();
    }

    @Test
    void chainedNullSafeFirstNonNull() {
        Foo foo = new Foo();
        foo.setBar(null);
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        assertThat(ExecutionMode.INTERPRETED.eval("foo!.bar!.name", vars)).isNull();
    }

    @Test
    void nullSafeInTernary() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("str", null);
        assertThat(ExecutionMode.INTERPRETED.eval("str!.length() != null ? str!.length() : -1", vars))
                .isEqualTo(-1);
    }

    @Test
    void nullSafeOnNonNullChainedMethodResult() {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(ExecutionMode.INTERPRETED.eval("foo!.bar!.name", vars)).isEqualTo("dog");
    }

    @Test
    void intComparisonDoesNotWidenToDouble() {
        Object result = ExecutionMode.INTERPRETED.eval("a < b", new HashMap<>(Map.of("a", 3, "b", 5)));
        assertThat(result).isEqualTo(true);
        assertThat(result.getClass()).isEqualTo(Boolean.class);
    }


}
