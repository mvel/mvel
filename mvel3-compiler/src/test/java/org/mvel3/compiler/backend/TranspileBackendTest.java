package org.mvel3.compiler.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mvel3.compiler.MvelProjectCompiler;
import org.mvel3.compiler.ProjectCompilationResult;
import org.mvel3.trait.TypeDescriptor;
import org.mvel3.trait.jackson.JacksonSchemaAdapter;

import java.io.IOException;
import java.nio.file.Files;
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
    void generatesCompanionForImportedSchemaType(@TempDir Path root) throws IOException {
        Path model = Files.createDirectories(root.resolve("com/example/model"));
        Files.writeString(model.resolve("Employee.schema.json"),
                "{\"title\":\"Employee\",\"type\":\"object\",\"properties\":{\"name\":{\"type\":\"string\"}}}");
        Path service = Files.createDirectories(root.resolve("com/example/service"));
        Files.writeString(service.resolve("Greeter.mvel"), """
                package com.example.service;

                import com.example.model.Employee;

                class Greeter {
                    String greet(Employee emp) {
                        return "Hello " + emp.getName();
                    }
                }
                """);

        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                .sourceRoot(root)
                .schemaParser(JSON_SCHEMA_PARSER)
                .build()
                .compile();

        TranspileBackend.Result result = new TranspileBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.companionFqns()).containsExactly("com.example.model.Employee");
        assertThat(result.bytecode()).containsKeys("com.example.model.Employee", "com.example.service.Greeter");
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
    void javacTypeErrorMapsBackToMvelSourcePosition() {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                                                               .sourceRoot(Path.of("src/test/resources/projects/typeerror"))
                                                               .build()
                                                               .compile();

        TranspileBackend        backend = new TranspileBackend();
        TranspileBackend.Result result  = backend.compile(frontEnd);

        assertThat(result.hasErrors()).isTrue();

        var javacErrors = result.diagnostics().stream()
                                .filter(d -> d.phase() == org.mvel3.compiler.MvelDiagnostic.Phase.JAVAC)
                                .filter(d -> d.severity() == org.mvel3.compiler.MvelDiagnostic.Severity.ERROR)
                                .toList();

        assertThat(javacErrors).isNotEmpty();
        org.mvel3.compiler.MvelDiagnostic first = javacErrors.get(0);
        assertThat(first.file()).as("diagnostic should reference .mvel file")
                                .endsWith(".mvel");
        assertThat(first.line()).as("line should be mapped to MVEL source")
                                .isGreaterThan(0);
        assertThat(first.message()).as("should contain type mismatch message")
                                   .containsIgnoringCase("incompatible types");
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
