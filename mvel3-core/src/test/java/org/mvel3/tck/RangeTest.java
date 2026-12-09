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
}
