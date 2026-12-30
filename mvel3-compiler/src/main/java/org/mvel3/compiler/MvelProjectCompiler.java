package org.mvel3.compiler;

import org.mvel3.compiler.typesolver.MvelSourceTypeSolver;
import org.mvel3.compiler.typesolver.MvelTypeSolver;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.TypeDescriptor;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

public class MvelProjectCompiler {

    private final List<Path> sourceRoots;
    private final ClassLoader classLoader;
    private final MetaModel metaModel;
    private final BiFunction<Path, String, TypeDescriptor> schemaParser;
    private final org.mvel3.Mode                           mode;
    private final org.mvel3.ClassFilter                    classFilter;

    private record IncrementalResult(
            List<MvelCompilationUnit> units,
            Set<String> staleOutputClasses
    ) {}

    private final Path                                     incrementalCacheDir;
    private final AnnotationProcessingConfig               annotationProcessingConfig;


    private MvelProjectCompiler(Builder builder) {
        this.sourceRoots = builder.sourceRoots;
        this.classLoader = builder.classLoader != null
                ? builder.classLoader : getClass().getClassLoader();
        this.metaModel = builder.metaModel != null ? builder.metaModel : new MetaModel();
        this.schemaParser = builder.schemaParser;
        this.mode = builder.mode;
        this.classFilter = builder.classFilter;
        this.incrementalCacheDir = builder.incrementalCacheDir;
        this.annotationProcessingConfig = builder.annotationProcessingConfig;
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

        List<Path> filesToCompile = discovered.mvelFiles();
        if (diagnostics.stream().anyMatch(d -> d.severity() == MvelDiagnostic.Severity.ERROR)) {
            Set<String> erroredFiles = diagnostics.stream()
                    .filter(d -> d.severity() == MvelDiagnostic.Severity.ERROR)
                    .map(MvelDiagnostic::file)
                    .collect(java.util.stream.Collectors.toSet());
            filesToCompile = filesToCompile.stream()
                    .filter(f -> !erroredFiles.contains(f.toString()))
                    .toList();
        }

        if (filesToCompile.isEmpty()) {
            return new ProjectCompilationResult(List.of(), metaModel,
                                                new MvelTypeSolver(metaModel, new MvelSourceTypeSolver(), classLoader),
                                                diagnostics, mode, classFilter, Map.of());
        }

        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver       typeSolver  = new MvelTypeSolver(metaModel, mvelSources, classLoader);
        TwoPassCompiler      compiler    = new TwoPassCompiler(typeSolver, mvelSources);

        List<Path> allFiles = filesToCompile;
        List<MvelCompilationUnit> units;
        Set<String>               staleOutputClasses;

        if (incrementalCacheDir != null) {
            IncrementalResult incr = compileIncrementally(compiler, allFiles, mvelSources, diagnostics);
            units              = incr.units();
            staleOutputClasses = incr.staleOutputClasses();
        } else {
            TwoPassCompiler.Result twoPassResult = compiler.compile(allFiles);
            diagnostics.addAll(twoPassResult.diagnostics());
            units              = twoPassResult.units();
            staleOutputClasses = Set.of();
        }

        Map<Path, Set<Path>> depGraph = TwoPassCompiler.buildFileDependencyGraph(units, mvelSources);
        ProjectCompilationResult frontEnd = new ProjectCompilationResult(units, metaModel, typeSolver, diagnostics, mode, classFilter, depGraph, staleOutputClasses);

        if (annotationProcessingConfig != null && annotationProcessingConfig.isConfigured() && !units.isEmpty()) {
            ProjectCompilationResult aptInput = frontEnd;
            if (incrementalCacheDir != null) {
                MvelSourceTypeSolver fullSources = new MvelSourceTypeSolver();
                MvelTypeSolver fullTypeSolver = new MvelTypeSolver(metaModel, fullSources, classLoader);
                TwoPassCompiler fullCompiler = new TwoPassCompiler(fullTypeSolver, fullSources);
                TwoPassCompiler.Result fullResult = fullCompiler.compile(allFiles);
                Map<Path, Set<Path>> fullDepGraph = TwoPassCompiler.buildFileDependencyGraph(fullResult.units(), fullSources);
                aptInput = new ProjectCompilationResult(fullResult.units(), metaModel, fullTypeSolver,
                        new java.util.ArrayList<>(diagnostics), mode, classFilter, fullDepGraph, staleOutputClasses);
                mvelSources = fullSources;
                typeSolver = fullTypeSolver;
            }

            AnnotationProcessingPhase aptPhase = new AnnotationProcessingPhase(annotationProcessingConfig, classLoader);
            AnnotationProcessingPhase.Result aptResult = aptPhase.process(aptInput, typeSolver, mvelSources);
            ProjectCompilationResult enriched = aptResult.enrichedResult();
            Map<Path, Set<Path>> enrichedDepGraph = TwoPassCompiler.buildFileDependencyGraph(enriched.units(), mvelSources);

            if (incrementalCacheDir != null) {
                java.util.Optional<IncrementalState> prevOpt = IncrementalStateStore.load(incrementalCacheDir);
                saveIncrementalState(aptInput.units(), filesToCompile, sourceRoots.get(0), mvelSources,
                        prevOpt.orElse(null), aptResult.generatedFqns());
            }

            return new ProjectCompilationResult(enriched.units(), enriched.metaModel(), enriched.typeSolver(),
                    enriched.diagnostics(), enriched.mode(), enriched.classFilter(), enrichedDepGraph,
                    enriched.staleOutputClasses(), aptResult.generatedFqns(), aptResult.generatedResources(), true);
        }

        return frontEnd;
    }

    private IncrementalResult compileIncrementally(
            TwoPassCompiler compiler, List<Path> allFiles,
            MvelSourceTypeSolver mvelSources, List<MvelDiagnostic> diagnostics) {

        Path                                 sourceRoot  = sourceRoots.get(0);
        java.util.Optional<IncrementalState> previousOpt = IncrementalStateStore.load(incrementalCacheDir);

        if (previousOpt.isEmpty()) {
            TwoPassCompiler.Result result = compiler.compile(allFiles);
            saveIncrementalState(result.units(), allFiles, sourceRoot, mvelSources, null, Set.of());
            return new IncrementalResult(result.units(), Set.of());
        }

        IncrementalState previous = previousOpt.get();
        DirtySetComputer.ChangeResult changes = DirtySetComputer.detectChanges(
                previous, allFiles, sourceRoot);

        Set<String> staleOutputClasses = new java.util.HashSet<>();

        Set<Path> dirtyFiles = new java.util.HashSet<>(changes.dirty());

        // Deleted file dependents become dirty; collect stale outputs
        for (String deletedPath : changes.deleted()) {
            FileState deletedState = previous.files().get(deletedPath);
            if (deletedState != null) {
                staleOutputClasses.addAll(deletedState.outputClassNames());
                dirtyFiles.addAll(previousUnitsReferencingFqns(previous, deletedState, allFiles, sourceRoot));
            }
        }

        // Coarse APT invalidation: if any file changed and APT is configured, stale all APT outputs
        if (!dirtyFiles.isEmpty() && annotationProcessingConfig != null && annotationProcessingConfig.isConfigured()) {
            staleOutputClasses.addAll(previous.processorGeneratedOutputs());
        }

        if (dirtyFiles.isEmpty()) {
            if (!staleOutputClasses.isEmpty()) {
                saveIncrementalState(List.of(), allFiles, sourceRoot, mvelSources, previous, previous.processorGeneratedOutputs());
            }
            return new IncrementalResult(List.of(), staleOutputClasses);
        }

        if (DirtySetComputer.exceedsThreshold(dirtyFiles, allFiles, 0.5)) {
            TwoPassCompiler.Result result = compiler.compile(allFiles);
            saveIncrementalState(result.units(), allFiles, sourceRoot, mvelSources, null, Set.of());
            return new IncrementalResult(result.units(), staleOutputClasses);
        }

        List<MvelCompilationUnit> units = compiler.compileIncremental(allFiles, dirtyFiles).units();

        // Detect stale outputs from recompiled files whose type names changed
        for (MvelCompilationUnit unit : units) {
            String    relativePath      = sourceRoot.relativize(unit.mvelFile()).toString();
            FileState previousFileState = previous.files().get(relativePath);
            if (previousFileState != null) {
                Set<String> newOutputNames = unit.outputClassNames();
                for (String oldName : previousFileState.outputClassNames()) {
                    if (!newOutputNames.contains(oldName)) {
                        staleOutputClasses.add(oldName);
                    }
                }
            }
        }

        // ABI propagation: check if dirty files' ABIs changed
        Map<Path, String> previousAbis = new java.util.HashMap<>();
        for (var entry : previous.files().entrySet()) {
            previousAbis.put(sourceRoot.resolve(entry.getKey()), entry.getValue().abiHash());
        }
        Map<Path, String> newAbis = new java.util.HashMap<>();
        for (MvelCompilationUnit unit : units) {
            newAbis.put(unit.mvelFile(), unit.abiHash());
        }
        Map<Path, Set<Path>> depGraph = buildMergedDepGraph(units, mvelSources, previous, sourceRoot);

        Set<Path> propagated = DirtySetComputer.propagate(dirtyFiles, previousAbis, newAbis, depGraph);
        Set<Path> newlyDirty = new java.util.HashSet<>(propagated);
        newlyDirty.removeAll(dirtyFiles);

        if (!newlyDirty.isEmpty()) {
            dirtyFiles.addAll(newlyDirty);
            units = compiler.compileIncremental(allFiles, dirtyFiles).units();
        }

        saveIncrementalState(units, allFiles, sourceRoot, mvelSources, previous, Set.of());
        return new IncrementalResult(units, staleOutputClasses);
    }

    private Set<Path> previousUnitsReferencingFqns(IncrementalState previous, FileState deletedState,
                                                   List<Path> allFiles, Path sourceRoot) {
        Set<String> deletedOutputs = deletedState.outputClassNames();
        Set<Path>   dependents     = new java.util.HashSet<>();
        for (var entry : previous.files().entrySet()) {
            if (entry.getValue().referencedFqns().stream().anyMatch(deletedOutputs::contains)) {
                Path filePath = sourceRoot.resolve(entry.getKey());
                if (allFiles.contains(filePath)) {
                    dependents.add(filePath);
                }
            }
        }
        return dependents;
    }

    private Map<Path, Set<Path>> buildMergedDepGraph(
            List<MvelCompilationUnit> dirtyUnits, MvelSourceTypeSolver mvelSources,
            IncrementalState previous, Path sourceRoot) {
        Map<Path, Set<Path>> graph = new java.util.HashMap<>();
        for (var entry : previous.files().entrySet()) {
            Path      filePath = sourceRoot.resolve(entry.getKey());
            Set<Path> deps     = new java.util.HashSet<>();
            for (String fqn : entry.getValue().referencedFqns()) {
                mvelSources.getFileForType(fqn).ifPresent(dep -> {
                    if (!dep.equals(filePath)) {deps.add(dep);}
                });
            }
            graph.put(filePath, deps);
        }
        Map<Path, Set<Path>> dirtyGraph = TwoPassCompiler.buildFileDependencyGraph(dirtyUnits, mvelSources);
        graph.putAll(dirtyGraph);
        return graph;
    }


    private void saveIncrementalState(List<MvelCompilationUnit> units, List<Path> allFiles,
                                      Path sourceRoot, MvelSourceTypeSolver mvelSources,
                                      IncrementalState previousState,
                                      Set<String> processorGeneratedOutputs) {
        try {
            Map<String, FileState> files = new java.util.HashMap<>();

            if (previousState != null) {
                Set<String> currentRelativePaths = new java.util.HashSet<>();
                for (Path f : allFiles) {
                    currentRelativePaths.add(sourceRoot.relativize(f).toString());
                }
                for (var entry : previousState.files().entrySet()) {
                    if (currentRelativePaths.contains(entry.getKey())) {
                        files.put(entry.getKey(), entry.getValue());
                    }
                }
            }

            for (MvelCompilationUnit unit : units) {
                String relativePath = sourceRoot.relativize(unit.mvelFile()).toString();
                long   lastModified = java.nio.file.Files.getLastModifiedTime(unit.mvelFile()).toMillis();
                String contentHash  = DirtySetComputer.sha256File(unit.mvelFile());
                Set<String> outputClassNames = unit.outputClassNames();
                files.put(relativePath, new FileState(relativePath, lastModified, contentHash,
                                                      unit.abiHash(), outputClassNames, unit.referencedMvelSourceTypes()));
            }
            IncrementalState state = new IncrementalState(IncrementalState.CURRENT_VERSION, files, processorGeneratedOutputs);
            IncrementalStateStore.save(incrementalCacheDir, state);
        } catch (java.io.IOException e) {
            // Best-effort: state save failure is non-fatal
        }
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
        private Path                                     incrementalCacheDir;
        private AnnotationProcessingConfig               annotationProcessingConfig;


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

        public Builder classFilter(org.mvel3.ClassFilter classFilter) {
            this.classFilter = classFilter;
            return this;
        }

        public Builder annotationProcessing(AnnotationProcessingConfig config) {
            this.annotationProcessingConfig = config;
            return this;
        }

        public Builder incrementalCacheDir(Path cacheDir) {
            this.incrementalCacheDir = cacheDir;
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
