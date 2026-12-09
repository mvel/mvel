package org.mvel3.parser.antlr4;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.NameExpr;
import org.junit.jupiter.api.Test;
import org.mvel3.parser.ast.expr.EndPositionExpr;
import org.mvel3.parser.ast.expr.FromEndExpr;
import org.mvel3.parser.ast.expr.RangeExpr;

import static org.assertj.core.api.Assertions.assertThat;

class RangeVisitorTest {

    private Expression parse(String expr) {
        Antlr4MvelParser parser = new Antlr4MvelParser();
        ParseResult<Expression> result = parser.parseExpression(expr);
        assertThat(result.getResult()).isPresent();
        return result.getResult().get();
    }

    @Test
    void closedRangeProducesRangeExpr() {
        Expression e = parse("1..10");
        assertThat(e).isInstanceOf(RangeExpr.class);
        RangeExpr range = (RangeExpr) e;
        assertThat(range.getLeft()).isPresent();
        assertThat(range.getLeft().get()).isInstanceOf(IntegerLiteralExpr.class);
        assertThat(range.getRight()).isPresent();
        assertThat(range.getRight().get()).isInstanceOf(IntegerLiteralExpr.class);
        assertThat(range.isInclusive()).isTrue();
        assertThat(range.getStep()).isEmpty();
    }

    @Test
    void exclusiveRangeProducesRangeExpr() {
        Expression e = parse("1..<10");
        assertThat(e).isInstanceOf(RangeExpr.class);
        RangeExpr range = (RangeExpr) e;
        assertThat(range.isInclusive()).isFalse();
    }

    @Test
    void rangeWithStepProducesRangeExprWithStep() {
        Expression e = parse("1..10 step 2");
        assertThat(e).isInstanceOf(RangeExpr.class);
        RangeExpr range = (RangeExpr) e;
        assertThat(range.getLeft().get()).isInstanceOf(IntegerLiteralExpr.class);
        assertThat(range.getRight().get()).isInstanceOf(IntegerLiteralExpr.class);
        assertThat(range.getStep().get()).isInstanceOf(IntegerLiteralExpr.class);
        assertThat(range.isInclusive()).isTrue();
    }

    @Test
    void rangeWithVariableEndpoints() {
        Expression e = parse("start..end");
        assertThat(e).isInstanceOf(RangeExpr.class);
        RangeExpr range = (RangeExpr) e;
        assertThat(range.getLeft().get()).isInstanceOf(NameExpr.class);
        assertThat(range.getRight().get()).isInstanceOf(NameExpr.class);
    }

    @Test
    void floatRange() {
        Expression e = parse("1.0..10.0");
        assertThat(e).isInstanceOf(RangeExpr.class);
    }

    @Test
    void fromEndProducesFromEndExpr() {
        Expression e = parse("^1");
        assertThat(e).isInstanceOf(FromEndExpr.class);
        FromEndExpr fromEnd = (FromEndExpr) e;
        assertThat(fromEnd.getOperand()).isInstanceOf(IntegerLiteralExpr.class);
    }

    @Test
    void endPositionProducesEndPositionExpr() {
        Expression e = parse("$");
        assertThat(e).isInstanceOf(EndPositionExpr.class);
    }

    @Test
    void endPositionArithmeticProducesBinaryWithEndPosition() {
        Expression e = parse("$ - 1");
        assertThat(e).isInstanceOf(BinaryExpr.class);
        BinaryExpr binary = (BinaryExpr) e;
        assertThat(binary.getLeft()).isInstanceOf(EndPositionExpr.class);
    }

    @Test
    void rangeInBracketsProducesArrayAccessWithRangeIndex() {
        Expression e = parse("list[1..3]");
        assertThat(e).isInstanceOf(ArrayAccessExpr.class);
        ArrayAccessExpr access = (ArrayAccessExpr) e;
        assertThat(access.getName()).isInstanceOf(NameExpr.class);
        assertThat(access.getIndex()).isInstanceOf(RangeExpr.class);
        RangeExpr range = (RangeExpr) access.getIndex();
        assertThat(range.isInclusive()).isTrue();
    }

    @Test
    void slicePrefixProducesArrayAccessWithNullLeft() {
        Expression e = parse("list[..3]");
        assertThat(e).isInstanceOf(ArrayAccessExpr.class);
        ArrayAccessExpr access = (ArrayAccessExpr) e;
        assertThat(access.getIndex()).isInstanceOf(RangeExpr.class);
        RangeExpr range = (RangeExpr) access.getIndex();
        assertThat(range.getLeft()).isEmpty();
        assertThat(range.getRight().get()).isInstanceOf(IntegerLiteralExpr.class);
    }

    @Test
    void slicePrefixExclProducesNonInclusiveRange() {
        Expression e = parse("list[..<3]");
        assertThat(e).isInstanceOf(ArrayAccessExpr.class);
        ArrayAccessExpr access = (ArrayAccessExpr) e;
        RangeExpr range = (RangeExpr) access.getIndex();
        assertThat(range.isInclusive()).isFalse();
    }

    @Test
    void slicePostfixProducesArrayAccessWithNullRight() {
        Expression e = parse("list[2..]");
        assertThat(e).isInstanceOf(ArrayAccessExpr.class);
        ArrayAccessExpr access = (ArrayAccessExpr) e;
        assertThat(access.getIndex()).isInstanceOf(RangeExpr.class);
        RangeExpr range = (RangeExpr) access.getIndex();
        assertThat(range.getLeft().get()).isInstanceOf(IntegerLiteralExpr.class);
        assertThat(range.getRight()).isEmpty();
    }

    @Test
    void sliceFullProducesArrayAccessWithBothNull() {
        Expression e = parse("list[..]");
        assertThat(e).isInstanceOf(ArrayAccessExpr.class);
        ArrayAccessExpr access = (ArrayAccessExpr) e;
        assertThat(access.getIndex()).isInstanceOf(RangeExpr.class);
        RangeExpr range = (RangeExpr) access.getIndex();
        assertThat(range.getLeft()).isEmpty();
        assertThat(range.getRight()).isEmpty();
    }

    @Test
    void sliceFullWithStepProducesRangeWithStep() {
        Expression e = parse("list[.. step 2]");
        assertThat(e).isInstanceOf(ArrayAccessExpr.class);
        ArrayAccessExpr access = (ArrayAccessExpr) e;
        RangeExpr range = (RangeExpr) access.getIndex();
        assertThat(range.getStep().get()).isInstanceOf(IntegerLiteralExpr.class);
    }

    @Test
    void fromEndInsideRange() {
        Expression e = parse("list[1..^1]");
        assertThat(e).isInstanceOf(ArrayAccessExpr.class);
        ArrayAccessExpr access = (ArrayAccessExpr) e;
        RangeExpr range = (RangeExpr) access.getIndex();
        assertThat(range.getRight().get()).isInstanceOf(FromEndExpr.class);
    }

    @Test
    void endPositionInBrackets() {
        Expression e = parse("list[$ - 1]");
        assertThat(e).isInstanceOf(ArrayAccessExpr.class);
        ArrayAccessExpr access = (ArrayAccessExpr) e;
        assertThat(access.getIndex()).isInstanceOf(BinaryExpr.class);
        BinaryExpr binary = (BinaryExpr) access.getIndex();
        assertThat(binary.getLeft()).isInstanceOf(EndPositionExpr.class);
    }
}
