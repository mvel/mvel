package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpression;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpressionElement;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.ast.expr.InfixOperatorExpr;

public class InfixOperatorExpressionConverter {

    public static Node convert(
            final Mvel3Parser.InfixOperatorExpressionContext ctx,
            final Mvel3ToJavaParserVisitor visitor) {
        Expression left         = (Expression) visitor.visit(ctx.expression(0));
        Expression right        = (Expression) visitor.visit(ctx.expression(1));
        String     operatorName = ctx.infixIdentifier().getText();
        boolean    imperfect    = ctx.TILDE() != null;

        if (!imperfect
            && left instanceof EnclosedExpr enclosedLeft
            && enclosedLeft.getInner() instanceof NameExpr typeNameExpr
            && right instanceof ListCreationLiteralExpression listLiteral
            && listLiteral.getExpressions().size() == 1) {
            Expression           indexElement = listLiteral.getExpressions().get(0);
            Expression           index        = (indexElement instanceof ListCreationLiteralExpressionElement elem) ? elem.getValue() : indexElement;
            ClassOrInterfaceType castType     = new ClassOrInterfaceType(null, typeNameExpr.getNameAsString());
            ArrayAccessExpr      arrayAccess  = new ArrayAccessExpr(new NameExpr(operatorName), index);
            CastExpr             castExpr     = new CastExpr(castType, arrayAccess);
            castExpr.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return castExpr;
        }

        NodeList<Expression> arguments = new NodeList<>();
        if (ctx.expressionList() != null) {
            for (Mvel3Parser.ExpressionContext exprCtx : ctx.expressionList().expression()) {
                arguments.add((Expression) visitor.visit(exprCtx));
            }
        }

        return new InfixOperatorExpr(
                TokenRangeConverter.createTokenRange(ctx),
                left, right,
                new SimpleName(operatorName),
                arguments,
                imperfect);
    }
}
