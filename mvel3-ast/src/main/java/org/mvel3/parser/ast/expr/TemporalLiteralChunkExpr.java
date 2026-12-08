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

import java.util.concurrent.TimeUnit;
import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import java.util.Optional;
import static com.github.javaparser.utils.Utils.assertNotNull;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.metamodel.TemporalLiteralChunkExprMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.ast.observer.ObservableProperty;

public class TemporalLiteralChunkExpr extends TemporalChunkExpr {

    private int value;

    private TimeUnit timeUnit;

    @AllFieldsConstructor
    public TemporalLiteralChunkExpr(String value, TimeUnit timeUnit) {
        this((TokenRange) null, value, timeUnit);
    }

    public TemporalLiteralChunkExpr(TokenRange tokenRange, String value) {
        super(tokenRange);
        this.value = Integer.parseInt(value);
        this.timeUnit = TimeUnit.MILLISECONDS;
    }

    public TemporalLiteralChunkExpr(TokenRange tokenRange, String value, TimeUnit timeUnit) {
        super(tokenRange);
        this.value = Integer.parseInt(value);
        this.timeUnit = timeUnit;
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
    public int getValue() {
        return value;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public TimeUnit getTimeUnit() {
        return timeUnit;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public TemporalLiteralChunkExpr setTimeUnit(final TimeUnit timeUnit) {
        assertNotNull(timeUnit);
        if (timeUnit == this.timeUnit) {
            return this;
        }
        this.timeUnit = timeUnit;
        return this;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public TemporalLiteralChunkExpr setValue(final int value) {
        if (value == this.value) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.VALUE, this.value, value);
        this.value = value;
        return this;
    }

    /**
     * This constructor is used by the parser and is considered private.
     */
    @Generated("com.github.javaparser.generator.core.node.MainConstructorGenerator")
    public TemporalLiteralChunkExpr(TokenRange tokenRange, int value, TimeUnit timeUnit) {
        super(tokenRange);
        setValue(value);
        setTimeUnit(timeUnit);
        customInitialization();
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public TemporalLiteralChunkExpr clone() {
        return (TemporalLiteralChunkExpr) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public TemporalLiteralChunkExprMetaModel getMetaModel() {
        return MvelMetaModel.temporalLiteralChunkExprMetaModel;
    }
}
