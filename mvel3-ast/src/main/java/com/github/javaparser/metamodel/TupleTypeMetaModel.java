package com.github.javaparser.metamodel;

import java.util.Optional;
import org.mvel3.parser.ast.type.TupleType;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;

@Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
public class TupleTypeMetaModel extends TypeMetaModel {

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    TupleTypeMetaModel(Optional<BaseNodeMetaModel> superBaseNodeMetaModel) {
        super(superBaseNodeMetaModel, TupleType.class, "TupleType", "org.mvel3.parser.ast.type", false, false);
    }

    @Generated("com.github.javaparser.generator.metamodel.NodeMetaModelGenerator")
    protected TupleTypeMetaModel(Optional<BaseNodeMetaModel> superNodeMetaModel, Class<? extends Node> type, String name, String packageName, boolean isAbstract, boolean hasWildcard) {
        super(superNodeMetaModel, type, name, packageName, isAbstract, hasWildcard);
    }

    public PropertyMetaModel elementTypesPropertyMetaModel;
}
