package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.ArrayCreationLevel;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.PackageDeclaration;
import com.github.javaparser.ast.body.AnnotationDeclaration;
import com.github.javaparser.ast.body.AnnotationMemberDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.CompactConstructorDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.InitializerDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.ReceiverParameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.comments.BlockComment;
import com.github.javaparser.ast.comments.LineComment;
import com.github.javaparser.ast.comments.MarkdownComment;
import com.github.javaparser.ast.comments.TraditionalJavadocComment;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.ArrayCreationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.CharLiteralExpr;
import com.github.javaparser.ast.expr.ClassExpr;
import com.github.javaparser.ast.expr.ConditionalExpr;
import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.InstanceOfExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.MarkerAnnotationExpr;
import com.github.javaparser.ast.expr.MatchAllPatternExpr;
import com.github.javaparser.ast.expr.MemberValuePair;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.Name;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.RecordPatternExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.SuperExpr;
import com.github.javaparser.ast.expr.SwitchExpr;
import com.github.javaparser.ast.expr.TextBlockLiteralExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.expr.TypeExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.modules.ModuleDeclaration;
import com.github.javaparser.ast.modules.ModuleExportsDirective;
import com.github.javaparser.ast.modules.ModuleOpensDirective;
import com.github.javaparser.ast.modules.ModuleProvidesDirective;
import com.github.javaparser.ast.modules.ModuleRequiresDirective;
import com.github.javaparser.ast.modules.ModuleUsesDirective;
import com.github.javaparser.ast.stmt.AssertStmt;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.BreakStmt;
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.ContinueStmt;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.EmptyStmt;
import com.github.javaparser.ast.stmt.ExplicitConstructorInvocationStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.IfStmt;
import com.github.javaparser.ast.stmt.LabeledStmt;
import com.github.javaparser.ast.stmt.LocalClassDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalRecordDeclarationStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.SwitchStmt;
import com.github.javaparser.ast.stmt.SynchronizedStmt;
import com.github.javaparser.ast.stmt.ThrowStmt;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.stmt.UnparsableStmt;
import com.github.javaparser.ast.stmt.WhileStmt;
import com.github.javaparser.ast.stmt.YieldStmt;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.IntersectionType;
import com.github.javaparser.ast.type.PrimitiveType;
import com.github.javaparser.ast.type.TypeParameter;
import com.github.javaparser.ast.type.UnionType;
import com.github.javaparser.ast.type.UnknownType;
import com.github.javaparser.ast.type.VarType;
import com.github.javaparser.ast.type.VoidType;
import com.github.javaparser.ast.type.WildcardType;
import com.github.javaparser.ast.visitor.VoidVisitor;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.visitor.VoidVisitorAdapter;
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

public class MvelVoidVisitorAdapter<A> extends VoidVisitorAdapter<A> implements MvelVoidVisitor<A> {
    @Override
    public <N extends Node> void visitExtensionNode(N n, A arg) {
        if (n instanceof BigDecimalLiteralExpr) {
            visit((BigDecimalLiteralExpr) n, arg);
            return;
        }
        if (n instanceof BigIntegerLiteralExpr) {
            visit((BigIntegerLiteralExpr) n, arg);
            return;
        }
        if (n instanceof CompactWithExpression) {
            visit((CompactWithExpression) n, arg);
            return;
        }
        if (n instanceof DrlNameExpr) {
            visit((DrlNameExpr) n, arg);
            return;
        }
        if (n instanceof DrlxExpression) {
            visit((DrlxExpression) n, arg);
            return;
        }
        if (n instanceof FullyQualifiedInlineCastExpr) {
            visit((FullyQualifiedInlineCastExpr) n, arg);
            return;
        }
        if (n instanceof HalfBinaryExpr) {
            visit((HalfBinaryExpr) n, arg);
            return;
        }
        if (n instanceof HalfPointFreeExpr) {
            visit((HalfPointFreeExpr) n, arg);
            return;
        }
        if (n instanceof InfixOperatorExpr) {
            visit((InfixOperatorExpr) n, arg);
            return;
        }
        if (n instanceof InlineCastExpr) {
            visit((InlineCastExpr) n, arg);
            return;
        }
        if (n instanceof ListCreationLiteralExpressionElement) {
            visit((ListCreationLiteralExpressionElement) n, arg);
            return;
        }
        if (n instanceof ListCreationLiteralExpression) {
            visit((ListCreationLiteralExpression) n, arg);
            return;
        }
        if (n instanceof MapCreationLiteralExpressionKeyValuePair) {
            visit((MapCreationLiteralExpressionKeyValuePair) n, arg);
            return;
        }
        if (n instanceof MapCreationLiteralExpression) {
            visit((MapCreationLiteralExpression) n, arg);
            return;
        }
        if (n instanceof ModifyStatement) {
            visit((ModifyStatement) n, arg);
            return;
        }
        if (n instanceof NullSafeFieldAccessExpr) {
            visit((NullSafeFieldAccessExpr) n, arg);
            return;
        }
        if (n instanceof NullSafeMethodCallExpr) {
            visit((NullSafeMethodCallExpr) n, arg);
            return;
        }
        if (n instanceof OOPathChunk) {
            visit((OOPathChunk) n, arg);
            return;
        }
        if (n instanceof OOPathExpr) {
            visit((OOPathExpr) n, arg);
            return;
        }
        if (n instanceof PointFreeExpr) {
            visit((PointFreeExpr) n, arg);
            return;
        }
        if (n instanceof TemporalLiteralChunkExpr) {
            visit((TemporalLiteralChunkExpr) n, arg);
            return;
        }
        if (n instanceof TemporalLiteralExpr) {
            visit((TemporalLiteralExpr) n, arg);
            return;
        }
        if (n instanceof TemporalLiteralInfiniteChunkExpr) {
            visit((TemporalLiteralInfiniteChunkExpr) n, arg);
            return;
        }
        if (n instanceof WithStatement) {
            visit((WithStatement) n, arg);
            return;
        }
        super.visitExtensionNode(n, arg);
    }


    protected VoidVisitor<A> wrapped;

    public MvelVoidVisitorAdapter() {
    }

    public MvelVoidVisitorAdapter(VoidVisitor<A> wrapped) {
        this.wrapped = wrapped;
    }

    @Override()
    public void visit(BigDecimalLiteralExpr n, A arg) {
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(BigIntegerLiteralExpr n, A arg) {
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(CompactWithExpression n, A arg) {
        n.getAssignments().forEach(p -> p.accept(this, arg));
        n.getTarget().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(DrlNameExpr n, A arg) {
        n.getName().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(DrlxExpression n, A arg) {
        n.getBind().accept(this, arg);
        n.getExpr().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(FullyQualifiedInlineCastExpr n, A arg) {
        n.getExpression().accept(this, arg);
        n.getType().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(HalfBinaryExpr n, A arg) {
        n.getRight().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(HalfPointFreeExpr n, A arg) {
        n.getArg1().accept(this, arg);
        n.getArg2().accept(this, arg);
        n.getArg3().accept(this, arg);
        n.getArg4().accept(this, arg);
        n.getOperator().accept(this, arg);
        n.getRight().forEach(p -> p.accept(this, arg));
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(InfixOperatorExpr n, A arg) {
        n.getArguments().forEach(p -> p.accept(this, arg));
        n.getLeft().accept(this, arg);
        n.getOperator().accept(this, arg);
        n.getRight().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(InlineCastExpr n, A arg) {
        n.getExpression().accept(this, arg);
        n.getType().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(ListCreationLiteralExpressionElement n, A arg) {
        n.getValue().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(ListCreationLiteralExpression n, A arg) {
        n.getExpressions().forEach(p -> p.accept(this, arg));
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(MapCreationLiteralExpressionKeyValuePair n, A arg) {
        n.getKey().accept(this, arg);
        n.getValue().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(MapCreationLiteralExpression n, A arg) {
        n.getExpressions().forEach(p -> p.accept(this, arg));
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(ModifyStatement n, A arg) {
        n.getExpressions().forEach(p -> p.accept(this, arg));
        n.getTarget().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(NullSafeFieldAccessExpr n, A arg) {
        n.getName().accept(this, arg);
        n.getScope().accept(this, arg);
        n.getTypeArguments().ifPresent(l -> l.forEach(v -> v.accept(this, arg)));
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(NullSafeMethodCallExpr n, A arg) {
        n.getArguments().forEach(p -> p.accept(this, arg));
        n.getName().accept(this, arg);
        n.getScope().ifPresent(l -> l.accept(this, arg));
        n.getTypeArguments().ifPresent(l -> l.forEach(v -> v.accept(this, arg)));
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(OOPathChunk n, A arg) {
        n.getCondition().forEach(p -> p.accept(this, arg));
        n.getField().accept(this, arg);
        n.getInlineCast().ifPresent(l -> l.accept(this, arg));
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(OOPathExpr n, A arg) {
        n.getChunks().forEach(p -> p.accept(this, arg));
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(PointFreeExpr n, A arg) {
        n.getArg1().accept(this, arg);
        n.getArg2().accept(this, arg);
        n.getArg3().accept(this, arg);
        n.getArg4().accept(this, arg);
        n.getLeft().accept(this, arg);
        n.getOperator().accept(this, arg);
        n.getRight().forEach(p -> p.accept(this, arg));
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(TemporalLiteralChunkExpr n, A arg) {
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(TemporalLiteralExpr n, A arg) {
        n.getChunks().forEach(p -> p.accept(this, arg));
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(TemporalLiteralInfiniteChunkExpr n, A arg) {
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(WithStatement n, A arg) {
        n.getExpressions().forEach(p -> p.accept(this, arg));
        n.getTarget().accept(this, arg);
        n.getComment().ifPresent(l -> l.accept(this, arg));
    }

    @Override()
    public void visit(AnnotationDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(AnnotationMemberDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ArrayAccessExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ArrayCreationExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ArrayCreationLevel n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ArrayInitializerExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ArrayType n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(AssertStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(AssignExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(BinaryExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(BlockComment n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(BlockStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(BooleanLiteralExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(BreakStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(CastExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(CatchClause n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(CharLiteralExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ClassExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ClassOrInterfaceDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ClassOrInterfaceType n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(CompactConstructorDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(CompilationUnit n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ConditionalExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ConstructorDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ContinueStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(DoStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(DoubleLiteralExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(EmptyStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(EnclosedExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(EnumConstantDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(EnumDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ExplicitConstructorInvocationStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ExpressionStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(FieldAccessExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(FieldDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ForEachStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ForStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(IfStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ImportDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(InitializerDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(InstanceOfExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(IntegerLiteralExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(IntersectionType n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(LabeledStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(LambdaExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(LineComment n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(LocalClassDeclarationStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(LocalRecordDeclarationStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(LongLiteralExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(MarkdownComment n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(MarkerAnnotationExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(MatchAllPatternExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(MemberValuePair n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(MethodCallExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(MethodDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(MethodReferenceExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(Modifier n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ModuleDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ModuleExportsDirective n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ModuleOpensDirective n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ModuleProvidesDirective n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ModuleRequiresDirective n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ModuleUsesDirective n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(NameExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(Name n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(NormalAnnotationExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(NullLiteralExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ObjectCreationExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(PackageDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(Parameter n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(PrimitiveType n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ReceiverParameter n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(RecordDeclaration n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(RecordPatternExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ReturnStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(SimpleName n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(SingleMemberAnnotationExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(StringLiteralExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(SuperExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(SwitchEntry n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(SwitchExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(SwitchStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(SynchronizedStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(TextBlockLiteralExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ThisExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(ThrowStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(TraditionalJavadocComment n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(TryStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(TypeExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(TypeParameter n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(TypePatternExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(UnaryExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(UnionType n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(UnknownType n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(UnparsableStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(VarType n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(VariableDeclarationExpr n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(VariableDeclarator n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(VoidType n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(WhileStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(WildcardType n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }

    @Override()
    public void visit(YieldStmt n, A arg) {
        if (wrapped != null) {
            wrapped.visit(n, arg);
            return;
        }
        super.visit(n, arg);
    }
}
