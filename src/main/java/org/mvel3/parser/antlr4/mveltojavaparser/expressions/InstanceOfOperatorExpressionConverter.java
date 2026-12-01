package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.InstanceOfExpr;
import com.github.javaparser.ast.expr.PatternExpr;
import com.github.javaparser.ast.type.ReferenceType;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.PatternConverter;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.antlr4.mveltojavaparser.TypeConverter;

public final class InstanceOfOperatorExpressionConverter {

    private InstanceOfOperatorExpressionConverter() {
    }

    public static Node convertInstanceOfOperatorExpression(
            final Mvel3Parser.InstanceOfOperatorExpressionContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        Expression expression = (Expression) mvel3toJavaParserVisitor.visit(ctx.expression());

        if (ctx.pattern() != null) {
            // Java 14+ pattern matching: expr instanceof pattern
            Mvel3Parser.PatternContext patternCtx  = ctx.pattern();
            ReferenceType              type        = (ReferenceType) TypeConverter.convertTypeType(patternCtx.typeType(), mvel3toJavaParserVisitor);
            PatternExpr                patternExpr = (PatternExpr) PatternConverter.convertPattern(patternCtx, mvel3toJavaParserVisitor);

            InstanceOfExpr instanceOfExpr = new InstanceOfExpr(expression, type, patternExpr);
            instanceOfExpr.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return instanceOfExpr;
        } else {
            // Classic instanceof: expr instanceof Type
            ReferenceType  type           = (ReferenceType) TypeConverter.convertTypeType(ctx.typeType(), mvel3toJavaParserVisitor);
            InstanceOfExpr instanceOfExpr = new InstanceOfExpr(expression, type);
            instanceOfExpr.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return instanceOfExpr;
        }
    }
}
