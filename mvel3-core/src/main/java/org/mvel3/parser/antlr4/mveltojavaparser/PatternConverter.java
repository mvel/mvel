package org.mvel3.parser.antlr4.mveltojavaparser;

import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ComponentPatternExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MatchAllPatternExpr;
import com.github.javaparser.ast.expr.RecordPatternExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.type.ReferenceType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.type.VarType;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;

public final class PatternConverter {

    private PatternConverter() {
    }

    public static Expression convertPattern(
            final Mvel3Parser.PatternContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (ctx.variableDeclaratorId() != null) {
            // Type pattern: variableModifier* typeType annotation* variableDeclaratorId
            Type type = (Type) TypeConverter.convertTypeType(ctx.typeType(), mvel3toJavaParserVisitor);
            String name = ctx.variableDeclaratorId().identifier().getText();

            NodeList<Modifier>       modifiers   = new NodeList<>();
            NodeList<AnnotationExpr> annotations = new NodeList<>();

            if (ctx.variableModifier() != null) {
                for (Mvel3Parser.VariableModifierContext modCtx : ctx.variableModifier()) {
                    if (modCtx.FINAL() != null) {
                        modifiers.add(Modifier.finalModifier());
                    } else if (modCtx.annotation() != null) {
                        annotations.add(ModifiersConverter.convertAnnotationExpr(modCtx.annotation()));
                    }
                }
            }

            if (ctx.annotation() != null) {
                for (Mvel3Parser.AnnotationContext annCtx : ctx.annotation()) {
                    annotations.add(ModifiersConverter.convertAnnotationExpr(annCtx));
                }
            }

            if (!annotations.isEmpty()) {
                type.setAnnotations(annotations);
            }

            TypePatternExpr patternExpr = new TypePatternExpr(modifiers, type, new SimpleName(name));
            patternExpr.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return patternExpr;
        } else {
            // Record pattern: typeType '(' componentPatternList? ')'
            ReferenceType type = (ReferenceType) TypeConverter.convertTypeType(ctx.typeType(), mvel3toJavaParserVisitor);

            NodeList<ComponentPatternExpr> components = new NodeList<>();
            if (ctx.componentPatternList() != null) {
                for (Mvel3Parser.ComponentPatternContext compCtx : ctx.componentPatternList().componentPattern()) {
                    components.add(convertComponentPattern(compCtx, mvel3toJavaParserVisitor));
                }
            }

            RecordPatternExpr patternExpr = new RecordPatternExpr(new NodeList<>(), type, components);
            patternExpr.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return patternExpr;
        }
    }

    public static ComponentPatternExpr convertComponentPattern(
            final Mvel3Parser.ComponentPatternContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (ctx.VAR() != null) {
            NodeList<Modifier> modifiers = new NodeList<>();
            ctx.variableModifier().stream().filter(modifier -> modifier.FINAL() != null).forEach(modifier -> modifiers.add(Modifier.finalModifier()));
            VarType type = new VarType();
            type.setTokenRange(TokenRangeConverter.createTokenRange(ctx.VAR().getSymbol()));
            TypePatternExpr patternExpr = new TypePatternExpr(modifiers, type, new SimpleName(ctx.identifier().getText()));
            patternExpr.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return patternExpr;
        } else if (ctx.pattern() != null) {
            return (ComponentPatternExpr) convertPattern(ctx.pattern(), mvel3toJavaParserVisitor);
        } else if (ctx.identifier() != null) {
            // Unnamed pattern: '_'
            MatchAllPatternExpr matchAll = new MatchAllPatternExpr(new NodeList<>());
            matchAll.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return matchAll;
        }
        throw new IllegalStateException("Unexpected componentPattern alternative: " + ctx.getText());
    }
}
