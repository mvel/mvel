package org.mvel3.tck;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Foo;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;

class LambdaTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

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
        eval(mode, 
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
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaWithReturn(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().map(x -> { return x + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(2, 3, 4));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaIfElseReturn(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().map(x -> { if (x > 0) { return x; } else { return -x; } }).toList()",
                new HashMap<>(Map.of("list", List.of(-3, -1, 2, 5)))))
                .isEqualTo(List.of(3, 1, 2, 5));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaIfWithoutElseFallThrough(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().map(x -> { if (x > 0) { return x; } return -x; }).toList()",
                new HashMap<>(Map.of("list", List.of(-3, 2)))))
                .isEqualTo(List.of(3, 2));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnDoesNotLeakFromInnerLambda(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().map(x -> { return x * 2; }).map(x -> { return x + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaMultipleStatements(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().map(x -> { y = x * 2; return y + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaLocalVarDeclaration(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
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
        eval(mode, 
                "list.forEach(x -> { result.add(x.toUpperCase()); return; })", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("A", "B", "C"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaWithFilterAndReturn(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().filter(x -> { return x > 2; }).map(x -> { return x * 10; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4)))))
                .isEqualTo(List.of(30, 40));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaMultiParamReduce(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().reduce(0, (a, b) -> { return a + b; })",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5)))))
                .isEqualTo(15);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaParamMutation(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().map(x -> { x = x + 10; return x; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(11, 12, 13));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedExpressionAndBlockBodyLambdas(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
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
        eval(mode, 
                "list.forEach(x -> { log.add(x); log.add(x.toUpperCase()); })", vars);
        assertThat(vars.get("log")).isEqualTo(List.of("a", "A", "b", "B"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unboundMethodReference(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        assertThat(eval(mode, 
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
        assertThat(eval(mode, 
                "list.stream().map(foo::toUC).toList()", vars))
                .isEqualTo(List.of("A", "B", "C"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodReference(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        assertThat(eval(mode, 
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
        assertThat(eval(mode, 
                "list.stream().filter(s -> s.length() > 0).map(String::toUpperCase).toList()", vars))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceChained(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "method references");
        assertThat(eval(mode, 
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
        eval(mode, "list.forEach(result::add)", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("a", "b", "c"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void capturedVariableLiveReference(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 10);
        vars.put("list", List.of(1, 2, 3));
        assertThat(eval(mode, 
                "list.stream().map(n -> n + x).toList()", vars))
                .isEqualTo(List.of(11, 12, 13));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedBlockLambdasWithCapture(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().map(x -> { int doubled = x * 2; return doubled + offset; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3), "offset", 100))))
                .isEqualTo(List.of(102, 104, 106));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaWithMethodRefInChain(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().map(x -> { return x + suffix; }).map(String::toUpperCase).toList()",
                new HashMap<>(Map.of("list", List.of("hello", "world"), "suffix", "!"))))
                .isEqualTo(List.of("HELLO!", "WORLD!"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deeplyNestedIfElseInLambda(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        Map<String, Object> vars = new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5, 6)));
        assertThat(eval(mode, 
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
        assertThat(eval(mode, 
                "list.stream().map(x -> { int a = x + 1; int b = a * 2; return b; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(4, 6, 8));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnFromOuterBlockDoesNotAffectLambda(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "implicit variable creation");
        assertThat(eval(mode, 
                "{ result = list.stream().map(x -> { return x * 2; }).toList(); return result; }",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(2, 4, 6));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnInFilterBlockDoesNotLeakToMap(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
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
        eval(mode, 
                "list.forEach(x -> counter.incrementAndGet())", vars);
        assertThat(((java.util.concurrent.atomic.AtomicInteger) vars.get("counter")).get())
                .isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceAndBlockBodyMixed(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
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
        assertThat(eval(mode, 
                "list.stream().reduce(\"\", (acc, x) -> { " +
                "  if (acc.length() > 0) { return acc + \",\" + x; } " +
                "  return x; " +
                "})",
                new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("a,b,c");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedLambdaParameter(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(eval(mode, 
                "list.stream().map((String x) -> x.toUpperCase()).toList()",
                new HashMap<>(Map.of("list", List.of("hello", "world")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedLambdaMultipleParams(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(eval(mode, 
                "list.stream().reduce(0, (Integer a, Integer b) -> a + b)",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedLambdaWithBlockBody(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "block-body lambdas");
        assertThat(eval(mode, 
                "list.stream().map((String x) -> { return x.length(); }).toList()",
                new HashMap<>(Map.of("list", List.of("hi", "hello", "!")))))
                .isEqualTo(List.of(2, 5, 1));
    }
}
