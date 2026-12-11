package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.observer.ObservableProperty;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.metamodel.TupleExprMetaModel;

public class TupleExpr extends Expression {

    private NodeList<Expression> elements;

    @AllFieldsConstructor
    public TupleExpr(NodeList<Expression> elements) {
        this(null, elements);
    }

    public TupleExpr(TokenRange tokenRange, NodeList<Expression> elements) {
        super(tokenRange);
        setElements(elements);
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
    public NodeList<Expression> getElements() {
        return elements;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public TupleExpr setElements(final NodeList<Expression> elements) {
        if (elements == this.elements) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.ARGUMENTS, this.elements, elements);
        if (this.elements != null)
            this.elements.setParentNode(null);
        this.elements = elements;
        setAsParentNodeOf(elements);
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        for (int i = 0; i < elements.size(); i++) {
            if (elements.get(i) == node) {
                elements.set(i, (Expression) replacementNode);
                return true;
            }
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public TupleExpr clone() {
        NodeList<Expression> clonedElements = new NodeList<>();
        for (Expression e : elements) {
            clonedElements.add(e.clone());
        }
        return new TupleExpr(getTokenRange().orElse(null), clonedElements);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public TupleExprMetaModel getMetaModel() {
        return MvelMetaModel.tupleExprMetaModel;
    }
}
