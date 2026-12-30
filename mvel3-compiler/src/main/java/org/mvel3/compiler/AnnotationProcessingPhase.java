package org.mvel3.compiler;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import org.mvel3.compiler.typesolver.MvelSourceTypeSolver;
import org.mvel3.compiler.typesolver.MvelTypeSolver;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Antlr4ParseStart;
import org.mvel3.parser.printer.PrintUtil;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.github.javaparser.ParserConfiguration.LanguageLevel.JAVA_17;
import static org.mvel3.parser.Providers.provider;

public class AnnotationProcessingPhase {

    private final AnnotationProcessingConfig config;
    private final ClassLoader classLoader;

    public AnnotationProcessingPhase(AnnotationProcessingConfig config, ClassLoader classLoader) {
        this.config = config;
        this.classLoader = classLoader;
    }

    public record Result(
            ProjectCompilationResult enrichedResult,
            Map<String, byte[]> generatedResources,
            Set<String> generatedFqns
    ) {}

    public Result process(ProjectCompilationResult frontEnd,
                          MvelTypeSolver typeSolver,
                          MvelSourceTypeSolver mvelSources) {
        if (!config.isConfigured()) {
            return new Result(frontEnd, Map.of(), Set.of());
        }

        Map<String, String> renderedSources = new LinkedHashMap<>();
        for (MvelCompilationUnit unit : frontEnd.units()) {
            String fqn = unitFqn(unit);
            String javaSource = PrintUtil.printNode(unit.ast());
            renderedSources.put(fqn, javaSource);
        }

        if (renderedSources.isEmpty()) {
            return new Result(frontEnd, Map.of(), Set.of());
        }

        List<MvelDiagnostic> diagnostics = new ArrayList<>(frontEnd.diagnostics());
        AptOutput aptOutput = runProcessors(renderedSources, diagnostics);

        if (aptOutput.generatedSources.isEmpty()) {
            ProjectCompilationResult updatedResult = new ProjectCompilationResult(
                    frontEnd.units(), frontEnd.metaModel(), frontEnd.typeSolver(),
                    diagnostics, frontEnd.mode(), frontEnd.classFilter(),
                    frontEnd.fileDependencyGraph(), frontEnd.staleOutputClasses());
            return new Result(updatedResult, aptOutput.generatedResources, Set.of());
        }

        List<MvelCompilationUnit> generatedUnits = harvestGeneratedSources(
                aptOutput.generatedSources, mvelSources, diagnostics);

        Set<String> generatedFqns = new HashSet<>();
        for (MvelCompilationUnit unit : generatedUnits) {
            generatedFqns.addAll(unit.outputClassNames());
        }

        List<MvelCompilationUnit> allUnits = new ArrayList<>(frontEnd.units());
        allUnits.addAll(generatedUnits);

        Map<Path, Set<Path>> depGraph = new HashMap<>(frontEnd.fileDependencyGraph());
        for (MvelCompilationUnit unit : generatedUnits) {
            depGraph.put(unit.mvelFile(), Set.of());
        }

        ProjectCompilationResult enriched = new ProjectCompilationResult(
                allUnits, frontEnd.metaModel(), frontEnd.typeSolver(),
                diagnostics, frontEnd.mode(), frontEnd.classFilter(),
                depGraph, frontEnd.staleOutputClasses());

        return new Result(enriched, aptOutput.generatedResources, generatedFqns);
    }

    private record AptOutput(
            Map<String, String> generatedSources,
            Map<String, byte[]> generatedResources
    ) {}

    private AptOutput runProcessors(Map<String, String> sources,
                                    List<MvelDiagnostic> diagnostics) {
        javax.tools.JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> javacDiagnostics = new DiagnosticCollector<>();

        Map<String, String> generatedSources = new LinkedHashMap<>();
        Map<String, byte[]> generatedResources = new LinkedHashMap<>();

        try (StandardJavaFileManager standardFm = compiler.getStandardFileManager(javacDiagnostics, null, null)) {
            configureClasspath(standardFm);

            AptFileManager fileManager = new AptFileManager(standardFm, generatedSources, generatedResources);

            List<JavaFileObject> compilationUnits = new ArrayList<>();
            for (var entry : sources.entrySet()) {
                compilationUnits.add(new InMemorySource(entry.getKey(), entry.getValue()));
            }

            List<String> options = buildOptions();

            javax.tools.JavaCompiler.CompilationTask task = compiler.getTask(
                    null, fileManager, javacDiagnostics, options, null, compilationUnits);

            if (!config.processorClassNames().isEmpty()) {
                List<javax.annotation.processing.Processor> processors = loadProcessors();
                task.setProcessors(processors);
            }

            try {
                task.call();
            } catch (Exception e) {
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR, MvelDiagnostic.Phase.JAVAC,
                        "", 0, 0, "APT_ERROR",
                        "Annotation processing failed: " + e.getMessage()));
            }

            for (Diagnostic<? extends JavaFileObject> d : javacDiagnostics.getDiagnostics()) {
                if (d.getKind() == Diagnostic.Kind.ERROR || d.getKind() == Diagnostic.Kind.WARNING) {
                    diagnostics.add(new MvelDiagnostic(
                            d.getKind() == Diagnostic.Kind.ERROR
                                    ? MvelDiagnostic.Severity.ERROR
                                    : MvelDiagnostic.Severity.WARNING,
                            MvelDiagnostic.Phase.JAVAC,
                            d.getSource() != null ? d.getSource().getName() : "",
                            (int) d.getLineNumber(), (int) d.getColumnNumber(),
                            "APT_DIAGNOSTIC", d.getMessage(null)));
                }
            }
        } catch (IOException e) {
            diagnostics.add(new MvelDiagnostic(
                    MvelDiagnostic.Severity.ERROR, MvelDiagnostic.Phase.JAVAC,
                    "", 0, 0, "APT_ERROR",
                    "Failed to initialize annotation processing: " + e.getMessage()));
        }

        return new AptOutput(generatedSources, generatedResources);
    }

    private void configureClasspath(StandardJavaFileManager fileManager) throws IOException {
        List<File> classpath = new ArrayList<>();
        Iterable<? extends File> defaults = fileManager.getLocation(StandardLocation.CLASS_PATH);
        if (defaults != null) {
            defaults.forEach(classpath::add);
        }
        if (classLoader instanceof URLClassLoader urlCL) {
            for (URL url : urlCL.getURLs()) {
                try {
                    classpath.add(new File(url.toURI()));
                } catch (URISyntaxException | IllegalArgumentException ignored) {
                }
            }
        }
        fileManager.setLocation(StandardLocation.CLASS_PATH, classpath);
        fileManager.setLocation(StandardLocation.CLASS_OUTPUT,
                Collections.singletonList(new File("target/classes")));
    }

    private List<String> buildOptions() {
        List<String> options = new ArrayList<>();
        options.add("-proc:only");
        options.add("-source");
        options.add("17");
        options.add("-target");
        options.add("17");

        if (!config.processorPath().isEmpty()) {
            options.add("-processorpath");
            StringBuilder sb = new StringBuilder();
            for (Path p : config.processorPath()) {
                if (!sb.isEmpty()) sb.append(File.pathSeparatorChar);
                sb.append(p.toAbsolutePath());
            }
            options.add(sb.toString());
        }

        for (var entry : config.options().entrySet()) {
            options.add("-A" + entry.getKey() + "=" + entry.getValue());
        }

        return options;
    }

    private List<javax.annotation.processing.Processor> loadProcessors() {
        List<javax.annotation.processing.Processor> processors = new ArrayList<>();
        for (String name : config.processorClassNames()) {
            try {
                Class<?> clazz = classLoader.loadClass(name);
                processors.add((javax.annotation.processing.Processor) clazz.getDeclaredConstructor().newInstance());
            } catch (Exception e) {
                throw new RuntimeException("Failed to load processor: " + name, e);
            }
        }
        return processors;
    }

    private List<MvelCompilationUnit> harvestGeneratedSources(
            Map<String, String> generatedSources,
            MvelSourceTypeSolver mvelSources,
            List<MvelDiagnostic> diagnostics) {

        ParserConfiguration conf = new ParserConfiguration();
        conf.setLanguageLevel(JAVA_17);

        List<MvelCompilationUnit> units = new ArrayList<>();
        for (var entry : generatedSources.entrySet()) {
            String fqn = entry.getKey();
            String source = entry.getValue();

            try {
                Antlr4MvelParser parser = new Antlr4MvelParser(conf);
                ParseResult<CompilationUnit> result = parser.parse(
                        Antlr4ParseStart.COMPILATION_UNIT, provider(source));

                if (result.isSuccessful() && result.getResult().isPresent()) {
                    CompilationUnit cu = result.getResult().get();
                    String packageName = cu.getPackageDeclaration()
                            .map(pd -> pd.getNameAsString()).orElse("");

                    for (TypeDeclaration<?> td : cu.getTypes()) {
                        String typeFqn = packageName.isEmpty()
                                ? td.getNameAsString()
                                : packageName + "." + td.getNameAsString();
                        if (td instanceof ClassOrInterfaceDeclaration classDecl) {
                            mvelSources.registerSignature(typeFqn, classDecl);
                        } else if (td instanceof EnumDeclaration enumDecl) {
                            mvelSources.registerSignature(typeFqn, enumDecl);
                        } else if (td instanceof RecordDeclaration recordDecl) {
                            mvelSources.registerSignature(typeFqn, recordDecl);
                        }
                    }

                    String abiHash = AbiSnapshot.computeFileAbi(cu);
                    Path syntheticPath = Path.of("generated-apt", fqn.replace('.', '/') + ".java");
                    units.add(new MvelCompilationUnit(syntheticPath, packageName, cu,
                            Set.of(), Set.of(), abiHash));
                }
            } catch (Exception e) {
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR, MvelDiagnostic.Phase.JAVAC,
                        fqn, 0, 0, "APT_HARVEST_ERROR",
                        "Failed to parse processor-generated source: " + e.getMessage()));
            }
        }
        return units;
    }

    private String unitFqn(MvelCompilationUnit unit) {
        String className = unit.ast().getTypes().stream()
                .findFirst()
                .map(TypeDeclaration::getNameAsString)
                .orElse(unit.mvelFile().getFileName().toString().replace(".mvel", ""));
        return unit.packageName().isEmpty() ? className : unit.packageName() + "." + className;
    }

    private static class InMemorySource extends SimpleJavaFileObject {
        private final String content;

        InMemorySource(String fqn, String content) {
            super(URI.create("memo:///" + fqn.replace('.', '/') + ".java"), Kind.SOURCE);
            this.content = content;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return content;
        }
    }

    private static class AptFileManager extends ForwardingJavaFileManager<JavaFileManager> {
        private final Map<String, String> generatedSources;
        private final Map<String, byte[]> generatedResources;

        AptFileManager(JavaFileManager delegate,
                       Map<String, String> generatedSources,
                       Map<String, byte[]> generatedResources) {
            super(delegate);
            this.generatedSources = generatedSources;
            this.generatedResources = generatedResources;
        }

        @Override
        public JavaFileObject getJavaFileForOutput(Location location, String className,
                                                    JavaFileObject.Kind kind, FileObject sibling) {
            if (kind == JavaFileObject.Kind.SOURCE) {
                return new GeneratedSource(className, generatedSources);
            }
            return new DiscardingOutput(className, kind);
        }

        @Override
        public FileObject getFileForOutput(Location location, String packageName,
                                           String relativeName, FileObject sibling) {
            String key = packageName.isEmpty() ? relativeName : packageName.replace('.', '/') + "/" + relativeName;
            return new ResourceOutput(key, generatedResources);
        }
    }

    private static class GeneratedSource extends SimpleJavaFileObject {
        private final String className;
        private final Map<String, String> target;

        GeneratedSource(String className, Map<String, String> target) {
            super(URI.create("memo:///" + className.replace('.', '/') + ".java"), Kind.SOURCE);
            this.className = className;
            this.target = target;
        }

        @Override
        public Writer openWriter() {
            return new StringWriter() {
                @Override
                public void close() throws IOException {
                    super.close();
                    target.put(className, toString());
                }
            };
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return target.getOrDefault(className, "");
        }
    }

    private static class DiscardingOutput extends SimpleJavaFileObject {
        DiscardingOutput(String name, Kind kind) {
            super(URI.create("memo:///" + name.replace('.', '/') + kind.extension), kind);
        }

        @Override
        public OutputStream openOutputStream() {
            return new ByteArrayOutputStream();
        }
    }

    private static class ResourceOutput extends SimpleJavaFileObject {
        private final String key;
        private final Map<String, byte[]> target;

        ResourceOutput(String key, Map<String, byte[]> target) {
            super(URI.create("memo:///resource/" + key), Kind.OTHER);
            this.key = key;
            this.target = target;
        }

        @Override
        public OutputStream openOutputStream() {
            return new ByteArrayOutputStream() {
                @Override
                public void close() throws IOException {
                    super.close();
                    target.put(key, toByteArray());
                }
            };
        }

        @Override
        public Writer openWriter() {
            return new OutputStreamWriter(openOutputStream(), StandardCharsets.UTF_8);
        }
    }
}
