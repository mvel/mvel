package org.mvel3.parser.antlr4.mveltojavaparser;

import java.util.List;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.LocalClassDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalRecordDeclarationStmt;
import com.github.javaparser.ast.stmt.Statement;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.tolerant.TolerantBlockConverter;

public final class BlockConverter {

    private BlockConverter() {
    }

    public static Node convertBlock(final Mvel3Parser.BlockContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (mvel3toJavaParserVisitor.isTolerantMode()) {
            return TolerantBlockConverter.convertBlock(ctx, mvel3toJavaParserVisitor);
        } else {
            BlockStmt blockStmt = new BlockStmt();
            blockStmt.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
            blockStmt.setStatements(convertStatements(ctx.blockStatement(), mvel3toJavaParserVisitor));
            return blockStmt;
        }
    }

    public static NodeList<Statement> convertStatements(final List<Mvel3Parser.BlockStatementContext> contexts,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        NodeList<Statement> statements = new NodeList<>();
        for (Mvel3Parser.BlockStatementContext context : contexts) {
            Node node = convertBlockStatement(context, mvel3toJavaParserVisitor);
            if (node instanceof BlockStmt inlinedBlock && VariableConverter.isInlineDestructuring(inlinedBlock)) {
                statements.addAll(inlinedBlock.getStatements());
            } else if (node instanceof Statement statement) {
                statements.add(statement);
            }
        }
        return statements;
    }

    public static Node convertBlockStatement(final Mvel3Parser.BlockStatementContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (mvel3toJavaParserVisitor.isTolerantMode()) {
            return TolerantBlockConverter.convertBlockStatement(ctx, mvel3toJavaParserVisitor);
        } else {
            if (ctx.localVariableDeclaration() != null) {
                com.github.javaparser.ast.Node varNode = VariableConverter.convertLocalVariableDeclaration(ctx.localVariableDeclaration(), mvel3toJavaParserVisitor);
                if (varNode instanceof BlockStmt) {
                    return varNode;
                }
                VariableDeclarationExpr varDecl = (VariableDeclarationExpr) varNode;
                ExpressionStmt exprStmt = new ExpressionStmt(varDecl);
                exprStmt.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
                return exprStmt;
            } else if (ctx.statement() != null) {
                return StatementConverter.convertStatement(ctx.statement(), mvel3toJavaParserVisitor);
            } else if (ctx.localTypeDeclaration() != null) {
                Mvel3Parser.LocalTypeDeclarationContext localCtx = ctx.localTypeDeclaration();
                if (localCtx.classDeclaration() != null) {
                    ClassOrInterfaceDeclaration classDecl = (ClassOrInterfaceDeclaration) TypeConverter.convertClassDeclaration(localCtx.classDeclaration(), mvel3toJavaParserVisitor);
                    LocalClassDeclarationStmt stmt = new LocalClassDeclarationStmt(classDecl);
                    stmt.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
                    return stmt;
                } else if (localCtx.interfaceDeclaration() != null) {
                    ClassOrInterfaceDeclaration interfaceDecl = (ClassOrInterfaceDeclaration) InterfaceConverter.convertInterfaceDeclaration(localCtx.interfaceDeclaration(), mvel3toJavaParserVisitor);
                    LocalClassDeclarationStmt stmt = new LocalClassDeclarationStmt(interfaceDecl);
                    stmt.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
                    return stmt;
                } else if (localCtx.recordDeclaration() != null) {
                    RecordDeclaration recordDecl = (RecordDeclaration) RecordConverter.convertRecordDeclaration(localCtx.recordDeclaration(), mvel3toJavaParserVisitor);
                    LocalRecordDeclarationStmt stmt = new LocalRecordDeclarationStmt(recordDecl);
                    stmt.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
                    return stmt;
                }
            }
            return null;
        }
    }
}
