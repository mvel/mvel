package org.mvel3.parser.ast.type;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.observer.ObservableProperty;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import org.mvel3.parser.ast.metamodel.TupleTypeMetaModel;
import com.github.javaparser.ast.visitor.CloneVisitor;
import static com.github.javaparser.utils.Utils.assertNotNull;

public class TupleType extends Type {

    private NodeList<Type> elementTypes;

    @AllFieldsConstructor
    public TupleType(NodeList<Type> elementTypes) {
        this(null, elementTypes);
    }

    public TupleType(TokenRange tokenRange, NodeList<Type> elementTypes) {
        super(tokenRange);
        setElementTypes(elementTypes);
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
    public NodeList<Type> getElementTypes() {
        return elementTypes;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public TupleType setElementTypes(final NodeList<Type> elementTypes) {
        assertNotNull(elementTypes);
        if (elementTypes == this.elementTypes) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.ARGUMENTS, this.elementTypes, elementTypes);
        if (this.elementTypes != null)
            this.elementTypes.setParentNode(null);
        this.elementTypes = elementTypes;
        setAsParentNodeOf(elementTypes);
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        for (int i = 0; i < elementTypes.size(); i++) {
            if (elementTypes.get(i) == node) {
                elementTypes.set(i, (Type) replacementNode);
                return true;
            }
        }
        return super.replace(node, replacementNode);
    }

    // Written by hand: it also works where MvelCloneVisitor is not registered
    @Override
    public TupleType clone() {
        NodeList<Type> cloned = new NodeList<>();
        for (Type element : elementTypes) {
            cloned.add(element.clone());
        }
        return new TupleType(getTokenRange().orElse(null), cloned);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public TupleTypeMetaModel getMetaModel() {
        return MvelMetaModel.tupleTypeMetaModel;
    }

    @Override
    public String asString() {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < elementTypes.size(); i++) {
            if (i > 0)
                sb.append(", ");
            sb.append(elementTypes.get(i).asString());
        }
        sb.append(")");
        return sb.toString();
    }

    @Override
    public TupleType setAnnotations(NodeList annotations) {
        return (TupleType) super.setAnnotations(annotations);
    }

    @Override
    public com.github.javaparser.resolution.types.ResolvedType resolve() {
        throw new UnsupportedOperationException("TupleType must be lowered to ClassOrInterfaceType before resolution");
    }

    @Override
    public com.github.javaparser.resolution.types.ResolvedType convertToUsage(com.github.javaparser.resolution.Context context) {
        throw new UnsupportedOperationException("TupleType must be lowered to ClassOrInterfaceType before resolution");
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionRemoveMethodGenerator")
    public boolean remove(Node node) {
        if (node == null) {
            return false;
        }
        for (int i = 0; i < elementTypes.size(); i++) {
            if (elementTypes.get(i) == node) {
                elementTypes.remove(i);
                return true;
            }
        }
        return super.remove(node);
    }
}
