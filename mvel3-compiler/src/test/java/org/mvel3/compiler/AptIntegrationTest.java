package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.mvel3.compiler.backend.BytecodeBackend;
import org.mvel3.compiler.backend.TranspileBackend;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AptIntegrationTest {

    private AnnotationProcessingConfig testConfig() {
        return new AnnotationProcessingConfig(
                List.of("org.mvel3.compiler.testprocessor.GeneratingProcessor"),
                List.of(Path.of("target/test-classes")), Map.of());
    }

    @Test
    void transpileBackendWithAptGeneratesHelper() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/apt-simple"))
                .annotationProcessing(testConfig())
                .build()
                .compile();

        assertThat(result.hasErrors()).isFalse();
        assertThat(result.aptGeneratedFqns()).contains("com.example.AnnotatedServiceHelper");
        assertThat(result.aptRan()).isTrue();

        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result backendResult = backend.compile(result, getClass().getClassLoader());
        assertThat(backendResult.hasErrors()).isFalse();
        assertThat(backendResult.bytecode()).containsKey("com.example.AnnotatedServiceHelper");
    }

    @Test
    void bytecodeBackendWithAptGeneratesHelper() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/apt-simple"))
                .annotationProcessing(testConfig())
                .build()
                .compile();

        assertThat(result.hasErrors()).isFalse();
        assertThat(result.aptGeneratedFqns()).contains("com.example.AnnotatedServiceHelper");

        BytecodeBackend backend = new BytecodeBackend();
        BytecodeBackend.Result backendResult = backend.compile(result, getClass().getClassLoader());
        assertThat(backendResult.hasErrors()).isFalse();
        assertThat(backendResult.bytecode()).containsKey("com.example.AnnotatedServiceHelper");
    }

    @Test
    void noAptConfigWorksUnchanged() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/simple"))
                .build()
                .compile();

        assertThat(result.hasErrors()).isFalse();
        assertThat(result.aptGeneratedFqns()).isEmpty();
        assertThat(result.aptRan()).isFalse();
    }

    @Test
    void aptGeneratedResourcesAvailable() {
        AnnotationProcessingConfig resourceConfig = new AnnotationProcessingConfig(
                List.of("org.mvel3.compiler.testprocessor.ResourceProcessor"),
                List.of(Path.of("target/test-classes")), Map.of());

        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/apt-simple"))
                .annotationProcessing(resourceConfig)
                .build()
                .compile();

        assertThat(result.aptGeneratedResources())
                .containsKey("META-INF/services/com.example.Spi");
    }
}
