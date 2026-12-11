package org.mvel3.parser.antlr4;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import org.junit.jupiter.api.Test;
import org.mvel3.parser.ast.expr.TupleExpr;

import static org.assertj.core.api.Assertions.assertThat;

class TupleParserTest {

    private Expression parse(String expr) {
        Antlr4MvelParser parser = new Antlr4MvelParser();
        ParseResult<Expression> result = parser.parseExpression(expr);
        assertThat(result.getResult()).isPresent();
        return result.getResult().get();
    }

    @Test
    void parseTuple2() {
        Expression result = parse("(\"Alice\", 42)");
        assertThat(result).isInstanceOf(TupleExpr.class);
        TupleExpr tuple = (TupleExpr) result;
        assertThat(tuple.getElements()).hasSize(2);
        assertThat(tuple.getElements().get(0)).isInstanceOf(StringLiteralExpr.class);
        assertThat(tuple.getElements().get(1)).isInstanceOf(IntegerLiteralExpr.class);
    }

    @Test
    void parseTuple3() {
        Expression result = parse("(1, 2, 3)");
        assertThat(result).isInstanceOf(TupleExpr.class);
        TupleExpr tuple = (TupleExpr) result;
        assertThat(tuple.getElements()).hasSize(3);
    }

    @Test
    void parenthesizedExpressionNotTuple() {
        Expression result = parse("(42)");
        assertThat(result).isNotInstanceOf(TupleExpr.class);
    }

    @Test
    void parseTupleWithExpressions() {
        Expression result = parse("(1 + 2, 3 * 4)");
        assertThat(result).isInstanceOf(TupleExpr.class);
        TupleExpr tuple = (TupleExpr) result;
        assertThat(tuple.getElements()).hasSize(2);
    }
}
