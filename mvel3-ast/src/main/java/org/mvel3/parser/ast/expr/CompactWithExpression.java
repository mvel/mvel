package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import java.util.Optional;
import static com.github.javaparser.utils.Utils.assertNotNull;
import org.mvel3.parser.ast.metamodel.CompactWithExpressionMetaModel;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import com.github.javaparser.ast.observer.ObservableProperty;

public class CompactWithExpression extends Expression {

    private NameExpr target;

    private NodeList<AssignExpr> assignments;

    @AllFieldsConstructor
    public CompactWithExpression(NameExpr target, NodeList<AssignExpr> assignments) {
        this(null, target, assignments);
    }

    @Generated("com.github.javaparser.generator.core.node.MainConstructorGenerator")
    public CompactWithExpression(TokenRange tokenRange, NameExpr target, NodeList<AssignExpr> assignments) {
        super(tokenRange);
        setTarget(target);
        setAssignments(assignments);
        customInitialization();
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionAcceptGenerator")
    public <R, A> R accept(final GenericVisitor<R, A> v, final A arg) {
        return v.visitExtensionNode(this, arg);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionAcceptGenerator")
    public <A> void accept(final VoidVisitor<A> v, final A arg) {
        v.visitExtensionNode(this, arg);
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public NameExpr getTarget() {
        return target;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public CompactWithExpression setTarget(final NameExpr target) {
        assertNotNull(target);
        if (target == this.target) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.TARGET, this.target, target);
        if (this.target != null)
            this.target.setParentNode(null);
        this.target = target;
        setAsParentNodeOf(target);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public NodeList<AssignExpr> getAssignments() {
        return assignments;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public CompactWithExpression setAssignments(final NodeList<AssignExpr> assignments) {
        assertNotNull(assignments);
        if (assignments == this.assignments) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.ELEMENTS, this.assignments, assignments);
        if (this.assignments != null)
            this.assignments.setParentNode(null);
        this.assignments = assignments;
        setAsParentNodeOf(assignments);
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionRemoveMethodGenerator")
    public boolean remove(Node node) {
        if (node == null) {
            return false;
        }
        for (int i = 0; i < assignments.size(); i++) {
            if (assignments.get(i) == node) {
                assignments.remove(i);
                return true;
            }
        }
        return super.remove(node);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        for (int i = 0; i < assignments.size(); i++) {
            if (assignments.get(i) == node) {
                assignments.set(i, (AssignExpr) replacementNode);
                return true;
            }
        }
        if (node == target) {
            setTarget((NameExpr) replacementNode);
            return true;
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public CompactWithExpressionMetaModel getMetaModel() {
        return MvelMetaModel.compactWithExpressionMetaModel;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public CompactWithExpression clone() {
        return (CompactWithExpression) accept(CloneVisitor.create(), null);
    }
}
