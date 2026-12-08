package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.SimpleName;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.ast.expr.HashTagExpr;

public final class HashTagExpressionConverter {

    private HashTagExpressionConverter() {
    }

    public static HashTagExpr convert(Mvel3Parser.HashTagExpressionContext ctx,
                                      Mvel3ToJavaParserVisitor visitor) {
        Expression expression = (Expression) visitor.visit(ctx.expression());
        String tag = ctx.identifier().getText();
        HashTagExpr result = new HashTagExpr(
                TokenRangeConverter.createTokenRange(ctx),
                expression,
                new SimpleName(tag));
        visitor.associateAntlrTokenWithJPNode(ctx, result);
        return result;
    }
}
