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

    @Test
    void discoveryErrorDoesNotBlockUnrelatedFiles() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                                                             .sourceRoot(Path.of("src/test/resources/projects/error-discovery"))
                                                             .schemaParser((path, fqn) -> {
                                                                 throw new RuntimeException("bad schema");
                                                             })
                                                             .build()
                                                             .compile();

        assertThat(result.diagnostics())
                .anyMatch(d -> d.errorCode().equals("SCHEMA_PARSE_ERROR"));

        assertThat(result.units())
                .anyMatch(u -> u.mvelFile().toString().contains("Good.mvel"));
    }

}
