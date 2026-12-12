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
        String     tag         = identifiers.get(identifiers.size() - 1).getText();
        String     qualifier   = null;
        if (identifiers.size() > 1) {
            StringBuilder qb = new StringBuilder(identifiers.get(0).getText());
            for (int i = 1; i < identifiers.size() - 1; i++) {
                qb.append('.').append(identifiers.get(i).getText());
            }
            qualifier = qb.toString();
        }
        HashTagExpr result = new HashTagExpr(
                TokenRangeConverter.createTokenRange(ctx),
                expression,
                new SimpleName(tag));
        if (qualifier != null) {
            result.setQualifier(qualifier);
        }
        visitor.associateAntlrTokenWithJPNode(ctx, result);
        return result;
    }
}
