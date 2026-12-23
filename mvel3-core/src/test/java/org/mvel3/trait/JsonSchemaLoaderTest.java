package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonSchemaLoaderTest {

    private static final Path SCHEMA = Path.of("src/test/resources/hospital-graph.json");

    @Test
    void loadsTypesFromSchema() {
        MetaModel mm = MetaModel.fromJson(SCHEMA);

        assertThat(mm.getType("Hospital")).isNotNull();
        assertThat(mm.getType("Department")).isNotNull();
        assertThat(mm.getType("Team")).isNotNull();
        assertThat(mm.getType("Employee")).isNotNull();
        assertThat(mm.getType("Manager")).isNotNull();
    }

    @Test
    void scalarPropertiesAreSingleCardinality() {
        MetaModel mm = MetaModel.fromJson(SCHEMA);
        TypeDescriptor dept = mm.getType("Department");

        PropertyDescriptor name = dept.properties().get("name");
        assertThat(name.typeName()).isEqualTo("String");
        assertThat(name.cardinality()).isEqualTo(Cardinality.SINGLE);

        PropertyDescriptor budget = dept.properties().get("budget");
        assertThat(budget.typeName()).isEqualTo("Integer");
        assertThat(budget.cardinality()).isEqualTo(Cardinality.SINGLE);
    }

    @Test
    void edgesAreListCardinalityWithTargetType() {
        MetaModel mm = MetaModel.fromJson(SCHEMA);
        TypeDescriptor dept = mm.getType("Department");

        PropertyDescriptor teams = dept.properties().get("teams");
        assertThat(teams.typeName()).isEqualTo("Team");
        assertThat(teams.cardinality()).isEqualTo(Cardinality.LIST);

        PropertyDescriptor employees = dept.properties().get("employees");
        assertThat(employees.typeName()).isEqualTo("Employee");
        assertThat(employees.cardinality()).isEqualTo(Cardinality.LIST);
    }

    @Test
    void supertypesArePreserved() {
        MetaModel mm = MetaModel.fromJson(SCHEMA);
        TypeDescriptor manager = mm.getType("Manager");

        assertThat(manager.supertypes()).containsExactly("Employee");
        assertThat(mm.isSubtype("Manager", "Employee")).isTrue();
    }

    @Test
    void managerInheritsEmployeeProperties() {
        MetaModel mm = MetaModel.fromJson(SCHEMA);
        PropertyDescriptor level = mm.findProperty("Manager", "level");
        assertThat(level).isNotNull();

        PropertyDescriptor salary = mm.findProperty("Manager", "salary");
        assertThat(salary).isNotNull();
        assertThat(salary.typeName()).isEqualTo("Integer");
    }

    @Test
    void schemaOnlyTypesHaveNullJavaType() {
        MetaModel mm = MetaModel.fromJson(SCHEMA);
        TypeDescriptor dept = mm.getType("Department");
        assertThat(dept.javaType()).isNull();
    }

    @Test
    void missingFileThrowsMeaningfulError() {
        assertThatThrownBy(() -> MetaModel.fromJson(Path.of("nonexistent.json")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nonexistent.json");
    }

    @Test
    void malformedJsonThrowsMeaningfulError() {
        assertThatThrownBy(() -> MetaModel.fromJson(Path.of("src/test/java/org/mvel3/trait/JsonSchemaLoaderTest.java")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void subtypeBeforeSupertypeInSchemaStillWorks() throws Exception {
        String json = """
                      {
                        "types": {
                          "Manager": {
                            "supertypes": ["Employee"],
                            "properties": { "level": { "type": "String" } }
                          },
                          "Employee": {
                            "properties": { "name": { "type": "String" } }
                          }
                        }
                      }
                      """;
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("schema", ".json");
        java.nio.file.Files.writeString(tmp, json);
        try {
            MetaModel mm = MetaModel.fromJson(tmp);
            assertThat(mm.getType("Manager")).isNotNull();
            assertThat(mm.getType("Employee")).isNotNull();
            assertThat(mm.isSubtype("Manager", "Employee")).isTrue();
        } finally {
            java.nio.file.Files.deleteIfExists(tmp);
        }
    }

    @Test
    void missingTypeFieldThrowsDescriptiveError() throws Exception {
        String json = """
                      {
                        "types": {
                          "Dept": {
                            "properties": { "name": {} }
                          }
                        }
                      }
                      """;
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("schema", ".json");
        java.nio.file.Files.writeString(tmp, json);
        try {
            assertThatThrownBy(() -> MetaModel.fromJson(tmp))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("name")
                    .hasMessageContaining("Dept")
                    .hasMessageContaining("type");
        } finally {
            java.nio.file.Files.deleteIfExists(tmp);
        }
    }


}
