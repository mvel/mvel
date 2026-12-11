package org.mvel3.parser.ast.expr;

import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.metamodel.MvelMetaModel;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TupleExprTest {

    @Test
    void tupleExprHoldsElements() {
        NodeList<Expression> elements = new NodeList<>(
                new StringLiteralExpr("Alice"),
                new IntegerLiteralExpr("42"));
        TupleExpr tuple = new TupleExpr(elements);
        assertThat(tuple.getElements()).hasSize(2);
        assertThat(tuple.getElements().get(0)).isInstanceOf(StringLiteralExpr.class);
    }

    @Test
    void tupleExprMetaModelRegistered() {
        assertThat(MvelMetaModel.tupleExprMetaModel).isNotNull();
        assertThat(MvelMetaModel.tupleExprMetaModel.getTypeName()).isEqualTo("TupleExpr");
    }

    @Test
    void tupleExprClone() {
        NodeList<Expression> elements = new NodeList<>(
                new StringLiteralExpr("a"),
                new IntegerLiteralExpr("1"));
        TupleExpr original = new TupleExpr(elements);
        TupleExpr cloned = original.clone();
        assertThat(cloned.getElements()).hasSize(2);
        assertThat(cloned).isNotSameAs(original);
    }

    @Test
    void tupleExprReplace() {
        NodeList<Expression> elements = new NodeList<>(
                new StringLiteralExpr("a"),
                new IntegerLiteralExpr("1"));
        TupleExpr tuple = new TupleExpr(elements);
        StringLiteralExpr replacement = new StringLiteralExpr("b");
        boolean replaced = tuple.replace(elements.get(0), replacement);
        assertThat(replaced).isTrue();
        assertThat(tuple.getElements().get(0)).isEqualTo(replacement);
    }
}
