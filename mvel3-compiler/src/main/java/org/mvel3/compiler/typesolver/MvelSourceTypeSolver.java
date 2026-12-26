package org.mvel3.compiler.typesolver;

import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;

import java.util.concurrent.ConcurrentHashMap;

public class MvelSourceTypeSolver implements TypeSolver {

    private final ConcurrentHashMap<String, ClassOrInterfaceDeclaration> signatures =
            new ConcurrentHashMap<>();
    private TypeSolver parent;

    public void registerSignature(String fqn, ClassOrInterfaceDeclaration declaration) {
        signatures.put(fqn, declaration);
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
        ClassOrInterfaceDeclaration decl = signatures.get(name);
        if (decl == null) {
            return SymbolReference.unsolved();
        }
        return SymbolReference.solved(new MvelSourceTypeDeclaration(name, decl));
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveTypeInModule(
            String qualifiedModuleName, String simpleTypeName) {
        return SymbolReference.unsolved();
    }
}
