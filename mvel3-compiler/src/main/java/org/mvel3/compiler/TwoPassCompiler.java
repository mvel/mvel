package org.mvel3.compiler;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import org.mvel3.MVELParseException;
import org.mvel3.compiler.typesolver.MvelSourceTypeSolver;
import org.mvel3.compiler.typesolver.MvelTypeSolver;
import org.mvel3.compiler.typesolver.SchemaTypeDeclaration;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Antlr4ParseStart;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.github.javaparser.ParserConfiguration.LanguageLevel.JAVA_17;
import static org.mvel3.parser.Providers.provider;

public class TwoPassCompiler {

    private final MvelTypeSolver typeSolver;
    private final MvelSourceTypeSolver mvelSources;

    public TwoPassCompiler(MvelTypeSolver typeSolver, MvelSourceTypeSolver mvelSources) {
        this.typeSolver = typeSolver;
        this.mvelSources = mvelSources;
    }

    public Result compile(List<Path> mvelFiles) {
        List<MvelDiagnostic> diagnostics = new ArrayList<>();
        Set<Path> failedFiles = new HashSet<>();
        Set<String> failedFqns = new HashSet<>();

        List<ParsedFile> parsed = pass1(mvelFiles, diagnostics, failedFiles, failedFqns);
        List<MvelCompilationUnit> units = pass2(parsed, diagnostics, failedFiles);
        flagDependenciesOnErroredFiles(units, failedFqns, failedFiles, diagnostics);
        return new Result(units, diagnostics);
    }

    public record Result(List<MvelCompilationUnit> units, List<MvelDiagnostic> diagnostics) {}

    public Result compileIncremental(List<Path> allFiles, Set<Path> dirtyFiles) {
        List<MvelDiagnostic> diagnostics = new ArrayList<>();
        Set<Path> failedFiles = new HashSet<>();
        Set<String> failedFqns = new HashSet<>();

        List<ParsedFile> allParsed = pass1(allFiles, diagnostics, failedFiles, failedFqns);

        List<ParsedFile> dirtyParsed = allParsed.stream()
                .filter(pf -> dirtyFiles.contains(pf.file()))
                .toList();

        List<MvelCompilationUnit> units = pass2(dirtyParsed, diagnostics, failedFiles);
        flagDependenciesOnErroredFiles(units, failedFqns, failedFiles, diagnostics);
        return new Result(units, diagnostics);
    }

    private List<ParsedFile> pass1(List<Path> mvelFiles, List<MvelDiagnostic> diagnostics,
                                   Set<Path> failedFiles, Set<String> failedFqns) {
        ParserConfiguration conf = new ParserConfiguration();
        conf.setLanguageLevel(JAVA_17);

        List<ParsedFile> results = new ArrayList<>();
        for (Path file : mvelFiles) {
            try {
                String source = Files.readString(file);
                Antlr4MvelParser parser = new Antlr4MvelParser(conf);
                ParseResult<CompilationUnit> result = parser.parse(
                        Antlr4ParseStart.COMPILATION_UNIT, provider(source));

                if (result.isSuccessful() && result.getResult().isPresent()) {
                    CompilationUnit cu = result.getResult().get();
                    String packageName = cu.getPackageDeclaration()
                            .map(pd -> pd.getNameAsString())
                            .orElse("");

                    for (TypeDeclaration<?> td : cu.getTypes()) {
                        String fqn = packageName.isEmpty()
                                ? td.getNameAsString()
                                : packageName + "." + td.getNameAsString();
                        if (td instanceof ClassOrInterfaceDeclaration classDecl) {
                            mvelSources.registerSignature(fqn, classDecl);
                        } else if (td instanceof com.github.javaparser.ast.body.EnumDeclaration enumDecl) {
                            mvelSources.registerSignature(fqn, enumDecl);
                        } else if (td instanceof com.github.javaparser.ast.body.RecordDeclaration recordDecl) {
                            mvelSources.registerSignature(fqn, recordDecl);
                        }
                        mvelSources.registerFileMapping(fqn, file);
                    }
                    String abiHash = AbiSnapshot.computeFileAbi(cu);
                    results.add(new ParsedFile(file, source, cu, packageName, abiHash));
                } else {
                    failedFiles.add(file);
                    failedFqns.add(deriveSimpleName(file));
                    diagnostics.add(new MvelDiagnostic(
                            MvelDiagnostic.Severity.ERROR,
                            MvelDiagnostic.Phase.PARSE,
                            file.toString(), 0, 0, "PARSE_ERROR",
                            "Failed to parse: " + file));
                }
            } catch (MVELParseException e) {
                failedFiles.add(file);
                failedFqns.add(deriveSimpleName(file));
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.PARSE,
                        file.toString(),
                        e.getLine(), e.getColumn(), "PARSE_ERROR",
                        e.getMessage()));
            } catch (IOException e) {
                failedFiles.add(file);
                failedFqns.add(deriveSimpleName(file));
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.PARSE,
                        file.toString(), 0, 0, "IO_ERROR",
                        "Failed to read file: " + e.getMessage()));
            }
        }
        return results;
    }

    private List<MvelCompilationUnit> pass2(List<ParsedFile> parsedFiles,
                                            List<MvelDiagnostic> diagnostics,
                                            Set<Path> failedFiles) {
        ParserConfiguration conf = new ParserConfiguration();
        conf.setLanguageLevel(JAVA_17);
        conf.setSymbolResolver(new JavaSymbolSolver(typeSolver));

        String failedFileNames = failedFiles.stream()
                .map(f -> f.getFileName().toString())
                .collect(java.util.stream.Collectors.joining(", "));

        List<MvelCompilationUnit> units = new ArrayList<>();
        for (ParsedFile pf : parsedFiles) {
            try {
                Antlr4MvelParser parser = new Antlr4MvelParser(conf);
                ParseResult<CompilationUnit> result = parser.parse(
                        Antlr4ParseStart.COMPILATION_UNIT, provider(pf.source));

                if (result.isSuccessful() && result.getResult().isPresent()) {
                    CompilationUnit cu = result.getResult().get();
                    Set<String> referencedSchemaTypes = collectReferencedSchemaTypes(cu);
                    Set<String> referencedMvelSourceTypes = collectReferencedMvelSourceTypes(cu);
                    units.add(new MvelCompilationUnit(pf.file, pf.packageName, cu, referencedSchemaTypes, referencedMvelSourceTypes, pf.abiHash));
                }
            } catch (MVELParseException e) {
                String errorCode = failedFiles.isEmpty() ? "ANALYSIS_ERROR" : "DEPENDS_ON_ERRORED_FILE";
                String message = failedFiles.isEmpty()
                        ? e.getMessage()
                        : e.getMessage() + " — the following files had parse errors: " + failedFileNames;
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.SEMANTIC_ANALYSIS,
                        pf.file.toString(),
                        e.getLine(), e.getColumn(), errorCode,
                        message));
            } catch (Exception e) {
                String errorCode = failedFiles.isEmpty() ? "ANALYSIS_ERROR" : "DEPENDS_ON_ERRORED_FILE";
                String message = failedFiles.isEmpty()
                        ? e.getMessage()
                        : e.getMessage() + " — the following files had parse errors: " + failedFileNames;
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.SEMANTIC_ANALYSIS,
                        pf.file.toString(), 0, 0, errorCode,
                        message));
            }
        }
        return units;
    }

    private Set<String> collectReferencedSchemaTypes(CompilationUnit cu) {
        Set<String> referenced = new HashSet<>();
        cu.findAll(com.github.javaparser.ast.type.ClassOrInterfaceType.class).forEach(type -> {
            String name = type.getNameWithScope();
            if (typeSolver.hasType(name)) {
                try {
                    var ref = typeSolver.tryToSolveType(name);
                    if (ref.isSolved() && ref.getCorrespondingDeclaration()
                            instanceof SchemaTypeDeclaration) {
                        referenced.add(name);
                    }
                } catch (Exception ignored) {
                }
            }
        });
        return referenced;
    }

    private Set<String> collectReferencedMvelSourceTypes(CompilationUnit cu) {
        Set<String> referenced = new HashSet<>();
        String packageName = cu.getPackageDeclaration()
                               .map(pd -> pd.getNameAsString())
                               .orElse("");

        cu.findAll(com.github.javaparser.ast.type.ClassOrInterfaceType.class).forEach(type -> {
            String name     = type.getNameWithScope();
            String resolved = resolveToMvelSourceFqn(name, packageName, cu);
            if (resolved != null) {
                referenced.add(resolved);
            }
        });
        return referenced;
    }

    private String resolveToMvelSourceFqn(String name, String packageName, CompilationUnit cu) {
        if (mvelSources.tryToSolveType(name).isSolved()) {
            return name;
        }
        if (!name.contains(".")) {
            if (!packageName.isEmpty()) {
                String fqn = packageName + "." + name;
                if (mvelSources.tryToSolveType(fqn).isSolved()) {
                    return fqn;
                }
            }
            for (var imp : cu.getImports()) {
                if (imp.isAsterisk()) {
                    String fqn = imp.getNameAsString() + "." + name;
                    if (mvelSources.tryToSolveType(fqn).isSolved()) {
                        return fqn;
                    }
                } else if (imp.getNameAsString().endsWith("." + name)) {
                    String fqn = imp.getNameAsString();
                    if (mvelSources.tryToSolveType(fqn).isSolved()) {
                        return fqn;
                    }
                }
            }
        }
        return null;
    }

    public static Map<Path, Set<Path>> buildFileDependencyGraph(
            List<MvelCompilationUnit> units, MvelSourceTypeSolver mvelSources) {
        Map<Path, Set<Path>> graph = new HashMap<>();
        for (MvelCompilationUnit unit : units) {
            Set<Path> deps = new HashSet<>();
            for (String fqn : unit.referencedMvelSourceTypes()) {
                mvelSources.getFileForType(fqn).ifPresent(depFile -> {
                    if (!depFile.equals(unit.mvelFile())) {
                        deps.add(depFile);
                    }
                });
            }
            graph.put(unit.mvelFile(), deps);
        }
        return graph;
    }

    private static String deriveSimpleName(Path file) {
        String name = file.getFileName().toString();
        if (name.endsWith(".mvel")) {
            return name.substring(0, name.length() - 5);
        }
        return name;
    }

    private void flagDependenciesOnErroredFiles(List<MvelCompilationUnit> units,
                                                Set<String> failedFqns,
                                                Set<Path> failedFiles,
                                                List<MvelDiagnostic> diagnostics) {
        if (failedFqns.isEmpty()) {return;}

        String failedFileNames = failedFiles.stream()
                                            .map(f -> f.getFileName().toString())
                                            .collect(java.util.stream.Collectors.joining(", "));

        java.util.Iterator<MvelCompilationUnit> it = units.iterator();
        while (it.hasNext()) {
            MvelCompilationUnit unit                  = it.next();
            Set<String>         referencedSimpleNames = new HashSet<>();
            unit.ast().findAll(com.github.javaparser.ast.type.ClassOrInterfaceType.class)
                .forEach(type -> referencedSimpleNames.add(type.getNameAsString()));

            for (String failedName : failedFqns) {
                if (referencedSimpleNames.contains(failedName)) {
                    diagnostics.add(new MvelDiagnostic(
                            MvelDiagnostic.Severity.ERROR,
                            MvelDiagnostic.Phase.SEMANTIC_ANALYSIS,
                            unit.mvelFile().toString(), 0, 0,
                            "DEPENDS_ON_ERRORED_FILE",
                            "Type '" + failedName + "' is unavailable — "
                            + failedFileNames + " had parse errors"));
                    it.remove();
                    break;
                }
            }
        }
    }

    private record ParsedFile(Path file, String source, CompilationUnit ast, String packageName, String abiHash) {}
}
