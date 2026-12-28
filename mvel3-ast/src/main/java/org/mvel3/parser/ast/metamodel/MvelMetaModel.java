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

import static com.github.javaparser.metamodel.JavaParserMetaModel.assignExprMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.expressionMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.literalExprMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.literalStringValueExprMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.nameExprMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.simpleNameMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.statementMetaModel;
import static com.github.javaparser.metamodel.JavaParserMetaModel.typeMetaModel;

/**
 * Warning: The content of this class is partially or completely generated - manual edits risk being overwritten.
 */
public final class MvelMetaModel {

    private MvelMetaModel() {
    }

    private static final List<BaseNodeMetaModel> nodeMetaModels = new ArrayList<>();

    @Generated("com.github.javaparser.generator.metamodel.MetaModelGenerator")
    private static void initializeNodeMetaModels() {
        nodeMetaModels.add(abstractContextStatementMetaModel);
        nodeMetaModels.add(bareSuffixExprMetaModel);
        nodeMetaModels.add(bigDecimalLiteralExprMetaModel);
        nodeMetaModels.add(bigIntegerLiteralExprMetaModel);
        nodeMetaModels.add(compactWithExpressionMetaModel);
        nodeMetaModels.add(drlNameExprMetaModel);
        nodeMetaModels.add(drlxExpressionMetaModel);
        nodeMetaModels.add(endPositionExprMetaModel);
        nodeMetaModels.add(fromEndExprMetaModel);
        nodeMetaModels.add(fullyQualifiedInlineCastExprMetaModel);
        nodeMetaModels.add(halfBinaryExprMetaModel);
        nodeMetaModels.add(halfPointFreeExprMetaModel);
        nodeMetaModels.add(hashTagExprMetaModel);
        nodeMetaModels.add(infixOperatorExprMetaModel);
        nodeMetaModels.add(inlineCastExprMetaModel);
        nodeMetaModels.add(listCreationLiteralExpressionElementMetaModel);
        nodeMetaModels.add(listCreationLiteralExpressionMetaModel);
        nodeMetaModels.add(localEnumDeclarationStmtMetaModel);
        nodeMetaModels.add(mapCreationLiteralExpressionKeyValuePairMetaModel);
        nodeMetaModels.add(mapCreationLiteralExpressionMetaModel);
        nodeMetaModels.add(modifyStatementMetaModel);
        nodeMetaModels.add(nullSafeFieldAccessExprMetaModel);
        nodeMetaModels.add(nullSafeMethodCallExprMetaModel);
        nodeMetaModels.add(oOPathChunkMetaModel);
        nodeMetaModels.add(oOPathExprMetaModel);
        nodeMetaModels.add(pointFreeExprMetaModel);
        nodeMetaModels.add(rangeExprMetaModel);
        nodeMetaModels.add(tupleExprMetaModel);
        nodeMetaModels.add(tupleTypeMetaModel);

        nodeMetaModels.add(withStatementMetaModel);
    }

    @Generated("com.github.javaparser.generator.metamodel.MetaModelGenerator")
    private static void initializePropertyMetaModels() {
        inlineCastExprMetaModel.expressionPropertyMetaModel = new PropertyMetaModel(inlineCastExprMetaModel, "expression", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        inlineCastExprMetaModel.getDeclaredPropertyMetaModels().add(inlineCastExprMetaModel.expressionPropertyMetaModel);
        inlineCastExprMetaModel.typePropertyMetaModel = new PropertyMetaModel(inlineCastExprMetaModel, "type", com.github.javaparser.ast.type.Type.class, Optional.of(typeMetaModel), false, false, false, false);
        inlineCastExprMetaModel.getDeclaredPropertyMetaModels().add(inlineCastExprMetaModel.typePropertyMetaModel);
        fullyQualifiedInlineCastExprMetaModel.expressionPropertyMetaModel = new PropertyMetaModel(fullyQualifiedInlineCastExprMetaModel, "expression", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        fullyQualifiedInlineCastExprMetaModel.getDeclaredPropertyMetaModels().add(fullyQualifiedInlineCastExprMetaModel.expressionPropertyMetaModel);
        fullyQualifiedInlineCastExprMetaModel.typePropertyMetaModel = new PropertyMetaModel(fullyQualifiedInlineCastExprMetaModel, "type", com.github.javaparser.ast.type.Type.class, Optional.of(typeMetaModel), false, false, false, false);
        fullyQualifiedInlineCastExprMetaModel.getDeclaredPropertyMetaModels().add(fullyQualifiedInlineCastExprMetaModel.typePropertyMetaModel);
        drlNameExprMetaModel.backReferencesCountPropertyMetaModel = new PropertyMetaModel(drlNameExprMetaModel, "backReferencesCount", int.class, Optional.empty(), false, false, false, false);
        drlNameExprMetaModel.getDeclaredPropertyMetaModels().add(drlNameExprMetaModel.backReferencesCountPropertyMetaModel);
        drlxExpressionMetaModel.bindPropertyMetaModel = new PropertyMetaModel(drlxExpressionMetaModel, "bind", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        drlxExpressionMetaModel.getDeclaredPropertyMetaModels().add(drlxExpressionMetaModel.bindPropertyMetaModel);
        drlxExpressionMetaModel.exprPropertyMetaModel = new PropertyMetaModel(drlxExpressionMetaModel, "expr", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        drlxExpressionMetaModel.getDeclaredPropertyMetaModels().add(drlxExpressionMetaModel.exprPropertyMetaModel);
        halfBinaryExprMetaModel.operatorPropertyMetaModel = new PropertyMetaModel(halfBinaryExprMetaModel, "operator", org.mvel3.parser.ast.expr.HalfBinaryExpr.Operator.class, Optional.empty(), false, false, false, false);
        halfBinaryExprMetaModel.getDeclaredPropertyMetaModels().add(halfBinaryExprMetaModel.operatorPropertyMetaModel);
        halfBinaryExprMetaModel.rightPropertyMetaModel = new PropertyMetaModel(halfBinaryExprMetaModel, "right", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        halfBinaryExprMetaModel.getDeclaredPropertyMetaModels().add(halfBinaryExprMetaModel.rightPropertyMetaModel);
        pointFreeExprMetaModel.arg1PropertyMetaModel = new PropertyMetaModel(pointFreeExprMetaModel, "arg1", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        pointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(pointFreeExprMetaModel.arg1PropertyMetaModel);
        pointFreeExprMetaModel.arg2PropertyMetaModel = new PropertyMetaModel(pointFreeExprMetaModel, "arg2", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        pointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(pointFreeExprMetaModel.arg2PropertyMetaModel);
        pointFreeExprMetaModel.arg3PropertyMetaModel = new PropertyMetaModel(pointFreeExprMetaModel, "arg3", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        pointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(pointFreeExprMetaModel.arg3PropertyMetaModel);
        pointFreeExprMetaModel.arg4PropertyMetaModel = new PropertyMetaModel(pointFreeExprMetaModel, "arg4", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        pointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(pointFreeExprMetaModel.arg4PropertyMetaModel);
        pointFreeExprMetaModel.leftPropertyMetaModel = new PropertyMetaModel(pointFreeExprMetaModel, "left", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        pointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(pointFreeExprMetaModel.leftPropertyMetaModel);
        pointFreeExprMetaModel.negatedPropertyMetaModel = new PropertyMetaModel(pointFreeExprMetaModel, "negated", boolean.class, Optional.empty(), false, false, false, false);
        pointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(pointFreeExprMetaModel.negatedPropertyMetaModel);
        pointFreeExprMetaModel.operatorPropertyMetaModel = new PropertyMetaModel(pointFreeExprMetaModel, "operator", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        pointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(pointFreeExprMetaModel.operatorPropertyMetaModel);
        pointFreeExprMetaModel.rightPropertyMetaModel = new PropertyMetaModel(pointFreeExprMetaModel, "right", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, true, false);
        pointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(pointFreeExprMetaModel.rightPropertyMetaModel);
        halfPointFreeExprMetaModel.arg1PropertyMetaModel = new PropertyMetaModel(halfPointFreeExprMetaModel, "arg1", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        halfPointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(halfPointFreeExprMetaModel.arg1PropertyMetaModel);
        halfPointFreeExprMetaModel.arg2PropertyMetaModel = new PropertyMetaModel(halfPointFreeExprMetaModel, "arg2", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        halfPointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(halfPointFreeExprMetaModel.arg2PropertyMetaModel);
        halfPointFreeExprMetaModel.arg3PropertyMetaModel = new PropertyMetaModel(halfPointFreeExprMetaModel, "arg3", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        halfPointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(halfPointFreeExprMetaModel.arg3PropertyMetaModel);
        halfPointFreeExprMetaModel.arg4PropertyMetaModel = new PropertyMetaModel(halfPointFreeExprMetaModel, "arg4", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        halfPointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(halfPointFreeExprMetaModel.arg4PropertyMetaModel);
        halfPointFreeExprMetaModel.negatedPropertyMetaModel = new PropertyMetaModel(halfPointFreeExprMetaModel, "negated", boolean.class, Optional.empty(), false, false, false, false);
        halfPointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(halfPointFreeExprMetaModel.negatedPropertyMetaModel);
        halfPointFreeExprMetaModel.operatorPropertyMetaModel = new PropertyMetaModel(halfPointFreeExprMetaModel, "operator", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        halfPointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(halfPointFreeExprMetaModel.operatorPropertyMetaModel);
        halfPointFreeExprMetaModel.rightPropertyMetaModel = new PropertyMetaModel(halfPointFreeExprMetaModel, "right", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, true, false);
        halfPointFreeExprMetaModel.getDeclaredPropertyMetaModels().add(halfPointFreeExprMetaModel.rightPropertyMetaModel);
        listCreationLiteralExpressionMetaModel.expressionsPropertyMetaModel = new PropertyMetaModel(listCreationLiteralExpressionMetaModel, "expressions", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, true, false);
        listCreationLiteralExpressionMetaModel.getDeclaredPropertyMetaModels().add(listCreationLiteralExpressionMetaModel.expressionsPropertyMetaModel);
        listCreationLiteralExpressionElementMetaModel.valuePropertyMetaModel = new PropertyMetaModel(listCreationLiteralExpressionElementMetaModel, "value", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        listCreationLiteralExpressionElementMetaModel.getDeclaredPropertyMetaModels().add(listCreationLiteralExpressionElementMetaModel.valuePropertyMetaModel);
        mapCreationLiteralExpressionMetaModel.expressionsPropertyMetaModel = new PropertyMetaModel(mapCreationLiteralExpressionMetaModel, "expressions", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, true, false);
        mapCreationLiteralExpressionMetaModel.getDeclaredPropertyMetaModels().add(mapCreationLiteralExpressionMetaModel.expressionsPropertyMetaModel);
        mapCreationLiteralExpressionKeyValuePairMetaModel.keyPropertyMetaModel = new PropertyMetaModel(mapCreationLiteralExpressionKeyValuePairMetaModel, "key", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        mapCreationLiteralExpressionKeyValuePairMetaModel.getDeclaredPropertyMetaModels().add(mapCreationLiteralExpressionKeyValuePairMetaModel.keyPropertyMetaModel);
        mapCreationLiteralExpressionKeyValuePairMetaModel.valuePropertyMetaModel = new PropertyMetaModel(mapCreationLiteralExpressionKeyValuePairMetaModel, "value", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        mapCreationLiteralExpressionKeyValuePairMetaModel.getDeclaredPropertyMetaModels().add(mapCreationLiteralExpressionKeyValuePairMetaModel.valuePropertyMetaModel);
        nullSafeFieldAccessExprMetaModel.namePropertyMetaModel = new PropertyMetaModel(nullSafeFieldAccessExprMetaModel, "name", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        nullSafeFieldAccessExprMetaModel.getDeclaredPropertyMetaModels().add(nullSafeFieldAccessExprMetaModel.namePropertyMetaModel);
        nullSafeFieldAccessExprMetaModel.scopePropertyMetaModel = new PropertyMetaModel(nullSafeFieldAccessExprMetaModel, "scope", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        nullSafeFieldAccessExprMetaModel.getDeclaredPropertyMetaModels().add(nullSafeFieldAccessExprMetaModel.scopePropertyMetaModel);
        nullSafeFieldAccessExprMetaModel.typeArgumentsPropertyMetaModel = new PropertyMetaModel(nullSafeFieldAccessExprMetaModel, "typeArguments", com.github.javaparser.ast.type.Type.class, Optional.of(typeMetaModel), true, false, true, false);
        nullSafeFieldAccessExprMetaModel.getDeclaredPropertyMetaModels().add(nullSafeFieldAccessExprMetaModel.typeArgumentsPropertyMetaModel);
        nullSafeFieldAccessExprMetaModel.usingDiamondOperatorPropertyMetaModel = new PropertyMetaModel(nullSafeFieldAccessExprMetaModel, "usingDiamondOperator", boolean.class, Optional.empty(), false, false, false, false);
        nullSafeFieldAccessExprMetaModel.getDerivedPropertyMetaModels().add(nullSafeFieldAccessExprMetaModel.usingDiamondOperatorPropertyMetaModel);
        nullSafeMethodCallExprMetaModel.argumentsPropertyMetaModel = new PropertyMetaModel(nullSafeMethodCallExprMetaModel, "arguments", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, true, false);
        nullSafeMethodCallExprMetaModel.getDeclaredPropertyMetaModels().add(nullSafeMethodCallExprMetaModel.argumentsPropertyMetaModel);
        nullSafeMethodCallExprMetaModel.namePropertyMetaModel = new PropertyMetaModel(nullSafeMethodCallExprMetaModel, "name", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        nullSafeMethodCallExprMetaModel.getDeclaredPropertyMetaModels().add(nullSafeMethodCallExprMetaModel.namePropertyMetaModel);
        nullSafeMethodCallExprMetaModel.scopePropertyMetaModel = new PropertyMetaModel(nullSafeMethodCallExprMetaModel, "scope", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), true, false, false, false);
        nullSafeMethodCallExprMetaModel.getDeclaredPropertyMetaModels().add(nullSafeMethodCallExprMetaModel.scopePropertyMetaModel);
        nullSafeMethodCallExprMetaModel.typeArgumentsPropertyMetaModel = new PropertyMetaModel(nullSafeMethodCallExprMetaModel, "typeArguments", com.github.javaparser.ast.type.Type.class, Optional.of(typeMetaModel), true, false, true, false);
        nullSafeMethodCallExprMetaModel.getDeclaredPropertyMetaModels().add(nullSafeMethodCallExprMetaModel.typeArgumentsPropertyMetaModel);
        nullSafeMethodCallExprMetaModel.usingDiamondOperatorPropertyMetaModel = new PropertyMetaModel(nullSafeMethodCallExprMetaModel, "usingDiamondOperator", boolean.class, Optional.empty(), false, false, false, false);
        nullSafeMethodCallExprMetaModel.getDerivedPropertyMetaModels().add(nullSafeMethodCallExprMetaModel.usingDiamondOperatorPropertyMetaModel);
        bareSuffixExprMetaModel.numericLiteralPropertyMetaModel = new PropertyMetaModel(bareSuffixExprMetaModel, "numericLiteral", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        bareSuffixExprMetaModel.getDeclaredPropertyMetaModels().add(bareSuffixExprMetaModel.numericLiteralPropertyMetaModel);
        bareSuffixExprMetaModel.unitNamePropertyMetaModel = new PropertyMetaModel(bareSuffixExprMetaModel, "unitName", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        bareSuffixExprMetaModel.getDeclaredPropertyMetaModels().add(bareSuffixExprMetaModel.unitNamePropertyMetaModel);
        hashTagExprMetaModel.expressionPropertyMetaModel = new PropertyMetaModel(hashTagExprMetaModel, "expression", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        hashTagExprMetaModel.getDeclaredPropertyMetaModels().add(hashTagExprMetaModel.expressionPropertyMetaModel);
        hashTagExprMetaModel.tagPropertyMetaModel = new PropertyMetaModel(hashTagExprMetaModel, "tag", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        hashTagExprMetaModel.getDeclaredPropertyMetaModels().add(hashTagExprMetaModel.tagPropertyMetaModel);
        localEnumDeclarationStmtMetaModel.enumDeclarationPropertyMetaModel = new PropertyMetaModel(localEnumDeclarationStmtMetaModel, "enumDeclaration", com.github.javaparser.ast.body.EnumDeclaration.class, Optional.of(com.github.javaparser.metamodel.JavaParserMetaModel.enumDeclarationMetaModel), false, false, false, false);
        localEnumDeclarationStmtMetaModel.getDeclaredPropertyMetaModels().add(localEnumDeclarationStmtMetaModel.enumDeclarationPropertyMetaModel);

        rangeExprMetaModel.leftPropertyMetaModel = new PropertyMetaModel(rangeExprMetaModel, "left", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), true, false, false, false);
        rangeExprMetaModel.getDeclaredPropertyMetaModels().add(rangeExprMetaModel.leftPropertyMetaModel);
        rangeExprMetaModel.rightPropertyMetaModel = new PropertyMetaModel(rangeExprMetaModel, "right", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), true, false, false, false);
        rangeExprMetaModel.getDeclaredPropertyMetaModels().add(rangeExprMetaModel.rightPropertyMetaModel);
        rangeExprMetaModel.stepPropertyMetaModel = new PropertyMetaModel(rangeExprMetaModel, "step", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), true, false, false, false);
        rangeExprMetaModel.getDeclaredPropertyMetaModels().add(rangeExprMetaModel.stepPropertyMetaModel);
        rangeExprMetaModel.inclusivePropertyMetaModel = new PropertyMetaModel(rangeExprMetaModel, "inclusive", boolean.class, Optional.empty(), false, false, false, false);
        rangeExprMetaModel.getDeclaredPropertyMetaModels().add(rangeExprMetaModel.inclusivePropertyMetaModel);
        tupleExprMetaModel.elementsPropertyMetaModel = new PropertyMetaModel(tupleExprMetaModel, "elements", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, true, false);
        tupleExprMetaModel.getDeclaredPropertyMetaModels().add(tupleExprMetaModel.elementsPropertyMetaModel);
        tupleTypeMetaModel.elementTypesPropertyMetaModel = new PropertyMetaModel(tupleTypeMetaModel, "elementTypes", com.github.javaparser.ast.type.Type.class, Optional.of(typeMetaModel), false, false, true, false);
        tupleTypeMetaModel.getDeclaredPropertyMetaModels().add(tupleTypeMetaModel.elementTypesPropertyMetaModel);
        fromEndExprMetaModel.operandPropertyMetaModel = new PropertyMetaModel(fromEndExprMetaModel, "operand", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        fromEndExprMetaModel.getDeclaredPropertyMetaModels().add(fromEndExprMetaModel.operandPropertyMetaModel);

        abstractContextStatementMetaModel.expressionsPropertyMetaModel = new PropertyMetaModel(abstractContextStatementMetaModel, "expressions", com.github.javaparser.ast.stmt.Statement.class, Optional.of(statementMetaModel), false, false, true, false);
        abstractContextStatementMetaModel.getDeclaredPropertyMetaModels().add(abstractContextStatementMetaModel.expressionsPropertyMetaModel);
        abstractContextStatementMetaModel.targetPropertyMetaModel = new PropertyMetaModel(abstractContextStatementMetaModel, "target", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        abstractContextStatementMetaModel.getDeclaredPropertyMetaModels().add(abstractContextStatementMetaModel.targetPropertyMetaModel);
        oOPathChunkMetaModel.conditionPropertyMetaModel = new PropertyMetaModel(oOPathChunkMetaModel, "condition", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, true, false);
        oOPathChunkMetaModel.getDeclaredPropertyMetaModels().add(oOPathChunkMetaModel.conditionPropertyMetaModel);
        oOPathChunkMetaModel.fieldPropertyMetaModel = new PropertyMetaModel(oOPathChunkMetaModel, "field", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        oOPathChunkMetaModel.getDeclaredPropertyMetaModels().add(oOPathChunkMetaModel.fieldPropertyMetaModel);
        oOPathChunkMetaModel.inlineCastPropertyMetaModel = new PropertyMetaModel(oOPathChunkMetaModel, "inlineCast", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), true, false, false, false);
        oOPathChunkMetaModel.getDeclaredPropertyMetaModels().add(oOPathChunkMetaModel.inlineCastPropertyMetaModel);
        oOPathChunkMetaModel.passivePropertyMetaModel = new PropertyMetaModel(oOPathChunkMetaModel, "passive", boolean.class, Optional.empty(), false, false, false, false);
        oOPathChunkMetaModel.getDeclaredPropertyMetaModels().add(oOPathChunkMetaModel.passivePropertyMetaModel);
        oOPathChunkMetaModel.singleValuePropertyMetaModel = new PropertyMetaModel(oOPathChunkMetaModel, "singleValue", boolean.class, Optional.empty(), false, false, false, false);
        oOPathChunkMetaModel.getDeclaredPropertyMetaModels().add(oOPathChunkMetaModel.singleValuePropertyMetaModel);
        oOPathExprMetaModel.rootPropertyMetaModel = new PropertyMetaModel(oOPathExprMetaModel, "root", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        oOPathExprMetaModel.getDeclaredPropertyMetaModels().add(oOPathExprMetaModel.rootPropertyMetaModel);
        oOPathExprMetaModel.chunksPropertyMetaModel = new PropertyMetaModel(oOPathExprMetaModel, "chunks", org.mvel3.parser.ast.expr.OOPathChunk.class, Optional.of(oOPathChunkMetaModel), false, false, true, false);
        oOPathExprMetaModel.getDeclaredPropertyMetaModels().add(oOPathExprMetaModel.chunksPropertyMetaModel);
        infixOperatorExprMetaModel.argumentsPropertyMetaModel = new PropertyMetaModel(infixOperatorExprMetaModel, "arguments", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, true, false);
        infixOperatorExprMetaModel.getDeclaredPropertyMetaModels().add(infixOperatorExprMetaModel.argumentsPropertyMetaModel);
        infixOperatorExprMetaModel.imperfectPropertyMetaModel = new PropertyMetaModel(infixOperatorExprMetaModel, "imperfect", boolean.class, Optional.empty(), false, false, false, false);
        infixOperatorExprMetaModel.getDeclaredPropertyMetaModels().add(infixOperatorExprMetaModel.imperfectPropertyMetaModel);
        infixOperatorExprMetaModel.leftPropertyMetaModel = new PropertyMetaModel(infixOperatorExprMetaModel, "left", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        infixOperatorExprMetaModel.getDeclaredPropertyMetaModels().add(infixOperatorExprMetaModel.leftPropertyMetaModel);
        infixOperatorExprMetaModel.operatorPropertyMetaModel = new PropertyMetaModel(infixOperatorExprMetaModel, "operator", com.github.javaparser.ast.expr.SimpleName.class, Optional.of(simpleNameMetaModel), false, false, false, false);
        infixOperatorExprMetaModel.getDeclaredPropertyMetaModels().add(infixOperatorExprMetaModel.operatorPropertyMetaModel);
        infixOperatorExprMetaModel.rightPropertyMetaModel = new PropertyMetaModel(infixOperatorExprMetaModel, "right", com.github.javaparser.ast.expr.Expression.class, Optional.of(expressionMetaModel), false, false, false, false);
        infixOperatorExprMetaModel.getDeclaredPropertyMetaModels().add(infixOperatorExprMetaModel.rightPropertyMetaModel);
        compactWithExpressionMetaModel.assignmentsPropertyMetaModel = new PropertyMetaModel(compactWithExpressionMetaModel, "assignments", com.github.javaparser.ast.expr.AssignExpr.class, Optional.of(assignExprMetaModel), false, false, true, false);
        compactWithExpressionMetaModel.getDeclaredPropertyMetaModels().add(compactWithExpressionMetaModel.assignmentsPropertyMetaModel);
        compactWithExpressionMetaModel.targetPropertyMetaModel = new PropertyMetaModel(compactWithExpressionMetaModel, "target", com.github.javaparser.ast.expr.NameExpr.class, Optional.of(nameExprMetaModel), false, false, false, false);
        compactWithExpressionMetaModel.getDeclaredPropertyMetaModels().add(compactWithExpressionMetaModel.targetPropertyMetaModel);
    }

    @Generated("com.github.javaparser.generator.metamodel.MetaModelGenerator")
    private static void initializeConstructorParameters() {
        inlineCastExprMetaModel.getConstructorParameters().add(inlineCastExprMetaModel.typePropertyMetaModel);
        inlineCastExprMetaModel.getConstructorParameters().add(inlineCastExprMetaModel.expressionPropertyMetaModel);
        fullyQualifiedInlineCastExprMetaModel.getConstructorParameters().add(fullyQualifiedInlineCastExprMetaModel.expressionPropertyMetaModel);
        fullyQualifiedInlineCastExprMetaModel.getConstructorParameters().add(fullyQualifiedInlineCastExprMetaModel.typePropertyMetaModel);
        bigDecimalLiteralExprMetaModel.getConstructorParameters().add(literalStringValueExprMetaModel.valuePropertyMetaModel);
        bigIntegerLiteralExprMetaModel.getConstructorParameters().add(literalStringValueExprMetaModel.valuePropertyMetaModel);
        drlNameExprMetaModel.getConstructorParameters().add(nameExprMetaModel.namePropertyMetaModel);
        drlNameExprMetaModel.getConstructorParameters().add(drlNameExprMetaModel.backReferencesCountPropertyMetaModel);
        drlxExpressionMetaModel.getConstructorParameters().add(drlxExpressionMetaModel.bindPropertyMetaModel);
        drlxExpressionMetaModel.getConstructorParameters().add(drlxExpressionMetaModel.exprPropertyMetaModel);
        halfBinaryExprMetaModel.getConstructorParameters().add(halfBinaryExprMetaModel.rightPropertyMetaModel);
        halfBinaryExprMetaModel.getConstructorParameters().add(halfBinaryExprMetaModel.operatorPropertyMetaModel);
        pointFreeExprMetaModel.getConstructorParameters().add(pointFreeExprMetaModel.leftPropertyMetaModel);
        pointFreeExprMetaModel.getConstructorParameters().add(pointFreeExprMetaModel.rightPropertyMetaModel);
        pointFreeExprMetaModel.getConstructorParameters().add(pointFreeExprMetaModel.operatorPropertyMetaModel);
        pointFreeExprMetaModel.getConstructorParameters().add(pointFreeExprMetaModel.negatedPropertyMetaModel);
        pointFreeExprMetaModel.getConstructorParameters().add(pointFreeExprMetaModel.arg1PropertyMetaModel);
        pointFreeExprMetaModel.getConstructorParameters().add(pointFreeExprMetaModel.arg2PropertyMetaModel);
        pointFreeExprMetaModel.getConstructorParameters().add(pointFreeExprMetaModel.arg3PropertyMetaModel);
        pointFreeExprMetaModel.getConstructorParameters().add(pointFreeExprMetaModel.arg4PropertyMetaModel);
        halfPointFreeExprMetaModel.getConstructorParameters().add(halfPointFreeExprMetaModel.rightPropertyMetaModel);
        halfPointFreeExprMetaModel.getConstructorParameters().add(halfPointFreeExprMetaModel.operatorPropertyMetaModel);
        halfPointFreeExprMetaModel.getConstructorParameters().add(halfPointFreeExprMetaModel.negatedPropertyMetaModel);
        halfPointFreeExprMetaModel.getConstructorParameters().add(halfPointFreeExprMetaModel.arg1PropertyMetaModel);
        halfPointFreeExprMetaModel.getConstructorParameters().add(halfPointFreeExprMetaModel.arg2PropertyMetaModel);
        halfPointFreeExprMetaModel.getConstructorParameters().add(halfPointFreeExprMetaModel.arg3PropertyMetaModel);
        halfPointFreeExprMetaModel.getConstructorParameters().add(halfPointFreeExprMetaModel.arg4PropertyMetaModel);
        listCreationLiteralExpressionMetaModel.getConstructorParameters().add(listCreationLiteralExpressionMetaModel.expressionsPropertyMetaModel);
        listCreationLiteralExpressionElementMetaModel.getConstructorParameters().add(listCreationLiteralExpressionElementMetaModel.valuePropertyMetaModel);
        mapCreationLiteralExpressionMetaModel.getConstructorParameters().add(mapCreationLiteralExpressionMetaModel.expressionsPropertyMetaModel);
        mapCreationLiteralExpressionKeyValuePairMetaModel.getConstructorParameters().add(mapCreationLiteralExpressionKeyValuePairMetaModel.keyPropertyMetaModel);
        mapCreationLiteralExpressionKeyValuePairMetaModel.getConstructorParameters().add(mapCreationLiteralExpressionKeyValuePairMetaModel.valuePropertyMetaModel);
        nullSafeFieldAccessExprMetaModel.getConstructorParameters().add(nullSafeFieldAccessExprMetaModel.scopePropertyMetaModel);
        nullSafeFieldAccessExprMetaModel.getConstructorParameters().add(nullSafeFieldAccessExprMetaModel.typeArgumentsPropertyMetaModel);
        nullSafeFieldAccessExprMetaModel.getConstructorParameters().add(nullSafeFieldAccessExprMetaModel.namePropertyMetaModel);
        nullSafeMethodCallExprMetaModel.getConstructorParameters().add(nullSafeMethodCallExprMetaModel.scopePropertyMetaModel);
        nullSafeMethodCallExprMetaModel.getConstructorParameters().add(nullSafeMethodCallExprMetaModel.typeArgumentsPropertyMetaModel);
        nullSafeMethodCallExprMetaModel.getConstructorParameters().add(nullSafeMethodCallExprMetaModel.namePropertyMetaModel);
        nullSafeMethodCallExprMetaModel.getConstructorParameters().add(nullSafeMethodCallExprMetaModel.argumentsPropertyMetaModel);

        abstractContextStatementMetaModel.getConstructorParameters().add(abstractContextStatementMetaModel.targetPropertyMetaModel);
        abstractContextStatementMetaModel.getConstructorParameters().add(abstractContextStatementMetaModel.expressionsPropertyMetaModel);
        modifyStatementMetaModel.getConstructorParameters().add(abstractContextStatementMetaModel.targetPropertyMetaModel);
        modifyStatementMetaModel.getConstructorParameters().add(abstractContextStatementMetaModel.expressionsPropertyMetaModel);
        withStatementMetaModel.getConstructorParameters().add(abstractContextStatementMetaModel.targetPropertyMetaModel);
        withStatementMetaModel.getConstructorParameters().add(abstractContextStatementMetaModel.expressionsPropertyMetaModel);
        oOPathChunkMetaModel.getConstructorParameters().add(oOPathChunkMetaModel.fieldPropertyMetaModel);
        oOPathChunkMetaModel.getConstructorParameters().add(oOPathChunkMetaModel.inlineCastPropertyMetaModel);
        oOPathChunkMetaModel.getConstructorParameters().add(oOPathChunkMetaModel.conditionPropertyMetaModel);
        oOPathExprMetaModel.getConstructorParameters().add(oOPathExprMetaModel.rootPropertyMetaModel);
        oOPathExprMetaModel.getConstructorParameters().add(oOPathExprMetaModel.chunksPropertyMetaModel);
        bareSuffixExprMetaModel.getConstructorParameters().add(bareSuffixExprMetaModel.numericLiteralPropertyMetaModel);
        bareSuffixExprMetaModel.getConstructorParameters().add(bareSuffixExprMetaModel.unitNamePropertyMetaModel);
        hashTagExprMetaModel.getConstructorParameters().add(hashTagExprMetaModel.expressionPropertyMetaModel);
        hashTagExprMetaModel.getConstructorParameters().add(hashTagExprMetaModel.tagPropertyMetaModel);
        localEnumDeclarationStmtMetaModel.getConstructorParameters().add(localEnumDeclarationStmtMetaModel.enumDeclarationPropertyMetaModel);
        infixOperatorExprMetaModel.getConstructorParameters().add(infixOperatorExprMetaModel.leftPropertyMetaModel);
        infixOperatorExprMetaModel.getConstructorParameters().add(infixOperatorExprMetaModel.rightPropertyMetaModel);
        infixOperatorExprMetaModel.getConstructorParameters().add(infixOperatorExprMetaModel.operatorPropertyMetaModel);
        infixOperatorExprMetaModel.getConstructorParameters().add(infixOperatorExprMetaModel.argumentsPropertyMetaModel);
        infixOperatorExprMetaModel.getConstructorParameters().add(infixOperatorExprMetaModel.imperfectPropertyMetaModel);
        compactWithExpressionMetaModel.getConstructorParameters().add(compactWithExpressionMetaModel.targetPropertyMetaModel);
        compactWithExpressionMetaModel.getConstructorParameters().add(compactWithExpressionMetaModel.assignmentsPropertyMetaModel);
        rangeExprMetaModel.getConstructorParameters().add(rangeExprMetaModel.leftPropertyMetaModel);
        rangeExprMetaModel.getConstructorParameters().add(rangeExprMetaModel.rightPropertyMetaModel);
        rangeExprMetaModel.getConstructorParameters().add(rangeExprMetaModel.stepPropertyMetaModel);
        rangeExprMetaModel.getConstructorParameters().add(rangeExprMetaModel.inclusivePropertyMetaModel);
        tupleExprMetaModel.getConstructorParameters().add(tupleExprMetaModel.elementsPropertyMetaModel);
        tupleTypeMetaModel.getConstructorParameters().add(tupleTypeMetaModel.elementTypesPropertyMetaModel);
        fromEndExprMetaModel.getConstructorParameters().add(fromEndExprMetaModel.operandPropertyMetaModel);
    }

    public static List<BaseNodeMetaModel> getNodeMetaModels() {
        return nodeMetaModels;
    }

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final InlineCastExprMetaModel inlineCastExprMetaModel = new InlineCastExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final FullyQualifiedInlineCastExprMetaModel fullyQualifiedInlineCastExprMetaModel = new FullyQualifiedInlineCastExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final BigDecimalLiteralExprMetaModel bigDecimalLiteralExprMetaModel = new BigDecimalLiteralExprMetaModel(Optional.of(literalStringValueExprMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final BigIntegerLiteralExprMetaModel bigIntegerLiteralExprMetaModel = new BigIntegerLiteralExprMetaModel(Optional.of(literalStringValueExprMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final BareSuffixExprMetaModel bareSuffixExprMetaModel = new BareSuffixExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final DrlNameExprMetaModel drlNameExprMetaModel = new DrlNameExprMetaModel(Optional.of(nameExprMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final DrlxExpressionMetaModel drlxExpressionMetaModel = new DrlxExpressionMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final HalfBinaryExprMetaModel halfBinaryExprMetaModel = new HalfBinaryExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final PointFreeExprMetaModel pointFreeExprMetaModel = new PointFreeExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final HalfPointFreeExprMetaModel halfPointFreeExprMetaModel = new HalfPointFreeExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final HashTagExprMetaModel hashTagExprMetaModel = new HashTagExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final ListCreationLiteralExpressionMetaModel listCreationLiteralExpressionMetaModel = new ListCreationLiteralExpressionMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final ListCreationLiteralExpressionElementMetaModel listCreationLiteralExpressionElementMetaModel = new ListCreationLiteralExpressionElementMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final MapCreationLiteralExpressionMetaModel mapCreationLiteralExpressionMetaModel = new MapCreationLiteralExpressionMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final MapCreationLiteralExpressionKeyValuePairMetaModel mapCreationLiteralExpressionKeyValuePairMetaModel = new MapCreationLiteralExpressionKeyValuePairMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final NullSafeFieldAccessExprMetaModel nullSafeFieldAccessExprMetaModel = new NullSafeFieldAccessExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final NullSafeMethodCallExprMetaModel nullSafeMethodCallExprMetaModel = new NullSafeMethodCallExprMetaModel(Optional.of(expressionMetaModel));



    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final AbstractContextStatementMetaModel abstractContextStatementMetaModel = new AbstractContextStatementMetaModel(Optional.of(statementMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final ModifyStatementMetaModel modifyStatementMetaModel = new ModifyStatementMetaModel(Optional.of(abstractContextStatementMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final LocalEnumDeclarationStmtMetaModel localEnumDeclarationStmtMetaModel = new LocalEnumDeclarationStmtMetaModel(Optional.of(statementMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final WithStatementMetaModel withStatementMetaModel = new WithStatementMetaModel(Optional.of(abstractContextStatementMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final OOPathChunkMetaModel oOPathChunkMetaModel = new OOPathChunkMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final OOPathExprMetaModel oOPathExprMetaModel = new OOPathExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final InfixOperatorExprMetaModel infixOperatorExprMetaModel = new InfixOperatorExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final CompactWithExpressionMetaModel compactWithExpressionMetaModel = new CompactWithExpressionMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final RangeExprMetaModel rangeExprMetaModel = new RangeExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final TupleExprMetaModel tupleExprMetaModel = new TupleExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final TupleTypeMetaModel tupleTypeMetaModel = new TupleTypeMetaModel(Optional.of(typeMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final FromEndExprMetaModel fromEndExprMetaModel = new FromEndExprMetaModel(Optional.of(expressionMetaModel));

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    public static final EndPositionExprMetaModel endPositionExprMetaModel = new EndPositionExprMetaModel(Optional.of(expressionMetaModel));

    static {
        initializeNodeMetaModels();
        initializePropertyMetaModels();
        initializeConstructorParameters();
        MetaModelRegistry.getInstance().register("mvel", nodeMetaModels);
    }
}
