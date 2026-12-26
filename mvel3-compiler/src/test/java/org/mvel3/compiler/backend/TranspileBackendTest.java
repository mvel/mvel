package org.mvel3.compiler.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mvel3.compiler.MvelProjectCompiler;
import org.mvel3.compiler.ProjectCompilationResult;
import org.mvel3.trait.TypeDescriptor;
import org.mvel3.trait.jackson.JacksonSchemaAdapter;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.BiFunction;

import static org.assertj.core.api.Assertions.assertThat;

class TranspileBackendTest {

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
    void compilesCircularReferences() {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/circular"))
                .build()
                .compile();

        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result result = backend.compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.ServiceA");
        assertThat(result.bytecode()).containsKey("com.example.ServiceB");
    }

    @Test
    void compilesJavaCompatibleMvelToBytecode() {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/javacompat"))
                .build()
                .compile();

        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result result = backend.compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Calculator");
    }

    @Test
    void compilesGoodFileFromErrorProject() {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/error"))
                .build()
                .compile();

        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result result = backend.compile(frontEnd);

        assertThat(result.bytecode()).containsKey("com.example.Good");
    }

    @Test
    void companionGenerationProducesSourceForSchemaTypes() {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/simple"))
                .schemaParser(JSON_SCHEMA_PARSER)
                .build()
                .compile();

        assertThat(frontEnd.metaModel().getType("com.example.model.Employee"))
                .isNotNull();
        assertThat(frontEnd.units()).hasSize(1);
        assertThat(frontEnd.units().get(0).packageName())
                .isEqualTo("com.example.service");
    }

    @Test
    void companionInterfaceIsGeneratedFromTypeDescriptor() {
        CompanionGenerator gen = new CompanionGenerator();
        var td = frontEnd().metaModel().getType("com.example.model.Employee");
        assertThat(td).isNotNull();

        var cu = gen.generate(td);
        String source = cu.toString();

        assertThat(source).contains("interface Employee");
        assertThat(source).contains("String getName()");
        assertThat(source).contains("Double getSalary()");
    }

    private ProjectCompilationResult frontEnd() {
        return MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/simple"))
                .schemaParser(JSON_SCHEMA_PARSER)
                .build()
                .compile();
    }
}
