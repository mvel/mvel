package org.mvel3.parser.antlr4.mveltojavaparser;

import java.util.List;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.LocalClassDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalEnumDeclarationStmt;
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
                return convertLocalType(ctx, mvel3toJavaParserVisitor);
            }
            return null;
        }
    }

    public static Statement convertLocalType(final Mvel3Parser.BlockStatementContext ctx, final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        Mvel3Parser.LocalTypeDeclarationContext localCtx = ctx.localTypeDeclaration();
        Statement stmt;
        if (localCtx.classDeclaration() != null) {
            stmt = new LocalClassDeclarationStmt((ClassOrInterfaceDeclaration) TypeConverter.convertClassDeclaration(localCtx.classDeclaration(), mvel3toJavaParserVisitor));
        } else if (localCtx.interfaceDeclaration() != null) {
            stmt = new LocalClassDeclarationStmt((ClassOrInterfaceDeclaration) InterfaceConverter.convertInterfaceDeclaration(localCtx.interfaceDeclaration(), mvel3toJavaParserVisitor));
        } else if (localCtx.recordDeclaration() != null) {
            stmt = new LocalRecordDeclarationStmt((RecordDeclaration) RecordConverter.convertRecordDeclaration(localCtx.recordDeclaration(), mvel3toJavaParserVisitor));
        } else {
            stmt = new LocalEnumDeclarationStmt((EnumDeclaration) EnumConverter.convertEnumDeclaration(localCtx.enumDeclaration(), mvel3toJavaParserVisitor));
        }
        stmt.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
        return stmt;
    }
}
