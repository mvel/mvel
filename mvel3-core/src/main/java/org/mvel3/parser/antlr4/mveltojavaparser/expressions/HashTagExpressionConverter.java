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
        Expression expression  = (Expression) visitor.visit(ctx.expression());
        var        identifiers = ctx.qualifiedHashTag().identifier();
        // Build full qualified tag name (e.g. "climate.hot" or just "hot")
        StringBuilder tagBuilder = new StringBuilder(identifiers.get(0).getText());
        for (int i = 1; i < identifiers.size(); i++) {
            tagBuilder.append('.').append(identifiers.get(i).getText());
        }
        String tag = tagBuilder.toString();
        HashTagExpr result = new HashTagExpr(
                TokenRangeConverter.createTokenRange(ctx),
                expression,
                new SimpleName(identifiers.get(identifiers.size() - 1).getText()));
        visitor.associateAntlrTokenWithJPNode(ctx, result);
        return result;
    }
}
