package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.comments.Comment;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.visitor.CloneVisitor;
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
import org.mvel3.parser.ast.expr.TemporalChunkExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralChunkExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralInfiniteChunkExpr;
import org.mvel3.parser.ast.expr.WithStatement;

public class MvelCloneVisitor extends CloneVisitor implements MvelGenericVisitor<Visitable, Object> {
    @Override
    public <N extends Node> Visitable visitExtensionNode(N n, Object arg) {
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
    public Visitable visit(BigDecimalLiteralExpr n, Object arg) {
        Comment comment = cloneNode(n.getComment(), arg);
        BigDecimalLiteralExpr r = new BigDecimalLiteralExpr(n.getTokenRange().orElse(null), n.getValue());
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(BigIntegerLiteralExpr n, Object arg) {
        Comment comment = cloneNode(n.getComment(), arg);
        BigIntegerLiteralExpr r = new BigIntegerLiteralExpr(n.getTokenRange().orElse(null), n.getValue());
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(CompactWithExpression n, Object arg) {
        NodeList<AssignExpr> assignments = cloneList(n.getAssignments(), arg);
        NameExpr target = cloneNode(n.getTarget(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        CompactWithExpression r = new CompactWithExpression(n.getTokenRange().orElse(null), target, assignments);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(DrlNameExpr n, Object arg) {
        SimpleName name = cloneNode(n.getName(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        DrlNameExpr r = new DrlNameExpr(n.getTokenRange().orElse(null), name, n.getBackReferencesCount());
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(DrlxExpression n, Object arg) {
        SimpleName bind = cloneNode(n.getBind(), arg);
        Expression expr = cloneNode(n.getExpr(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        DrlxExpression r = new DrlxExpression(n.getTokenRange().orElse(null), bind, expr);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(FullyQualifiedInlineCastExpr n, Object arg) {
        Expression expression = cloneNode(n.getExpression(), arg);
        Type type = cloneNode(n.getType(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        FullyQualifiedInlineCastExpr r = new FullyQualifiedInlineCastExpr(n.getTokenRange().orElse(null), expression, type);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(HalfBinaryExpr n, Object arg) {
        Expression right = cloneNode(n.getRight(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        HalfBinaryExpr r = new HalfBinaryExpr(n.getTokenRange().orElse(null), right, n.getOperator());
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(HalfPointFreeExpr n, Object arg) {
        Expression arg1 = cloneNode(n.getArg1(), arg);
        Expression arg2 = cloneNode(n.getArg2(), arg);
        Expression arg3 = cloneNode(n.getArg3(), arg);
        Expression arg4 = cloneNode(n.getArg4(), arg);
        SimpleName operator = cloneNode(n.getOperator(), arg);
        NodeList<Expression> right = cloneList(n.getRight(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        HalfPointFreeExpr r = new HalfPointFreeExpr(n.getTokenRange().orElse(null), right, operator, n.isNegated(), arg1, arg2, arg3, arg4);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(InfixOperatorExpr n, Object arg) {
        NodeList<Expression> arguments = cloneList(n.getArguments(), arg);
        Expression left = cloneNode(n.getLeft(), arg);
        SimpleName operator = cloneNode(n.getOperator(), arg);
        Expression right = cloneNode(n.getRight(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        InfixOperatorExpr r = new InfixOperatorExpr(n.getTokenRange().orElse(null), left, right, operator, arguments, n.isImperfect());
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(InlineCastExpr n, Object arg) {
        Expression expression = cloneNode(n.getExpression(), arg);
        Type type = cloneNode(n.getType(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        InlineCastExpr r = new InlineCastExpr(n.getTokenRange().orElse(null), type, expression);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(ListCreationLiteralExpressionElement n, Object arg) {
        Expression value = cloneNode(n.getValue(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        ListCreationLiteralExpressionElement r = new ListCreationLiteralExpressionElement(n.getTokenRange().orElse(null), value);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(ListCreationLiteralExpression n, Object arg) {
        NodeList<Expression> expressions = cloneList(n.getExpressions(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        ListCreationLiteralExpression r = new ListCreationLiteralExpression(n.getTokenRange().orElse(null), expressions);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(MapCreationLiteralExpressionKeyValuePair n, Object arg) {
        Expression key = cloneNode(n.getKey(), arg);
        Expression value = cloneNode(n.getValue(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        MapCreationLiteralExpressionKeyValuePair r = new MapCreationLiteralExpressionKeyValuePair(n.getTokenRange().orElse(null), key, value);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(MapCreationLiteralExpression n, Object arg) {
        NodeList<Expression> expressions = cloneList(n.getExpressions(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        MapCreationLiteralExpression r = new MapCreationLiteralExpression(n.getTokenRange().orElse(null), expressions);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(ModifyStatement n, Object arg) {
        NodeList<Statement> expressions = cloneList(n.getExpressions(), arg);
        Expression target = cloneNode(n.getTarget(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        ModifyStatement r = new ModifyStatement(n.getTokenRange().orElse(null), target, expressions);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(NullSafeFieldAccessExpr n, Object arg) {
        SimpleName name = cloneNode(n.getName(), arg);
        Expression scope = cloneNode(n.getScope(), arg);
        NodeList<Type> typeArguments = cloneList(n.getTypeArguments().orElse(null), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        NullSafeFieldAccessExpr r = new NullSafeFieldAccessExpr(n.getTokenRange().orElse(null), scope, typeArguments, name);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(NullSafeMethodCallExpr n, Object arg) {
        NodeList<Expression> arguments = cloneList(n.getArguments(), arg);
        SimpleName name = cloneNode(n.getName(), arg);
        Expression scope = cloneNode(n.getScope(), arg);
        NodeList<Type> typeArguments = cloneList(n.getTypeArguments().orElse(null), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        NullSafeMethodCallExpr r = new NullSafeMethodCallExpr(n.getTokenRange().orElse(null), scope, typeArguments, name, arguments);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(OOPathChunk n, Object arg) {
        NodeList<DrlxExpression> condition = cloneList(n.getCondition(), arg);
        SimpleName field = cloneNode(n.getField(), arg);
        SimpleName inlineCast = cloneNode(n.getInlineCast(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        OOPathChunk r = new OOPathChunk(n.getTokenRange().orElse(null), field, inlineCast, condition);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(OOPathExpr n, Object arg) {
        NodeList<OOPathChunk> chunks = cloneList(n.getChunks(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        OOPathExpr r = new OOPathExpr(n.getTokenRange().orElse(null), chunks);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(PointFreeExpr n, Object arg) {
        Expression arg1 = cloneNode(n.getArg1(), arg);
        Expression arg2 = cloneNode(n.getArg2(), arg);
        Expression arg3 = cloneNode(n.getArg3(), arg);
        Expression arg4 = cloneNode(n.getArg4(), arg);
        Expression left = cloneNode(n.getLeft(), arg);
        SimpleName operator = cloneNode(n.getOperator(), arg);
        NodeList<Expression> right = cloneList(n.getRight(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        PointFreeExpr r = new PointFreeExpr(n.getTokenRange().orElse(null), left, right, operator, n.isNegated(), arg1, arg2, arg3, arg4);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(TemporalLiteralChunkExpr n, Object arg) {
        Comment comment = cloneNode(n.getComment(), arg);
        TemporalLiteralChunkExpr r = new TemporalLiteralChunkExpr(n.getTokenRange().orElse(null), n.getValue(), n.getTimeUnit());
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(TemporalLiteralExpr n, Object arg) {
        NodeList<TemporalChunkExpr> chunks = cloneList(n.getChunks(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        TemporalLiteralExpr r = new TemporalLiteralExpr(n.getTokenRange().orElse(null), chunks);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(TemporalLiteralInfiniteChunkExpr n, Object arg) {
        Comment comment = cloneNode(n.getComment(), arg);
        TemporalLiteralInfiniteChunkExpr r = new TemporalLiteralInfiniteChunkExpr(n.getTokenRange().orElse(null), n.getValue(), n.getTimeUnit());
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(WithStatement n, Object arg) {
        NodeList<Statement> expressions = cloneList(n.getExpressions(), arg);
        Expression target = cloneNode(n.getTarget(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        WithStatement r = new WithStatement(n.getTokenRange().orElse(null), target, expressions);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }
}
