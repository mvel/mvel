package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.observer.ObservableProperty;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import com.github.javaparser.metamodel.FromEndExprMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import static com.github.javaparser.utils.Utils.assertNotNull;

public class FromEndExpr extends Expression {

    private Expression operand;

    @AllFieldsConstructor
    public FromEndExpr(Expression operand) {
        this(null, operand);
    }

    public FromEndExpr(TokenRange tokenRange, Expression operand) {
        super(tokenRange);
        setOperand(operand);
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
    public Expression getOperand() {
        return operand;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public FromEndExpr setOperand(final Expression operand) {
        assertNotNull(operand);
        if (operand == this.operand) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.EXPRESSION, this.operand, operand);
        if (this.operand != null)
            this.operand.setParentNode(null);
        this.operand = operand;
        setAsParentNodeOf(operand);
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        if (node == operand) {
            setOperand((Expression) replacementNode);
            return true;
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public FromEndExpr clone() {
        return (FromEndExpr) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public FromEndExprMetaModel getMetaModel() {
        return MvelMetaModel.fromEndExprMetaModel;
    }
}
