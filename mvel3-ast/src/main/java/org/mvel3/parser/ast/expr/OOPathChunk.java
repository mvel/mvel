/*
 * Copyright 2019 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 *
 */
package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import java.util.Optional;
import static com.github.javaparser.utils.Utils.assertNotNull;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.metamodel.OptionalProperty;
import org.mvel3.parser.ast.metamodel.OOPathChunkMetaModel;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import com.github.javaparser.ast.observer.ObservableProperty;

public class OOPathChunk extends Expression {

    private SimpleName field;

    @OptionalProperty
    private SimpleName inlineCast;

    private NodeList<Expression> condition;

    private boolean singleValue;

    private boolean passive;

    @AllFieldsConstructor
    public OOPathChunk(SimpleName field, SimpleName inlineCast, NodeList<Expression> condition) {
        this(null, field, inlineCast, condition);
    }

    /**
     * This constructor is used by the parser and is considered private.
     */
    @Generated("com.github.javaparser.generator.core.node.MainConstructorGenerator")
    public OOPathChunk(TokenRange tokenRange, SimpleName field, SimpleName inlineCast, NodeList<Expression> condition) {
        super(tokenRange);
        setField(field);
        setInlineCast(inlineCast);
        setCondition(condition);
        customInitialization();
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public SimpleName getField() {
        return field;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public Optional<SimpleName> getInlineCast() {
        return Optional.ofNullable(inlineCast);
    }

    public NodeList<Expression> getConditions() {
        return condition;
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

    public OOPathChunk singleValue() {
        singleValue = true;
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public boolean isSingleValue() {
        return singleValue;
    }

    public OOPathChunk passive() {
        passive = true;
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public boolean isPassive() {
        return passive;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public NodeList<Expression> getCondition() {
        return condition;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public OOPathChunk setCondition(final NodeList<Expression> condition) {
        assertNotNull(condition);
        if (condition == this.condition) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.CONDITION, this.condition, condition);
        if (this.condition != null)
            this.condition.setParentNode(null);
        this.condition = condition;
        setAsParentNodeOf(condition);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public OOPathChunk setField(final SimpleName field) {
        assertNotNull(field);
        if (field == this.field) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.NAME, this.field, field);
        if (this.field != null)
            this.field.setParentNode(null);
        this.field = field;
        setAsParentNodeOf(field);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public OOPathChunk setInlineCast(final SimpleName inlineCast) {
        if (inlineCast == this.inlineCast) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.TYPE, this.inlineCast, inlineCast);
        if (this.inlineCast != null)
            this.inlineCast.setParentNode(null);
        this.inlineCast = inlineCast;
        setAsParentNodeOf(inlineCast);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public OOPathChunk setPassive(final boolean passive) {
        if (passive == this.passive) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.OPERATOR, this.passive, passive);
        this.passive = passive;
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public OOPathChunk setSingleValue(final boolean singleValue) {
        if (singleValue == this.singleValue) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.OPERATOR, this.singleValue, singleValue);
        this.singleValue = singleValue;
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionRemoveMethodGenerator")
    public boolean remove(Node node) {
        if (node == null) {
            return false;
        }
        for (int i = 0; i < condition.size(); i++) {
            if (condition.get(i) == node) {
                condition.remove(i);
                return true;
            }
        }
        if (inlineCast != null) {
            if (node == inlineCast) {
                setInlineCast(null);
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
        for (int i = 0; i < condition.size(); i++) {
            if (condition.get(i) == node) {
                condition.set(i, (Expression) replacementNode);
                return true;
            }
        }
        if (node == field) {
            setField((SimpleName) replacementNode);
            return true;
        }
        if (inlineCast != null) {
            if (node == inlineCast) {
                setInlineCast((SimpleName) replacementNode);
                return true;
            }
        }
        return super.replace(node, replacementNode);
    }

    @Generated("com.github.javaparser.generator.core.node.RemoveMethodGenerator")
    public OOPathChunk removeInlineCast() {
        return setInlineCast((SimpleName) null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public OOPathChunk clone() {
        return (OOPathChunk) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public OOPathChunkMetaModel getMetaModel() {
        return MvelMetaModel.oOPathChunkMetaModel;
    }
}
