package org.mvel3.compiler.typesolver;

import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import com.github.javaparser.symbolsolver.javaparsermodel.declarations.JavaParserClassDeclaration;
import com.github.javaparser.symbolsolver.javaparsermodel.declarations.JavaParserEnumDeclaration;
import com.github.javaparser.symbolsolver.javaparsermodel.declarations.JavaParserInterfaceDeclaration;
import com.github.javaparser.symbolsolver.javaparsermodel.declarations.JavaParserRecordDeclaration;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class MvelSourceTypeSolver implements TypeSolver {

    private final ConcurrentHashMap<String, TypeDeclaration<?>> signatures =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Path>               fileMappings = new ConcurrentHashMap<>();

    private TypeSolver parent;

    public void registerSignature(String fqn, ClassOrInterfaceDeclaration declaration) {
        signatures.put(fqn, declaration);
    }

    public void registerSignature(String fqn, EnumDeclaration declaration) {
        signatures.put(fqn, declaration);
    }

    public void registerSignature(String fqn, RecordDeclaration declaration) {
        signatures.put(fqn, declaration);
    }

    public void registerFileMapping(String fqn, Path sourceFile) {
        fileMappings.put(fqn, sourceFile);
    }

    public Optional<Path> getFileForType(String fqn) {
        return Optional.ofNullable(fileMappings.get(fqn));
    }


    @Override
    public TypeSolver getParent() {
        return parent;
    }

    @Override
    public void setParent(TypeSolver parent) {
        this.parent = parent;
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveType(String name) {
        TypeDeclaration<?> decl = signatures.get(name);
        if (decl == null) {
            return SymbolReference.unsolved();
        }
        if (decl.findCompilationUnit().isPresent()) {
            TypeSolver solver = parent != null ? parent : this;
            if (decl instanceof EnumDeclaration ed) {
                return SymbolReference.solved(new JavaParserEnumDeclaration(ed, solver));
            }
            if (decl instanceof ClassOrInterfaceDeclaration cid) {
                ResolvedReferenceTypeDeclaration resolved = cid.isInterface()
                        ? new JavaParserInterfaceDeclaration(cid, solver)
                        : new JavaParserClassDeclaration(cid, solver);
                return SymbolReference.solved(resolved);
            }
            if (decl instanceof RecordDeclaration rd) {
                return SymbolReference.solved(new JavaParserRecordDeclaration(rd, solver));
            }
        }
        if (decl instanceof ClassOrInterfaceDeclaration cid) {
            return SymbolReference.solved(new MvelSourceTypeDeclaration(name, cid));
        }
        return SymbolReference.unsolved();
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveTypeInModule(
            String qualifiedModuleName, String simpleTypeName) {
        return SymbolReference.unsolved();
    }
}
