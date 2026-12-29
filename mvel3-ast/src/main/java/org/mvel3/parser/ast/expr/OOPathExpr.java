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
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import org.mvel3.parser.ast.metamodel.OOPathExprMetaModel;
import static com.github.javaparser.utils.Utils.assertNotNull;
import com.github.javaparser.ast.observer.ObservableProperty;

public class OOPathExpr extends Expression {

    private Expression root;

    private NodeList<OOPathChunk> chunks;

    @AllFieldsConstructor
    public OOPathExpr(Expression root, NodeList<OOPathChunk> chunks) {
        this(null, root, chunks);
    }

    public OOPathExpr(NodeList<OOPathChunk> chunks) {
        this(null, null, chunks);
    }

    @Generated("com.github.javaparser.generator.core.node.MainConstructorGenerator")
    public OOPathExpr(TokenRange tokenRange, Expression root, NodeList<OOPathChunk> chunks) {
        super(tokenRange);
        setRoot(root);
        setChunks(chunks);
        customInitialization();
    }

    public Expression getRoot() {
        return root;
    }

    public OOPathExpr setRoot(final Expression root) {
        if (root == this.root) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.SCOPE, this.root, root);
        if (this.root != null) {
            this.root.setParentNode(null);
        }
        this.root = root;
        if (root != null) {
            setAsParentNodeOf(root);
        }
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public NodeList<OOPathChunk> getChunks() {
        return chunks;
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
    public OOPathExpr setChunks(final NodeList<OOPathChunk> chunks) {
        assertNotNull(chunks);
        if (chunks == this.chunks) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.ELEMENTS, this.chunks, chunks);
        if (this.chunks != null)
            this.chunks.setParentNode(null);
        this.chunks = chunks;
        setAsParentNodeOf(chunks);
        return this;
    }

    // Written by hand, like setRoot: the root can be null
    @Override
    public boolean remove(Node node) {
        if (node == null) {
            return false;
        }
        if (root != null && node == root) {
            setRoot(null);
            return true;
        }
        for (int i = 0; i < chunks.size(); i++) {
            if (chunks.get(i) == node) {
                chunks.remove(i);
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
        if (node == root) {
            setRoot((Expression) replacementNode);
            return true;
        }
        for (int i = 0; i < chunks.size(); i++) {
            if (chunks.get(i) == node) {
                chunks.set(i, (OOPathChunk) replacementNode);
                return true;
            }
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public OOPathExpr clone() {
        return (OOPathExpr) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public OOPathExprMetaModel getMetaModel() {
        return MvelMetaModel.oOPathExprMetaModel;
    }
}
