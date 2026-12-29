package org.mvel3.parser.antlr4.mveltojavaparser;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.ReceiverParameter;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Name;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.type.Type;
import org.mvel3.parser.antlr4.ModifiersAnnotations;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;

public final class ParametersConverter {

    private ParametersConverter() {
    }

    public static NodeList<Parameter> convertFormalParameters(Mvel3Parser.FormalParametersContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (ctx == null) {
            return new NodeList<>();
        }
        NodeList<Parameter> parameters = new NodeList<>();
        // New grammar: '(' ( ( receiverParameter | formalParameter ) (',' formalParameterList)* )? ')'
        if (ctx.formalParameter() != null) {
            parameters.add((Parameter) convertFormalParameter(ctx.formalParameter(), mvel3toJavaParserVisitor));
        }
        if (ctx.formalParameterList() != null) {
            parameters.addAll(convertFormalParameterList(ctx.formalParameterList(), mvel3toJavaParserVisitor));
        }
        return parameters;
    }

    public static Node convertFormalParameter(final Mvel3Parser.FormalParameterContext ctx,
                                              final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        ModifiersAnnotations modifiersAnnotations = VariableParser.parseVariableModifiers(ctx.variableModifier());
        Type                 type                 = (Type) TypeConverter.convertTypeType(ctx.typeType(), mvel3toJavaParserVisitor);
        Type                 adjustedType         = ArrayConverter.applyArrayDimensions(type, ctx.variableDeclaratorId());
        SimpleName name = ctx.variableDeclaratorId() != null
                          ? createSimpleName(ctx.variableDeclaratorId().identifier())
                          : new SimpleName("$param");

        boolean                  isVarArgs          = ctx.ELLIPSIS() != null;
        NodeList<AnnotationExpr> varArgsAnnotations = new NodeList<>();
        if (isVarArgs && ctx.annotation() != null) {
            for (Mvel3Parser.AnnotationContext annotationContext : ctx.annotation()) {
                varArgsAnnotations.add(ModifiersConverter.convertAnnotationExpr(annotationContext));
            }
        }

        Parameter parameter = new Parameter(modifiersAnnotations.modifiers(),
                                            modifiersAnnotations.annotations(),
                                            adjustedType,
                                            isVarArgs,
                                            varArgsAnnotations,
                                            name);
        parameter.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
        return parameter;
    }

    public static NodeList<Parameter> convertFormalParameterList(final Mvel3Parser.FormalParameterListContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        NodeList<Parameter> parameters = new NodeList<>();
        if (ctx == null) {
            return parameters;
        }

        if (ctx.formalParameter() != null) {
            for (Mvel3Parser.FormalParameterContext formalParameterContext : ctx.formalParameter()) {
                parameters.add((Parameter) convertFormalParameter(formalParameterContext, mvel3toJavaParserVisitor));
            }
        }

        return parameters;
    }

    public static SimpleName createSimpleName(Mvel3Parser.IdentifierContext identifierContext) {
        SimpleName name = new SimpleName(identifierContext.getText());
        name.setTokenRange(TokenRangeConverter.createTokenRange(identifierContext));
        return name;
    }

    /**
     * Process receiver parameter (e.g., {@code Foo this} or {@code Outer.Inner this}) from
     * formalParameters and set it on the containing method or constructor declaration.
     * The receiver parameter is not a regular parameter — it's set via
     * {@link CallableDeclaration#setReceiverParameter(ReceiverParameter)}.
     */
    public static void convertReceiverParameter(
            final Mvel3Parser.FormalParametersContext formalParamsCtx,
            final CallableDeclaration<?> callableDecl,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (formalParamsCtx == null || formalParamsCtx.receiverParameter() == null) {
            return;
        }
        Mvel3Parser.ReceiverParameterContext rpCtx = formalParamsCtx.receiverParameter();

        // Parse the type
        Type type = (Type) TypeConverter.convertTypeType(rpCtx.typeType(), mvel3toJavaParserVisitor);

        // Build name from optional qualifiers + "this"
        // Grammar: typeType (identifier '.')* THIS
        StringBuilder nameBuilder = new StringBuilder();
        if (rpCtx.identifier() != null) {
            for (Mvel3Parser.IdentifierContext idCtx : rpCtx.identifier()) {
                nameBuilder.append(idCtx.getText()).append(".");
            }
        }
        nameBuilder.append("this");
        Name name = new Name(nameBuilder.toString());

        ReceiverParameter receiverParam = new ReceiverParameter(type, name);
        receiverParam.setTokenRange(TokenRangeConverter.createTokenRange(rpCtx));
        callableDecl.setReceiverParameter(receiverParam);
    }
}
