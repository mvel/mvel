package org.mvel3.parser.ast.metamodel;

import java.util.Optional;
import org.mvel3.parser.ast.expr.BareSuffixExpr;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.ExpressionMetaModel;
import com.github.javaparser.metamodel.PropertyMetaModel;

@Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
public class BareSuffixExprMetaModel extends ExpressionMetaModel {

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    BareSuffixExprMetaModel(Optional<BaseNodeMetaModel> superBaseNodeMetaModel) {
        super(superBaseNodeMetaModel, BareSuffixExpr.class, "BareSuffixExpr", "org.mvel3.parser.ast.expr", false, false);
    }

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    protected BareSuffixExprMetaModel(Optional<BaseNodeMetaModel> superNodeMetaModel, Class<? extends Node> type, String name, String packageName, boolean isAbstract, boolean hasWildcard) {
        super(superNodeMetaModel, type, name, packageName, isAbstract, hasWildcard);
    }

    public PropertyMetaModel numericLiteralPropertyMetaModel;

    public PropertyMetaModel unitNamePropertyMetaModel;
}
