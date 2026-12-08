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
import com.github.javaparser.metamodel.BareSuffixExprMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import static com.github.javaparser.utils.Utils.assertNotNull;

public class BareSuffixExpr extends Expression {

    private Expression numericLiteral;

    private SimpleName unitName;

    @AllFieldsConstructor
    public BareSuffixExpr(Expression numericLiteral, SimpleName unitName) {
        this(null, numericLiteral, unitName);
    }

    public BareSuffixExpr(TokenRange tokenRange, Expression numericLiteral, SimpleName unitName) {
        super(tokenRange);
        setNumericLiteral(numericLiteral);
        setUnitName(unitName);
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
    public Expression getNumericLiteral() {
        return numericLiteral;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public SimpleName getUnitName() {
        return unitName;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public BareSuffixExpr setNumericLiteral(final Expression numericLiteral) {
        assertNotNull(numericLiteral);
        if (numericLiteral == this.numericLiteral) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.EXPRESSION, this.numericLiteral, numericLiteral);
        if (this.numericLiteral != null)
            this.numericLiteral.setParentNode(null);
        this.numericLiteral = numericLiteral;
        setAsParentNodeOf(numericLiteral);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public BareSuffixExpr setUnitName(final SimpleName unitName) {
        assertNotNull(unitName);
        if (unitName == this.unitName) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.NAME, this.unitName, unitName);
        if (this.unitName != null)
            this.unitName.setParentNode(null);
        this.unitName = unitName;
        setAsParentNodeOf(unitName);
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        if (node == numericLiteral) {
            setNumericLiteral((Expression) replacementNode);
            return true;
        }
        if (node == unitName) {
            setUnitName((SimpleName) replacementNode);
            return true;
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public BareSuffixExpr clone() {
        return (BareSuffixExpr) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public BareSuffixExprMetaModel getMetaModel() {
        return MvelMetaModel.bareSuffixExprMetaModel;
    }
}
