package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.visitor.VoidVisitorWithDefaults;
import org.mvel3.parser.ast.expr.BigDecimalLiteralExpr;
import org.mvel3.parser.ast.expr.BigIntegerLiteralExpr;
import org.mvel3.parser.ast.expr.CompactWithExpression;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import org.mvel3.parser.ast.expr.DrlxExpression;
import org.mvel3.parser.ast.expr.FullyQualifiedInlineCastExpr;
import org.mvel3.parser.ast.expr.HalfBinaryExpr;
import org.mvel3.parser.ast.expr.HalfPointFreeExpr;
import org.mvel3.parser.ast.expr.InfixOperatorExpr;
import org.mvel3.parser.ast.expr.InlineCastExpr;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpressionElement;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpression;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpressionKeyValuePair;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpression;
import org.mvel3.parser.ast.expr.ModifyStatement;
import org.mvel3.parser.ast.expr.NullSafeFieldAccessExpr;
import org.mvel3.parser.ast.expr.NullSafeMethodCallExpr;
import org.mvel3.parser.ast.expr.OOPathChunk;
import org.mvel3.parser.ast.expr.OOPathExpr;
import org.mvel3.parser.ast.expr.PointFreeExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralChunkExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralInfiniteChunkExpr;
import org.mvel3.parser.ast.expr.WithStatement;

public abstract class MvelVoidVisitorWithDefaults<A> extends VoidVisitorWithDefaults<A> implements MvelVoidVisitor<A> {

    @Override()
    public void visit(BigDecimalLiteralExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(BigIntegerLiteralExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(CompactWithExpression n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(DrlNameExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(DrlxExpression n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(FullyQualifiedInlineCastExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(HalfBinaryExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(HalfPointFreeExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(InfixOperatorExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(InlineCastExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(ListCreationLiteralExpressionElement n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(ListCreationLiteralExpression n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(MapCreationLiteralExpressionKeyValuePair n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(MapCreationLiteralExpression n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(ModifyStatement n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(NullSafeFieldAccessExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(NullSafeMethodCallExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(OOPathChunk n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(OOPathExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(PointFreeExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(TemporalLiteralChunkExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(TemporalLiteralExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(TemporalLiteralInfiniteChunkExpr n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(WithStatement n, A arg) {
        defaultAction(n, arg);
    }
}
