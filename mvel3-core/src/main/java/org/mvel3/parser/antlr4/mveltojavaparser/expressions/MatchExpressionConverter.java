package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.antlr.v4.runtime.tree.Trees;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;

public final class MatchExpressionConverter {

    private MatchExpressionConverter() {}

    public static Node convertMatchExpression(
            final Mvel3Parser.MatchExpressionContext ctx,
            final Mvel3ToJavaParserVisitor visitor) {

        Expression eventExpr = (Expression) visitor.visit(ctx.expression());
        String patternString = reconstructPattern(ctx.structuralPattern());

        String escaped = patternString.replace("\\", "\\\\").replace("\"", "\\\"");
        return new MethodCallExpr(
            TokenRangeConverter.createTokenRange(ctx),
            new NameExpr("org.mvel3.eventmatcher.MatchExpressionSupport"),
            null,
            new SimpleName("matches"),
            new NodeList<>(eventExpr, new StringLiteralExpr(escaped)));
    }

    /**
     * The text of a condition, to be parsed again. Unlike {@code getText()} it puts a space where the source has
     * whitespace or a comment, so that {@code value instanceof String} stays three tokens. Comments are left out
     * because PatternParser does not know them and would read a brace or comma in one as the end of the condition.
     */
    public static String expressionText(final Mvel3Parser.ExpressionContext ctx) {
        StringBuilder sb = new StringBuilder();
        Token previous = null;
        for (ParseTree node : Trees.getDescendants(ctx)) {
            if (node instanceof TerminalNode terminal) {
                Token token = terminal.getSymbol();
                if (previous != null && token.getStartIndex() > previous.getStopIndex() + 1) {
                    sb.append(' ');
                }
                sb.append(token.getText());
                previous = token;
            }
        }
        return sb.toString();
    }

    private static String reconstructPattern(Mvel3Parser.StructuralPatternContext ctx) {
        StringBuilder sb = new StringBuilder();
        sb.append("{ ");

        if (ctx.fieldPredicateList() != null) {
            reconstructFieldPredicateList(ctx.fieldPredicateList(), sb);
        }

        sb.append(" }");

        if (ctx.WHERE() != null) {
            sb.append(" where ");
            sb.append(expressionText(ctx.expression()));
        }

        return sb.toString();
    }

    private static void reconstructFieldPredicateList(
            Mvel3Parser.FieldPredicateListContext ctx, StringBuilder sb) {
        boolean first = true;
        for (Mvel3Parser.FieldPredicateContext fieldCtx : ctx.fieldPredicate()) {
            if (!first) sb.append(", ");
            first = false;
            reconstructFieldPredicate(fieldCtx, sb);
        }
    }

    private static void reconstructFieldPredicate(
            Mvel3Parser.FieldPredicateContext ctx, StringBuilder sb) {
        sb.append(ctx.identifier().getText()).append(": ");

        if (ctx.fieldPredicateValue() != null) {
            reconstructFieldPredicateValue(ctx.fieldPredicateValue(), sb);
        } else if (ctx.fieldPredicateList() != null) {
            sb.append("{ ");
            reconstructFieldPredicateList(ctx.fieldPredicateList(), sb);
            sb.append(" }");
        }
    }

    private static void reconstructFieldPredicateValue(
            Mvel3Parser.FieldPredicateValueContext ctx, StringBuilder sb) {
        if (ctx.PREFIX_KW() != null) {
            sb.append("prefix(").append(ctx.STRING_LITERAL(0).getText()).append(")");
        } else if (ctx.MATCHES() != null) {
            sb.append("matches(").append(ctx.STRING_LITERAL(0).getText()).append(")");
        } else if (!ctx.STRING_LITERAL().isEmpty()) {
            boolean first = true;
            for (var lit : ctx.STRING_LITERAL()) {
                if (!first) sb.append(" | ");
                first = false;
                sb.append(lit.getText());
            }
        } else {
            sb.append(expressionText(ctx.expression()));
        }
    }
}
