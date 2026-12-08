package com.github.javaparser.metamodel;

import java.util.Optional;
import org.mvel3.parser.ast.expr.HashTagExpr;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;

@Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
public class HashTagExprMetaModel extends ExpressionMetaModel {

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    HashTagExprMetaModel(Optional<BaseNodeMetaModel> superBaseNodeMetaModel) {
        super(superBaseNodeMetaModel, HashTagExpr.class, "HashTagExpr", "org.mvel3.parser.ast.expr", false, false);
    }

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    protected HashTagExprMetaModel(Optional<BaseNodeMetaModel> superNodeMetaModel, Class<? extends Node> type, String name, String packageName, boolean isAbstract, boolean hasWildcard) {
        super(superNodeMetaModel, type, name, packageName, isAbstract, hasWildcard);
    }

    public PropertyMetaModel expressionPropertyMetaModel;

    public PropertyMetaModel tagPropertyMetaModel;
}
