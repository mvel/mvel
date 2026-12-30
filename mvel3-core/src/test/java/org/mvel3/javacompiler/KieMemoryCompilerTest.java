package org.mvel3.javacompiler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class KieMemoryCompilerTest {

    @Test
    void deleteStaleClassesRemovesMatchingFiles(@TempDir Path outputDir) throws IOException {
        KieMemoryCompiler.persist(Map.of(
                "com.example.OldService", new byte[]{0},
                "com.example.KeepService", new byte[]{0}
                                        ), outputDir);

        assertThat(outputDir.resolve("com/example/OldService.class")).exists();
        assertThat(outputDir.resolve("com/example/KeepService.class")).exists();

        KieMemoryCompiler.DeletionResult result = KieMemoryCompiler.deleteStaleClasses(
                Set.of("com.example.OldService"), outputDir);

        assertThat(result.deleted()).hasSize(1);
        assertThat(result.hasFailures()).isFalse();
        assertThat(outputDir.resolve("com/example/OldService.class")).doesNotExist();
        assertThat(outputDir.resolve("com/example/KeepService.class")).exists();
    }

    @Test
    void deleteStaleClassesIgnoresMissingFiles(@TempDir Path outputDir) {
        KieMemoryCompiler.DeletionResult result = KieMemoryCompiler.deleteStaleClasses(
                Set.of("com.example.DoesNotExist"), outputDir);

        assertThat(result.deleted()).isEmpty();
        assertThat(result.hasFailures()).isFalse();
    }
}
