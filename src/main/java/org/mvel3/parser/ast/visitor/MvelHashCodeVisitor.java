package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.visitor.HashCodeVisitor;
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

public class MvelHashCodeVisitor extends HashCodeVisitor implements MvelGenericVisitor<Integer, Void> {
    @Override
    public <N extends Node> Integer visitExtensionNode(N n, Void arg) {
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
    public Integer visit(BigDecimalLiteralExpr n, Void arg) {
        return (n.getValue().hashCode()) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(BigIntegerLiteralExpr n, Void arg) {
        return (n.getValue().hashCode()) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(CompactWithExpression n, Void arg) {
        return (n.getAssignments().accept(this, arg)) * 31 + (n.getTarget().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(DrlNameExpr n, Void arg) {
        return n.getBackReferencesCount() * 31 + (n.getName().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(DrlxExpression n, Void arg) {
        return (n.getBind().accept(this, arg)) * 31 + (n.getExpr().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(FullyQualifiedInlineCastExpr n, Void arg) {
        return (n.getExpression().accept(this, arg)) * 31 + (n.getType().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(HalfBinaryExpr n, Void arg) {
        return (n.getOperator().hashCode()) * 31 + (n.getRight().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(HalfPointFreeExpr n, Void arg) {
        return (n.getArg1().accept(this, arg)) * 31 + (n.getArg2().accept(this, arg)) * 31 + (n.getArg3().accept(this, arg)) * 31 + (n.getArg4().accept(this, arg)) * 31 + (n.isNegated() ? 1 : 0) * 31 + (n.getOperator().accept(this, arg)) * 31 + (n.getRight().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(InfixOperatorExpr n, Void arg) {
        return (n.getArguments().accept(this, arg)) * 31 + (n.isImperfect() ? 1 : 0) * 31 + (n.getLeft().accept(this, arg)) * 31 + (n.getOperator().accept(this, arg)) * 31 + (n.getRight().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(InlineCastExpr n, Void arg) {
        return (n.getExpression().accept(this, arg)) * 31 + (n.getType().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(ListCreationLiteralExpressionElement n, Void arg) {
        return (n.getValue().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(ListCreationLiteralExpression n, Void arg) {
        return (n.getExpressions().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(MapCreationLiteralExpressionKeyValuePair n, Void arg) {
        return (n.getKey().accept(this, arg)) * 31 + (n.getValue().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(MapCreationLiteralExpression n, Void arg) {
        return (n.getExpressions().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(ModifyStatement n, Void arg) {
        return (n.getExpressions().accept(this, arg)) * 31 + (n.getTarget().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(NullSafeFieldAccessExpr n, Void arg) {
        return (n.getName().accept(this, arg)) * 31 + (n.getScope().accept(this, arg)) * 31 + (n.getTypeArguments().isPresent() ? n.getTypeArguments().get().accept(this, arg) : 0) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(NullSafeMethodCallExpr n, Void arg) {
        return (n.getArguments().accept(this, arg)) * 31 + (n.getName().accept(this, arg)) * 31 + (n.getScope().isPresent() ? n.getScope().get().accept(this, arg) : 0) * 31 + (n.getTypeArguments().isPresent() ? n.getTypeArguments().get().accept(this, arg) : 0) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(OOPathChunk n, Void arg) {
        return (n.getCondition().accept(this, arg)) * 31 + (n.getField().accept(this, arg)) * 31 + (n.getInlineCast().isPresent() ? n.getInlineCast().get().accept(this, arg) : 0) * 31 + (n.isPassive() ? 1 : 0) * 31 + (n.isSingleValue() ? 1 : 0) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(OOPathExpr n, Void arg) {
        return (n.getChunks().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(PointFreeExpr n, Void arg) {
        return (n.getArg1().accept(this, arg)) * 31 + (n.getArg2().accept(this, arg)) * 31 + (n.getArg3().accept(this, arg)) * 31 + (n.getArg4().accept(this, arg)) * 31 + (n.getLeft().accept(this, arg)) * 31 + (n.isNegated() ? 1 : 0) * 31 + (n.getOperator().accept(this, arg)) * 31 + (n.getRight().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(TemporalLiteralChunkExpr n, Void arg) {
        return (n.getTimeUnit().hashCode()) * 31 + n.getValue() * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(TemporalLiteralExpr n, Void arg) {
        return (n.getChunks().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(TemporalLiteralInfiniteChunkExpr n, Void arg) {
        return (n.getTimeUnit().hashCode()) * 31 + (n.getValue().hashCode()) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(WithStatement n, Void arg) {
        return (n.getExpressions().accept(this, arg)) * 31 + (n.getTarget().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }
}
