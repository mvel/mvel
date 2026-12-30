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

    @Test
    void deletedSourceProducesStaleOutputClasses(@TempDir Path workDir) throws IOException {
        // Copy crossfile project: Warehouse.mvel references StockReport.mvel
        Path sourceRoot = workDir.resolve("src");
        Path crossfile  = Path.of("src/test/resources/projects/crossfile");
        copyTree(crossfile, sourceRoot);
        Path cacheDir = workDir.resolve("cache");
        java.nio.file.Files.createDirectories(cacheDir);

        // First compile: full build
        ProjectCompilationResult first = MvelProjectCompiler.builder()
                                                            .sourceRoot(sourceRoot)
                                                            .incrementalCacheDir(cacheDir)
                                                            .build()
                                                            .compile();
        assertThat(first.units()).hasSize(2);
        assertThat(first.staleOutputClasses()).isEmpty();

        // Delete StockReport.mvel
        java.nio.file.Files.delete(sourceRoot.resolve("com/example/StockReport.mvel"));

        // Second compile: StockReport deleted → its output class is stale
        ProjectCompilationResult second = MvelProjectCompiler.builder()
                                                             .sourceRoot(sourceRoot)
                                                             .incrementalCacheDir(cacheDir)
                                                             .build()
                                                             .compile();

        assertThat(second.staleOutputClasses())
                .as("Deleted source's output class should be reported as stale")
                .contains("com.example.StockReport");
    }

    @Test
    void renamedTypeProducesStaleOutputFromOldName(@TempDir Path workDir) throws IOException {
        // Copy crossfile project
        Path sourceRoot = workDir.resolve("src");
        Path crossfile  = Path.of("src/test/resources/projects/crossfile");
        copyTree(crossfile, sourceRoot);
        Path cacheDir = workDir.resolve("cache");
        java.nio.file.Files.createDirectories(cacheDir);

        // First compile: full build
        MvelProjectCompiler.builder()
                           .sourceRoot(sourceRoot)
                           .incrementalCacheDir(cacheDir)
                           .build()
                           .compile();

        // Rename the type inside StockReport.mvel: class StockReport → class InventoryReport
        Path   stockReportFile = sourceRoot.resolve("com/example/StockReport.mvel");
        String original        = java.nio.file.Files.readString(stockReportFile);
        String renamed         = original.replace("class StockReport", "class InventoryReport");
        java.nio.file.Files.writeString(stockReportFile, renamed);

        // Second compile: content hash changed → recompiled, old type name is stale
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                                                             .sourceRoot(sourceRoot)
                                                             .incrementalCacheDir(cacheDir)
                                                             .build()
                                                             .compile();

        assertThat(result.staleOutputClasses())
                .as("Old type name should be stale after rename")
                .contains("com.example.StockReport");
    }

    @Test
    void noChangesProducesNoStaleOutputs(@TempDir Path workDir) throws IOException {
        Path sourceRoot = workDir.resolve("src");
        copyTree(Path.of("src/test/resources/projects/crossfile"), sourceRoot);
        Path cacheDir = workDir.resolve("cache");
        java.nio.file.Files.createDirectories(cacheDir);

        // First compile
        MvelProjectCompiler.builder()
                           .sourceRoot(sourceRoot)
                           .incrementalCacheDir(cacheDir)
                           .build()
                           .compile();

        // Second compile: no changes
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                                                             .sourceRoot(sourceRoot)
                                                             .incrementalCacheDir(cacheDir)
                                                             .build()
                                                             .compile();

        assertThat(result.staleOutputClasses()).isEmpty();
    }

    @Test
    void deletedStandaloneFileStaleOutputAndStateUpdated(@TempDir Path workDir) throws IOException {
        Path sourceRoot = workDir.resolve("src");
        copyTree(Path.of("src/test/resources/projects/crossfile"), sourceRoot);
        Path cacheDir = workDir.resolve("cache");
        java.nio.file.Files.createDirectories(cacheDir);

        // Add a standalone file that nothing references
        Path standaloneFile = sourceRoot.resolve("com/example/Standalone.mvel");
        java.nio.file.Files.writeString(standaloneFile,
                                        "package com.example;\n\nclass Standalone {\n    int value() { return 42; }\n}\n");

        // First compile: full build (3 files)
        ProjectCompilationResult first = MvelProjectCompiler.builder()
                                                            .sourceRoot(sourceRoot)
                                                            .incrementalCacheDir(cacheDir)
                                                            .build()
                                                            .compile();
        assertThat(first.units()).hasSize(3);

        // Delete the standalone file
        java.nio.file.Files.delete(standaloneFile);

        // Second compile: standalone deleted, no dependents → stale output reported
        ProjectCompilationResult second = MvelProjectCompiler.builder()
                                                             .sourceRoot(sourceRoot)
                                                             .incrementalCacheDir(cacheDir)
                                                             .build()
                                                             .compile();
        assertThat(second.staleOutputClasses()).contains("com.example.Standalone");
        assertThat(second.units()).isEmpty();

        // Third compile: state was saved, deletion not re-detected
        ProjectCompilationResult third = MvelProjectCompiler.builder()
                                                            .sourceRoot(sourceRoot)
                                                            .incrementalCacheDir(cacheDir)
                                                            .build()
                                                            .compile();
        assertThat(third.staleOutputClasses())
                .as("Third build should not re-detect the already-pruned deletion")
                .isEmpty();
    }


    private static void copyTree(Path source, Path target) throws IOException {
        java.nio.file.Files.walkFileTree(source, new java.nio.file.SimpleFileVisitor<>() {
            @Override
            public java.nio.file.FileVisitResult preVisitDirectory(Path dir, java.nio.file.attribute.BasicFileAttributes attrs) throws IOException {
                java.nio.file.Files.createDirectories(target.resolve(source.relativize(dir)));
                return java.nio.file.FileVisitResult.CONTINUE;
            }

            @Override
            public java.nio.file.FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs) throws IOException {
                java.nio.file.Files.copy(file, target.resolve(source.relativize(file)));
                return java.nio.file.FileVisitResult.CONTINUE;
            }
        });
    }


}
