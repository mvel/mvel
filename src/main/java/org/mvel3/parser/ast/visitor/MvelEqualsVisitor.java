package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.visitor.EqualsVisitor;
import com.github.javaparser.ast.visitor.Visitable;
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

public class MvelEqualsVisitor extends EqualsVisitor implements MvelGenericVisitor<Boolean, Visitable> {
    @Override
    public <N extends Node> Boolean visitExtensionNode(N n, Visitable arg) {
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
    public Boolean visit(BigDecimalLiteralExpr n, Visitable arg) {
        final BigDecimalLiteralExpr n2 = (BigDecimalLiteralExpr) arg;
        if (!objEquals(n.getValue(), n2.getValue()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(BigIntegerLiteralExpr n, Visitable arg) {
        final BigIntegerLiteralExpr n2 = (BigIntegerLiteralExpr) arg;
        if (!objEquals(n.getValue(), n2.getValue()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(CompactWithExpression n, Visitable arg) {
        final CompactWithExpression n2 = (CompactWithExpression) arg;
        if (!nodesEquals(n.getAssignments(), n2.getAssignments()))
            return false;
        if (!nodeEquals(n.getTarget(), n2.getTarget()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(DrlNameExpr n, Visitable arg) {
        final DrlNameExpr n2 = (DrlNameExpr) arg;
        if (!objEquals(n.getBackReferencesCount(), n2.getBackReferencesCount()))
            return false;
        if (!nodeEquals(n.getName(), n2.getName()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(DrlxExpression n, Visitable arg) {
        final DrlxExpression n2 = (DrlxExpression) arg;
        if (!nodeEquals(n.getBind(), n2.getBind()))
            return false;
        if (!nodeEquals(n.getExpr(), n2.getExpr()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(FullyQualifiedInlineCastExpr n, Visitable arg) {
        final FullyQualifiedInlineCastExpr n2 = (FullyQualifiedInlineCastExpr) arg;
        if (!nodeEquals(n.getExpression(), n2.getExpression()))
            return false;
        if (!nodeEquals(n.getType(), n2.getType()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(HalfBinaryExpr n, Visitable arg) {
        final HalfBinaryExpr n2 = (HalfBinaryExpr) arg;
        if (!objEquals(n.getOperator(), n2.getOperator()))
            return false;
        if (!nodeEquals(n.getRight(), n2.getRight()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(HalfPointFreeExpr n, Visitable arg) {
        final HalfPointFreeExpr n2 = (HalfPointFreeExpr) arg;
        if (!nodeEquals(n.getArg1(), n2.getArg1()))
            return false;
        if (!nodeEquals(n.getArg2(), n2.getArg2()))
            return false;
        if (!nodeEquals(n.getArg3(), n2.getArg3()))
            return false;
        if (!nodeEquals(n.getArg4(), n2.getArg4()))
            return false;
        if (!objEquals(n.isNegated(), n2.isNegated()))
            return false;
        if (!nodeEquals(n.getOperator(), n2.getOperator()))
            return false;
        if (!nodesEquals(n.getRight(), n2.getRight()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(InfixOperatorExpr n, Visitable arg) {
        final InfixOperatorExpr n2 = (InfixOperatorExpr) arg;
        if (!nodesEquals(n.getArguments(), n2.getArguments()))
            return false;
        if (!objEquals(n.isImperfect(), n2.isImperfect()))
            return false;
        if (!nodeEquals(n.getLeft(), n2.getLeft()))
            return false;
        if (!nodeEquals(n.getOperator(), n2.getOperator()))
            return false;
        if (!nodeEquals(n.getRight(), n2.getRight()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(InlineCastExpr n, Visitable arg) {
        final InlineCastExpr n2 = (InlineCastExpr) arg;
        if (!nodeEquals(n.getExpression(), n2.getExpression()))
            return false;
        if (!nodeEquals(n.getType(), n2.getType()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(ListCreationLiteralExpressionElement n, Visitable arg) {
        final ListCreationLiteralExpressionElement n2 = (ListCreationLiteralExpressionElement) arg;
        if (!nodeEquals(n.getValue(), n2.getValue()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(ListCreationLiteralExpression n, Visitable arg) {
        final ListCreationLiteralExpression n2 = (ListCreationLiteralExpression) arg;
        if (!nodesEquals(n.getExpressions(), n2.getExpressions()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(MapCreationLiteralExpressionKeyValuePair n, Visitable arg) {
        final MapCreationLiteralExpressionKeyValuePair n2 = (MapCreationLiteralExpressionKeyValuePair) arg;
        if (!nodeEquals(n.getKey(), n2.getKey()))
            return false;
        if (!nodeEquals(n.getValue(), n2.getValue()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(MapCreationLiteralExpression n, Visitable arg) {
        final MapCreationLiteralExpression n2 = (MapCreationLiteralExpression) arg;
        if (!nodesEquals(n.getExpressions(), n2.getExpressions()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(ModifyStatement n, Visitable arg) {
        final ModifyStatement n2 = (ModifyStatement) arg;
        if (!nodesEquals(n.getExpressions(), n2.getExpressions()))
            return false;
        if (!nodeEquals(n.getTarget(), n2.getTarget()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(NullSafeFieldAccessExpr n, Visitable arg) {
        final NullSafeFieldAccessExpr n2 = (NullSafeFieldAccessExpr) arg;
        if (!nodeEquals(n.getName(), n2.getName()))
            return false;
        if (!nodeEquals(n.getScope(), n2.getScope()))
            return false;
        if (!nodesEquals(n.getTypeArguments(), n2.getTypeArguments()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(NullSafeMethodCallExpr n, Visitable arg) {
        final NullSafeMethodCallExpr n2 = (NullSafeMethodCallExpr) arg;
        if (!nodesEquals(n.getArguments(), n2.getArguments()))
            return false;
        if (!nodeEquals(n.getName(), n2.getName()))
            return false;
        if (!nodeEquals(n.getScope(), n2.getScope()))
            return false;
        if (!nodesEquals(n.getTypeArguments(), n2.getTypeArguments()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(OOPathChunk n, Visitable arg) {
        final OOPathChunk n2 = (OOPathChunk) arg;
        if (!nodesEquals(n.getCondition(), n2.getCondition()))
            return false;
        if (!nodeEquals(n.getField(), n2.getField()))
            return false;
        if (!nodeEquals(n.getInlineCast(), n2.getInlineCast()))
            return false;
        if (!objEquals(n.isPassive(), n2.isPassive()))
            return false;
        if (!objEquals(n.isSingleValue(), n2.isSingleValue()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(OOPathExpr n, Visitable arg) {
        final OOPathExpr n2 = (OOPathExpr) arg;
        if (!nodesEquals(n.getChunks(), n2.getChunks()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(PointFreeExpr n, Visitable arg) {
        final PointFreeExpr n2 = (PointFreeExpr) arg;
        if (!nodeEquals(n.getArg1(), n2.getArg1()))
            return false;
        if (!nodeEquals(n.getArg2(), n2.getArg2()))
            return false;
        if (!nodeEquals(n.getArg3(), n2.getArg3()))
            return false;
        if (!nodeEquals(n.getArg4(), n2.getArg4()))
            return false;
        if (!nodeEquals(n.getLeft(), n2.getLeft()))
            return false;
        if (!objEquals(n.isNegated(), n2.isNegated()))
            return false;
        if (!nodeEquals(n.getOperator(), n2.getOperator()))
            return false;
        if (!nodesEquals(n.getRight(), n2.getRight()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(TemporalLiteralChunkExpr n, Visitable arg) {
        final TemporalLiteralChunkExpr n2 = (TemporalLiteralChunkExpr) arg;
        if (!objEquals(n.getTimeUnit(), n2.getTimeUnit()))
            return false;
        if (!objEquals(n.getValue(), n2.getValue()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(TemporalLiteralExpr n, Visitable arg) {
        final TemporalLiteralExpr n2 = (TemporalLiteralExpr) arg;
        if (!nodesEquals(n.getChunks(), n2.getChunks()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(TemporalLiteralInfiniteChunkExpr n, Visitable arg) {
        final TemporalLiteralInfiniteChunkExpr n2 = (TemporalLiteralInfiniteChunkExpr) arg;
        if (!objEquals(n.getTimeUnit(), n2.getTimeUnit()))
            return false;
        if (!objEquals(n.getValue(), n2.getValue()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(WithStatement n, Visitable arg) {
        final WithStatement n2 = (WithStatement) arg;
        if (!nodesEquals(n.getExpressions(), n2.getExpressions()))
            return false;
        if (!nodeEquals(n.getTarget(), n2.getTarget()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }
}
