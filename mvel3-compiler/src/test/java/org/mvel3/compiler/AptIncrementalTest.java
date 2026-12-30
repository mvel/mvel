package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class AptIncrementalTest {

    @TempDir
    Path tempDir;

    private AnnotationProcessingConfig testConfig() {
        return new AnnotationProcessingConfig(
                List.of("org.mvel3.compiler.testprocessor.GeneratingProcessor"),
                List.of(Path.of("target/test-classes")), Map.of());
    }

    private void writeAnnotatedFile(Path sourceRoot, String className) throws IOException {
        Path dir = sourceRoot.resolve("com/example");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(className + ".mvel"),
                "package com.example;\n\n" +
                "import org.mvel3.compiler.testprocessor.GenerateHelper;\n\n" +
                "@GenerateHelper\n" +
                "public class " + className + " {\n" +
                "    public String serve() { return \"serving\"; }\n" +
                "}\n");
    }

    @Test
    void aptOutputsSavedInIncrementalState() throws IOException {
        Path sourceRoot = tempDir.resolve("src");
        Path cacheDir = tempDir.resolve("cache");
        writeAnnotatedFile(sourceRoot, "MyService");

        MvelProjectCompiler.builder()
                .sourceRoot(sourceRoot)
                .annotationProcessing(testConfig())
                .incrementalCacheDir(cacheDir)
                .build()
                .compile();

        Optional<IncrementalState> state = IncrementalStateStore.load(cacheDir);
        assertThat(state).isPresent();
        assertThat(state.get().processorGeneratedOutputs())
                .contains("com.example.MyServiceHelper");
    }

    @Test
    void noChangeRebuildSkipsApt() throws IOException {
        Path sourceRoot = tempDir.resolve("src");
        Path cacheDir = tempDir.resolve("cache");
        writeAnnotatedFile(sourceRoot, "MyService");

        MvelProjectCompiler.builder()
                .sourceRoot(sourceRoot)
                .annotationProcessing(testConfig())
                .incrementalCacheDir(cacheDir)
                .build()
                .compile();

        ProjectCompilationResult second = MvelProjectCompiler.builder()
                .sourceRoot(sourceRoot)
                .annotationProcessing(testConfig())
                .incrementalCacheDir(cacheDir)
                .build()
                .compile();

        assertThat(second.units()).isEmpty();
        assertThat(second.aptGeneratedFqns()).isEmpty();
    }

    @Test
    void changedFileTriggersFullAptRerun() throws IOException, InterruptedException {
        Path sourceRoot = tempDir.resolve("src");
        Path cacheDir = tempDir.resolve("cache");
        writeAnnotatedFile(sourceRoot, "ServiceA");
        writeAnnotatedFile(sourceRoot, "ServiceB");

        MvelProjectCompiler.builder()
                .sourceRoot(sourceRoot)
                .annotationProcessing(testConfig())
                .incrementalCacheDir(cacheDir)
                .build()
                .compile();

        Thread.sleep(50);
        Path dir = sourceRoot.resolve("com/example");
        Files.writeString(dir.resolve("ServiceA.mvel"),
                "package com.example;\n\n" +
                "import org.mvel3.compiler.testprocessor.GenerateHelper;\n\n" +
                "@GenerateHelper\n" +
                "public class ServiceA {\n" +
                "    public String serve() { return \"serving v2\"; }\n" +
                "}\n");

        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(sourceRoot)
                .annotationProcessing(testConfig())
                .incrementalCacheDir(cacheDir)
                .build()
                .compile();

        assertThat(result.aptGeneratedFqns())
                .contains("com.example.ServiceAHelper", "com.example.ServiceBHelper");
    }

    @Test
    void v1StateMigratedToV2() throws IOException {
        Path cacheDir = tempDir.resolve("cache");
        Files.createDirectories(cacheDir);
        Files.writeString(cacheDir.resolve("mvel-ic-state.json"),
                "{\"version\":1,\"files\":{}}");

        Optional<IncrementalState> state = IncrementalStateStore.load(cacheDir);
        assertThat(state).isPresent();
        assertThat(state.get().processorGeneratedOutputs()).isEmpty();
    }

    @Test
    void staleAptOutputsTrackedAfterAnnotationRemoved() throws IOException, InterruptedException {
        Path sourceRoot = tempDir.resolve("src");
        Path cacheDir = tempDir.resolve("cache");
        writeAnnotatedFile(sourceRoot, "MyService");

        ProjectCompilationResult first = MvelProjectCompiler.builder()
                .sourceRoot(sourceRoot)
                .annotationProcessing(testConfig())
                .incrementalCacheDir(cacheDir)
                .build()
                .compile();

        assertThat(first.aptGeneratedFqns()).contains("com.example.MyServiceHelper");

        Thread.sleep(50);
        Path dir = sourceRoot.resolve("com/example");
        Files.writeString(dir.resolve("MyService.mvel"),
                "package com.example;\n\n" +
                "public class MyService {\n" +
                "    public String serve() { return \"serving\"; }\n" +
                "}\n");

        ProjectCompilationResult second = MvelProjectCompiler.builder()
                .sourceRoot(sourceRoot)
                .annotationProcessing(testConfig())
                .incrementalCacheDir(cacheDir)
                .build()
                .compile();

        assertThat(second.staleOutputClasses())
                .contains("com.example.MyServiceHelper");
    }
}
