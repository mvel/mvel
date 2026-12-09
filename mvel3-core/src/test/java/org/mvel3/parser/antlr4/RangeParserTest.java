package org.mvel3.parser.antlr4;

import org.antlr.v4.runtime.tree.ParseTree;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RangeParserTest {

    private Mvel3Parser.ExpressionContext parseExpression(String expr) {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST(expr);
        Mvel3Parser.MvelStartContext startCtx = (Mvel3Parser.MvelStartContext) tree;
        return startCtx.mvelExpression().expression();
    }

    @Test
    void parsesClosedRange() {
        Mvel3Parser.ExpressionContext expr = parseExpression("1..10");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
        Mvel3Parser.RangeExpressionContext range = (Mvel3Parser.RangeExpressionContext) expr;
        assertThat(range.expression(0).getText()).isEqualTo("1");
        assertThat(range.expression(1).getText()).isEqualTo("10");
        assertThat(range.STEP()).isNull();
    }

    @Test
    void parsesExclusiveRange() {
        Mvel3Parser.ExpressionContext expr = parseExpression("1..<10");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExclExpressionContext.class);
        Mvel3Parser.RangeExclExpressionContext range = (Mvel3Parser.RangeExclExpressionContext) expr;
        assertThat(range.expression(0).getText()).isEqualTo("1");
        assertThat(range.expression(1).getText()).isEqualTo("10");
    }

    @Test
    void parsesRangeWithStep() {
        Mvel3Parser.ExpressionContext expr = parseExpression("1..10 step 2");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
        Mvel3Parser.RangeExpressionContext range = (Mvel3Parser.RangeExpressionContext) expr;
        assertThat(range.expression(0).getText()).isEqualTo("1");
        assertThat(range.expression(1).getText()).isEqualTo("10");
        assertThat(range.STEP()).isNotNull();
        assertThat(range.expression(2).getText()).isEqualTo("2");
    }

    @Test
    void parsesRangeExclWithStep() {
        Mvel3Parser.ExpressionContext expr = parseExpression("1..<10 step 3");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExclExpressionContext.class);
        Mvel3Parser.RangeExclExpressionContext range = (Mvel3Parser.RangeExclExpressionContext) expr;
        assertThat(range.expression(0).getText()).isEqualTo("1");
        assertThat(range.expression(1).getText()).isEqualTo("10");
        assertThat(range.STEP()).isNotNull();
        assertThat(range.expression(2).getText()).isEqualTo("3");
    }

    @Test
    void parsesRangeWithVariableEndpoints() {
        Mvel3Parser.ExpressionContext expr = parseExpression("start..end");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
    }

    @Test
    void parsesRangeWithArithmeticEndpoints() {
        Mvel3Parser.ExpressionContext expr = parseExpression("a + 1 .. b * 2");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
        Mvel3Parser.RangeExpressionContext range = (Mvel3Parser.RangeExpressionContext) expr;
        assertThat(range.expression(0).getText()).isEqualTo("a+1");
        assertThat(range.expression(1).getText()).isEqualTo("b*2");
    }

    @Test
    void parsesFloatRange() {
        Mvel3Parser.ExpressionContext expr = parseExpression("1.0..10.0");
        assertThat(expr).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
        Mvel3Parser.RangeExpressionContext range = (Mvel3Parser.RangeExpressionContext) expr;
        assertThat(range.expression(0).getText()).isEqualTo("1.0");
        assertThat(range.expression(1).getText()).isEqualTo("10.0");
    }

    @Test
    void parsesFromEndExpression() {
        Mvel3Parser.ExpressionContext expr = parseExpression("^1");
        assertThat(expr).isInstanceOf(Mvel3Parser.FromEndExpressionContext.class);
        Mvel3Parser.FromEndExpressionContext fromEnd = (Mvel3Parser.FromEndExpressionContext) expr;
        assertThat(fromEnd.expression().getText()).isEqualTo("1");
    }

    @Test
    void parsesEndPositionExpression() {
        Mvel3Parser.ExpressionContext expr = parseExpression("$");
        assertThat(expr).isInstanceOf(Mvel3Parser.EndPositionExpressionContext.class);
    }

    @Test
    void parsesEndPositionArithmetic() {
        Mvel3Parser.ExpressionContext expr = parseExpression("$ - 1");
        assertThat(expr).isInstanceOf(Mvel3Parser.BinaryOperatorExpressionContext.class);
        Mvel3Parser.BinaryOperatorExpressionContext binary = (Mvel3Parser.BinaryOperatorExpressionContext) expr;
        assertThat(binary.expression(0)).isInstanceOf(Mvel3Parser.EndPositionExpressionContext.class);
        assertThat(binary.expression(1).getText()).isEqualTo("1");
    }

    @Test
    void parsesSliceWithOmittedStart() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[..3]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SlicePrefixExpressionContext.class);
        Mvel3Parser.SlicePrefixExpressionContext slice = (Mvel3Parser.SlicePrefixExpressionContext) expr;
        assertThat(slice.expression(0).getText()).isEqualTo("list");
        assertThat(slice.expression(1).getText()).isEqualTo("3");
    }

    @Test
    void parsesSliceExclWithOmittedStart() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[..<3]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SlicePrefixExclExpressionContext.class);
        Mvel3Parser.SlicePrefixExclExpressionContext slice = (Mvel3Parser.SlicePrefixExclExpressionContext) expr;
        assertThat(slice.expression(0).getText()).isEqualTo("list");
        assertThat(slice.expression(1).getText()).isEqualTo("3");
    }

    @Test
    void parsesSliceWithOmittedEnd() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[2..]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SlicePostfixExpressionContext.class);
        Mvel3Parser.SlicePostfixExpressionContext slice = (Mvel3Parser.SlicePostfixExpressionContext) expr;
        assertThat(slice.expression(0).getText()).isEqualTo("list");
        assertThat(slice.expression(1).getText()).isEqualTo("2");
    }

    @Test
    void parsesFullSlice() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[..]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SliceFullExpressionContext.class);
        Mvel3Parser.SliceFullExpressionContext slice = (Mvel3Parser.SliceFullExpressionContext) expr;
        assertThat(slice.expression(0).getText()).isEqualTo("list");
    }

    @Test
    void parsesSliceWithStep() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[.. step 2]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SliceFullExpressionContext.class);
        Mvel3Parser.SliceFullExpressionContext slice = (Mvel3Parser.SliceFullExpressionContext) expr;
        assertThat(slice.STEP()).isNotNull();
        assertThat(slice.expression(1).getText()).isEqualTo("2");
    }

    @Test
    void parsesSlicePostfixWithStepUsesExplicitEnd() {
        // Step with omitted end is not supported at grammar level.
        // Users use explicit end: list[2..<$ step 3]
        Mvel3Parser.ExpressionContext expr = parseExpression("list[2..<$ step 3]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
        Mvel3Parser.SquareBracketExpressionContext bracket = (Mvel3Parser.SquareBracketExpressionContext) expr;
        assertThat(bracket.expression(1)).isInstanceOf(Mvel3Parser.RangeExclExpressionContext.class);
    }

    @Test
    void parsesFromEndInBrackets() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[^1]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
        Mvel3Parser.SquareBracketExpressionContext bracket = (Mvel3Parser.SquareBracketExpressionContext) expr;
        assertThat(bracket.expression(1)).isInstanceOf(Mvel3Parser.FromEndExpressionContext.class);
    }

    @Test
    void parsesEndPositionInBrackets() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[$ - 1]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
        Mvel3Parser.SquareBracketExpressionContext bracket = (Mvel3Parser.SquareBracketExpressionContext) expr;
        assertThat(bracket.expression(1)).isInstanceOf(Mvel3Parser.BinaryOperatorExpressionContext.class);
    }

    @Test
    void parsesRangeInBrackets() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[1..3]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
        Mvel3Parser.SquareBracketExpressionContext bracket = (Mvel3Parser.SquareBracketExpressionContext) expr;
        assertThat(bracket.expression(1)).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
    }

    @Test
    void parsesRangeExclInBrackets() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[1..<3]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
        Mvel3Parser.SquareBracketExpressionContext bracket = (Mvel3Parser.SquareBracketExpressionContext) expr;
        assertThat(bracket.expression(1)).isInstanceOf(Mvel3Parser.RangeExclExpressionContext.class);
    }

    @Test
    void parsesRangeWithStepInBrackets() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[1..10 step 2]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
        Mvel3Parser.SquareBracketExpressionContext bracket = (Mvel3Parser.SquareBracketExpressionContext) expr;
        assertThat(bracket.expression(1)).isInstanceOf(Mvel3Parser.RangeExpressionContext.class);
    }

    @Test
    void stepRemainsValidIdentifier() {
        Mvel3Parser.ExpressionContext expr = parseExpression("step");
        assertThat(expr).isInstanceOf(Mvel3Parser.PrimaryExpressionContext.class);
    }

    @Test
    void stepAsVariableInAssignment() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("int step = 5;");
        assertThat(tree).isNotNull();
    }

    @Test
    void xorStillWorks() {
        Mvel3Parser.ExpressionContext expr = parseExpression("a ^ b");
        assertThat(expr).isInstanceOf(Mvel3Parser.BinaryOperatorExpressionContext.class);
    }

    @Test
    void dollarVariablePrefixStillWorks() {
        Mvel3Parser.ExpressionContext expr = parseExpression("$person");
        assertThat(expr).isInstanceOf(Mvel3Parser.PrimaryExpressionContext.class);
    }

    @Test
    void parsesFromEndInSlice() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[1..^1]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
        Mvel3Parser.SquareBracketExpressionContext bracket = (Mvel3Parser.SquareBracketExpressionContext) expr;
        Mvel3Parser.RangeExpressionContext range = (Mvel3Parser.RangeExpressionContext) bracket.expression(1);
        assertThat(range.expression(1)).isInstanceOf(Mvel3Parser.FromEndExpressionContext.class);
    }

    @Test
    void parsesEndPositionDivide() {
        Mvel3Parser.ExpressionContext expr = parseExpression("list[$ / 2]");
        assertThat(expr).isInstanceOf(Mvel3Parser.SquareBracketExpressionContext.class);
    }
}
