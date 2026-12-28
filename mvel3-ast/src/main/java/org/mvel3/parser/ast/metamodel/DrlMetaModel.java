/*
 * Copyright (C) 2007-2010 Júlio Vilmar Gesser.
 * Copyright (C) 2011, 2013-2026 The JavaParser Team.
 *
 * This file is part of JavaParser.
 *
 * JavaParser can be used either under the terms of
 * a) the GNU Lesser General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 * b) the terms of the Apache License
 *
 * You should have received a copy of both licenses in LICENCE.LGPL and
 * LICENCE.APACHE. Please refer to those files for details.
 *
 * JavaParser is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 */
package org.mvel3.parser.ast.metamodel;

import com.github.javaparser.ast.Generated;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.MetaModelRegistry;
import com.github.javaparser.metamodel.PropertyMetaModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.github.javaparser.metamodel.JavaParserMetaModel.bodyDeclarationMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.nodeMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.simpleNameMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.statementMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.typeDeclarationMetaModel;
import static org.mvel3.parser.ast.metamodel.MvelMetaModel.oOPathExprMetaModel;

/**
 * Warning: The content of this class is partially or completely generated - manual edits risk being overwritten.
 */
public final class DrlMetaModel {

    private DrlMetaModel() {
    }

    private static final List<BaseNodeMetaModel> nodeMetaModels = new ArrayList<>();

    @Generated("com.github.javaparser.generator.metamodel.MetaModelGenerator")
    private static void initializeNodeMetaModels() {
        nodeMetaModels.add(ruleBodyMetaModel);
        nodeMetaModels.add(ruleConsequenceMetaModel);
        nodeMetaModels.add(ruleDeclarationMetaModel);
        nodeMetaModels.add(ruleItemMetaModel);
        nodeMetaModels.add(ruleJoinedPatternsMetaModel);
        nodeMetaModels.add(rulePatternMetaModel);
    }

    @Generated("com.github.javaparser.generator.metamodel.MetaModelGenerator")
    private static void initializePropertyMetaModels() {
        rulePatternMetaModel.bindPropertyMetaModel = new PropertyMetaModel(rulePatternMetaModel, "bind", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        rulePatternMetaModel.getDeclaredPropertyMetaModels().add(rulePatternMetaModel.bindPropertyMetaModel);
        rulePatternMetaModel.exprPropertyMetaModel = new PropertyMetaModel(rulePatternMetaModel, "expr", org.mvel3.parser.ast.expr.OOPathExpr.class, Optional.of(oOPathExprMetaModel), false, false, false, false);
        rulePatternMetaModel.getDeclaredPropertyMetaModels().add(rulePatternMetaModel.exprPropertyMetaModel);
        rulePatternMetaModel.typePropertyMetaModel = new PropertyMetaModel(rulePatternMetaModel, "type", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        rulePatternMetaModel.getDeclaredPropertyMetaModels().add(rulePatternMetaModel.typePropertyMetaModel);
        ruleJoinedPatternsMetaModel.itemsPropertyMetaModel = new PropertyMetaModel(ruleJoinedPatternsMetaModel, "items", org.mvel3.parser.ast.expr.RuleItem.class, Optional.of(ruleItemMetaModel), false, false, true, false);
        ruleJoinedPatternsMetaModel.getDeclaredPropertyMetaModels().add(ruleJoinedPatternsMetaModel.itemsPropertyMetaModel);
        ruleJoinedPatternsMetaModel.typePropertyMetaModel = new PropertyMetaModel(ruleJoinedPatternsMetaModel, "type", org.mvel3.parser.ast.expr.RuleJoinedPatterns.Type.class, Optional.empty(), false, false, false, false);
        ruleJoinedPatternsMetaModel.getDeclaredPropertyMetaModels().add(ruleJoinedPatternsMetaModel.typePropertyMetaModel);
        ruleConsequenceMetaModel.statementPropertyMetaModel = new PropertyMetaModel(ruleConsequenceMetaModel, "statement", com.github.javaparser.ast.stmt.Statement.class, Optional.of(statementMetaModel), false, false, false, false);
        ruleConsequenceMetaModel.getDeclaredPropertyMetaModels().add(ruleConsequenceMetaModel.statementPropertyMetaModel);
        ruleBodyMetaModel.itemsPropertyMetaModel = new PropertyMetaModel(ruleBodyMetaModel, "items", org.mvel3.parser.ast.expr.RuleItem.class, Optional.of(ruleItemMetaModel), false, false, true, false);
        ruleBodyMetaModel.getDeclaredPropertyMetaModels().add(ruleBodyMetaModel.itemsPropertyMetaModel);
        ruleDeclarationMetaModel.ruleBodyPropertyMetaModel = new PropertyMetaModel(ruleDeclarationMetaModel, "ruleBody", org.mvel3.parser.ast.expr.RuleBody.class, Optional.of(ruleBodyMetaModel), false, false, false, false);
        ruleDeclarationMetaModel.getDeclaredPropertyMetaModels().add(ruleDeclarationMetaModel.ruleBodyPropertyMetaModel);
    }

    @Generated("com.github.javaparser.generator.metamodel.MetaModelGenerator")
    private static void initializeConstructorParameters() {
        rulePatternMetaModel.getConstructorParameters().add(rulePatternMetaModel.typePropertyMetaModel);
        rulePatternMetaModel.getConstructorParameters().add(rulePatternMetaModel.bindPropertyMetaModel);
        rulePatternMetaModel.getConstructorParameters().add(rulePatternMetaModel.exprPropertyMetaModel);
        ruleJoinedPatternsMetaModel.getConstructorParameters().add(ruleJoinedPatternsMetaModel.typePropertyMetaModel);
        ruleJoinedPatternsMetaModel.getConstructorParameters().add(ruleJoinedPatternsMetaModel.itemsPropertyMetaModel);
        ruleConsequenceMetaModel.getConstructorParameters().add(ruleConsequenceMetaModel.statementPropertyMetaModel);
        ruleBodyMetaModel.getConstructorParameters().add(ruleBodyMetaModel.itemsPropertyMetaModel);
        ruleDeclarationMetaModel.getConstructorParameters().add(typeDeclarationMetaModel.modifiersPropertyMetaModel);
        ruleDeclarationMetaModel.getConstructorParameters().add(bodyDeclarationMetaModel.annotationsPropertyMetaModel);
        ruleDeclarationMetaModel.getConstructorParameters().add(typeDeclarationMetaModel.namePropertyMetaModel);
        ruleDeclarationMetaModel.getConstructorParameters().add(typeDeclarationMetaModel.membersPropertyMetaModel);
        ruleDeclarationMetaModel.getConstructorParameters().add(ruleDeclarationMetaModel.ruleBodyPropertyMetaModel);
    }

    public static List<BaseNodeMetaModel> getNodeMetaModels() {
        return nodeMetaModels;
    }

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final RuleItemMetaModel ruleItemMetaModel = new RuleItemMetaModel(Optional.of(nodeMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final RulePatternMetaModel rulePatternMetaModel = new RulePatternMetaModel(Optional.of(ruleItemMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final RuleJoinedPatternsMetaModel ruleJoinedPatternsMetaModel = new RuleJoinedPatternsMetaModel(Optional.of(ruleItemMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final RuleConsequenceMetaModel ruleConsequenceMetaModel = new RuleConsequenceMetaModel(Optional.of(ruleItemMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final RuleBodyMetaModel ruleBodyMetaModel = new RuleBodyMetaModel(Optional.of(nodeMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final RuleDeclarationMetaModel ruleDeclarationMetaModel = new RuleDeclarationMetaModel(Optional.of(typeDeclarationMetaModel));

    static {
        initializeNodeMetaModels();
        initializePropertyMetaModels();
        initializeConstructorParameters();
        MetaModelRegistry.getInstance().register("drl", nodeMetaModels);
    }
}
