package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.visitor.GenericVisitorWithDefaults;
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

public abstract class MvelGenericVisitorWithDefaults<R, A> extends GenericVisitorWithDefaults<R, A> implements MvelGenericVisitor<R, A> {

    @Override()
    public R visit(BigDecimalLiteralExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(BigIntegerLiteralExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(CompactWithExpression n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(DrlNameExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(DrlxExpression n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(FullyQualifiedInlineCastExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(HalfBinaryExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(HalfPointFreeExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(InfixOperatorExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(InlineCastExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(ListCreationLiteralExpressionElement n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(ListCreationLiteralExpression n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(MapCreationLiteralExpressionKeyValuePair n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(MapCreationLiteralExpression n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(ModifyStatement n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(NullSafeFieldAccessExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(NullSafeMethodCallExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(OOPathChunk n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(OOPathExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(PointFreeExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(TemporalLiteralChunkExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(TemporalLiteralExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(TemporalLiteralInfiniteChunkExpr n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(WithStatement n, A arg) {
        return defaultAction(n, arg);
    }
}
