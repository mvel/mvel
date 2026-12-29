package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.observer.ObservableProperty;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import org.mvel3.parser.ast.metamodel.InfixOperatorExprMetaModel;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import static com.github.javaparser.utils.Utils.assertNotNull;

public class InfixOperatorExpr extends Expression {

    private Expression left;

    private Expression right;

    private SimpleName operator;

    private NodeList<Expression> arguments;

    private boolean imperfect;

    @AllFieldsConstructor
    public InfixOperatorExpr(Expression left, Expression right, SimpleName operator, NodeList<Expression> arguments, boolean imperfect) {
        this(null, left, right, operator, arguments, imperfect);
    }

    public InfixOperatorExpr(TokenRange tokenRange, Expression left, Expression right, SimpleName operator, NodeList<Expression> arguments, boolean imperfect) {
        super(tokenRange);
        setLeft(left);
        setRight(right);
        setOperator(operator);
        setArguments(arguments);
        setImperfect(imperfect);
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
    public Expression getLeft() {
        return left;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public Expression getRight() {
        return right;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public SimpleName getOperator() {
        return operator;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public NodeList<Expression> getArguments() {
        return arguments;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public boolean isImperfect() {
        return imperfect;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public InfixOperatorExpr setLeft(final Expression left) {
        assertNotNull(left);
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
    public InfixOperatorExpr setRight(final Expression right) {
        assertNotNull(right);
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
    public InfixOperatorExpr setOperator(final SimpleName operator) {
        assertNotNull(operator);
        if (operator == this.operator) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.OPERATOR, this.operator, operator);
        if (this.operator != null)
            this.operator.setParentNode(null);
        this.operator = operator;
        setAsParentNodeOf(operator);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public InfixOperatorExpr setArguments(final NodeList<Expression> arguments) {
        assertNotNull(arguments);
        if (arguments == this.arguments) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.ARGUMENTS, this.arguments, arguments);
        if (this.arguments != null)
            this.arguments.setParentNode(null);
        this.arguments = arguments;
        setAsParentNodeOf(arguments);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public InfixOperatorExpr setImperfect(final boolean imperfect) {
        if (imperfect == this.imperfect) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.OPERATOR, this.imperfect, imperfect);
        this.imperfect = imperfect;
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionRemoveMethodGenerator")
    public boolean remove(Node node) {
        if (node == null) {
            return false;
        }
        for (int i = 0; i < arguments.size(); i++) {
            if (arguments.get(i) == node) {
                arguments.remove(i);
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
        for (int i = 0; i < arguments.size(); i++) {
            if (arguments.get(i) == node) {
                arguments.set(i, (Expression) replacementNode);
                return true;
            }
        }
        if (node == left) {
            setLeft((Expression) replacementNode);
            return true;
        }
        if (node == operator) {
            setOperator((SimpleName) replacementNode);
            return true;
        }
        if (node == right) {
            setRight((Expression) replacementNode);
            return true;
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public InfixOperatorExpr clone() {
        return (InfixOperatorExpr) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public InfixOperatorExprMetaModel getMetaModel() {
        return MvelMetaModel.infixOperatorExprMetaModel;
    }
}
