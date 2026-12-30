package org.mvel3.compiler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mvel3.trait.TypeDescriptor;
import org.mvel3.trait.jackson.JacksonSchemaAdapter;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.BiFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MvelProjectCompilerTest {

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
    void compilesSimpleProject() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/simple"))
                .schemaParser(JSON_SCHEMA_PARSER)
                .build()
                .compile();

        assertThat(result.hasErrors()).isFalse();
        assertThat(result.units()).hasSize(1);
        assertThat(result.units().get(0).packageName())
                .isEqualTo("com.example.service");
        assertThat(result.metaModel().getType("com.example.model.Employee"))
                .isNotNull();
    }

    @Test
    void compilesProjectWithCircularReferences() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/circular"))
                .build()
                .compile();

        assertThat(result.units()).hasSize(2);
        var fileNames = result.units().stream()
                .map(u -> u.mvelFile().getFileName().toString())
                .toList();
        assertThat(fileNames).containsExactlyInAnyOrder("ServiceA.mvel", "ServiceB.mvel");
    }

    @Test
    void compilesProjectWithErrors() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/error"))
                .build()
                .compile();

        assertThat(result.units()).hasSizeGreaterThanOrEqualTo(1);
        var goodUnit = result.units().stream()
                .filter(u -> u.mvelFile().toString().endsWith("Good.mvel"))
                .findFirst();
        assertThat(goodUnit).isPresent();
    }

    @Test
    void builderRequiresSourceRoot() {
        assertThatThrownBy(() -> MvelProjectCompiler.builder().build())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("source root");
    }

    @Test
    void typeSolverResolvesSchemaAndJavaTypes() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/simple"))
                .schemaParser(JSON_SCHEMA_PARSER)
                .build()
                .compile();

        assertThat(result.typeSolver().hasType("com.example.model.Employee"))
                .as("Schema type resolves").isTrue();
        assertThat(result.typeSolver().hasType("java.lang.String"))
                .as("Java type resolves").isTrue();
        assertThat(result.typeSolver().hasType("com.example.service.PayrollService"))
                .as("MVEL source type resolves").isTrue();
    }

    @Test
    void compileWithCustomClassLoader() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/simple"))
                .classLoader(getClass().getClassLoader())
                .build()
                .compile();

        assertThat(result.units()).isNotEmpty();
    }

    @Test
    void fileDependencyGraphExposedOnResult() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                                                             .sourceRoot(Path.of("src/test/resources/projects/crossfile"))
                                                             .build()
                                                             .compile();

        assertThat(result.fileDependencyGraph()).isNotNull();

        var warehouseEntry = result.fileDependencyGraph().entrySet().stream()
                                   .filter(e -> e.getKey().toString().endsWith("Warehouse.mvel"))
                                   .findFirst().orElseThrow();
        assertThat(warehouseEntry.getValue().stream()
                                 .anyMatch(p -> p.toString().endsWith("StockReport.mvel")))
                .as("Warehouse depends on StockReport").isTrue();
    }

    @Test
    void incrementalCompileSkipsCleanFiles(@TempDir Path cacheDir) throws IOException {
        Path sourceRoot = Path.of("src/test/resources/projects/crossfile");

        // First compile: full build, saves state
        ProjectCompilationResult first = MvelProjectCompiler.builder()
                                                            .sourceRoot(sourceRoot)
                                                            .incrementalCacheDir(cacheDir)
                                                            .build()
                                                            .compile();

        assertThat(first.units()).hasSize(2);
        assertThat(cacheDir.resolve("mvel-ic-state.json")).exists();

        // Second compile: nothing changed, no files should be recompiled
        ProjectCompilationResult second = MvelProjectCompiler.builder()
                                                             .sourceRoot(sourceRoot)
                                                             .incrementalCacheDir(cacheDir)
                                                             .build()
                                                             .compile();

        // With no changes, dirty set is empty → no units recompiled
        assertThat(second.units()).isEmpty();
    }

    @Test
    void incrementalCompileFallsBackOnMissingState() {
        Path sourceRoot       = Path.of("src/test/resources/projects/crossfile");
        Path nonExistentCache = Path.of("/tmp/mvel-test-nonexistent-" + System.nanoTime());

        ProjectCompilationResult result = MvelProjectCompiler.builder()
                                                             .sourceRoot(sourceRoot)
                                                             .incrementalCacheDir(nonExistentCache)
                                                             .build()
                                                             .compile();

        // Falls back to full build — all files compiled
        assertThat(result.units()).hasSize(2);
    }


}
