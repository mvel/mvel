package org.mvel3.compiler;

import org.mvel3.compiler.typesolver.MvelSourceTypeSolver;
import org.mvel3.compiler.typesolver.MvelTypeSolver;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.TypeDescriptor;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

public class MvelProjectCompiler {

    private final List<Path> sourceRoots;
    private final ClassLoader classLoader;
    private final MetaModel metaModel;
    private final BiFunction<Path, String, TypeDescriptor> schemaParser;
    private final org.mvel3.Mode                           mode;
    private final org.mvel3.ClassFilter                    classFilter;


    private MvelProjectCompiler(Builder builder) {
        this.sourceRoots = builder.sourceRoots;
        this.classLoader = builder.classLoader != null
                ? builder.classLoader : getClass().getClassLoader();
        this.metaModel = builder.metaModel != null ? builder.metaModel : new MetaModel();
        this.schemaParser = builder.schemaParser;
        this.mode = builder.mode;
        this.classFilter = builder.classFilter;
    }

    public static Builder builder() {
        return new Builder();
    }

    public ProjectCompilationResult compile() {
        List<MvelDiagnostic> diagnostics = new ArrayList<>();

        MvelSourceDiscovery.Result discovered;
        if (schemaParser != null) {
            MvelSourceDiscovery discovery = new MvelSourceDiscovery(metaModel, schemaParser);
            discovered = discovery.discover(sourceRoots);
            diagnostics.addAll(discovered.diagnostics());
        } else {
            discovered = discoverMvelFilesOnly();
        }

        if (diagnostics.stream().anyMatch(d -> d.severity() == MvelDiagnostic.Severity.ERROR)) {
            return new ProjectCompilationResult(List.of(), metaModel,
                    new MvelTypeSolver(metaModel, new MvelSourceTypeSolver(), classLoader),
                    diagnostics, mode, classFilter);
        }

        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources, classLoader);

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(discovered.mvelFiles());

        return new ProjectCompilationResult(units, metaModel, typeSolver, diagnostics, mode, classFilter);
    }

    private MvelSourceDiscovery.Result discoverMvelFilesOnly() {
        List<Path> mvelFiles = new ArrayList<>();
        for (Path root : sourceRoots) {
            try {
                java.nio.file.Files.walkFileTree(root, new java.nio.file.SimpleFileVisitor<>() {
                    @Override
                    public java.nio.file.FileVisitResult visitFile(Path file,
                            java.nio.file.attribute.BasicFileAttributes attrs) {
                        if (file.getFileName().toString().endsWith(".mvel")) {
                            mvelFiles.add(file);
                        }
                        return java.nio.file.FileVisitResult.CONTINUE;
                    }
                });
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException("Failed to scan source root: " + root, e);
            }
        }
        return new MvelSourceDiscovery.Result(mvelFiles, List.of());
    }

    public static class Builder {
        private final List<Path> sourceRoots = new ArrayList<>();
        private ClassLoader classLoader;
        private MetaModel metaModel;
        private BiFunction<Path, String, TypeDescriptor> schemaParser;
        private org.mvel3.Mode                           mode = org.mvel3.Mode.COMPILED;
        private org.mvel3.ClassFilter                    classFilter;


        public Builder sourceRoot(Path root) {
            this.sourceRoots.add(root);
            return this;
        }

        public Builder sourceRoots(List<Path> roots) {
            this.sourceRoots.addAll(roots);
            return this;
        }

        public Builder classLoader(ClassLoader classLoader) {
            this.classLoader = classLoader;
            return this;
        }

        public Builder metaModel(MetaModel metaModel) {
            this.metaModel = metaModel;
            return this;
        }

        public Builder schemaParser(BiFunction<Path, String, TypeDescriptor> schemaParser) {
            this.schemaParser = schemaParser;
            return this;
        }

        public Builder mode(org.mvel3.Mode mode) {
            this.mode = mode;
            return this;
        }

        /**
         * Not a security boundary.
         *
         * @deprecated see {@link org.mvel3.ClassFilter}.
         */
        @Deprecated(since = "3.0.0", forRemoval = true)
        public Builder classFilter(org.mvel3.ClassFilter classFilter) {
            this.classFilter = classFilter;
            return this;
        }


        public MvelProjectCompiler build() {
            if (sourceRoots.isEmpty()) {
                throw new IllegalStateException("At least one source root must be specified");
            }
            return new MvelProjectCompiler(this);
        }
    }
}
