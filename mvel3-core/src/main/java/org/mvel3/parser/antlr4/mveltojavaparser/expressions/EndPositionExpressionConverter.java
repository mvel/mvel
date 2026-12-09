package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.ast.expr.EndPositionExpr;

public final class EndPositionExpressionConverter {

    private EndPositionExpressionConverter() {
    }

    public static Node convert(Mvel3Parser.EndPositionExpressionContext ctx,
                               Mvel3ToJavaParserVisitor visitor) {
        EndPositionExpr result = new EndPositionExpr(TokenRangeConverter.createTokenRange(ctx));
        visitor.associateAntlrTokenWithJPNode(ctx, result);
        return result;
    }
}
