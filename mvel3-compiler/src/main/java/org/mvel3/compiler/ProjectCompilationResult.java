package org.mvel3.compiler;

import org.mvel3.compiler.typesolver.MvelTypeSolver;
import org.mvel3.trait.MetaModel;

import java.util.List;

public record ProjectCompilationResult(
        List<MvelCompilationUnit> units,
        MetaModel metaModel,
        MvelTypeSolver typeSolver,
        List<MvelDiagnostic> diagnostics,
        org.mvel3.Mode mode,
        org.mvel3.ClassFilter classFilter
) {
    public boolean hasErrors() {
        return diagnostics.stream()
                .anyMatch(d -> d.severity() == MvelDiagnostic.Severity.ERROR);
    }
}
