package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import java.util.Optional;
import static com.github.javaparser.utils.Utils.assertNotNull;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.Generated;
import org.mvel3.parser.ast.metamodel.MapCreationLiteralExpressionKeyValuePairMetaModel;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import com.github.javaparser.ast.observer.ObservableProperty;

public class MapCreationLiteralExpressionKeyValuePair extends Expression {

    private Expression key;

    private Expression value;

    @AllFieldsConstructor
    public MapCreationLiteralExpressionKeyValuePair(Expression key, Expression value) {
        this(null, key, value);
    }

    /**
     * This constructor is used by the parser and is considered private.
     */
    @Generated("com.github.javaparser.generator.core.node.MainConstructorGenerator")
    public MapCreationLiteralExpressionKeyValuePair(TokenRange tokenRange, Expression key, Expression value) {
        super(tokenRange);
        setKey(key);
        setValue(value);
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
    public Expression getKey() {
        return key;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public Expression getValue() {
        return value;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public MapCreationLiteralExpressionKeyValuePair setKey(final Expression key) {
        assertNotNull(key);
        if (key == this.key) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.EXPRESSION, this.key, key);
        if (this.key != null)
            this.key.setParentNode(null);
        this.key = key;
        setAsParentNodeOf(key);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public MapCreationLiteralExpressionKeyValuePair setValue(final Expression value) {
        assertNotNull(value);
        if (value == this.value) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.VALUE, this.value, value);
        if (this.value != null)
            this.value.setParentNode(null);
        this.value = value;
        setAsParentNodeOf(value);
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        if (node == key) {
            setKey((Expression) replacementNode);
            return true;
        }
        if (node == value) {
            setValue((Expression) replacementNode);
            return true;
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public MapCreationLiteralExpressionKeyValuePair clone() {
        return (MapCreationLiteralExpressionKeyValuePair) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public MapCreationLiteralExpressionKeyValuePairMetaModel getMetaModel() {
        return MvelMetaModel.mapCreationLiteralExpressionKeyValuePairMetaModel;
    }
}
