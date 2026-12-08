package org.mvel3.units;

import com.github.javaparser.ParseResult;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.ast.expr.BareSuffixExpr;
import org.mvel3.parser.ast.expr.HashTagExpr;
import com.github.javaparser.ast.expr.Expression;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ParserTest {

    private Expression parse(String expr) {
        Antlr4MvelParser parser = new Antlr4MvelParser();
        ParseResult<Expression> result = parser.parseExpression(expr);
        assertThat(result.getResult()).isPresent();
        return result.getResult().get();
    }

    @Test
    void bareSuffix_5s_producesBareSuffixExpr() {
        Expression e = parse("5s");
        assertThat(e).isInstanceOf(BareSuffixExpr.class);
        BareSuffixExpr bse = (BareSuffixExpr) e;
        assertThat(bse.getUnitName().asString()).isEqualTo("s");
    }

    @Test
    void hashOnNumeric_5HashS_producesHashTagExpr() {
        Expression e = parse("5#s");
        assertThat(e).isInstanceOf(HashTagExpr.class);
        HashTagExpr hte = (HashTagExpr) e;
        assertThat(hte.getTag().asString()).isEqualTo("s");
    }

    @Test
    void hashOnString_producesHashTagExpr() {
        Expression e = parse("\"5\"#s");
        assertThat(e).isInstanceOf(HashTagExpr.class);
        HashTagExpr hte = (HashTagExpr) e;
        assertThat(hte.getTag().asString()).isEqualTo("s");
    }
}
