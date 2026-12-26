package org.mvel3.compiler.typesolver;

import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import org.junit.jupiter.api.Test;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TypeDescriptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MvelTypeSolverTest {

    @Test
    void resolvesSchemaTypeFromMetaModel() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of("name", new PropertyDescriptor("name", "java.lang.String",
                        Cardinality.SINGLE, true, true)),
                List.of()));

        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver solver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        SymbolReference<ResolvedReferenceTypeDeclaration> ref =
                solver.tryToSolveType("com.example.Employee");

        assertThat(ref.isSolved()).isTrue();
        assertThat(ref.getCorrespondingDeclaration().getQualifiedName())
                .isEqualTo("com.example.Employee");
    }

    @Test
    void resolvesMvelSourceType() {
        MetaModel metaModel = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();

        ClassOrInterfaceDeclaration decl = new ClassOrInterfaceDeclaration();
        decl.setName("PayrollService");
        mvelSources.registerSignature("com.example.PayrollService", decl);

        MvelTypeSolver solver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        SymbolReference<ResolvedReferenceTypeDeclaration> ref =
                solver.tryToSolveType("com.example.PayrollService");

        assertThat(ref.isSolved()).isTrue();
        assertThat(ref.getCorrespondingDeclaration().getQualifiedName())
                .isEqualTo("com.example.PayrollService");
    }

    @Test
    void resolvesJavaClasspathType() {
        MetaModel metaModel = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver solver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        SymbolReference<ResolvedReferenceTypeDeclaration> ref =
                solver.tryToSolveType("java.lang.String");

        assertThat(ref.isSolved()).isTrue();
        assertThat(ref.getCorrespondingDeclaration().getQualifiedName())
                .isEqualTo("java.lang.String");
    }

    @Test
    void resolvesJdkType() {
        MetaModel metaModel = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver solver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        SymbolReference<ResolvedReferenceTypeDeclaration> ref =
                solver.tryToSolveType("java.util.ArrayList");

        assertThat(ref.isSolved()).isTrue();
        assertThat(ref.getCorrespondingDeclaration().getQualifiedName())
                .isEqualTo("java.util.ArrayList");
    }

    @Test
    void returnsUnsolvedForUnknownType() {
        MetaModel metaModel = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver solver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        SymbolReference<ResolvedReferenceTypeDeclaration> ref =
                solver.tryToSolveType("com.example.DoesNotExist");

        assertThat(ref.isSolved()).isFalse();
    }

    @Test
    void allThreeSourcesWorkTogether() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.SchemaType", null,
                Map.of(), List.of()));

        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        ClassOrInterfaceDeclaration decl = new ClassOrInterfaceDeclaration();
        decl.setName("MvelType");
        mvelSources.registerSignature("com.example.MvelType", decl);

        MvelTypeSolver solver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        assertThat(solver.tryToSolveType("com.example.SchemaType").isSolved())
                .as("Schema type resolves").isTrue();
        assertThat(solver.tryToSolveType("com.example.MvelType").isSolved())
                .as("MVEL source type resolves").isTrue();
        assertThat(solver.tryToSolveType("java.lang.String").isSolved())
                .as("Java classpath type resolves").isTrue();
        assertThat(solver.tryToSolveType("com.nonexistent.Type").isSolved())
                .as("Unknown type does not resolve").isFalse();
    }
}
