package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.Expression;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.ast.expr.RangeExpr;

public final class SliceExpressionConverter {

    private SliceExpressionConverter() {
    }

    public static Node convertSlicePrefix(Mvel3Parser.SlicePrefixExpressionContext ctx,
                                          Mvel3ToJavaParserVisitor visitor) {
        Expression target = (Expression) visitor.visit(ctx.expression(0));
        Expression end = (Expression) visitor.visit(ctx.expression(1));
        Expression step = ctx.STEP() != null ? (Expression) visitor.visit(ctx.expression(2)) : null;
        RangeExpr range = new RangeExpr(TokenRangeConverter.createTokenRange(ctx), null, end, step, true);
        ArrayAccessExpr result = new ArrayAccessExpr(target, range);
        result.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
        return result;
    }

    public static Node convertSlicePrefixExcl(Mvel3Parser.SlicePrefixExclExpressionContext ctx,
                                              Mvel3ToJavaParserVisitor visitor) {
        Expression target = (Expression) visitor.visit(ctx.expression(0));
        Expression end = (Expression) visitor.visit(ctx.expression(1));
        Expression step = ctx.STEP() != null ? (Expression) visitor.visit(ctx.expression(2)) : null;
        RangeExpr range = new RangeExpr(TokenRangeConverter.createTokenRange(ctx), null, end, step, false);
        ArrayAccessExpr result = new ArrayAccessExpr(target, range);
        result.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
        return result;
    }

    public static Node convertSlicePostfix(Mvel3Parser.SlicePostfixExpressionContext ctx,
                                           Mvel3ToJavaParserVisitor visitor) {
        Expression target = (Expression) visitor.visit(ctx.expression(0));
        Expression start = (Expression) visitor.visit(ctx.expression(1));
        RangeExpr range = new RangeExpr(TokenRangeConverter.createTokenRange(ctx), start, null, null, true);
        ArrayAccessExpr result = new ArrayAccessExpr(target, range);
        result.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
        return result;
    }

    public static Node convertSliceFull(Mvel3Parser.SliceFullExpressionContext ctx,
                                        Mvel3ToJavaParserVisitor visitor) {
        Expression target = (Expression) visitor.visit(ctx.expression(0));
        Expression step = ctx.STEP() != null ? (Expression) visitor.visit(ctx.expression(1)) : null;
        RangeExpr range = new RangeExpr(TokenRangeConverter.createTokenRange(ctx), null, null, step, true);
        ArrayAccessExpr result = new ArrayAccessExpr(target, range);
        result.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
        return result;
    }
}
