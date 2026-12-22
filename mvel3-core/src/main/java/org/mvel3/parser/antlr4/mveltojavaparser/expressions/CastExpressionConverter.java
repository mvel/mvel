package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.ArrayCreationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.ClassExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.ReferenceType;
import com.github.javaparser.ast.type.Type;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;
import org.mvel3.parser.antlr4.mveltojavaparser.TypeConverter;

public final class CastExpressionConverter {

    private CastExpressionConverter() {
    }

    public static Node convertCastExpression(
            final Mvel3Parser.CastExpressionContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        NodeList<Type> parsedTypes = new NodeList<>();
        for (Mvel3Parser.TypeTypeContext typeCtx : ctx.typeType()) {
            parsedTypes.add((Type) TypeConverter.convertTypeType(typeCtx, mvel3toJavaParserVisitor));
        }

        Expression expression = (Expression) mvel3toJavaParserVisitor.visit(ctx.expression());

        if (parsedTypes.size() == 1) {
            CastExpr castExpr = new CastExpr(parsedTypes.get(0), expression);
            castExpr.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return castExpr;
        }

        NodeList<Expression> classExprs = new NodeList<>();
        for (Type type : parsedTypes) {
            classExprs.add(new ClassExpr(type));
        }
        ArrayInitializerExpr arrayInit = new ArrayInitializerExpr(classExprs);
        ArrayCreationExpr classArray = new ArrayCreationExpr(
                new ClassOrInterfaceType(null, "Class"),
                NodeList.nodeList(new com.github.javaparser.ast.ArrayCreationLevel()),
                arrayInit);
        MethodCallExpr autoCastCall = new MethodCallExpr(
                new NameExpr("org.mvel3.trait.TraitProxy"),
                "autoCast",
                NodeList.nodeList(classArray, expression));
        CastExpr castResult = new CastExpr(parsedTypes.get(0).clone(), autoCastCall);
        castResult.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
        return castResult;
    }
}
