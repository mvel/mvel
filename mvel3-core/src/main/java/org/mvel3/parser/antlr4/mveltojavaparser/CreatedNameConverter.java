package org.mvel3.parser.antlr4.mveltojavaparser;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.Type;
import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;

public final class CreatedNameConverter {

    public CreatedNameConverter() {
    }

    public static Node convertCreatedName(
            final Mvel3Parser.CreatedNameContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (ctx.primitiveType() != null) {
            return TypeConverter.convertPrimitiveType(ctx.primitiveType());
        } else if (ctx.identifier() != null && !ctx.identifier().isEmpty()) {
            // Handle class/interface type creation - build qualified name with type arguments
            ClassOrInterfaceType type = null;

            // Any part of the name may have type arguments or a diamond, so each belongs to the identifier
            // it follows: in java.util.HashMap<> that is the third one.
            for (ParseTree child : ctx.children) {
                if (child instanceof Mvel3Parser.IdentifierContext) {
                    type = new ClassOrInterfaceType(type, child.getText());
                } else if (child instanceof Mvel3Parser.TypeArgumentsOrDiamondContext) {
                    type.setTypeArguments(handleTypeArgumentsOrDiamond((Mvel3Parser.TypeArgumentsOrDiamondContext) child, mvel3toJavaParserVisitor));
                }
            }

            if (type != null) {
                type.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            }
            return type;
        }

        throw new IllegalArgumentException("Unsupported created name: " + ctx.getText());
    }

    private static NodeList<Type> handleTypeArgumentsOrDiamond(
            final Mvel3Parser.TypeArgumentsOrDiamondContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (ctx.typeArguments() != null) {
            return ArgumentsConverter.convertTypeArguments(ctx.typeArguments(), mvel3toJavaParserVisitor);
        } else {
            // Handle diamond operator: <> - return empty NodeList to represent diamond
            return new NodeList<>();
        }
    }
}
