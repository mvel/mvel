package org.mvel3.compiler.typesolver;

import com.github.javaparser.resolution.declarations.ResolvedFieldDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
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

class MetaModelTypeSolverTest {

    @Test
    void resolvesSchemaTypeFromMetaModel() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(
                        "name", new PropertyDescriptor("name", "java.lang.String",
                                Cardinality.SINGLE, true, true),
                        "age", new PropertyDescriptor("age", "java.lang.Integer",
                                Cardinality.SINGLE, false, true)
                ), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        SymbolReference<ResolvedReferenceTypeDeclaration> ref =
                solver.tryToSolveType("com.example.Employee");

        assertThat(ref.isSolved()).isTrue();
        ResolvedReferenceTypeDeclaration decl = ref.getCorrespondingDeclaration();
        assertThat(decl.getQualifiedName()).isEqualTo("com.example.Employee");
        assertThat(decl.getName()).isEqualTo("Employee");
        assertThat(decl.getPackageName()).isEqualTo("com.example");
        assertThat(decl.getClassName()).isEqualTo("Employee");
        assertThat(decl.isInterface()).isTrue();
        assertThat(decl.isClass()).isFalse();
    }

    @Test
    void returnsUnsolvedForUnknownType() {
        MetaModelTypeSolver solver = new MetaModelTypeSolver(new MetaModel());
        SymbolReference<ResolvedReferenceTypeDeclaration> ref =
                solver.tryToSolveType("com.example.Unknown");
        assertThat(ref.isSolved()).isFalse();
    }

    @Test
    void schemaTypeHasFieldsFromProperties() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(
                        "name", new PropertyDescriptor("name", "java.lang.String",
                                Cardinality.SINGLE, true, true),
                        "salary", new PropertyDescriptor("salary", "java.lang.Double",
                                Cardinality.SINGLE, false, true)
                ), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration decl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        assertThat(decl.hasField("name")).isTrue();
        assertThat(decl.hasField("salary")).isTrue();
        assertThat(decl.hasField("missing")).isFalse();

        List<ResolvedFieldDeclaration> fields = decl.getAllFields();
        assertThat(fields).hasSize(2);

        ResolvedFieldDeclaration nameField = decl.getField("name");
        assertThat(nameField.getName()).isEqualTo("name");
        assertThat(nameField.getType().describe()).isEqualTo("java.lang.String");
        assertThat(nameField.isStatic()).isFalse();
    }

    @Test
    void schemaTypeHasGetterMethodsFromProperties() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(
                        "name", new PropertyDescriptor("name", "java.lang.String",
                                Cardinality.SINGLE, true, true),
                        "active", new PropertyDescriptor("active", "java.lang.Boolean",
                                Cardinality.SINGLE, false, false)
                ), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration decl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        var methods = decl.getDeclaredMethods();
        var methodNames = methods.stream().map(ResolvedMethodDeclaration::getName).toList();

        assertThat(methodNames).contains("getName");
        assertThat(methodNames).contains("setName");
        assertThat(methodNames).contains("getActive");
        assertThat(methodNames).doesNotContain("setActive");
    }

    @Test
    void schemaTypeWithListCardinalityHasListReturnType() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Order", null,
                Map.of(
                        "items", new PropertyDescriptor("items", "java.lang.String",
                                Cardinality.LIST, false, true)
                ), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration decl =
                solver.tryToSolveType("com.example.Order").getCorrespondingDeclaration();

        ResolvedFieldDeclaration itemsField = decl.getField("items");
        assertThat(itemsField.getType().describe()).isEqualTo("java.util.List<java.lang.String>");
    }

    @Test
    void schemaTypeWithSupertypeIncludesInheritedFields() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Person", null,
                Map.of(
                        "name", new PropertyDescriptor("name", "java.lang.String",
                                Cardinality.SINGLE, true, true)
                ), List.of()));
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(
                        "salary", new PropertyDescriptor("salary", "java.lang.Double",
                                Cardinality.SINGLE, false, true)
                ), List.of("com.example.Person")));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration employeeDecl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        assertThat(employeeDecl.hasField("salary")).isTrue();
        assertThat(employeeDecl.hasField("name")).isTrue();
    }

    @Test
    void schemaTypeIsNotAssignableFromUnrelatedType() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(), List.of()));
        metaModel.register(new TypeDescriptor("com.example.Order", null,
                Map.of(), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration employeeDecl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();
        ResolvedReferenceTypeDeclaration orderDecl =
                solver.tryToSolveType("com.example.Order").getCorrespondingDeclaration();

        assertThat(employeeDecl.isAssignableBy(orderDecl)).isFalse();
    }

    @Test
    void schemaTypeIsAssignableFromItself() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration employeeDecl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        assertThat(employeeDecl.isAssignableBy(employeeDecl)).isTrue();
    }

    @Test
    void schemaTypeIsAssignableFromSubtype() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Person", null,
                Map.of(), List.of()));
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(), List.of("com.example.Person")));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration personDecl =
                solver.tryToSolveType("com.example.Person").getCorrespondingDeclaration();
        ResolvedReferenceTypeDeclaration employeeDecl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        assertThat(personDecl.isAssignableBy(employeeDecl)).isTrue();
        assertThat(employeeDecl.isAssignableBy(personDecl)).isFalse();
    }

    @Test
    void schemaTypeHasNoConstructors() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration decl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        assertThat(decl.getConstructors()).isEmpty();
    }

    @Test
    void schemaTypeHasNoAnnotations() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration decl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        assertThat(decl.hasDirectlyAnnotation("javax.persistence.Entity")).isFalse();
    }

    @Test
    void schemaTypeHasNoTypeParameters() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration decl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        assertThat(decl.getTypeParameters()).isEmpty();
        assertThat(decl.isGeneric()).isFalse();
    }

    @Test
    void schemaTypeHasNoContainerType() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Employee", null,
                Map.of(), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration decl =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        assertThat(decl.containerType()).isEmpty();
    }

    @Test
    void setCardinalityProducesSetFieldType() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Order", null,
                Map.of(
                        "tags", new PropertyDescriptor("tags", "java.lang.String",
                                Cardinality.SET, false, true)
                ), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration decl =
                solver.tryToSolveType("com.example.Order").getCorrespondingDeclaration();

        ResolvedFieldDeclaration tagsField = decl.getField("tags");
        assertThat(tagsField.getType().describe()).isEqualTo("java.util.Set<java.lang.String>");
    }

    @Test
    void mapCardinalityProducesMapFieldType() {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.Config", null,
                Map.of(
                        "settings", new PropertyDescriptor("settings", "java.lang.String",
                                Cardinality.MAP, false, true)
                ), List.of()));

        MetaModelTypeSolver solver = new MetaModelTypeSolver(metaModel);
        ResolvedReferenceTypeDeclaration decl =
                solver.tryToSolveType("com.example.Config").getCorrespondingDeclaration();

        ResolvedFieldDeclaration settingsField = decl.getField("settings");
        assertThat(settingsField.getType().describe())
                .isEqualTo("java.util.Map<java.lang.String, java.lang.String>");
    }
}
