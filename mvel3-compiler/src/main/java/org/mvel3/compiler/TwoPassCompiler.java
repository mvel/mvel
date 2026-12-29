package org.mvel3.compiler;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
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

    public List<MvelCompilationUnit> compile(List<Path> mvelFiles) {
        List<MvelDiagnostic> diagnostics = new ArrayList<>();

        List<ParsedFile> parsed = pass1(mvelFiles, diagnostics);
        return pass2(parsed, diagnostics);
    }

    private List<ParsedFile> pass1(List<Path> mvelFiles, List<MvelDiagnostic> diagnostics) {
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
                    }
                    results.add(new ParsedFile(file, source, cu, packageName));
                } else {
                    diagnostics.add(new MvelDiagnostic(
                            MvelDiagnostic.Severity.ERROR,
                            MvelDiagnostic.Phase.PARSE,
                            file.toString(), 0, 0, "PARSE_ERROR",
                            "Failed to parse: " + file));
                }
            } catch (MVELParseException e) {
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.PARSE,
                        file.toString(),
                        e.getLine(), e.getColumn(), "PARSE_ERROR",
                        e.getMessage()));
            } catch (IOException e) {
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
                                            List<MvelDiagnostic> diagnostics) {
        ParserConfiguration conf = new ParserConfiguration();
        conf.setLanguageLevel(JAVA_17);
        conf.setSymbolResolver(new JavaSymbolSolver(typeSolver));

        List<MvelCompilationUnit> units = new ArrayList<>();
        for (ParsedFile pf : parsedFiles) {
            try {
                Antlr4MvelParser parser = new Antlr4MvelParser(conf);
                ParseResult<CompilationUnit> result = parser.parse(
                        Antlr4ParseStart.COMPILATION_UNIT, provider(pf.source));

                if (result.isSuccessful() && result.getResult().isPresent()) {
                    CompilationUnit cu = result.getResult().get();
                    Set<String> referencedTypes = collectReferencedSchemaTypes(cu);
                    units.add(new MvelCompilationUnit(pf.file, pf.packageName, cu, referencedTypes));
                }
            } catch (MVELParseException e) {
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.SEMANTIC_ANALYSIS,
                        pf.file.toString(),
                        e.getLine(), e.getColumn(), "ANALYSIS_ERROR",
                        e.getMessage()));
            }
        }
        return units;
    }

    private Set<String> collectReferencedSchemaTypes(CompilationUnit cu) {
        Set<String> referenced = new HashSet<>();
        cu.findAll(com.github.javaparser.ast.type.ClassOrInterfaceType.class).forEach(type ->
                resolveSchemaType(cu, type.getNameWithScope()).ifPresent(referenced::add));
        return referenced;
    }

    /**
     * Returns the fully qualified name of the schema type that {@code name} refers to in {@code cu}.
     * As in Java, a single-type import wins over the unit's own package, which wins over
     * on-demand imports.
     */
    private Optional<String> resolveSchemaType(CompilationUnit cu, String name) {
        if (name.contains(".")) {
            return Optional.of(name).filter(this::isSchemaType);
        }
        Optional<String> singleImport = cu.getImports().stream()
                .filter(i -> !i.isStatic() && !i.isAsterisk())
                .map(ImportDeclaration::getNameAsString)
                .filter(imported -> imported.equals(name) || imported.endsWith("." + name))
                .findFirst();
        if (singleImport.isPresent()) {
            return singleImport.filter(this::isSchemaType);
        }
        String samePackage = cu.getPackageDeclaration()
                .map(pd -> pd.getNameAsString() + "." + name)
                .orElse(name);
        if (isSchemaType(samePackage)) {
            return Optional.of(samePackage);
        }
        return cu.getImports().stream()
                .filter(i -> !i.isStatic() && i.isAsterisk())
                .map(i -> i.getNameAsString() + "." + name)
                .filter(this::isSchemaType)
                .findFirst();
    }

    private boolean isSchemaType(String fqn) {
        if (!typeSolver.hasType(fqn)) {
            return false;
        }
        try {
            var ref = typeSolver.tryToSolveType(fqn);
            return ref.isSolved() && ref.getCorrespondingDeclaration() instanceof SchemaTypeDeclaration;
        } catch (Exception ignored) {
            return false;
        }
    }

    private record ParsedFile(Path file, String source, CompilationUnit ast, String packageName) {}
}
