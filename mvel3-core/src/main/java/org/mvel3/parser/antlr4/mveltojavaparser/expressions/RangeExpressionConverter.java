package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.Expression;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.ast.expr.RangeExpr;

public final class RangeExpressionConverter {

    private RangeExpressionConverter() {
    }

    public static Node convert(Mvel3Parser.RangeExpressionContext ctx,
                               Mvel3ToJavaParserVisitor visitor) {
        Expression left = (Expression) visitor.visit(ctx.expression(0));
        Expression right = (Expression) visitor.visit(ctx.expression(1));
        Expression step = ctx.STEP() != null ? (Expression) visitor.visit(ctx.expression(2)) : null;
        RangeExpr result = new RangeExpr(TokenRangeConverter.createTokenRange(ctx), left, right, step, true);
        visitor.associateAntlrTokenWithJPNode(ctx, result);
        return result;
    }

    public static Node convertExcl(Mvel3Parser.RangeExclExpressionContext ctx,
                                   Mvel3ToJavaParserVisitor visitor) {
        Expression left = (Expression) visitor.visit(ctx.expression(0));
        Expression right = (Expression) visitor.visit(ctx.expression(1));
        Expression step = ctx.STEP() != null ? (Expression) visitor.visit(ctx.expression(2)) : null;
        RangeExpr result = new RangeExpr(TokenRangeConverter.createTokenRange(ctx), left, right, step, false);
        visitor.associateAntlrTokenWithJPNode(ctx, result);
        return result;
    }
}
