package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.observer.ObservableProperty;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import org.mvel3.parser.ast.metamodel.HashTagExprMetaModel;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import static com.github.javaparser.utils.Utils.assertNotNull;

public class HashTagExpr extends Expression {

    private Expression expression;

    private SimpleName tag;

    private String qualifier;

    private java.util.List<Expression> arguments;

    @AllFieldsConstructor
    public HashTagExpr(Expression expression, SimpleName tag) {
        this(null, expression, tag);
    }

    public HashTagExpr(TokenRange tokenRange, Expression expression, SimpleName tag) {
        super(tokenRange);
        setExpression(expression);
        setTag(tag);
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
    public Expression getExpression() {
        return expression;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public SimpleName getTag() {
        return tag;
    }

    public String getQualifier() {
        return qualifier;
    }

    public HashTagExpr setQualifier(final String qualifier) {
        notifyPropertyChange(ObservableProperty.QUALIFIER, this.qualifier, qualifier);
        this.qualifier = qualifier;
        return this;
    }

    public java.util.List<Expression> getArguments() {
        return arguments;
    }

    public HashTagExpr setArguments(final java.util.List<Expression> arguments) {
        notifyPropertyChange(ObservableProperty.ARGUMENTS, this.arguments, arguments);
        this.arguments = arguments;
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public HashTagExpr setExpression(final Expression expression) {
        assertNotNull(expression);
        if (expression == this.expression) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.EXPRESSION, this.expression, expression);
        if (this.expression != null)
            this.expression.setParentNode(null);
        this.expression = expression;
        setAsParentNodeOf(expression);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public HashTagExpr setTag(final SimpleName tag) {
        assertNotNull(tag);
        if (tag == this.tag) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.NAME, this.tag, tag);
        if (this.tag != null)
            this.tag.setParentNode(null);
        this.tag = tag;
        setAsParentNodeOf(tag);
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        if (node == expression) {
            setExpression((Expression) replacementNode);
            return true;
        }
        if (node == tag) {
            setTag((SimpleName) replacementNode);
            return true;
        }
        return super.replace(node, replacementNode);
    }

    @Override
    public HashTagExpr clone() {
        HashTagExpr cloned = (HashTagExpr) accept(CloneVisitor.create(), null);
        cloned.qualifier = this.qualifier;
        if (this.arguments != null) {
            cloned.arguments = new java.util.ArrayList<>();
            for (Expression arg : this.arguments) {
                cloned.arguments.add(arg.clone());
            }
        }
        return cloned;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public HashTagExprMetaModel getMetaModel() {
        return MvelMetaModel.hashTagExprMetaModel;
    }
}
