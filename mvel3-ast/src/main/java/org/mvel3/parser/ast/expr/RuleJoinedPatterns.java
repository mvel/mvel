/*
 * Copyright 2021 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import static com.github.javaparser.utils.Utils.assertNotNull;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.Generated;
import org.mvel3.parser.ast.metamodel.RuleJoinedPatternsMetaModel;
import org.mvel3.parser.ast.metamodel.DrlMetaModel;
import com.github.javaparser.ast.observer.ObservableProperty;

public class RuleJoinedPatterns extends RuleItem {

    private Type type;

    private NodeList<RuleItem> items;

    public enum Type {

        AND, OR
    }

    @AllFieldsConstructor
    public RuleJoinedPatterns(Type type, NodeList<RuleItem> items) {
        this(null, type, items);
    }

    /**
     * This constructor is used by the parser and is considered private.
     */
    @Generated("com.github.javaparser.generator.core.node.MainConstructorGenerator")
    public RuleJoinedPatterns(TokenRange tokenRange, Type type, NodeList<RuleItem> items) {
        super(tokenRange);
        setType(type);
        setItems(items);
        customInitialization();
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public Type getType() {
        return type;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public NodeList<RuleItem> getItems() {
        return items;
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
    public RuleJoinedPatterns setItems(final NodeList<RuleItem> items) {
        assertNotNull(items);
        if (items == this.items) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.ELEMENTS, this.items, items);
        if (this.items != null)
            this.items.setParentNode(null);
        this.items = items;
        setAsParentNodeOf(items);
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public RuleJoinedPatterns setType(final Type type) {
        assertNotNull(type);
        if (type == this.type) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.TYPE, this.type, type);
        this.type = type;
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionRemoveMethodGenerator")
    public boolean remove(Node node) {
        if (node == null) {
            return false;
        }
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) == node) {
                items.remove(i);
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
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) == node) {
                items.set(i, (RuleItem) replacementNode);
                return true;
            }
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public RuleJoinedPatterns clone() {
        return (RuleJoinedPatterns) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public RuleJoinedPatternsMetaModel getMetaModel() {
        return DrlMetaModel.ruleJoinedPatternsMetaModel;
    }
}
