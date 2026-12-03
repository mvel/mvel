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

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralReturnsMutableList(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "list literal returns Arrays.ArrayList instead of ArrayList");
        Object result = mode.eval("[1, 2, 3]", new HashMap<>());
        assertThat(result).isInstanceOf(java.util.ArrayList.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralWithNullElement(ExecutionMode mode) {
        Object result = mode.eval("[1, null, 3]", new HashMap<>());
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

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndInt(ExecutionMode mode) {
        Object result = mode.eval("a & b", new HashMap<>(Map.of("a", 0xFF, "b", 0x0F)));
        assertThat(result).isEqualTo(0x0F);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOrInt(ExecutionMode mode) {
        Object result = mode.eval("a | b", new HashMap<>(Map.of("a", 0xF0, "b", 0x0F)));
        assertThat(result).isEqualTo(0xFF);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseXorInt(ExecutionMode mode) {
        Object result = mode.eval("a ^ b", new HashMap<>(Map.of("a", 0xFF, "b", 0x0F)));
        assertThat(result).isEqualTo(0xF0);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndLongWidens(ExecutionMode mode) {
        Object result = mode.eval("a & b", new HashMap<>(Map.of("a", 0xFFL, "b", 0x0F)));
        assertThat(result).isEqualTo(0x0FL);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }

    // === Division by zero ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intDivisionByZeroThrows(ExecutionMode mode) {
        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                () -> mode.eval("10 / 0", new HashMap<>())))
                .isInstanceOf(RuntimeException.class);
    }

    // === String escape sequences ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithNewline(ExecutionMode mode) {
        Object result = mode.eval("\"hello\\nworld\"", new HashMap<>());
        assertThat(result).isEqualTo("hello\nworld");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithTab(ExecutionMode mode) {
        Object result = mode.eval("\"a\\tb\"", new HashMap<>());
        assertThat(result).isEqualTo("a\tb");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithEscapedQuote(ExecutionMode mode) {
        Object result = mode.eval("\"say \\\"hi\\\"\"", new HashMap<>());
        assertThat(result).isEqualTo("say \"hi\"");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithBackslash(ExecutionMode mode) {
        Object result = mode.eval("\"a\\\\b\"", new HashMap<>());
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

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentReturnsValue(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 0);
        Object result = mode.eval("x = 5", vars);
        assertThat(result).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentMutatesMap(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 0);
        mode.eval("x = 5", vars);
        assertThat(vars.get("x")).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentCreatesNewVariable(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "in-expression variable assignment");
        Map<String, Object> vars   = new HashMap<>();
        Object              result = mode.eval("x = 10", vars);
        assertThat(result).isEqualTo(10);
        assertThat(vars.get("x")).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentWithExpression(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "in-expression variable assignment");
        Map<String, Object> vars   = new HashMap<>(Map.of("a", 3, "b", 4));
        Object              result = mode.eval("x = a + b", vars);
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

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaForEachSideEffect(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        mode.eval(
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

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaWithReturn(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { return x + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(2, 3, 4));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaIfElseReturn(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { if (x > 0) { return x; } else { return -x; } }).toList()",
                new HashMap<>(Map.of("list", List.of(-3, -1, 2, 5)))))
                .isEqualTo(List.of(3, 1, 2, 5));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaIfWithoutElseFallThrough(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { if (x > 0) { return x; } return -x; }).toList()",
                new HashMap<>(Map.of("list", List.of(-3, 2)))))
                .isEqualTo(List.of(3, 2));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnDoesNotLeakFromInnerLambda(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { return x * 2; }).map(x -> { return x + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaMultipleStatements(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { y = x * 2; return y + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaLocalVarDeclaration(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { int y = x * 2; return y + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaReturnVoid(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        mode.eval(
                "list.forEach(x -> { result.add(x.toUpperCase()); return; })", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("A", "B", "C"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaNestedIfReturn(ExecutionMode mode) {
        Map<String, Object> vars1 = new HashMap<>(Map.of("a", true, "b", true));
        assertThat(mode.eval(
                "{ if (a) { if (b) { return 1; } return 2; } return 3; }", vars1))
                .isEqualTo(1);

        Map<String, Object> vars2 = new HashMap<>(Map.of("a", true, "b", false));
        assertThat(mode.eval(
                "{ if (a) { if (b) { return 1; } return 2; } return 3; }", vars2))
                .isEqualTo(2);

        Map<String, Object> vars3 = new HashMap<>(Map.of("a", false, "b", true));
        assertThat(mode.eval(
                "{ if (a) { if (b) { return 1; } return 2; } return 3; }", vars3))
                .isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockCompletionValue(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(mode.eval("{ x = 1; x + 2; }", new HashMap<>()))
                .isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockWithLocalVar(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(mode.eval("{ int x = 5; x + 1; }", new HashMap<>()))
                .isEqualTo(6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockWithReturn(ExecutionMode mode) {
        assertThat(mode.eval("{ return 42; }", new HashMap<>()))
                .isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockReturnShortCircuits(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("result", new java.util.ArrayList<>());
        assertThat(mode.eval(
                "{ result.add(1); return 99; result.add(2); }", vars))
                .isEqualTo(99);
        assertThat(vars.get("result")).isEqualTo(List.of(1));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaWithFilterAndReturn(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().filter(x -> { return x > 2; }).map(x -> { return x * 10; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4)))))
                .isEqualTo(List.of(30, 40));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaMultiParamReduce(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().reduce(0, (a, b) -> { return a + b; })",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5)))))
                .isEqualTo(15);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaParamMutation(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { x = x + 10; return x; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(11, 12, 13));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedExpressionAndBlockBodyLambdas(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().filter(x -> x > 1).map(x -> { return x * 10; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(20, 30));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodySideEffectsThenReturn(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b"));
        vars.put("log", new java.util.ArrayList<>());
        mode.eval(
                "list.forEach(x -> { log.add(x); log.add(x.toUpperCase()); })", vars);
        assertThat(vars.get("log")).isEqualTo(List.of("a", "A", "b", "B"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void varDeclarationInBlock(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(mode.eval(
                "{ var x = 10; var y = 20; x + y; }", new HashMap<>()))
                .isEqualTo(30);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multipleVarDeclarationsInOneStatement(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(mode.eval(
                "{ int x = 3, y = 4; x + y; }", new HashMap<>()))
                .isEqualTo(7);
    }
// === Method references ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unboundMethodReference(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        assertThat(mode.eval(
                "list.stream().map(String::toUpperCase).toList()",
                new HashMap<>(Map.of("list", List.of("hello", "world")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void boundMethodReference(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        Foo foo = new Foo();
        foo.setName("test");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("foo", foo);
        assertThat(mode.eval(
                "list.stream().map(foo::toUC).toList()", vars))
                .isEqualTo(List.of("A", "B", "C"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodReference(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        assertThat(mode.eval(
                "list.stream().map(Integer::parseInt).toList()",
                new HashMap<>(Map.of("list", List.of("1", "2", "3")))))
                .isEqualTo(List.of(1, 2, 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceWithFilter(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("hello", "", "world", ""));
        assertThat(mode.eval(
                "list.stream().filter(s -> s.length() > 0).map(String::toUpperCase).toList()", vars))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceChained(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        assertThat(mode.eval(
                "list.stream().map(String::trim).map(String::toUpperCase).toList()",
                new HashMap<>(Map.of("list", List.of(" hello ", " world ")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceForEach(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        mode.eval("list.forEach(result::add)", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("a", "b", "c"));
    }
// === Edge cases: captures, scoping, nesting ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void capturedVariableLiveReference(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 10);
        vars.put("list", List.of(1, 2, 3));
        assertThat(mode.eval(
                "list.stream().map(n -> n + x).toList()", vars))
                .isEqualTo(List.of(11, 12, 13));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedBlockLambdasWithCapture(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { int doubled = x * 2; return doubled + offset; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3), "offset", 100))))
                .isEqualTo(List.of(102, 104, 106));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaWithMethodRefInChain(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { return x + suffix; }).map(String::toUpperCase).toList()",
                new HashMap<>(Map.of("list", List.of("hello", "world"), "suffix", "!"))))
                .isEqualTo(List.of("HELLO!", "WORLD!"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deeplyNestedIfElseInLambda(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        Map<String, Object> vars = new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5, 6)));
        assertThat(mode.eval(
                "list.stream().map(x -> { " +
                "  if (x < 2) { return \"tiny\"; } " +
                "  else { if (x < 4) { return \"small\"; } " +
                "  else { return \"big\"; } } " +
                "}).toList()", vars))
                .isEqualTo(List.of("tiny", "small", "small", "big", "big", "big"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaMultipleLocalVars(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map(x -> { int a = x + 1; int b = a * 2; return b; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(4, 6, 8));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnFromOuterBlockDoesNotAffectLambda(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(mode.eval(
                "{ result = list.stream().map(x -> { return x * 2; }).toList(); return result; }",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(2, 4, 6));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyBlockReturnsNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(mode.eval("{ }", new HashMap<>()))
                .isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockWithOnlyLocalVarDeclaration(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(mode.eval("{ int x = 42; }", new HashMap<>()))
                .isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ifWithoutElseReturnsFalsePathNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(mode.eval(
                "{ if (false) { return 42; } }", new HashMap<>()))
                .isNull();
    }
// === Hardest edge cases: scope boundary integrity ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnInFilterBlockDoesNotLeakToMap(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream()" +
                "    .filter(x -> { if (x > 2) { return true; } return false; })" +
                "    .map(x -> { return x * 10; })" +
                "    .toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5)))))
                .isEqualTo(List.of(30, 40, 50));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaCaptureMutatedBySiblingLambda(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("counter", new java.util.concurrent.atomic.AtomicInteger(0));
        mode.eval(
                "list.forEach(x -> counter.incrementAndGet())", vars);
        assertThat(((java.util.concurrent.atomic.AtomicInteger) vars.get("counter")).get())
                .isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceAndBlockBodyMixed(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream()" +
                "    .map(String::trim)" +
                "    .filter(s -> { return s.length() > 0; })" +
                "    .map(String::toUpperCase)" +
                "    .toList()",
                new HashMap<>(Map.of("list", List.of(" hello ", "  ", " world ", "")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyReduceWithAccumulator(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().reduce(\"\", (acc, x) -> { " +
                "  if (acc.length() > 0) { return acc + \",\" + x; } " +
                "  return x; " +
                "})",
                new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("a,b,c");
    }
// === Compound assignment ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundAddAssignment(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        assertThat(mode.eval("{ x += 5; x; }", vars)).isEqualTo(15);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundSubtractAssignment(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        assertThat(mode.eval("{ x -= 3; x; }", vars)).isEqualTo(7);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundMultiplyAssignment(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 4));
        assertThat(mode.eval("{ x *= 3; x; }", vars)).isEqualTo(12);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundStringConcatAssignment(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("s", "hello"));
        assertThat(mode.eval("{ s += \" world\"; s; }", vars)).isEqualTo("hello world");
    }

// === Pre/post increment/decrement ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preIncrement(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(mode.eval("++x", vars)).isEqualTo(6);
        assertThat(vars.get("x")).isEqualTo(6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preDecrement(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(mode.eval("--x", vars)).isEqualTo(4);
        assertThat(vars.get("x")).isEqualTo(4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postIncrementReturnsOldValue(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "post-increment returns new value instead of old (bug)");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(mode.eval("x++", vars)).isEqualTo(5);
        assertThat(vars.get("x")).isEqualTo(6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postDecrementReturnsOldValue(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "post-decrement returns new value instead of old (bug)");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(mode.eval("x--", vars)).isEqualTo(5);
        assertThat(vars.get("x")).isEqualTo(4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementInExpression(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        assertThat(mode.eval("{ y = x++; y + x; }", vars)).isEqualTo(11);
    }

// === For loops ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classicForLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        mode.eval("{ for (int i = 0; i < 5; i++) { sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopWithBreak(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        mode.eval(
                "{ for (int i = 0; i < 100; i++) { if (i >= 5) { break; } sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopWithContinue(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        mode.eval(
                "{ for (int i = 0; i < 10; i++) { if (i % 2 == 0) { continue; } sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(25);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(1, 2, 3, 4, 5));
        vars.put("sum", 0);
        mode.eval("{ for (int x : list) { sum += x; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(15);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForWithBreak(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(1, 2, 3, 4, 5));
        vars.put("sum", 0);
        mode.eval(
                "{ for (int x : list) { if (x > 3) { break; } sum += x; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForWithVar(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        mode.eval(
                "{ for (var x : list) { result.add(x.toUpperCase()); } }", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("A", "B", "C"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForOverPrimitiveArray(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        vars.put("sum", 0);
        mode.eval(
                "{ for (int x : arr) { sum += x; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(60);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedForLoops(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        mode.eval(
                "{ for (int i = 0; i < 3; i++) { for (int j = 0; j < 3; j++) { sum += 1; } } }", vars);
        assertThat(vars.get("sum")).isEqualTo(9);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedForBreakOnlyInner(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("count", 0);
        mode.eval(
                "{ for (int i = 0; i < 3; i++) { for (int j = 0; j < 10; j++) { if (j >= 2) { break; } count += 1; } } }", vars);
        assertThat(vars.get("count")).isEqualTo(6);
    }

// === While loops ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void whileLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0, "sum", 0));
        mode.eval("{ while (x < 5) { sum += x; x++; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void whileWithBreak(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0, "sum", 0));
        mode.eval(
                "{ while (true) { if (x >= 5) { break; } sum += x; x++; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doWhileLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0, "sum", 0));
        mode.eval("{ do { sum += x; x++; } while (x < 5); }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doWhileExecutesAtLeastOnce(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0));
        mode.eval("{ do { x = 42; } while (false); }", vars);
        assertThat(vars.get("x")).isEqualTo(42);
    }

// === Object creation ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newArrayList(ExecutionMode mode) {
        Object result = mode.eval("new ArrayList()", new HashMap<>());
        assertThat(result).isInstanceOf(java.util.ArrayList.class);
        assertThat(result).isEqualTo(new java.util.ArrayList<>());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newHashMap(ExecutionMode mode) {
        assertThat(mode.eval("new HashMap()", new HashMap<>()))
                .isInstanceOf(java.util.HashMap.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newObjectCreationAndMethodCall(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", new java.util.ArrayList<>());
        mode.eval("{ list.add(new ArrayList()); list.add(new HashMap()); }", vars);
        @SuppressWarnings("unchecked")
        java.util.List<Object> list = (java.util.List<Object>) vars.get("list");
        assertThat(list).hasSize(2);
        assertThat(list.get(0)).isInstanceOf(java.util.ArrayList.class);
        assertThat(list.get(1)).isInstanceOf(java.util.HashMap.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newWithConstructorArgs(ExecutionMode mode) {
        Foo                 foo  = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(mode.eval("new String(\"hello\")", vars))
                .isEqualTo("hello");
    }

// === MVEL-specific syntax ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compactWithReturnsSameObject(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "MVEL compact-with/modify/with syntax");
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        Object result = mode.eval("foo{name = \"alice\"}", vars);
        assertThat(result).isSameAs(foo);
        assertThat(foo.getName()).isEqualTo("alice");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compactWithMultipleProperties(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "MVEL compact-with/modify/with syntax");
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        Object result = mode.eval("foo{name = \"bob\", countTest = 42}", vars);
        assertThat(foo.getName()).isEqualTo("bob");
        assertThat(foo.getCountTest()).isEqualTo(42);
        assertThat(result).isSameAs(foo);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void modifyExecutesBodyStatements(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "MVEL compact-with/modify/with syntax");
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        mode.eval(
                "{ modify (foo) { foo.setName(\"carol\"); foo.setCountTest(99); } }", vars);
        assertThat(foo.getName()).isEqualTo("carol");
        assertThat(foo.getCountTest()).isEqualTo(99);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withExecutesBodyStatements(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        mode.eval(
                "{ with (foo) { foo.setName(\"dave\"); foo.setCountTest(77); } }", vars);
        assertThat(foo.getName()).isEqualTo("dave");
        assertThat(foo.getCountTest()).isEqualTo(77);
    }

// === Multi-dot type resolution ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedStaticMethodCall(ExecutionMode mode) {
        Object result = mode.eval("java.util.List.of(1, 2, 3)", new HashMap<>());
        assertThat(result).isEqualTo(List.of(1, 2, 3));
        assertThat(result).isInstanceOf(List.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedStaticField(ExecutionMode mode) {
        assertThat(mode.eval("java.lang.Integer.MAX_VALUE", new HashMap<>()))
                .isEqualTo(Integer.MAX_VALUE);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedChainedMethodCall(ExecutionMode mode) {
        Object result = mode.eval("java.util.List.of(1, 2, 3).size()", new HashMap<>());
        assertThat(result).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unresolvedFqcnThrows(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "different error message for unresolved FQCN");
        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                () -> mode.eval("com.nonexistent.Foo", new HashMap<>())))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Cannot resolve type");
    }

// === Switch/case ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchMatchesCorrectCase(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 2, "result", ""));
        mode.eval(
                "{ switch (x) { case 1: result = \"one\"; break; case 2: result = \"two\"; break; case 3: result = \"three\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("two");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchDefaultWhenNoMatch(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 99, "result", ""));
        mode.eval(
                "{ switch (x) { case 1: result = \"one\"; break; default: result = \"other\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("other");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchEmptyLabelFallThrough(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 1, "result", ""));
        mode.eval(
                "{ switch (x) { case 1: case 2: result = \"one or two\"; break; case 3: result = \"three\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("one or two");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchFallThroughExecutesBothBlocks(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 1, "count", 0));
        mode.eval(
                "{ switch (x) { case 1: count = count + 10; case 2: count = count + 1; break; case 3: count = count + 100; break; } }", vars);
        assertThat(vars.get("count")).isEqualTo(11);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchWithStringSelector(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("s", "hello", "result", 0));
        mode.eval(
                "{ switch (s) { case \"hello\": result = 1; break; case \"world\": result = 2; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchNoMatchLeavesUnchanged(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5, "result", "none"));
        mode.eval(
                "{ switch (x) { case 1: result = \"one\"; break; case 2: result = \"two\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("none");
    }

// === Try/catch/finally ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchNoException(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("result", ""));
        mode.eval(
                "{ try { result = \"tried\"; } catch (Exception e) { result = \"caught\"; } }", vars);
        assertThat(vars.get("result")).isEqualTo("tried");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchCatchesException(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("result", ""));
        vars.put("obj", null);
        mode.eval(
                "{ try { obj.toString(); result = \"not reached\"; } catch (Exception e) { result = \"caught\"; } }", vars);
        assertThat(vars.get("result")).isEqualTo("caught");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryFinallyAlwaysRuns(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("result", "", "cleanup", false));
        mode.eval(
                "{ try { result = \"tried\"; } finally { cleanup = true; } }", vars);
        assertThat(vars.get("result")).isEqualTo("tried");
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchFinallyAllExecute(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("result", "", "cleanup", false));
        vars.put("obj", null);
        mode.eval(
                "{ try { obj.toString(); } catch (Exception e) { result = \"caught\"; } finally { cleanup = true; } }", vars);
        assertThat(vars.get("result")).isEqualTo("caught");
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchExceptionVariableAccessible(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("msg", ""));
        mode.eval(
                "{ try { throw \"boom\"; } catch (Exception e) { msg = e.getMessage(); } }", vars);
        assertThat(vars.get("msg")).isEqualTo("boom");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsWhenExceptionPropagates(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false, "caught", false));
        vars.put("obj", null);
        mode.eval(
                "{ try { try { obj.toString(); } finally { cleanup = true; } } catch (Exception e) { caught = true; } }", vars);
        assertThat(vars.get("cleanup")).isEqualTo(true);
        assertThat(vars.get("caught")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsWhenCatchBodyReturns(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false));
        vars.put("obj", null);
        Object result = mode.eval(
                "{ try { obj.toString(); } catch (Exception e) { cleanup = true; return 42; } finally { cleanup = cleanup; } }", vars);
        assertThat(result).isEqualTo(42);
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsWhenCatchBodyThrows(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false, "outerCaught", false));
        vars.put("obj", null);
        mode.eval(
                "{ try { try { obj.toString(); } catch (Exception e) { throw \"rethrown\"; } finally { cleanup = true; } } catch (Exception e) { outerCaught = true; } }", vars);
        assertThat(vars.get("cleanup")).isEqualTo(true);
        assertThat(vars.get("outerCaught")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnInsideTryPropagatesValue(ExecutionMode mode) {
        Object result = mode.eval(
                "{ try { return 42; } finally { } }", new HashMap<>());
        assertThat(result).isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsOnReturn(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false));
        mode.eval(
                "{ try { return 42; } finally { cleanup = true; } }", vars);
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }

// === Array creation ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newSizedIntArray(ExecutionMode mode) {
        Object result = mode.eval("new int[3]", new HashMap<>());
        assertThat(result).isInstanceOf(int[].class);
        assertThat(((int[]) result).length).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newSizedStringArray(ExecutionMode mode) {
        Object result = mode.eval("new String[2]", new HashMap<>());
        assertThat(result).isInstanceOf(String[].class);
        assertThat(((String[]) result).length).isEqualTo(2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newInitializedStringArray(ExecutionMode mode) {
        Object result = mode.eval("new String[]{\"a\", \"b\", \"c\"}", new HashMap<>());
        assertThat(result).isEqualTo(new String[]{"a", "b", "c"});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newInitializedIntArray(ExecutionMode mode) {
        Object result = mode.eval("new int[]{1, 2, 3}", new HashMap<>());
        assertThat(result).isEqualTo(new int[]{1, 2, 3});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newSizedArrayWithExpression(ExecutionMode mode) {
        Object result = mode.eval("new int[2 + 3]", new HashMap<>());
        assertThat(result).isInstanceOf(int[].class);
        assertThat(((int[]) result).length).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newObjectArrayWithMixedTypes(ExecutionMode mode) {
        Object result = mode.eval("new Object[]{1, \"two\", 3.0}", new HashMap<>());
        assertThat(result).isEqualTo(new Object[]{1, "two", 3.0});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayElementAccessAfterCreation(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        assertThat(mode.eval("arr[1]", vars)).isEqualTo(20);
    }

// === Loops + lambdas combined ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopBuildingListWithLambda(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("names", List.of("alice", "bob", "charlie"));
        vars.put("result", new java.util.ArrayList<>());
        mode.eval(
                "{ for (var name : names) { " +
                "    result.add(name.toUpperCase()); " +
                "} }", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("ALICE", "BOB", "CHARLIE"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnFromInsideForLoop(ExecutionMode mode) {
        assertThat(mode.eval(
                "{ for (int i = 0; i < 100; i++) { if (i == 42) { return i; } } return -1; }",
                new HashMap<>()))
                .isEqualTo(42);
    }
// === Array/List/Map indexing ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listIndexAccess(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(mode.eval("list[0]",
                                                  new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("a");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listIndexAccessLastElement(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(mode.eval("list[2]",
                                                  new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("c");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapKeyAccess(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(mode.eval("map[\"key\"]",
                                                  new HashMap<>(Map.of("map", Map.of("key", "value")))))
                .isEqualTo("value");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapKeyAccessWithVariable(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("map", Map.of("name", "alice"));
        vars.put("k", "name");
        assertThat(mode.eval("map[k]", vars))
                .isEqualTo("alice");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringCharAccess(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "string indexing via []");
        assertThat(mode.eval("s[0]",
                                                  new HashMap<>(Map.of("s", "hello"))))
                .isEqualTo('h');
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayAccess(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        assertThat(mode.eval("arr[1]", vars))
                .isEqualTo(20);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedIndexAccess(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("matrix", List.of(List.of(1, 2), List.of(3, 4)));
        assertThat(mode.eval("matrix[1][0]", vars))
                .isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void indexAccessInLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(10, 20, 30));
        vars.put("sum", 0);
        mode.eval(
                "{ for (int i = 0; i < 3; i++) { sum += list[i]; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(60);
    }

// === instanceof ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfTrue(ExecutionMode mode) {
        assertThat(mode.eval("x instanceof String",
                                                  new HashMap<>(Map.of("x", "hello"))))
                .isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfFalse(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "instanceof type checking");
        assertThat(mode.eval("x instanceof String",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        assertThat(mode.eval("x instanceof String", vars))
                .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfImportedType(ExecutionMode mode) {
        assertThat(mode.eval("x instanceof Integer",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(true);
    }

// === Cast ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void castIntToDouble(ExecutionMode mode) {
        assertThat(mode.eval("(double) x",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(42.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void castDoubleToInt(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "cast conversions");
        assertThat(mode.eval("(int) x",
                                                  new HashMap<>(Map.of("x", 3.14))))
                .isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void castToString(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "cast conversions");
        assertThat(mode.eval("(String) x",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo("42");
    }
// === Static method calls ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodCallListOf(ExecutionMode mode) {
        assertThat(mode.eval("List.of(1, 2, 3)", new HashMap<>()))
                .isEqualTo(List.of(1, 2, 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodCallMathMax(ExecutionMode mode) {
        assertThat(mode.eval("Math.max(a, b)",
                                                  new HashMap<>(Map.of("a", 10, "b", 20))))
                .isEqualTo(20);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodCallMathMin(ExecutionMode mode) {
        assertThat(mode.eval("Math.min(3, 7)", new HashMap<>()))
                .isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodCallChained(ExecutionMode mode) {
        assertThat(mode.eval("String.valueOf(42).length()", new HashMap<>()))
                .isEqualTo(2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticFieldAccess(ExecutionMode mode) {
        assertThat(mode.eval("Integer.MAX_VALUE", new HashMap<>()))
                .isEqualTo(Integer.MAX_VALUE);
    }

// === Typed lambda parameters ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedLambdaParameter(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(mode.eval(
                "list.stream().map((String x) -> x.toUpperCase()).toList()",
                new HashMap<>(Map.of("list", List.of("hello", "world")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedLambdaMultipleParams(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(mode.eval(
                "list.stream().reduce(0, (Integer a, Integer b) -> a + b)",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedLambdaWithBlockBody(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(mode.eval(
                "list.stream().map((String x) -> { return x.length(); }).toList()",
                new HashMap<>(Map.of("list", List.of("hi", "hello", "!")))))
                .isEqualTo(List.of(2, 5, 1));
    }
// === Type parity — arithmetic must preserve types ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusIntStaysInt(ExecutionMode mode) {
        Object result = mode.eval("a + b", new HashMap<>(Map.of("a", 3, "b", 4)));
        assertThat(result).isEqualTo(7);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void longPlusLongStaysLong(ExecutionMode mode) {
        Object result = mode.eval("a + b", new HashMap<>(Map.of("a", 3L, "b", 4L)));
        assertThat(result).isEqualTo(7L);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doublePlusDoubleStaysDouble(ExecutionMode mode) {
        Object result = mode.eval("a + b", new HashMap<>(Map.of("a", 3.0, "b", 4.0)));
        assertThat(result).isEqualTo(7.0);
        assertThat(result.getClass()).isEqualTo(Double.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusDoubleWidensToDouble(ExecutionMode mode) {
        Object result = mode.eval("a + b", new HashMap<>(Map.of("a", 3, "b", 4.0)));
        assertThat(result).isEqualTo(7.0);
        assertThat(result.getClass()).isEqualTo(Double.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusLongWidensToLong(ExecutionMode mode) {
        Object result = mode.eval("a + b", new HashMap<>(Map.of("a", 3, "b", 4L)));
        assertThat(result).isEqualTo(7L);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intTimesIntStaysInt(ExecutionMode mode) {
        Object result = mode.eval("a * b", new HashMap<>(Map.of("a", 3, "b", 4)));
        assertThat(result).isEqualTo(12);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intDivIntStaysInt(ExecutionMode mode) {
        Object result = mode.eval("10 / 3", new HashMap<>());
        assertThat(result).isEqualTo(3);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementPreservesIntType(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        mode.eval("x++", vars);
        assertThat(vars.get("x")).isEqualTo(6);
        assertThat(vars.get("x").getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementPreservesLongType(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5L));
        mode.eval("x++", vars);
        assertThat(vars.get("x")).isEqualTo(6L);
        assertThat(vars.get("x").getClass()).isEqualTo(Long.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundAddPreservesIntType(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        mode.eval("{ x += 5; }", vars);
        assertThat(vars.get("x")).isEqualTo(15);
        assertThat(vars.get("x").getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigDecimalNotCreatedFromIntArithmetic(ExecutionMode mode) {
        Object result = mode.eval("a + b * c",
                                                       new HashMap<>(Map.of("a", 10, "b", 20, "c", 30)));
        assertThat(result).isEqualTo(610);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigDecimalPreservedWhenInputIsBigDecimal(ExecutionMode mode) {
        Object result = mode.eval("a + b",
                                                       new HashMap<>(Map.of("a", new java.math.BigDecimal("1.5"), "b", new java.math.BigDecimal("2.5"))));
        assertThat(result).isEqualTo(new java.math.BigDecimal("4.0"));
        assertThat(result.getClass()).isEqualTo(java.math.BigDecimal.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopIncrementStaysInt(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("sum", 0));
        mode.eval(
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

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafePropertyOnNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "null-safe !. operator");
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        assertThat(mode.eval("foo!.bar", vars)).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafePropertyOnNonNull(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(mode.eval("foo!.name", vars)).isEqualTo("dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeMethodOnNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "null-safe !. operator");
        Map<String, Object> vars = new HashMap<>();
        vars.put("str", null);
        assertThat(mode.eval("str!.length()", vars)).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeMethodOnNonNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("str", "hello"));
        assertThat(mode.eval("str!.length()", vars)).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedNullSafeAllNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "null-safe !. operator");
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        assertThat(mode.eval("foo!.bar!.name", vars)).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedNullSafeFirstNonNull(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setBar(null);
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        assertThat(mode.eval("foo!.bar!.name", vars)).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeInTernary(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "null-safe !. operator");
        Map<String, Object> vars = new HashMap<>();
        vars.put("str", null);
        assertThat(mode.eval("str!.length() != null ? str!.length() : -1", vars))
                .isEqualTo(-1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeOnNonNullChainedMethodResult(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(mode.eval("foo!.bar!.name", vars)).isEqualTo("dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intComparisonDoesNotWidenToDouble(ExecutionMode mode) {
        Object result = mode.eval("a < b", new HashMap<>(Map.of("a", 3, "b", 5)));
        assertThat(result).isEqualTo(true);
        assertThat(result.getClass()).isEqualTo(Boolean.class);
    }


}
