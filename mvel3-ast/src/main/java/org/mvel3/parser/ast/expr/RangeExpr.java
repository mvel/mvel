package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.observer.ObservableProperty;
import java.util.Optional;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import org.mvel3.parser.ast.metamodel.RangeExprMetaModel;

public class RangeExpr extends Expression {

    private Expression left;

    private Expression right;

    private Expression step;

    private boolean inclusive;

    @AllFieldsConstructor
    public RangeExpr(Expression left, Expression right, Expression step, boolean inclusive) {
        this(null, left, right, step, inclusive);
    }

    public RangeExpr(TokenRange tokenRange, Expression left, Expression right, Expression step, boolean inclusive) {
        super(tokenRange);
        setLeft(left);
        setRight(right);
        setStep(step);
        setInclusive(inclusive);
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
    public Optional<Expression> getLeft() {
        return Optional.ofNullable(left);
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public Optional<Expression> getRight() {
        return Optional.ofNullable(right);
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public Optional<Expression> getStep() {
        return Optional.ofNullable(step);
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public boolean isInclusive() {
        return inclusive;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public RangeExpr setLeft(final Expression left) {
        if (left == this.left) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.LEFT, this.left, left);
        if (this.left != null)
            this.left.setParentNode(null);
        this.left = left;
        setAsParentNodeOf(left);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public RangeExpr setRight(final Expression right) {
        if (right == this.right) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.RIGHT, this.right, right);
        if (this.right != null)
            this.right.setParentNode(null);
        this.right = right;
        setAsParentNodeOf(right);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public RangeExpr setStep(final Expression step) {
        if (step == this.step) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.VALUE, this.step, step);
        if (this.step != null)
            this.step.setParentNode(null);
        this.step = step;
        setAsParentNodeOf(step);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public RangeExpr setInclusive(final boolean inclusive) {
        if (inclusive == this.inclusive) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.OPERATOR, this.inclusive, inclusive);
        this.inclusive = inclusive;
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        if (left != null) {
            if (node == left) {
                setLeft((Expression) replacementNode);
                return true;
            }
        }
        if (right != null) {
            if (node == right) {
                setRight((Expression) replacementNode);
                return true;
            }
        }
        if (step != null) {
            if (node == step) {
                setStep((Expression) replacementNode);
                return true;
            }
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public RangeExpr clone() {
        return (RangeExpr) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public RangeExprMetaModel getMetaModel() {
        return MvelMetaModel.rangeExprMetaModel;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionRemoveMethodGenerator")
    public boolean remove(Node node) {
        if (node == null) {
            return false;
        }
        if (left != null) {
            if (node == left) {
                setLeft(null);
                return true;
            }
        }
        if (right != null) {
            if (node == right) {
                setRight(null);
                return true;
            }
        }
        if (step != null) {
            if (node == step) {
                setStep(null);
                return true;
            }
        }
        return super.remove(node);
    }
}
