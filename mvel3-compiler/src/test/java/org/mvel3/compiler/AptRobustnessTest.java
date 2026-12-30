package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.mvel3.compiler.backend.TranspileBackend;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AptRobustnessTest {

    private AnnotationProcessingConfig generatingConfig() {
        return new AnnotationProcessingConfig(
                List.of("org.mvel3.compiler.testprocessor.GeneratingProcessor"),
                List.of(Path.of("target/test-classes")), Map.of());
    }

    @Test
    void processorFailureReportsDiagnosticAndCompilationContinues() {
        AnnotationProcessingConfig failConfig = new AnnotationProcessingConfig(
                List.of("org.mvel3.compiler.testprocessor.FailingProcessor"),
                List.of(Path.of("target/test-classes")), Map.of());

        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/apt-simple"))
                .annotationProcessing(failConfig)
                .build()
                .compile();

        assertThat(result.diagnostics())
                .anyMatch(d -> d.phase() == MvelDiagnostic.Phase.JAVAC);
        assertThat(result.units()).isNotEmpty();
    }

    @Test
    void resourceProcessorGeneratesServiceFile() {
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

    @Test
    void aptWithNoMatchingAnnotationsGeneratesNothing() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/bytecode-simple"))
                .annotationProcessing(generatingConfig())
                .build()
                .compile();

        assertThat(result.aptGeneratedFqns()).isEmpty();
    }

    @Test
    void transpileBackendWithProcNoneDoesNotRerunProcessors() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/apt-simple"))
                .annotationProcessing(generatingConfig())
                .build()
                .compile();

        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result backendResult = backend.compile(result, getClass().getClassLoader());
        assertThat(backendResult.hasErrors()).isFalse();
        assertThat(backendResult.bytecode()).containsKey("com.example.AnnotatedServiceHelper");
    }

    @Test
    void noAptConfigMeansZeroCostPath() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/simple"))
                .build()
                .compile();

        assertThat(result.aptRan()).isFalse();
        assertThat(result.aptGeneratedFqns()).isEmpty();
        assertThat(result.aptGeneratedResources()).isEmpty();
    }
}
