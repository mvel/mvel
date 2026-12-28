package org.mvel3.parser.ast.expr;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.DrlMetaModel;
import com.github.javaparser.metamodel.MetaModelRegistry;
import com.github.javaparser.metamodel.MvelMetaModel;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MetaModelRegistrationTest {

    /** JavaParser knows the nodes of MVEL and DRL only through its registry. */
    @Test
    void theNodesOfMvelAndDrlRegisterThemselves() {
        // Loading the classes registers their nodes
        assertThat(MvelMetaModel.getNodeMetaModels()).extracting(BaseNodeMetaModel::getTypeName)
                .contains("OOPathExpr", "InlineCastExpr", "MapCreationLiteralExpression", "TupleExpr");
        assertThat(DrlMetaModel.getNodeMetaModels()).extracting(BaseNodeMetaModel::getTypeName)
                .contains("RuleDeclaration", "RulePattern");

        MetaModelRegistry registry = MetaModelRegistry.getInstance();
        assertThat(registry.getNodeMetaModels("mvel")).isEqualTo(MvelMetaModel.getNodeMetaModels());
        assertThat(registry.getNodeMetaModels("drl")).isEqualTo(DrlMetaModel.getNodeMetaModels());
        assertThat(registry.getAllNodeMetaModels())
                .containsAll(MvelMetaModel.getNodeMetaModels())
                .containsAll(DrlMetaModel.getNodeMetaModels());
    }
}
