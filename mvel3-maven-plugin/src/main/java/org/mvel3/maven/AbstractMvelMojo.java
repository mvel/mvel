package org.mvel3.maven;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.mvel3.bytecode.BytecodeCompiler;
import org.mvel3.bytecode.UnsupportedConstructException;
import org.mvel3.compiler.MvelCompilationUnit;
import org.mvel3.compiler.MvelDiagnostic;
import org.mvel3.compiler.MvelProjectCompiler;
import org.mvel3.compiler.ProjectCompilationResult;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

public abstract class AbstractMvelMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    protected MavenProject project;

    @Parameter(property = "mvel.mode", defaultValue = "transpile")
    protected String mode;

    @Parameter
    protected List<String> sourceRoots;

    @Parameter
    protected Map<String, Boolean> features;

    protected abstract Path getDefaultSourceRoot();
    protected abstract Path getOutputDirectory();
    protected abstract List<String> getClasspathElements() throws org.apache.maven.artifact.DependencyResolutionRequiredException;

    @Override
    public void execute() throws MojoFailureException {
        validateMode();

        List<Path> roots = resolveSourceRoots();
        if (roots.isEmpty()) {
            getLog().info("No MVEL source roots found — skipping");
            return;
        }

        try (URLClassLoader projectClassLoader = buildClassLoader()) {
            BiFunction<Path, String, TypeDescriptor> schemaParser = createSchemaParser();

            MvelProjectCompiler.Builder builder = MvelProjectCompiler.builder()
                    .classLoader(projectClassLoader);
            roots.forEach(builder::sourceRoot);
            builder.schemaParser(schemaParser);

            ProjectCompilationResult result = builder.build().compile();
            checkErrors(result);

            Map<String, byte[]> bytecode = runBackend(result, projectClassLoader);
            Path outputDir = getOutputDirectory();
            Files.createDirectories(outputDir);
            KieMemoryCompiler.persist(bytecode, outputDir);

            getLog().info("Compiled " + result.units().size() + " .mvel file(s)"
                    + " [" + mode + "] → " + outputDir);

        } catch (MojoFailureException e) {
            throw e;
        } catch (Exception e) {
            throw new MojoFailureException("MVEL compilation failed: " + e.getMessage(), e);
        }
    }

    private void validateMode() throws MojoFailureException {
        if (!"transpile".equalsIgnoreCase(mode) && !"bytecode".equalsIgnoreCase(mode)) {
            throw new MojoFailureException("Invalid <mode>: '" + mode
                    + "'. Must be 'transpile' or 'bytecode'.");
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
        if ("bytecode".equalsIgnoreCase(mode)) {
            return runBytecodeBackend(result, classLoader);
        }
        return runTranspileBackend(result, classLoader);
    }

    private Map<String, byte[]> runTranspileBackend(ProjectCompilationResult result,
                                                    ClassLoader classLoader) throws MojoFailureException {
        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result backendResult = backend.compile(result, classLoader);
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

    private Map<String, byte[]> runBytecodeBackend(ProjectCompilationResult result,
                                                   ClassLoader classLoader) throws MojoFailureException {
        Map<String, byte[]> allBytecode = new LinkedHashMap<>();
        for (MvelCompilationUnit unit : result.units()) {
            String sourceFile = unit.mvelFile().getFileName().toString();
            try {
                Map<String, byte[]> unitBytecode =
                        BytecodeCompiler.compile(unit.ast(), classLoader, sourceFile);
                allBytecode.putAll(unitBytecode);
            } catch (UnsupportedConstructException e) {
                throw new MojoFailureException(
                        "Bytecode compilation failed for " + sourceFile
                        + ": unsupported construct '" + e.construct() + "'\n"
                        + "Use <mode>transpile</mode> to compile with javac instead.");
            }
        }
        return allBytecode;
    }
}
