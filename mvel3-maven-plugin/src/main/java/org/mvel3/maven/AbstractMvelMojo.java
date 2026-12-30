package org.mvel3.maven;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.mvel3.bytecode.DirectBytecode;
import org.mvel3.compiler.AnnotationProcessingConfig;
import org.mvel3.compiler.MvelDiagnostic;
import org.mvel3.compiler.MvelProjectCompiler;
import org.mvel3.compiler.ProjectCompilationResult;
import org.mvel3.compiler.backend.BytecodeBackend;
import org.mvel3.compiler.backend.TranspileBackend;
import org.mvel3.javacompiler.KieMemoryCompiler;
import org.mvel3.trait.TypeDescriptor;
import org.mvel3.trait.jackson.JacksonSchemaAdapter;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

public abstract class AbstractMvelMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    protected MavenProject project;

    @Parameter(property = "mvel.backend", defaultValue = "javac")
    protected String backend;

    @Parameter
    protected List<String> sourceRoots;

    @Parameter
    protected Map<String, Boolean> features;
    @Parameter(property = "mvel.fallbackReport", defaultValue = "${project.build.directory}/mvel3/fallback.txt")
    protected File                 fallbackReport;
    @Parameter(property = "mvel.incrementalCacheDir", defaultValue = "${project.build.directory}/mvel3/ic-cache")
    protected File                 incrementalCacheDir;

    @Parameter
    protected List<org.apache.maven.model.Dependency> annotationProcessorPaths;

    @Parameter
    protected List<String> annotationProcessors;

    @Parameter
    protected List<String> compilerArgs;


    protected abstract Path getDefaultSourceRoot();
    protected abstract Path getOutputDirectory();
    protected abstract List<String> getClasspathElements() throws org.apache.maven.artifact.DependencyResolutionRequiredException;

    @Override
    public void execute() throws MojoFailureException {
        validateBackend();

        List<Path> roots = resolveSourceRoots();
        if (roots.isEmpty()) {
            getLog().info("No MVEL source roots found — skipping");
            return;
        }

        try (URLClassLoader projectClassLoader = buildClassLoader()) {
            BiFunction<Path, String, TypeDescriptor> schemaParser = createSchemaParser();

            MvelProjectCompiler.Builder builder = MvelProjectCompiler.builder()
                    .classLoader(projectClassLoader)
                    .incrementalCacheDir(incrementalCacheDir.toPath());
            roots.forEach(builder::sourceRoot);
            builder.schemaParser(schemaParser);

            AnnotationProcessingConfig aptConfig = buildAptConfig();
            if (aptConfig != null) {
                builder.annotationProcessing(aptConfig);
            }

            ProjectCompilationResult result = builder.build().compile();
            checkErrors(result);

            Map<String, byte[]> bytecode = runBackend(result, projectClassLoader);
            Path outputDir = getOutputDirectory();
            Files.createDirectories(outputDir);

            if (!result.aptGeneratedResources().isEmpty()) {
                for (var entry : result.aptGeneratedResources().entrySet()) {
                    Path resourcePath = outputDir.resolve(entry.getKey());
                    Files.createDirectories(resourcePath.getParent());
                    Files.write(resourcePath, entry.getValue());
                }
                getLog().info("Wrote " + result.aptGeneratedResources().size() + " processor-generated resource(s)");
            }

            if (!result.staleOutputClasses().isEmpty()) {
                KieMemoryCompiler.DeletionResult deletion = KieMemoryCompiler.deleteStaleClasses(
                        result.staleOutputClasses(), outputDir);
                if (!deletion.deleted().isEmpty()) {
                    getLog().info("Removed " + deletion.deleted().size() + " stale class file(s)");
                }
                if (deletion.hasFailures()) {
                    for (var entry : deletion.failed().entrySet()) {
                        getLog().warn("Failed to delete stale class: " + entry.getKey() + " — " + entry.getValue());
                    }
                }
            }

            KieMemoryCompiler.persist(bytecode, outputDir);

            getLog().info("Compiled " + result.units().size() + " .mvel file(s)"
                    + " [" + backend + "] → " + outputDir);

        } catch (MojoFailureException e) {
            throw e;
        } catch (Exception e) {
            throw new MojoFailureException("MVEL compilation failed: " + e.getMessage(), e);
        }
    }


    static void writeFallbackReport(Path reportPath,
                                    List<MvelDiagnostic> diagnostics,
                                    int totalUnits) throws java.io.IOException {
        List<MvelDiagnostic> fallbacks = diagnostics.stream()
                                                    .filter(d -> d.phase() == MvelDiagnostic.Phase.BYTECODE
                                                                 && "BYTECODE_FALLBACK".equals(d.errorCode()))
                                                    .toList();

        if (fallbacks.isEmpty()) {
            Files.deleteIfExists(reportPath);
            return;
        }

        Files.createDirectories(reportPath.getParent());
        StringBuilder sb = new StringBuilder();
        sb.append("# MVEL3 Bytecode Fallback Report\n");
        sb.append("# ").append(fallbacks.size()).append(" of ").append(totalUnits)
          .append(" units fell back to javac\n\n");

        for (MvelDiagnostic d : fallbacks) {
            sb.append(d.file()).append(": ").append(extractReason(d.message())).append('\n');
            sb.append("  ").append(d.message()).append("\n\n");
        }

        Files.writeString(reportPath, sb.toString());
    }

    private static String extractReason(String message) {
        int colonIdx = message.lastIndexOf(": ");
        return colonIdx >= 0 ? message.substring(colonIdx + 2) : message;
    }

    private AnnotationProcessingConfig buildAptConfig() {
        if (annotationProcessorPaths == null || annotationProcessorPaths.isEmpty()) {
            return null;
        }
        List<Path> processorJars = new ArrayList<>();
        for (org.apache.maven.model.Dependency dep : annotationProcessorPaths) {
            String localRepoPath = System.getProperty("user.home") + "/.m2/repository/"
                    + dep.getGroupId().replace('.', '/') + "/"
                    + dep.getArtifactId() + "/" + dep.getVersion() + "/"
                    + dep.getArtifactId() + "-" + dep.getVersion() + ".jar";
            processorJars.add(Path.of(localRepoPath));
        }
        Map<String, String> options = new java.util.LinkedHashMap<>();
        if (compilerArgs != null) {
            for (String arg : compilerArgs) {
                if (arg.startsWith("-A") && arg.contains("=")) {
                    String kv = arg.substring(2);
                    int eq = kv.indexOf('=');
                    options.put(kv.substring(0, eq), kv.substring(eq + 1));
                }
            }
        }
        return new AnnotationProcessingConfig(
                annotationProcessors != null ? annotationProcessors : List.of(),
                processorJars, options);
    }

    private void validateBackend() throws MojoFailureException {
        String b = backend.toLowerCase();
        if (!"javac".equals(b) && !"prefer".equals(b) && !"require".equals(b)) {
            throw new MojoFailureException("Invalid <backend>: '" + backend
                    + "'. Must be 'javac', 'prefer', or 'require'.");
        }
    }

    private List<Path> resolveSourceRoots() {
        List<Path> roots = new ArrayList<>();
        if (sourceRoots != null && !sourceRoots.isEmpty()) {
            for (String root : sourceRoots) {
                Path p = project.getBasedir().toPath().resolve(root);
                if (Files.isDirectory(p)) {
                    roots.add(p);
                }
            }
        } else {
            Path defaultRoot = getDefaultSourceRoot();
            if (Files.isDirectory(defaultRoot)) {
                roots.add(defaultRoot);
            }
        }
        return roots;
    }

    private URLClassLoader buildClassLoader() throws Exception {
        List<String> elements = getClasspathElements();
        URL[] urls = new URL[elements.size()];
        for (int i = 0; i < elements.size(); i++) {
            urls[i] = new File(elements.get(i)).toURI().toURL();
        }
        return new URLClassLoader(urls, getClass().getClassLoader());
    }

    private BiFunction<Path, String, TypeDescriptor> createSchemaParser() {
        JacksonSchemaAdapter adapter = new JacksonSchemaAdapter();
        ObjectMapper mapper = new ObjectMapper();
        return (path, fqn) -> {
            try {
                JsonNode schema = mapper.readTree(path.toFile());
                return adapter.fromSource(schema, fqn);
            } catch (Exception e) {
                throw new RuntimeException("Failed to parse schema: " + path, e);
            }
        };
    }

    private void checkErrors(ProjectCompilationResult result) throws MojoFailureException {
        if (!result.hasErrors()) return;

        StringBuilder sb = new StringBuilder("MVEL compilation errors:\n");
        for (MvelDiagnostic d : result.diagnostics()) {
            if (d.severity() == MvelDiagnostic.Severity.ERROR) {
                sb.append(String.format("  %s:[%d,%d] %s%n",
                        d.file(), d.line(), d.column(), d.message()));
            }
        }
        throw new MojoFailureException(sb.toString());
    }

    private Map<String, byte[]> runBackend(ProjectCompilationResult result,
                                           ClassLoader classLoader) throws MojoFailureException {
        switch (backend.toLowerCase()) {
            case "prefer":
                return runPreferBackend(result, classLoader);
            case "require":
                return runRequireBackend(result, classLoader);
            default:
                return runJavacBackend(result, classLoader);
        }
    }

    private Map<String, byte[]> runJavacBackend(ProjectCompilationResult result,
                                                ClassLoader classLoader) throws MojoFailureException {
        TranspileBackend transpile = new TranspileBackend();
        TranspileBackend.Result backendResult = transpile.compile(result, classLoader);
        if (backendResult.hasErrors()) {
            StringBuilder sb = new StringBuilder("MVEL transpilation errors:\n");
            for (MvelDiagnostic d : backendResult.diagnostics()) {
                if (d.severity() == MvelDiagnostic.Severity.ERROR) {
                    sb.append(String.format("  %s:[%d,%d] %s%n",
                            d.file(), d.line(), d.column(), d.message()));
                }
            }
            throw new MojoFailureException(sb.toString());
        }
        return backendResult.bytecode();
    }

    private Map<String, byte[]> runPreferBackend(ProjectCompilationResult result,
                                                  ClassLoader classLoader) throws MojoFailureException {
        BytecodeBackend bytecodeBackend = new BytecodeBackend();
        BytecodeBackend.Result backendResult = bytecodeBackend.compile(result, classLoader);
        if (backendResult.hasErrors()) {
            StringBuilder sb = new StringBuilder("MVEL compilation errors:\n");
            for (MvelDiagnostic d : backendResult.diagnostics()) {
                if (d.severity() == MvelDiagnostic.Severity.ERROR) {
                    sb.append(String.format("  %s:[%d,%d] %s%n",
                            d.file(), d.line(), d.column(), d.message()));
                }
            }
            throw new MojoFailureException(sb.toString());
        }
        DirectBytecode.Statistics stats = backendResult.stats();
        int total = stats.direct() + stats.fallback();
        getLog().info("Bytecode: " + stats.direct() + " of " + total
                + " units compiled directly; " + stats.fallback() + " fell back to javac");
        try {
            writeFallbackReport(fallbackReport.toPath(),
                    backendResult.diagnostics(), total);
            if (fallbackReport.exists()) {
                getLog().info("Fallback report: " + fallbackReport);
            }
        } catch (java.io.IOException e) {
            getLog().warn("Failed to write fallback report: " + e.getMessage());
        }
        return backendResult.bytecode();
    }

    private Map<String, byte[]> runRequireBackend(ProjectCompilationResult result,
                                                   ClassLoader classLoader) throws MojoFailureException {
        BytecodeBackend bytecodeBackend = new BytecodeBackend();
        BytecodeBackend.Result backendResult = bytecodeBackend.compile(result, classLoader);
        if (backendResult.stats().fallback() > 0) {
            StringBuilder sb = new StringBuilder("Bytecode backend could not compile all units (backend=require):\n");
            for (MvelDiagnostic d : backendResult.diagnostics()) {
                if (d.phase() == MvelDiagnostic.Phase.BYTECODE) {
                    sb.append(String.format("  %s: %s%n", d.file(), d.message()));
                }
            }
            throw new MojoFailureException(sb.toString());
        }
        if (backendResult.hasErrors()) {
            StringBuilder sb = new StringBuilder("MVEL compilation errors:\n");
            for (MvelDiagnostic d : backendResult.diagnostics()) {
                if (d.severity() == MvelDiagnostic.Severity.ERROR) {
                    sb.append(String.format("  %s:[%d,%d] %s%n",
                            d.file(), d.line(), d.column(), d.message()));
                }
            }
            throw new MojoFailureException(sb.toString());
        }
        getLog().info("Bytecode: all " + backendResult.stats().direct() + " units compiled directly");
        return backendResult.bytecode();
    }
}
