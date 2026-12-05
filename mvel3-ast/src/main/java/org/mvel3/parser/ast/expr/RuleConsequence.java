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
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import static com.github.javaparser.utils.Utils.assertNotNull;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.metamodel.RuleConsequenceMetaModel;
import com.github.javaparser.metamodel.DrlMetaModel;
import com.github.javaparser.ast.observer.ObservableProperty;

public class RuleConsequence extends RuleItem {

    private Statement statement;

    @AllFieldsConstructor
    public RuleConsequence(Statement statement) {
        this(null, statement);
    }

    /**
     * This constructor is used by the parser and is considered private.
     */
    @Generated("com.github.javaparser.generator.core.node.MainConstructorGenerator")
    public RuleConsequence(TokenRange tokenRange, Statement statement) {
        super(tokenRange);
        setStatement(statement);
        customInitialization();
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public Statement getStatement() {
        return statement;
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
    public RuleConsequence setStatement(final Statement statement) {
        assertNotNull(statement);
        if (statement == this.statement) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.STATEMENT, this.statement, statement);
        if (this.statement != null)
            this.statement.setParentNode(null);
        this.statement = statement;
        setAsParentNodeOf(statement);
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        if (node == statement) {
            setStatement((Statement) replacementNode);
            return true;
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public RuleConsequence clone() {
        return (RuleConsequence) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public RuleConsequenceMetaModel getMetaModel() {
        return DrlMetaModel.ruleConsequenceMetaModel;
    }
}
