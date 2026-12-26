package org.mvel3.compiler.backend;

import org.mvel3.compiler.MvelCompilationUnit;
import org.mvel3.compiler.MvelDiagnostic;
import org.mvel3.compiler.PositionTrackingPrinter;
import org.mvel3.compiler.ProjectCompilationResult;
import org.mvel3.compiler.SourcePositionMap;
import org.mvel3.javacompiler.JavaCompilerSettings;
import org.mvel3.javacompiler.KieMemoryCompiler;
import org.mvel3.trait.MetaModel;
import org.mvel3.parser.printer.PrintUtil;
import org.mvel3.trait.TypeDescriptor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class TranspileBackend {

    public Result compile(ProjectCompilationResult frontEnd) {
        List<MvelDiagnostic> diagnostics = new ArrayList<>(frontEnd.diagnostics());

        Set<String> schemaTypes = collectAllSchemaTypes(frontEnd);
        Map<String, String> companionSources = generateCompanions(
                frontEnd.metaModel(), schemaTypes);

        Map<String, SourcePositionMap> sourceMaps  = new LinkedHashMap<>();
        Map<String, String>            mvelSources = printMvelUnitsWithTracking(frontEnd, sourceMaps);

        Map<String, String> allSources = new LinkedHashMap<>();
        allSources.putAll(companionSources);
        allSources.putAll(mvelSources);

        if (allSources.isEmpty()) {
            return new Result(Map.of(), sourceMaps, diagnostics);
        }

        try {
            Map<String, byte[]> bytecode = KieMemoryCompiler.compileNoLoad(
                    allSources,
                    getClass().getClassLoader(),
                    new JavaCompilerSettings());

            injectSmaps(bytecode, sourceMaps);
            linkCompanionClasses(frontEnd.metaModel(), companionSources.keySet(), bytecode);

            return new Result(bytecode, sourceMaps, diagnostics);
        } catch (Exception e) {
            diagnostics.add(new MvelDiagnostic(
                    MvelDiagnostic.Severity.ERROR,
                    MvelDiagnostic.Phase.CODEGEN,
                    "", 0, 0, "JAVAC_ERROR",
                    "Java compilation failed: " + e.getMessage()));
            return new Result(Map.of(), sourceMaps, diagnostics);
        }
    }

    private Set<String> collectAllSchemaTypes(ProjectCompilationResult frontEnd) {
        Set<String> types = new LinkedHashSet<>();
        for (MvelCompilationUnit unit : frontEnd.units()) {
            types.addAll(unit.referencedSchemaTypes());
        }
        return types;
    }

    private Map<String, String> generateCompanions(MetaModel metaModel,
                                                   Set<String> schemaTypes) {
        CompanionGenerator gen = new CompanionGenerator();
        Map<String, String> sources = new LinkedHashMap<>();
        for (String typeName : schemaTypes) {
            TypeDescriptor td = metaModel.getType(typeName);
            if (td != null) {
                sources.put(typeName, PrintUtil.printNode(gen.generate(td)));
            }
        }
        return sources;
    }

    private Map<String, String> printMvelUnitsWithTracking(ProjectCompilationResult frontEnd,
                                                              Map<String, SourcePositionMap> sourceMaps) {
        PositionTrackingPrinter printer = new PositionTrackingPrinter();
        Map<String, String>     sources = new LinkedHashMap<>();
        for (MvelCompilationUnit unit : frontEnd.units()) {
            String fqn = unit.packageName().isEmpty()
                         ? extractClassName(unit)
                         : unit.packageName() + "." + extractClassName(unit);
            PositionTrackingPrinter.Result printResult = printer.print(
                    unit.ast(), unit.mvelFile().toString());
            sources.put(fqn, printResult.javaSource());
            sourceMaps.put(fqn, printResult.sourceMap());
        }
        return sources;
    }

    private String extractClassName(MvelCompilationUnit unit) {
        return unit.ast().getTypes().stream()
                .findFirst()
                .map(td -> td.getNameAsString())
                .orElse(unit.mvelFile().getFileName().toString().replace(".mvel", ""));
    }

    private void linkCompanionClasses(MetaModel metaModel, Set<String> companionFqns,
                                      Map<String, byte[]> bytecode) {
        // Companion classes will be linked after ClassManager.defineNamedClasses()
        // loads them — the caller handles that step since ClassManager is owned
        // by the compilation context, not the backend
    }

    private void injectSmaps(Map<String, byte[]> bytecode,
                             Map<String, SourcePositionMap> sourceMaps) {
        SmapGenerator smapGen  = new SmapGenerator();
        SmapInjector  injector = new SmapInjector();
        for (Map.Entry<String, SourcePositionMap> entry : sourceMaps.entrySet()) {
            String fqn        = entry.getKey();
            byte[] classBytes = bytecode.get(fqn);
            if (classBytes != null) {
                String smap = smapGen.generate(entry.getValue(), fqn);
                bytecode.put(fqn, injector.inject(classBytes, smap));
            }
        }
    }


    public record Result(Map<String, byte[]> bytecode, Map<String, SourcePositionMap> sourceMaps, List<MvelDiagnostic> diagnostics) {
        public boolean hasErrors() {
            return diagnostics.stream()
                    .anyMatch(d -> d.severity() == MvelDiagnostic.Severity.ERROR);
        }
    }
}
