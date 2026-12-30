package org.mvel3.compiler;

import org.mvel3.compiler.typesolver.MvelTypeSolver;
import org.mvel3.trait.MetaModel;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record ProjectCompilationResult(
        List<MvelCompilationUnit> units,
        MetaModel metaModel,
        MvelTypeSolver typeSolver,
        List<MvelDiagnostic> diagnostics,
        org.mvel3.Mode mode,
        org.mvel3.ClassFilter classFilter,
        Map<Path, Set<Path>> fileDependencyGraph,
        Set<String> staleOutputClasses,
        Set<String> aptGeneratedFqns,
        Map<String, byte[]> aptGeneratedResources,
        boolean aptRan
) {
    public ProjectCompilationResult(
            List<MvelCompilationUnit> units,
            MetaModel metaModel,
            MvelTypeSolver typeSolver,
            List<MvelDiagnostic> diagnostics,
            org.mvel3.Mode mode,
            org.mvel3.ClassFilter classFilter,
            Map<Path, Set<Path>> fileDependencyGraph) {
        this(units, metaModel, typeSolver, diagnostics, mode, classFilter, fileDependencyGraph, Set.of(), Set.of(), Map.of(), false);
    }

    public ProjectCompilationResult(
            List<MvelCompilationUnit> units,
            MetaModel metaModel,
            MvelTypeSolver typeSolver,
            List<MvelDiagnostic> diagnostics,
            org.mvel3.Mode mode,
            org.mvel3.ClassFilter classFilter,
            Map<Path, Set<Path>> fileDependencyGraph,
            Set<String> staleOutputClasses) {
        this(units, metaModel, typeSolver, diagnostics, mode, classFilter, fileDependencyGraph, staleOutputClasses, Set.of(), Map.of(), false);
    }

    public boolean hasErrors() {
        return diagnostics.stream()
                          .anyMatch(d -> d.severity() == MvelDiagnostic.Severity.ERROR);
    }
}
