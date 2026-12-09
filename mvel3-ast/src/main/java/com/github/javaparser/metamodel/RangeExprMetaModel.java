package com.github.javaparser.metamodel;

import java.util.Optional;
import org.mvel3.parser.ast.expr.RangeExpr;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;

@Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
public class RangeExprMetaModel extends ExpressionMetaModel {

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    RangeExprMetaModel(Optional<BaseNodeMetaModel> superBaseNodeMetaModel) {
        super(superBaseNodeMetaModel, RangeExpr.class, "RangeExpr", "org.mvel3.parser.ast.expr", false, false);
    }

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    protected RangeExprMetaModel(Optional<BaseNodeMetaModel> superNodeMetaModel, Class<? extends Node> type, String name, String packageName, boolean isAbstract, boolean hasWildcard) {
        super(superNodeMetaModel, type, name, packageName, isAbstract, hasWildcard);
    }

    public PropertyMetaModel leftPropertyMetaModel;

    public PropertyMetaModel rightPropertyMetaModel;

    public PropertyMetaModel stepPropertyMetaModel;

    public PropertyMetaModel inclusivePropertyMetaModel;
}
