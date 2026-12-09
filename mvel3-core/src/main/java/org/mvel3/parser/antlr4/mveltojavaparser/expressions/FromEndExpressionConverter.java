package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.Expression;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.ast.expr.FromEndExpr;

public final class FromEndExpressionConverter {

    private FromEndExpressionConverter() {
    }

    public static Node convert(Mvel3Parser.FromEndExpressionContext ctx,
                               Mvel3ToJavaParserVisitor visitor) {
        Expression operand = (Expression) visitor.visit(ctx.expression());
        FromEndExpr result = new FromEndExpr(TokenRangeConverter.createTokenRange(ctx), operand);
        visitor.associateAntlrTokenWithJPNode(ctx, result);
        return result;
    }
}
