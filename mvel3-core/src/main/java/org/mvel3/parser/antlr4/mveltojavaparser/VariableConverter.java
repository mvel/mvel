package org.mvel3.parser.antlr4.mveltojavaparser;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.type.VarType;
import org.mvel3.parser.antlr4.ModifiersAnnotations;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;

public final class VariableConverter {

    private static final com.github.javaparser.ast.DataKey<Boolean> INLINE_DESTRUCTURING = new com.github.javaparser.ast.DataKey<>() {};

    private static int tupleDestructuringCounter = 0;

    private VariableConverter() {
    }

    public static void resetDestructuringCounter() {
        tupleDestructuringCounter = 0;
    }

    public static boolean isInlineDestructuring(com.github.javaparser.ast.stmt.BlockStmt block) {
        return block.containsData(INLINE_DESTRUCTURING);
    }

    public static Node convertLocalVariableDeclaration(final Mvel3Parser.LocalVariableDeclarationContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        // Handle both: var x = expression; and Type name = expression;
        ModifiersAnnotations varModifiers = VariableParser.parseVariableModifiers(ctx.variableModifier());

        if (ctx.VAR() != null) {
            java.util.List<Mvel3Parser.IdentifierContext> identifiers = ctx.identifier();

            if (ctx.LPAREN() != null && identifiers.size() > 1) {
                return convertTupleDestructuring(ctx, identifiers, mvel3toJavaParserVisitor);
            }

            // Handle: var[] x = expression;
            if (ctx.LBRACK() != null) {
                Type varArrayType = new ArrayType(new VarType());
                varArrayType.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
                String varName = identifiers.get(0).getText();

                VariableDeclarator varDeclarator = new VariableDeclarator(varArrayType, varName);
                varDeclarator.setTokenRange(TokenRangeConverter.createTokenRange(ctx));

                if (ctx.expression() != null) {
                    Expression initializer = (Expression) mvel3toJavaParserVisitor.visit(ctx.expression());
                    varDeclarator.setInitializer(initializer);
                }

                NodeList<VariableDeclarator> declarators = new NodeList<>();
                declarators.add(varDeclarator);
                VariableDeclarationExpr varDecl = new VariableDeclarationExpr(varModifiers.modifiers(), varModifiers.annotations(), declarators);
                varDecl.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
                return varDecl;
            }

            // Handle: var x = expression;
            Type varType = new VarType();
            varType.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            String varName = identifiers.get(0).getText();

            VariableDeclarator varDeclarator = new VariableDeclarator(varType, varName);
            varDeclarator.setTokenRange(TokenRangeConverter.createTokenRange(ctx));

            // Handle initializer for var declaration
            if (ctx.expression() != null) {
                Expression initializer = (Expression) mvel3toJavaParserVisitor.visit(ctx.expression());
                varDeclarator.setInitializer(initializer);
            }

            NodeList<VariableDeclarator> declarators = new NodeList<>();
            declarators.add(varDeclarator);
            VariableDeclarationExpr varDecl = new VariableDeclarationExpr(varModifiers.modifiers(), varModifiers.annotations(), declarators);
            varDecl.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return varDecl;
        } else if (ctx.typeType() != null && ctx.variableDeclarators() != null) {
            // Handle: Type name = expression;
            Type varType = (Type) TypeConverter.convertTypeType(ctx.typeType(), mvel3toJavaParserVisitor);

            // Create NodeList for multiple declarators (though we usually have just one)
            NodeList<VariableDeclarator> declarators = new NodeList<>();

            for (Mvel3Parser.VariableDeclaratorContext declaratorCtx : ctx.variableDeclarators().variableDeclarator()) {
                // Get variable name
                String varName = declaratorCtx.variableDeclaratorId().identifier().getText();

                // Apply C-style array dimensions from variableDeclaratorId
                Type declType = ArrayConverter.applyArrayDimensions(varType, declaratorCtx.variableDeclaratorId());

                // Create variable declarator
                VariableDeclarator varDeclarator = new VariableDeclarator(declType, varName);
                varDeclarator.setTokenRange(TokenRangeConverter.createTokenRange(declaratorCtx));

                // Handle initializer if present
                if (declaratorCtx.variableInitializer() != null) {
                    Expression initializer = (Expression) convertVariableInitializer(declaratorCtx.variableInitializer(), mvel3toJavaParserVisitor);
                    varDeclarator.setInitializer(initializer);
                }

                declarators.add(varDeclarator);
            }

            // Create the variable declaration expression with all declarators
            VariableDeclarationExpr varDecl = new VariableDeclarationExpr(varModifiers.modifiers(), varModifiers.annotations(), declarators);
            varDecl.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            return varDecl;
        } else {
            throw new IllegalArgumentException("Unsupported local variable declaration: " + ctx.getText());
        }
    }

    public static Node convertVariableInitializer(Mvel3Parser.VariableInitializerContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (ctx.arrayInitializer() != null) {
            return ArrayConverter.convertArrayInitializer(ctx.arrayInitializer(), mvel3toJavaParserVisitor);
        } else if (ctx.expression() != null) {
            return mvel3toJavaParserVisitor.visit(ctx.expression());
        }
        return null;
    }

    private static Node convertTupleDestructuring(
            Mvel3Parser.LocalVariableDeclarationContext ctx,
            java.util.List<Mvel3Parser.IdentifierContext> identifiers,
            Mvel3ToJavaParserVisitor visitor) {

        Expression initializer = (Expression) visitor.visit(ctx.expression());

        String             tempName = "__tuple_" + tupleDestructuringCounter++;
        VariableDeclarator tempDecl = new VariableDeclarator(new VarType(), tempName);
        tempDecl.setInitializer(initializer);
        VariableDeclarationExpr tempVarDecl = new VariableDeclarationExpr(tempDecl);

        com.github.javaparser.ast.stmt.BlockStmt block = new com.github.javaparser.ast.stmt.BlockStmt();
        block.setData(INLINE_DESTRUCTURING, true);
        block.addStatement(new com.github.javaparser.ast.stmt.ExpressionStmt(tempVarDecl));

        for (int i = 0; i < identifiers.size(); i++) {
            String name = identifiers.get(i).getText();
            if ("_".equals(name)) {
                continue;
            }

            com.github.javaparser.ast.expr.MethodCallExpr componentCall = new com.github.javaparser.ast.expr.MethodCallExpr(
                    new com.github.javaparser.ast.expr.NameExpr(tempName), "get" + (char) ('A' + i));
            VariableDeclarator varDecl = new VariableDeclarator(new VarType(), name);
            varDecl.setInitializer(componentCall);
            VariableDeclarationExpr varDeclExpr = new VariableDeclarationExpr(varDecl);
            block.addStatement(new com.github.javaparser.ast.stmt.ExpressionStmt(varDeclExpr));
        }

        return block;
    }

}
