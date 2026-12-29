package org.mvel3.compiler;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class TwoPassCompilerDiagnosticTest {

    @Test
    void parseErrorProducesDiagnosticInResult() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/error"))
                .build()
                .compile();

        assertThat(result.diagnostics())
                .anyMatch(d -> d.errorCode().equals("PARSE_ERROR")
                        && d.file().contains("Bad.mvel"));
    }

    @Test
    void allValidFilesProducesNoDiagnostics() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/javacompat"))
                .build()
                .compile();

        assertThat(result.diagnostics()).isEmpty();
        assertThat(result.units()).isNotEmpty();
    }
}
