package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.visitor.GenericVisitor;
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

public interface MvelGenericVisitor<R, A> extends GenericVisitor<R, A> {

    R visit(BigDecimalLiteralExpr n, A arg);

    R visit(BigIntegerLiteralExpr n, A arg);

    R visit(CompactWithExpression n, A arg);

    R visit(DrlNameExpr n, A arg);

    R visit(DrlxExpression n, A arg);

    R visit(FullyQualifiedInlineCastExpr n, A arg);

    R visit(HalfBinaryExpr n, A arg);

    R visit(HalfPointFreeExpr n, A arg);

    R visit(InfixOperatorExpr n, A arg);

    R visit(InlineCastExpr n, A arg);

    R visit(ListCreationLiteralExpressionElement n, A arg);

    R visit(ListCreationLiteralExpression n, A arg);

    R visit(MapCreationLiteralExpressionKeyValuePair n, A arg);

    R visit(MapCreationLiteralExpression n, A arg);

    R visit(ModifyStatement n, A arg);

    R visit(NullSafeFieldAccessExpr n, A arg);

    R visit(NullSafeMethodCallExpr n, A arg);

    R visit(OOPathChunk n, A arg);

    R visit(OOPathExpr n, A arg);

    R visit(PointFreeExpr n, A arg);

    R visit(TemporalLiteralChunkExpr n, A arg);

    R visit(TemporalLiteralExpr n, A arg);

    R visit(TemporalLiteralInfiniteChunkExpr n, A arg);

    R visit(WithStatement n, A arg);
}
