package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.visitor.GenericVisitorAdapter;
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
import org.mvel3.parser.ast.expr.ListCreationLiteralExpression;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpressionElement;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpression;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpressionKeyValuePair;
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

public class MvelGenericVisitorAdapter<R, A> extends GenericVisitorAdapter<R, A> implements MvelGenericVisitor<R, A> {
    @Override
    public <N extends Node> R visitExtensionNode(N n, A arg) {
        if (n instanceof BigDecimalLiteralExpr) {return visit((BigDecimalLiteralExpr) n, arg);}
        if (n instanceof BigIntegerLiteralExpr) {return visit((BigIntegerLiteralExpr) n, arg);}
        if (n instanceof CompactWithExpression) {return visit((CompactWithExpression) n, arg);}
        if (n instanceof DrlNameExpr) {return visit((DrlNameExpr) n, arg);}
        if (n instanceof DrlxExpression) {return visit((DrlxExpression) n, arg);}
        if (n instanceof FullyQualifiedInlineCastExpr) {return visit((FullyQualifiedInlineCastExpr) n, arg);}
        if (n instanceof HalfBinaryExpr) {return visit((HalfBinaryExpr) n, arg);}
        if (n instanceof HalfPointFreeExpr) {return visit((HalfPointFreeExpr) n, arg);}
        if (n instanceof InfixOperatorExpr) {return visit((InfixOperatorExpr) n, arg);}
        if (n instanceof InlineCastExpr) {return visit((InlineCastExpr) n, arg);}
        if (n instanceof ListCreationLiteralExpressionElement) {
            return visit((ListCreationLiteralExpressionElement) n, arg);
        }
        if (n instanceof ListCreationLiteralExpression) {return visit((ListCreationLiteralExpression) n, arg);}
        if (n instanceof MapCreationLiteralExpressionKeyValuePair) {
            return visit((MapCreationLiteralExpressionKeyValuePair) n, arg);
        }
        if (n instanceof MapCreationLiteralExpression) {return visit((MapCreationLiteralExpression) n, arg);}
        if (n instanceof ModifyStatement) {return visit((ModifyStatement) n, arg);}
        if (n instanceof NullSafeFieldAccessExpr) {return visit((NullSafeFieldAccessExpr) n, arg);}
        if (n instanceof NullSafeMethodCallExpr) {return visit((NullSafeMethodCallExpr) n, arg);}
        if (n instanceof OOPathChunk) {return visit((OOPathChunk) n, arg);}
        if (n instanceof OOPathExpr) {return visit((OOPathExpr) n, arg);}
        if (n instanceof PointFreeExpr) {return visit((PointFreeExpr) n, arg);}
        if (n instanceof TemporalLiteralChunkExpr) {return visit((TemporalLiteralChunkExpr) n, arg);}
        if (n instanceof TemporalLiteralExpr) {return visit((TemporalLiteralExpr) n, arg);}
        if (n instanceof TemporalLiteralInfiniteChunkExpr) {return visit((TemporalLiteralInfiniteChunkExpr) n, arg);}
        if (n instanceof WithStatement) {return visit((WithStatement) n, arg);}
        return super.visitExtensionNode(n, arg);
    }


    @Override()
    public R visit(BigDecimalLiteralExpr n, A arg) {
        R result;
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(BigIntegerLiteralExpr n, A arg) {
        R result;
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(CompactWithExpression n, A arg) {
        R result;
        {
            result = n.getAssignments().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getTarget().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(DrlNameExpr n, A arg) {
        R result;
        {
            result = n.getName().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(DrlxExpression n, A arg) {
        R result;
        {
            result = n.getBind().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getExpr().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(FullyQualifiedInlineCastExpr n, A arg) {
        R result;
        {
            result = n.getExpression().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getType().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(HalfBinaryExpr n, A arg) {
        R result;
        {
            result = n.getRight().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(HalfPointFreeExpr n, A arg) {
        R result;
        {
            result = n.getArg1().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getArg2().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getArg3().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getArg4().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getOperator().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getRight().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(InfixOperatorExpr n, A arg) {
        R result;
        {
            result = n.getArguments().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getLeft().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getOperator().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getRight().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(InlineCastExpr n, A arg) {
        R result;
        {
            result = n.getExpression().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getType().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(ListCreationLiteralExpressionElement n, A arg) {
        R result;
        {
            result = n.getValue().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(ListCreationLiteralExpression n, A arg) {
        R result;
        {
            result = n.getExpressions().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(MapCreationLiteralExpressionKeyValuePair n, A arg) {
        R result;
        {
            result = n.getKey().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getValue().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(MapCreationLiteralExpression n, A arg) {
        R result;
        {
            result = n.getExpressions().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(ModifyStatement n, A arg) {
        R result;
        {
            result = n.getExpressions().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getTarget().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(NullSafeFieldAccessExpr n, A arg) {
        R result;
        {
            result = n.getName().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getScope().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getTypeArguments().isPresent()) {
            result = n.getTypeArguments().get().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(NullSafeMethodCallExpr n, A arg) {
        R result;
        {
            result = n.getArguments().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getName().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getScope().isPresent()) {
            result = n.getScope().get().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getTypeArguments().isPresent()) {
            result = n.getTypeArguments().get().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(OOPathChunk n, A arg) {
        R result;
        {
            result = n.getCondition().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getField().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getInlineCast().isPresent()) {
            result = n.getInlineCast().get().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(OOPathExpr n, A arg) {
        R result;
        {
            result = n.getChunks().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(PointFreeExpr n, A arg) {
        R result;
        {
            result = n.getArg1().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getArg2().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getArg3().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getArg4().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getLeft().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getOperator().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getRight().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(TemporalLiteralChunkExpr n, A arg) {
        R result;
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(TemporalLiteralExpr n, A arg) {
        R result;
        {
            result = n.getChunks().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(TemporalLiteralInfiniteChunkExpr n, A arg) {
        R result;
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(WithStatement n, A arg) {
        R result;
        {
            result = n.getExpressions().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getTarget().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }
}
