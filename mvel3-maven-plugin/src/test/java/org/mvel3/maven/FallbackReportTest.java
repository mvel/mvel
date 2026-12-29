package org.mvel3.maven;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mvel3.compiler.MvelDiagnostic;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FallbackReportTest {

    @Test
    void writesReportWithFallbackDiagnostics(@TempDir Path tempDir) throws Exception {
        Path reportFile = tempDir.resolve("fallback.txt");

        List<MvelDiagnostic> diagnostics = List.of(
                new MvelDiagnostic(
                        MvelDiagnostic.Severity.INFO,
                        MvelDiagnostic.Phase.BYTECODE,
                        "Status.mvel", 0, 0, "BYTECODE_FALLBACK",
                        "Falling back to javac for com.example.Status: enum constants with class bodies"),
                new MvelDiagnostic(
                        MvelDiagnostic.Severity.INFO,
                        MvelDiagnostic.Phase.BYTECODE,
                        "Config.mvel", 0, 0, "BYTECODE_FALLBACK",
                        "Falling back to javac for com.example.Config: a sealed type"),
                new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.JAVAC,
                        "Other.mvel", 0, 0, "JAVAC_ERROR",
                        "some javac error")
        );

        AbstractMvelMojo.writeFallbackReport(reportFile, diagnostics, 5);

        assertThat(reportFile).exists();
        String content = Files.readString(reportFile);
        assertThat(content).contains("# MVEL3 Bytecode Fallback Report");
        assertThat(content).contains("2 of 5 units fell back to javac");
        assertThat(content).contains("Status.mvel");
        assertThat(content).contains("enum constants with class bodies");
        assertThat(content).contains("Config.mvel");
        assertThat(content).contains("a sealed type");
        assertThat(content).doesNotContain("Other.mvel");
    }

    @Test
    void skipsReportWhenNoFallbacks(@TempDir Path tempDir) throws Exception {
        Path reportFile = tempDir.resolve("fallback.txt");

        List<MvelDiagnostic> diagnostics = List.of(
                new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.JAVAC,
                        "Other.mvel", 0, 0, "JAVAC_ERROR",
                        "some error")
        );

        AbstractMvelMojo.writeFallbackReport(reportFile, diagnostics, 3);

        assertThat(reportFile).doesNotExist();
    }

    @Test
    void deletesStaleReportWhenNoFallbacksRemain(@TempDir Path tempDir) throws Exception {
        Path reportFile = tempDir.resolve("fallback.txt");
        Files.writeString(reportFile, "old report content");

        List<MvelDiagnostic> diagnostics = List.of();

        AbstractMvelMojo.writeFallbackReport(reportFile, diagnostics, 3);

        assertThat(reportFile).doesNotExist();
    }
}
