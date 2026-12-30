package org.mvel3.compiler.backend;

import org.mvel3.compiler.MvelCompilationUnit;
import org.mvel3.compiler.MvelDiagnostic;
import org.mvel3.compiler.PositionTrackingPrinter;
import org.mvel3.compiler.ProjectCompilationResult;
import org.mvel3.compiler.SourcePositionMap;
import org.mvel3.javacompiler.CompilationProblem;
import org.mvel3.javacompiler.JavaCompilerSettings;
import org.mvel3.javacompiler.KieMemoryCompiler;
import org.mvel3.javacompiler.KieMemoryCompilerException;
import org.mvel3.parser.printer.PrintUtil;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.TypeDescriptor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class TranspileBackend {

    public Result compile(ProjectCompilationResult frontEnd) {
        return compile(frontEnd, getClass().getClassLoader());
    }

    public Result compile(ProjectCompilationResult frontEnd, ClassLoader classLoader) {
        List<MvelDiagnostic> diagnostics = new ArrayList<>(frontEnd.diagnostics());

        Set<String> schemaTypes = collectAllSchemaTypes(frontEnd);
        Map<String, String> companionSources = generateCompanions(
                frontEnd.metaModel(), schemaTypes);

        Map<String, SourcePositionMap> sourceMaps  = new LinkedHashMap<>();
        Map<String, String>            mvelSources = printMvelUnitsWithTracking(frontEnd, sourceMaps);

        Map<String, String> allSources = new LinkedHashMap<>();
        allSources.putAll(companionSources);
        allSources.putAll(mvelSources);

        Set<String> companionFqns = Set.copyOf(companionSources.keySet());

        if (allSources.isEmpty()) {
            return new Result(Map.of(), Set.of(), sourceMaps, diagnostics);
        }

        JavaCompilerSettings settings = new JavaCompilerSettings();
        if (frontEnd.aptRan()) {
            settings.addOption("-proc:none");
        }

        try {
            Map<String, byte[]> bytecode = KieMemoryCompiler.compileNoLoad(
                    allSources,
                    classLoader,
                    settings);

            injectSmaps(bytecode, sourceMaps);

            return new Result(bytecode, companionFqns, sourceMaps, diagnostics);
        } catch (KieMemoryCompilerException e) {
            return retryIndividually(allSources, companionFqns,
                    sourceMaps, diagnostics, classLoader, frontEnd.aptRan());
        } catch (Exception e) {
            return retryIndividually(allSources, companionFqns,
                    sourceMaps, diagnostics, classLoader, frontEnd.aptRan());
        }
    }


    private Result retryIndividually(Map<String, String> allSources,
                                     Set<String> companionFqns,
                                     Map<String, SourcePositionMap> sourceMaps,
                                     List<MvelDiagnostic> diagnostics,
                                     ClassLoader classLoader,
                                     boolean aptRan) {
        Map<String, byte[]> bytecode            = new LinkedHashMap<>();
        Set<String>         resultCompanionFqns = new LinkedHashSet<>();

        for (Map.Entry<String, String> entry : allSources.entrySet()) {
            String fqn = entry.getKey();
            try {
                JavaCompilerSettings retrySettings = new JavaCompilerSettings();
                if (aptRan) {
                    retrySettings.addOption("-proc:none");
                }
                Map<String, byte[]> single = KieMemoryCompiler.compileNoLoad(
                        Map.of(fqn, entry.getValue()),
                        classLoader,
                        retrySettings);
                bytecode.putAll(single);
                if (companionFqns.contains(fqn)) {
                    resultCompanionFqns.add(fqn);
                }
            } catch (KieMemoryCompilerException ex) {
                mapJavacDiagnostics(ex, sourceMaps, diagnostics);
            } catch (Exception ex) {
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.JAVAC,
                        fqn, 0, 0, "JAVAC_ERROR",
                        "Java compilation failed for " + fqn + ": " + ex.getMessage()));
            }
        }

        injectSmaps(bytecode, sourceMaps);
        return new Result(bytecode, Set.copyOf(resultCompanionFqns), sourceMaps, diagnostics);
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


    private void mapJavacDiagnostics(KieMemoryCompilerException e,
                                     Map<String, SourcePositionMap> sourceMaps,
                                     List<MvelDiagnostic> diagnostics) {
        CompilationProblem[] problems = e.getProblems();
        if (problems.length == 0) {
            diagnostics.add(new MvelDiagnostic(
                    MvelDiagnostic.Severity.ERROR,
                    MvelDiagnostic.Phase.JAVAC,
                    "", 0, 0, "JAVAC_ERROR",
                    "Java compilation failed: " + e.getMessage()));
            return;
        }

        for (CompilationProblem problem : problems) {
            String javaFile = problem.getFileName();
            String fqn      = javaFile.replace('/', '.').replaceFirst("\\.java$", "");

            SourcePositionMap sourceMap = sourceMaps.get(fqn);
            String            mvelFile  = sourceMap != null ? sourceMap.mvelFile() : javaFile;
            int               mvelLine  = sourceMap != null ? sourceMap.mapJavaLineToMvel(problem.getStartLine()) : problem.getStartLine();
            if (mvelLine < 0) {
                mvelLine = problem.getStartLine();
            }

            MvelDiagnostic.Severity severity = problem.isError()
                                               ? MvelDiagnostic.Severity.ERROR
                                               : MvelDiagnostic.Severity.WARNING;

            diagnostics.add(new MvelDiagnostic(
                    severity,
                    MvelDiagnostic.Phase.JAVAC,
                    mvelFile,
                    mvelLine,
                    problem.getStartColumn(),
                    "JAVAC_ERROR",
                    problem.getMessage()));
        }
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


    public record Result(Map<String, byte[]> bytecode, Set<String> companionFqns,
                         Map<String, SourcePositionMap> sourceMaps, List<MvelDiagnostic> diagnostics) {
        public boolean hasErrors() {
            return diagnostics.stream()
                              .anyMatch(d -> d.severity() == MvelDiagnostic.Severity.ERROR);
        }
    }
}
