package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.mvel3.compiler.typesolver.MvelSourceTypeSolver;
import org.mvel3.compiler.typesolver.MvelTypeSolver;
import org.mvel3.trait.MetaModel;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AnnotationProcessingPhaseTest {

    private ProjectCompilationResult compileFrontEnd(String projectDir) {
        return MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/" + projectDir))
                .build()
                .compile();
    }

    private AnnotationProcessingConfig generatingConfig() {
        Path testClasses = Path.of("target/test-classes");
        return new AnnotationProcessingConfig(
                List.of("org.mvel3.compiler.testprocessor.GeneratingProcessor"),
                List.of(testClasses),
                Map.of());
    }

    private AnnotationProcessingPhase.Result runPhase(ProjectCompilationResult frontEnd,
                                                       AnnotationProcessingConfig config) {
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(
                frontEnd.metaModel(), mvelSources, getClass().getClassLoader());

        AnnotationProcessingPhase phase = new AnnotationProcessingPhase(
                config, getClass().getClassLoader());
        return phase.process(frontEnd, typeSolver, mvelSources);
    }

    @Test
    void generatesHelperFromAnnotatedMvelFile() {
        ProjectCompilationResult frontEnd = compileFrontEnd("apt-simple");
        assertThat(frontEnd.hasErrors()).isFalse();

        AnnotationProcessingPhase.Result result = runPhase(frontEnd, generatingConfig());

        assertThat(result.generatedFqns())
                .contains("com.example.AnnotatedServiceHelper");
        assertThat(result.enrichedResult().units().size())
                .isGreaterThan(frontEnd.units().size());
    }

    @Test
    void noAnnotationsProducesUnchangedUnitCount() {
        ProjectCompilationResult frontEnd = compileFrontEnd("simple");

        AnnotationProcessingPhase.Result result = runPhase(frontEnd, generatingConfig());

        assertThat(result.generatedFqns()).isEmpty();
        assertThat(result.enrichedResult().units()).hasSize(frontEnd.units().size());
    }

    @Test
    void skippedWhenNotConfigured() {
        ProjectCompilationResult frontEnd = compileFrontEnd("apt-simple");
        AnnotationProcessingConfig emptyConfig = new AnnotationProcessingConfig(null, null, null);

        AnnotationProcessingPhase.Result result = runPhase(frontEnd, emptyConfig);

        assertThat(result.generatedFqns()).isEmpty();
        assertThat(result.enrichedResult()).isSameAs(frontEnd);
    }

    @Test
    void generatedUnitHasCorrectPackage() {
        ProjectCompilationResult frontEnd = compileFrontEnd("apt-simple");

        AnnotationProcessingPhase.Result result = runPhase(frontEnd, generatingConfig());

        var generatedUnit = result.enrichedResult().units().stream()
                .filter(u -> u.mvelFile().toString().contains("AnnotatedServiceHelper"))
                .findFirst();
        assertThat(generatedUnit).isPresent();
        assertThat(generatedUnit.get().packageName()).isEqualTo("com.example");
    }

    @Test
    void generatedTypeRegisteredInTypeSolver() {
        ProjectCompilationResult frontEnd = compileFrontEnd("apt-simple");
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(
                frontEnd.metaModel(), mvelSources, getClass().getClassLoader());

        AnnotationProcessingPhase phase = new AnnotationProcessingPhase(
                generatingConfig(), getClass().getClassLoader());
        phase.process(frontEnd, typeSolver, mvelSources);

        assertThat(mvelSources.tryToSolveType("com.example.AnnotatedServiceHelper").isSolved())
                .isTrue();
    }

    @Test
    void capturesResourceFiles() {
        ProjectCompilationResult frontEnd = compileFrontEnd("apt-simple");
        AnnotationProcessingConfig resourceConfig = new AnnotationProcessingConfig(
                List.of("org.mvel3.compiler.testprocessor.ResourceProcessor"),
                List.of(Path.of("target/test-classes")), Map.of());

        AnnotationProcessingPhase.Result result = runPhase(frontEnd, resourceConfig);

        assertThat(result.generatedResources())
                .containsKey("META-INF/services/com.example.Spi");
    }

    @Test
    void reportsDiagnosticOnProcessorFailure() {
        ProjectCompilationResult frontEnd = compileFrontEnd("apt-simple");
        AnnotationProcessingConfig failConfig = new AnnotationProcessingConfig(
                List.of("org.mvel3.compiler.testprocessor.FailingProcessor"),
                List.of(Path.of("target/test-classes")), Map.of());

        AnnotationProcessingPhase.Result result = runPhase(frontEnd, failConfig);

        assertThat(result.enrichedResult().diagnostics())
                .anyMatch(d -> "APT_ERROR".equals(d.errorCode()) || "APT_DIAGNOSTIC".equals(d.errorCode()));
    }

    @Test
    void emptyProcessorPathSkipsPhase() {
        ProjectCompilationResult frontEnd = compileFrontEnd("apt-simple");
        AnnotationProcessingConfig emptyConfig = new AnnotationProcessingConfig(
                List.of(), List.of(), Map.of());

        AnnotationProcessingPhase.Result result = runPhase(frontEnd, emptyConfig);

        assertThat(result.enrichedResult()).isSameAs(frontEnd);
        assertThat(result.generatedFqns()).isEmpty();
    }
}
