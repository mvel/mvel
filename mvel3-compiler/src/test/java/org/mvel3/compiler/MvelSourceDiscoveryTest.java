package org.mvel3.compiler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TypeDescriptor;
import org.mvel3.trait.jackson.JacksonSchemaAdapter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import static org.assertj.core.api.Assertions.assertThat;

class MvelSourceDiscoveryTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final JacksonSchemaAdapter JACKSON_ADAPTER = new JacksonSchemaAdapter();

    private static final BiFunction<Path, String, TypeDescriptor> JSON_SCHEMA_PARSER =
            (path, fqn) -> {
                try {
                    JsonNode node = MAPPER.readTree(path.toFile());
                    return JACKSON_ADAPTER.fromSource(node, fqn);
                } catch (IOException e) {
                    throw new RuntimeException("Failed to parse: " + path, e);
                }
            };

    @Test
    void discoversSchemaAndMvelFiles() {
        Path root = Path.of("src/test/resources/projects/simple");
        MetaModel metaModel = new MetaModel();
        MvelSourceDiscovery discovery = new MvelSourceDiscovery(metaModel, JSON_SCHEMA_PARSER);

        MvelSourceDiscovery.Result result = discovery.discover(List.of(root));

        assertThat(result.mvelFiles()).hasSize(1);
        assertThat(result.mvelFiles().get(0).toString()).endsWith("PayrollService.mvel");
        assertThat(metaModel.getType("com.example.model.Employee")).isNotNull();
        assertThat(metaModel.getType("com.example.model.Employee")
                .properties()).containsKey("name");
        assertThat(metaModel.getType("com.example.model.Employee")
                .properties()).containsKey("salary");
        assertThat(result.diagnostics()).isEmpty();
    }

    @Test
    void deriveFqnFromPathRemovesSchemaExtension() {
        Path root = Path.of("/src/main");
        Path file = Path.of("/src/main/com/example/model/Employee.schema.json");

        String fqn = MvelSourceDiscovery.deriveFqn(root, file);

        assertThat(fqn).isEqualTo("com.example.model.Employee");
    }

    @Test
    void deriveFqnFromYamlSchema() {
        Path root = Path.of("/src/main");
        Path file = Path.of("/src/main/com/example/Order.schema.yaml");

        String fqn = MvelSourceDiscovery.deriveFqn(root, file);

        assertThat(fqn).isEqualTo("com.example.Order");
    }

    @Test
    void topologicalSortOrdersSupertypesFirst() {
        TypeDescriptor parent = new TypeDescriptor("com.example.Person", null,
                Map.of("name", new PropertyDescriptor("name", "java.lang.String",
                        Cardinality.SINGLE, true, true)),
                List.of());
        TypeDescriptor child = new TypeDescriptor("com.example.Employee", null,
                Map.of("salary", new PropertyDescriptor("salary", "java.lang.Double",
                        Cardinality.SINGLE, false, true)),
                List.of("com.example.Person"));

        List<MvelDiagnostic> diagnostics = new java.util.ArrayList<>();
        List<TypeDescriptor> sorted = MvelSourceDiscovery.topologicalSort(
                List.of(child, parent), diagnostics);

        assertThat(diagnostics).isEmpty();
        assertThat(sorted.get(0).name()).isEqualTo("com.example.Person");
        assertThat(sorted.get(1).name()).isEqualTo("com.example.Employee");
    }

    @Test
    void topologicalSortDetectsCycles() {
        TypeDescriptor a = new TypeDescriptor("A", null, Map.of(), List.of("B"));
        TypeDescriptor b = new TypeDescriptor("B", null, Map.of(), List.of("A"));

        List<MvelDiagnostic> diagnostics = new java.util.ArrayList<>();
        MvelSourceDiscovery.topologicalSort(List.of(a, b), diagnostics);

        assertThat(diagnostics).isNotEmpty();
        assertThat(diagnostics.get(0).errorCode()).isEqualTo("SCHEMA_CYCLE");
    }

    @Test
    void detectsSchemaCollision(@TempDir Path tempDir) throws IOException {
        Path dir1 = tempDir.resolve("root1/com/example");
        Path dir2 = tempDir.resolve("root2/com/example");
        Files.createDirectories(dir1);
        Files.createDirectories(dir2);

        String schema = """
                {"title": "Foo", "type": "object", "properties": {"x": {"type": "string"}}}
                """;
        Files.writeString(dir1.resolve("Foo.schema.json"), schema);
        Files.writeString(dir2.resolve("Foo.schema.json"), schema);

        MetaModel metaModel = new MetaModel();
        MvelSourceDiscovery discovery = new MvelSourceDiscovery(metaModel, JSON_SCHEMA_PARSER);

        MvelSourceDiscovery.Result result = discovery.discover(
                List.of(tempDir.resolve("root1"), tempDir.resolve("root2")));

        assertThat(result.diagnostics()).isNotEmpty();
        assertThat(result.diagnostics().get(0).errorCode()).isEqualTo("SCHEMA_COLLISION");
    }

    @Test
    void handlesEmptySourceRoot(@TempDir Path tempDir) {
        MetaModel metaModel = new MetaModel();
        MvelSourceDiscovery discovery = new MvelSourceDiscovery(metaModel, JSON_SCHEMA_PARSER);

        MvelSourceDiscovery.Result result = discovery.discover(List.of(tempDir));

        assertThat(result.mvelFiles()).isEmpty();
        assertThat(result.diagnostics()).isEmpty();
    }

    @Test
    void handlesNonExistentSourceRoot() {
        MetaModel metaModel = new MetaModel();
        MvelSourceDiscovery discovery = new MvelSourceDiscovery(metaModel, JSON_SCHEMA_PARSER);

        MvelSourceDiscovery.Result result = discovery.discover(
                List.of(Path.of("/nonexistent/path")));

        assertThat(result.mvelFiles()).isEmpty();
        assertThat(result.diagnostics()).isEmpty();
    }

    @Test
    void schemaWithSupertypesRegistersInOrder(@TempDir Path tempDir) throws IOException {
        Path modelDir = tempDir.resolve("com/example/model");
        Files.createDirectories(modelDir);

        Files.writeString(modelDir.resolve("Person.schema.json"), """
                {
                    "title": "Person",
                    "type": "object",
                    "properties": {
                        "name": {"type": "string"}
                    }
                }
                """);
        Files.writeString(modelDir.resolve("Employee.schema.json"), """
                {
                    "title": "Employee",
                    "type": "object",
                    "properties": {
                        "salary": {"type": "number"}
                    }
                }
                """);

        MetaModel metaModel = new MetaModel();
        MvelSourceDiscovery discovery = new MvelSourceDiscovery(metaModel, JSON_SCHEMA_PARSER);

        MvelSourceDiscovery.Result result = discovery.discover(List.of(tempDir));

        assertThat(result.diagnostics()).isEmpty();
        assertThat(metaModel.getType("com.example.model.Person")).isNotNull();
        assertThat(metaModel.getType("com.example.model.Employee")).isNotNull();
    }
}
