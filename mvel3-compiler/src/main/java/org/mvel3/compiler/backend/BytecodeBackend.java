package org.mvel3.compiler.backend;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import org.mvel3.bytecode.BytecodeCompiler;
import org.mvel3.bytecode.ClassHierarchy;
import org.mvel3.bytecode.DirectBytecode;
import org.mvel3.bytecode.IrBuilder;
import org.mvel3.bytecode.IrEmitter;
import org.mvel3.bytecode.UnsupportedConstructException;
import org.mvel3.bytecode.ir.Ir;
import org.mvel3.compiler.MvelCompilationUnit;
import org.mvel3.compiler.MvelDiagnostic;
import org.mvel3.compiler.ProjectCompilationResult;
import org.mvel3.parser.printer.PrintUtil;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.TypeDescriptor;
import org.objectweb.asm.Opcodes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BytecodeBackend {

    public Result compile(ProjectCompilationResult frontEnd) {
        return compile(frontEnd, getClass().getClassLoader());
    }

    public Result compile(ProjectCompilationResult frontEnd, ClassLoader classLoader) {
        List<MvelDiagnostic> diagnostics = new ArrayList<>(frontEnd.diagnostics());
        ClassHierarchy hierarchy = new ClassHierarchy(classLoader);

        if (frontEnd.units().isEmpty()) {
            return new Result(Map.of(), Set.of(), diagnostics,
                    new DirectBytecode.Statistics(0, 0, 0, 0, Map.of()));
        }

        // Phase 1: Register all unit signatures in ClassHierarchy
        for (MvelCompilationUnit unit : frontEnd.units()) {
            registerUnit(unit, hierarchy);
        }

        // Generate and register companion classes
        Set<String> schemaTypes = collectAllSchemaTypes(frontEnd);
        Map<String, CompilationUnit> companionAsts = generateCompanionAsts(frontEnd.metaModel(), schemaTypes);
        for (var entry : companionAsts.entrySet()) {
            registerCompanionUnit(entry.getKey(), entry.getValue(), hierarchy);
        }

        // Phase 2: Build IR per unit
        JavaSymbolSolver solver = new JavaSymbolSolver(frontEnd.typeSolver());
        Map<String, List<Ir.ClassDef>> directIr = new LinkedHashMap<>();
        List<MvelCompilationUnit> fallbackUnits = new ArrayList<>();
        int directCount = 0;
        int fallbackCount = 0;

        for (MvelCompilationUnit unit : frontEnd.units()) {
            solver.inject(unit.ast());
            String sourceFile = unit.mvelFile().getFileName().toString();
            String fqn = unitFqn(unit);
            try {
                CompilationUnit solvable = BytecodeCompiler.solvable(unit.ast());
                normalizeMvelNodes(solvable);
                solver.inject(solvable);
                List<Ir.ClassDef> classes = new IrBuilder(hierarchy, sourceFile).build(solvable);
                directIr.put(fqn, classes);
                directCount++;
            } catch (UnsupportedConstructException e) {
                fallbackUnits.add(unit);
                fallbackCount++;
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.INFO,
                        MvelDiagnostic.Phase.BYTECODE,
                        sourceFile, 0, 0, "BYTECODE_FALLBACK",
                        "Falling back to javac for " + fqn + ": " + e.getMessage()));
            }
        }

        // Phase 3: Emit
        Map<String, byte[]> allBytecode = new LinkedHashMap<>();
        IrEmitter emitter = new IrEmitter(hierarchy);
        for (var entry : directIr.entrySet()) {
            for (Ir.ClassDef c : entry.getValue()) {
                allBytecode.put(c.name.replace('/', '.'), emitter.emit(c, entry.getValue()));
            }
        }

        // Emit companion classes
        Map<String, List<Ir.ClassDef>> companionIr = new LinkedHashMap<>();
        Set<String> companionFqns = new LinkedHashSet<>();
        for (var entry : companionAsts.entrySet()) {
            String fqn = entry.getKey();
            companionFqns.add(fqn);
            try {
                CompilationUnit solvable = BytecodeCompiler.solvable(entry.getValue());
                List<Ir.ClassDef> classes = new IrBuilder(hierarchy, fqn.replace('.', '/') + ".java")
                        .build(solvable);
                companionIr.put(fqn, classes);
            } catch (UnsupportedConstructException e) {
                // Companion fallback: generate source and compile via javac
                String source = PrintUtil.printNode(entry.getValue());
                try {
                    Map<String, byte[]> javacResult = org.mvel3.javacompiler.KieMemoryCompiler.compileNoLoad(
                            Map.of(fqn, source), classLoader, new org.mvel3.javacompiler.JavaCompilerSettings());
                    allBytecode.putAll(javacResult);
                } catch (Exception javacE) {
                    diagnostics.add(new MvelDiagnostic(
                            MvelDiagnostic.Severity.ERROR,
                            MvelDiagnostic.Phase.JAVAC,
                            "", 0, 0, "COMPANION_ERROR",
                            "Companion compilation failed for " + fqn + ": " + javacE.getMessage()));
                }
            }
        }
        for (var entry : companionIr.entrySet()) {
            for (Ir.ClassDef c : entry.getValue()) {
                allBytecode.put(c.name.replace('/', '.'), emitter.emit(c, entry.getValue()));
            }
        }

        // Fallback: compile failed units via TranspileBackend
        if (!fallbackUnits.isEmpty()) {
            TranspileBackend transpile = new TranspileBackend();
            ProjectCompilationResult fallbackFrontEnd = new ProjectCompilationResult(
                    fallbackUnits, frontEnd.metaModel(), frontEnd.typeSolver(),
                    List.of(), frontEnd.mode(), frontEnd.classFilter(), frontEnd.fileDependencyGraph());
            TranspileBackend.Result fallbackResult = transpile.compile(fallbackFrontEnd, classLoader);
            for (var entry : fallbackResult.bytecode().entrySet()) {
                if (!allBytecode.containsKey(entry.getKey())) {
                    allBytecode.put(entry.getKey(), entry.getValue());
                }
            }
            diagnostics.addAll(fallbackResult.diagnostics());
            companionFqns.addAll(fallbackResult.companionFqns());
        }

        DirectBytecode.Statistics stats = new DirectBytecode.Statistics(
                directCount, fallbackCount, 0, 0, Map.of());

        return new Result(allBytecode, Set.copyOf(companionFqns), diagnostics, stats);
    }

    private void registerUnit(MvelCompilationUnit unit, ClassHierarchy hierarchy) {
        CompilationUnit ast       = unit.ast();
        String          pkg       = unit.packageName();
        String          pkgPrefix = pkg.isEmpty() ? "" : pkg.replace('.', '/') + "/";
        for (TypeDeclaration<?> type : ast.getTypes()) {
            String       internalName = pkgPrefix + type.getNameAsString();
            int          access       = 0;
            String       superName    = "java/lang/Object";
            List<String> interfaces   = new ArrayList<>();

            if (type instanceof ClassOrInterfaceDeclaration cid) {
                if (cid.isInterface()) {
                    access = Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
                    for (ClassOrInterfaceType ext : cid.getExtendedTypes()) {
                        interfaces.add(qualifyInternalName(ext, pkgPrefix));
                    }
                } else {
                    access = Opcodes.ACC_SUPER;
                    if (!cid.getExtendedTypes().isEmpty()) {
                        superName = qualifyInternalName(cid.getExtendedTypes(0), pkgPrefix);
                    }
                    for (ClassOrInterfaceType impl : cid.getImplementedTypes()) {
                        interfaces.add(qualifyInternalName(impl, pkgPrefix));
                    }
                }
            } else if (type instanceof EnumDeclaration ed) {
                access    = Opcodes.ACC_ENUM | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER;
                superName = "java/lang/Enum";
                for (ClassOrInterfaceType impl : ed.getImplementedTypes()) {
                    interfaces.add(qualifyInternalName(impl, pkgPrefix));
                }
            } else if (type instanceof RecordDeclaration rd) {
                access    = Opcodes.ACC_RECORD | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER;
                superName = "java/lang/Record";
                for (ClassOrInterfaceType impl : rd.getImplementedTypes()) {
                    interfaces.add(qualifyInternalName(impl, pkgPrefix));
                }
            }

            hierarchy.registerUnit(internalName,
                                   new ClassHierarchy.ClassInfo(access, superName, interfaces, null));
        }
    }

    private void registerCompanionUnit(String fqn, CompilationUnit ast, ClassHierarchy hierarchy) {
        String internalName = fqn.replace('.', '/');
        String pkgPrefix = fqn.contains(".") ? fqn.substring(0, fqn.lastIndexOf('.')).replace('.', '/') + "/" : "";
        for (TypeDeclaration<?> type : ast.getTypes()) {
            int access = Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
            List<String> interfaces = new ArrayList<>();
            if (type instanceof ClassOrInterfaceDeclaration cid) {
                for (ClassOrInterfaceType ext : cid.getExtendedTypes()) {
                    interfaces.add(qualifyInternalName(ext, pkgPrefix));
                }
            }
            hierarchy.registerUnit(internalName,
                    new ClassHierarchy.ClassInfo(access, "java/lang/Object", interfaces, null));
        }
    }

    private String qualifyInternalName(ClassOrInterfaceType type, String pkgPrefix) {
        if (type.getScope().isPresent()) {
            return qualifyInternalName(type.getScope().get(), pkgPrefix) + "/" + type.getNameAsString();
        }
        String simple = type.getNameAsString();
        if (simple.contains(".")) {
            return simple.replace('.', '/');
        }
        return pkgPrefix + simple;
    }

    private void normalizeMvelNodes(CompilationUnit cu) {
        for (DrlNameExpr drl : cu.findAll(DrlNameExpr.class)) {
            NameExpr replacement = new NameExpr(drl.getName().clone());
            drl.getRange().ifPresent(replacement::setRange);
            drl.getTokenRange().ifPresent(replacement::setTokenRange);
            drl.replace(replacement);
        }
    }

    private String unitFqn(MvelCompilationUnit unit) {
        String className = unit.ast().getTypes().stream()
                .findFirst()
                .map(TypeDeclaration::getNameAsString)
                .orElse(unit.mvelFile().getFileName().toString().replace(".mvel", ""));
        return unit.packageName().isEmpty() ? className : unit.packageName() + "." + className;
    }

    private Set<String> collectAllSchemaTypes(ProjectCompilationResult frontEnd) {
        Set<String> types = new LinkedHashSet<>();
        for (MvelCompilationUnit unit : frontEnd.units()) {
            types.addAll(unit.referencedSchemaTypes());
        }
        return types;
    }

    private Map<String, CompilationUnit> generateCompanionAsts(MetaModel metaModel,
                                                                Set<String> schemaTypes) {
        CompanionGenerator gen = new CompanionGenerator();
        Map<String, CompilationUnit> asts = new LinkedHashMap<>();
        for (String typeName : schemaTypes) {
            TypeDescriptor td = metaModel.getType(typeName);
            if (td != null) {
                asts.put(typeName, gen.generate(td));
            }
        }
        return asts;
    }

    public record Result(
            Map<String, byte[]> bytecode,
            Set<String> companionFqns,
            List<MvelDiagnostic> diagnostics,
            DirectBytecode.Statistics stats
    ) {
        public boolean hasErrors() {
            return diagnostics.stream()
                    .anyMatch(d -> d.severity() == MvelDiagnostic.Severity.ERROR);
        }
    }
}
