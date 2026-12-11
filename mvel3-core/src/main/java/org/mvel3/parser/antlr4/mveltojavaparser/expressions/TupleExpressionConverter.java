package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.ast.expr.TupleExpr;

public final class TupleExpressionConverter {

    private TupleExpressionConverter() {
    }

    public static Node convert(Mvel3Parser.TupleExpressionContext ctx,
                               Mvel3ToJavaParserVisitor visitor) {
        NodeList<Expression> elements = new NodeList<>();
        for (Mvel3Parser.ExpressionContext exprCtx : ctx.expression()) {
            elements.add((Expression) visitor.visit(exprCtx));
        }
        TupleExpr result = new TupleExpr(TokenRangeConverter.createTokenRange(ctx), elements);
        visitor.associateAntlrTokenWithJPNode(ctx, result);
        return result;
    }
}
