package org.mvel3.tck;

import org.antlr.v4.runtime.tree.ParseTree;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class RangeTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    // --- Parser-level TCK: verify range syntax is accepted by the grammar ---

    private Mvel3Parser.ExpressionContext parseExpression(String expr) {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST(expr);
        Mvel3Parser.MvelStartContext startCtx = (Mvel3Parser.MvelStartContext) tree;
        return startCtx.mvelExpression().expression();
    }

    @Test
    void closedRangeParsesToRangeExpression() {
        assertThat(parseExpression("1..10"))
                .isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
    }

    @Test
    void halfOpenRangeParsesToRangeExclExpression() {
        assertThat(parseExpression("1..<10"))
                .isInstanceOf(Mvel3Parser.RangeExclExpressionContext.class);
    }

    @Test
    void rangeWithStepParsesCorrectly() {
        Mvel3Parser.ExpressionContext expr = parseExpression("1..10 step 2");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
        Mvel3Parser.RangeExpressionContext range = (Mvel3Parser.RangeExpressionContext) expr;
        assertThat(range.STEP()).isNotNull();
        assertThat(range.expression(0).getText()).isEqualTo("1");
        assertThat(range.expression(1).getText()).isEqualTo("10");
        assertThat(range.expression(2).getText()).isEqualTo("2");
    }

    @Test
    void integerRangeTokenizesCorrectly() {
        Mvel3Parser.ExpressionContext expr = parseExpression("2..5");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
        Mvel3Parser.RangeExpressionContext range = (Mvel3Parser.RangeExpressionContext) expr;
        assertThat(range.expression(0).getText()).isEqualTo("2");
        assertThat(range.expression(1).getText()).isEqualTo("5");
    }

    @Test
    void floatRangeTokenizesCorrectly() {
        Mvel3Parser.ExpressionContext expr = parseExpression("1.0..10.0");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
    }

    @Test
    void fromEndExpressionParsesCorrectly() {
        Mvel3Parser.ExpressionContext expr = parseExpression("^1");
        assertThat(expr).isInstanceOf(Mvel3Parser.FromEndExpressionContext.class);
    }

    @Test
    void endPositionExpressionParsesCorrectly() {
        Mvel3Parser.ExpressionContext expr = parseExpression("$");
        assertThat(expr).isInstanceOf(Mvel3Parser.EndPositionExpressionContext.class);
    }

    @Test
    void endPositionArithmeticParsesCorrectly() {
        Mvel3Parser.ExpressionContext expr = parseExpression("$ - 1");
        assertThat(expr).isInstanceOf(Mvel3Parser.BinaryOperatorExpressionContext.class);
    }

    @Test
    void slicePrefixOmittedStartParsesCorrectly() {
        assertThat(parseExpression("list[..3]"))
                .isInstanceOf(Mvel3Parser.SlicePrefixExpressionContext.class);
    }

    @Test
    void slicePrefixExclParsesCorrectly() {
        assertThat(parseExpression("list[..<3]"))
                .isInstanceOf(Mvel3Parser.SlicePrefixExclExpressionContext.class);
    }

    @Test
    void slicePostfixOmittedEndParsesCorrectly() {
        assertThat(parseExpression("list[2..]"))
                .isInstanceOf(Mvel3Parser.SlicePostfixExpressionContext.class);
    }

    @Test
    void sliceFullCopyParsesCorrectly() {
        assertThat(parseExpression("list[..]"))
                .isInstanceOf(Mvel3Parser.SliceFullExpressionContext.class);
    }

    @Test
    void rangeInsideBracketsParsesAsSquareBracketWithRangeIndex() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[1..3]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
        Mvel3Parser.SquareBracketExpressionContext bracket = (Mvel3Parser.SquareBracketExpressionContext) expr;
        assertThat(bracket.expression(1)).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
    }

    @Test
    void stepIsValidAsVariableName() {
        Mvel3Parser.ExpressionContext expr = parseExpression("step");
        assertThat(expr).isInstanceOf(Mvel3Parser.PrimaryExpressionContext.class);
    }

    @Test
    void xorOperatorUnaffectedByFromEnd() {
        Mvel3Parser.ExpressionContext expr = parseExpression("a ^ b");
        assertThat(expr).isInstanceOf(Mvel3Parser.BinaryOperatorExpressionContext.class);
    }

    @Test
    void dollarPrefixedIdentifierStillWorks() {
        Mvel3Parser.ExpressionContext expr = parseExpression("$person");
        assertThat(expr).isInstanceOf(Mvel3Parser.PrimaryExpressionContext.class);
    }

    @Test
    void fromEndInsideRangeInBrackets() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[1..^1]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
        Mvel3Parser.SquareBracketExpressionContext bracket = (Mvel3Parser.SquareBracketExpressionContext) expr;
        Mvel3Parser.RangeExpressionContext range = (Mvel3Parser.RangeExpressionContext) bracket.expression(1);
        assertThat(range.expression(1)).isInstanceOf(Mvel3Parser.FromEndExpressionContext.class);
    }

// --- Visitor-level TCK: verify ANTLR→JavaParser AST conversion ---

    private com.github.javaparser.ast.expr.Expression parseToJP(String expr) {
        org.mvel3.parser.antlr4.Antlr4MvelParser                                     parser = new org.mvel3.parser.antlr4.Antlr4MvelParser();
        com.github.javaparser.ParseResult<com.github.javaparser.ast.expr.Expression> result = parser.parseExpression(expr);
        assertThat(result.getResult()).isPresent();
        return result.getResult().get();
    }

    @Test
    void closedRangeProducesRangeExprAST() {
        com.github.javaparser.ast.expr.Expression e = parseToJP("1..10");
        assertThat(e).isInstanceOf(org.mvel3.parser.ast.expr.RangeExpr.class);
        org.mvel3.parser.ast.expr.RangeExpr range = (org.mvel3.parser.ast.expr.RangeExpr) e;
        assertThat(range.isInclusive()).isTrue();
        assertThat(range.getStep()).isEmpty();
    }

    @Test
    void exclusiveRangeProducesRangeExprAST() {
        com.github.javaparser.ast.expr.Expression e = parseToJP("1..<10");
        assertThat(e).isInstanceOf(org.mvel3.parser.ast.expr.RangeExpr.class);
        assertThat(((org.mvel3.parser.ast.expr.RangeExpr) e).isInclusive()).isFalse();
    }

    @Test
    void fromEndProducesFromEndExprAST() {
        com.github.javaparser.ast.expr.Expression e = parseToJP("^2");
        assertThat(e).isInstanceOf(org.mvel3.parser.ast.expr.FromEndExpr.class);
    }

    @Test
    void endPositionProducesEndPositionExprAST() {
        com.github.javaparser.ast.expr.Expression e = parseToJP("$");
        assertThat(e).isInstanceOf(org.mvel3.parser.ast.expr.EndPositionExpr.class);
    }

    @Test
    void slicePrefixProducesArrayAccessWithRangeIndexAST() {
        com.github.javaparser.ast.expr.Expression e = parseToJP("list[..3]");
        assertThat(e).isInstanceOf(com.github.javaparser.ast.expr.ArrayAccessExpr.class);
        com.github.javaparser.ast.expr.ArrayAccessExpr access = (com.github.javaparser.ast.expr.ArrayAccessExpr) e;
        assertThat(access.getIndex()).isInstanceOf(org.mvel3.parser.ast.expr.RangeExpr.class);
        org.mvel3.parser.ast.expr.RangeExpr range = (org.mvel3.parser.ast.expr.RangeExpr) access.getIndex();
        assertThat(range.getLeft()).isEmpty();
    }

    @Test
    void slicePostfixProducesArrayAccessWithNullRightAST() {
        com.github.javaparser.ast.expr.Expression e = parseToJP("list[2..]");
        assertThat(e).isInstanceOf(com.github.javaparser.ast.expr.ArrayAccessExpr.class);
        org.mvel3.parser.ast.expr.RangeExpr range = (org.mvel3.parser.ast.expr.RangeExpr) ((com.github.javaparser.ast.expr.ArrayAccessExpr) e).getIndex();
        assertThat(range.getRight()).isEmpty();
    }

    @Test
    void sliceFullProducesArrayAccessWithBothNullAST() {
        com.github.javaparser.ast.expr.Expression e = parseToJP("list[..]");
        assertThat(e).isInstanceOf(com.github.javaparser.ast.expr.ArrayAccessExpr.class);
        org.mvel3.parser.ast.expr.RangeExpr range = (org.mvel3.parser.ast.expr.RangeExpr) ((com.github.javaparser.ast.expr.ArrayAccessExpr) e).getIndex();
        assertThat(range.getLeft()).isEmpty();
        assertThat(range.getRight()).isEmpty();
    }


// --- Runtime-level TCK: compiled/interpreted parity ---

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void standaloneClosedRangeContains(ExecutionMode mode) {
        Object range = eval(mode, "1..10");
        assertThat(range).isInstanceOf(org.mvel3.units.Range.class);
        assertThat(((org.mvel3.units.Range<Integer>) range).contains(5)).isTrue();
        assertThat(((org.mvel3.units.Range<Integer>) range).contains(11)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void standaloneHalfOpenRangeExcludesEnd(ExecutionMode mode) {
        Object range = eval(mode, "1..<10");
        assertThat(range).isInstanceOf(org.mvel3.units.Range.class);
        assertThat(((org.mvel3.units.Range<Integer>) range).contains(9)).isTrue();
        assertThat(((org.mvel3.units.Range<Integer>) range).contains(10)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void inOperatorWithClosedRange(ExecutionMode mode) {
        assertEval(mode, "x in 1..10", Map.of("x", 5), true);
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void notInClosedRange(ExecutionMode mode) {
        assertEval(mode, "x in 1..10", Map.of("x", 15), false);
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void listSliceInclusive(ExecutionMode mode) {
        Object result = eval(mode, "list[1..3]", Map.of("list", new java.util.ArrayList<>(java.util.List.of("a", "b", "c", "d", "e"))));
        assertThat(result).isEqualTo(java.util.List.of("b", "c", "d"));
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void listSliceExclusive(ExecutionMode mode) {
        Object result = eval(mode, "list[1..<3]", Map.of("list", new java.util.ArrayList<>(java.util.List.of("a", "b", "c", "d", "e"))));
        assertThat(result).isEqualTo(java.util.List.of("b", "c"));
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void stringSlice(ExecutionMode mode) {
        assertEval(mode, "str[1..3]", Map.of("str", "hello"), "ell");
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void listSliceOmittedStart(ExecutionMode mode) {
        Object result = eval(mode, "list[..2]", Map.of("list", new java.util.ArrayList<>(java.util.List.of(10, 20, 30, 40, 50))));
        assertThat(result).isEqualTo(java.util.List.of(10, 20, 30));
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void listSliceOmittedEnd(ExecutionMode mode) {
        Object result = eval(mode, "list[2..]", Map.of("list", new java.util.ArrayList<>(java.util.List.of(10, 20, 30, 40, 50))));
        assertThat(result).isEqualTo(java.util.List.of(30, 40, 50));
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void listFullCopy(ExecutionMode mode) {
        java.util.List<Integer> original = new java.util.ArrayList<>(java.util.List.of(1, 2, 3));
        Object                  result   = eval(mode, "list[..]", Map.of("list", original));
        assertThat(result).isEqualTo(java.util.List.of(1, 2, 3));
        assertThat(result).isNotSameAs(original);
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void fromEndSingleIndex(ExecutionMode mode) {
        assertEval(mode, "list[^1]", Map.of("list", new java.util.ArrayList<>(java.util.List.of("a", "b", "c"))), "c");
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void fromEndSlice(ExecutionMode mode) {
        Object result = eval(mode, "list[^2..]", Map.of("list", new java.util.ArrayList<>(java.util.List.of("a", "b", "c", "d"))));
        assertThat(result).isEqualTo(java.util.List.of("c", "d"));
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void listSliceInclusiveWithStep(ExecutionMode mode) {
        Object result = eval(mode, "list[1..7 step 2]", Map.of("list", new java.util.ArrayList<>(java.util.List.of(0, 10, 20, 30, 40, 50, 60, 70))));
        assertThat(result).isEqualTo(java.util.List.of(10, 30, 50, 70));
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void listSliceExclusiveWithStep(ExecutionMode mode) {
        Object result = eval(mode, "list[0..<10 step 3]", Map.of("list", new java.util.ArrayList<>(java.util.List.of(0, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100))));
        assertThat(result).isEqualTo(java.util.List.of(0, 30, 60, 90));
    }

// --- Slice assignment TCK ---

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void sliceAssignInclusiveReplacesRange(ExecutionMode mode) {
        // Inventory restock: replace items at positions 1-3
        java.util.List<String> inventory = new java.util.ArrayList<>(java.util.List.of("flour", "sugar", "salt", "pepper", "oil"));
        eval(mode, "items[1..3] = [\"cumin\", \"paprika\", \"turmeric\"];", Map.of("items", inventory));
        assertThat(inventory).containsExactly("flour", "cumin", "paprika", "turmeric", "oil");
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void sliceAssignExclusiveReplacesRange(ExecutionMode mode) {
        // Schedule update: replace time slots 1 and 2 (exclusive of 3)
        java.util.List<String> slots = new java.util.ArrayList<>(java.util.List.of("9am", "10am", "11am", "12pm", "1pm"));
        eval(mode, "slots[1..<3] = [\"workshop\", \"review\"];", Map.of("slots", slots));
        assertThat(slots).containsExactly("9am", "workshop", "review", "12pm", "1pm");
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void sliceAssignOmittedStartReplacesFromBeginning(ExecutionMode mode) {
        // Replace first 3 elements of a priority queue
        java.util.List<Integer> priorities = new java.util.ArrayList<>(java.util.List.of(1, 2, 3, 4, 5));
        eval(mode, "priorities[..2] = [10, 20, 30];", Map.of("priorities", priorities));
        assertThat(priorities).containsExactly(10, 20, 30, 4, 5);
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void sliceAssignOmittedEndReplacesToEnd(ExecutionMode mode) {
        // Replace trailing sensor readings
        java.util.List<Integer> readings = new java.util.ArrayList<>(java.util.List.of(10, 20, 30, 40, 50));
        eval(mode, "readings[3..] = [99, 100];", Map.of("readings", readings));
        assertThat(readings).containsExactly(10, 20, 30, 99, 100);
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void sliceAssignDifferentSizeReplacement(ExecutionMode mode) {
        // Replace 2 elements with 4 — list grows
        java.util.List<String> crew = new java.util.ArrayList<>(java.util.List.of("captain", "engineer", "medic"));
        eval(mode, "crew[1..2] = [\"navigator\", \"pilot\", \"comms\", \"cook\"];", Map.of("crew", crew));
        assertThat(crew).containsExactly("captain", "navigator", "pilot", "comms", "cook");
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void sliceAssignReturnsAssignedValues(ExecutionMode mode) {
        // Assignment expression returns the assigned values
        java.util.List<Integer> nums   = new java.util.ArrayList<>(java.util.List.of(1, 2, 3, 4, 5));
        Object                  result = eval(mode, "nums[1..3] = [10, 20, 30];", Map.of("nums", nums));
        assertThat(result).isEqualTo(java.util.List.of(10, 20, 30));
        assertThat(nums).containsExactly(1, 10, 20, 30, 5);
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionMode.class)
    void sliceAssignFromEnd(ExecutionMode mode) {
        // Replace last 2 elements using from-end indexing
        java.util.List<String> colors = new java.util.ArrayList<>(java.util.List.of("red", "green", "blue", "yellow"));
        eval(mode, "colors[^2..] = [\"purple\", \"orange\"];", Map.of("colors", colors));
        assertThat(colors).containsExactly("red", "green", "purple", "orange");
    }


}
