package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;

public final class PlusMinusExpressionConverter {

    private PlusMinusExpressionConverter() {}

    public static Node convert(
            final Mvel3Parser.PlusMinusExpressionContext ctx,
            final Mvel3ToJavaParserVisitor visitor) {
        Expression left = (Expression) visitor.visit(ctx.expression(0));
        Expression right = (Expression) visitor.visit(ctx.expression(1));

        return new MethodCallExpr(
                TokenRangeConverter.createTokenRange(ctx),
                new NameExpr("UncertainQuantity"),
                null,
                new com.github.javaparser.ast.expr.SimpleName("of"),
                new NodeList<>(left, right));
    }
}
