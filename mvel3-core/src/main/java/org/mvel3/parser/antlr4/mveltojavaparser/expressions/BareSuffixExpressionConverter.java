package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.SimpleName;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.ast.expr.BareSuffixExpr;

public final class BareSuffixExpressionConverter {

    private BareSuffixExpressionConverter() {
    }

    public static BareSuffixExpr convert(Mvel3Parser.BareSuffixExpressionContext ctx,
                                         Mvel3ToJavaParserVisitor visitor) {
        Expression numericLiteral;
        if (ctx.DECIMAL_LITERAL() != null) {
            String text = ctx.DECIMAL_LITERAL().getText();
            if (text.endsWith("L") || text.endsWith("l")) {
                numericLiteral = new LongLiteralExpr(text);
            } else {
                numericLiteral = new IntegerLiteralExpr(text);
            }
        } else {
            numericLiteral = new DoubleLiteralExpr(ctx.FLOAT_LITERAL().getText());
        }
        numericLiteral.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
        String unitName = ctx.identifier().getText();
        BareSuffixExpr result = new BareSuffixExpr(
                TokenRangeConverter.createTokenRange(ctx),
                numericLiteral,
                new SimpleName(unitName));
        visitor.associateAntlrTokenWithJPNode(ctx, result);
        return result;
    }
}
