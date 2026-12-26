package org.mvel3.compiler.typesolver;

import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.TypeDescriptor;

public class MetaModelTypeSolver implements TypeSolver {

    private final MetaModel metaModel;
    private TypeSolver parent;

    public MetaModelTypeSolver(MetaModel metaModel) {
        this.metaModel = metaModel;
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
        TypeDescriptor td = metaModel.getType(name);
        if (td == null) {
            return SymbolReference.unsolved();
        }
        return SymbolReference.solved(new SchemaTypeDeclaration(td, metaModel, this));
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveTypeInModule(
            String qualifiedModuleName, String simpleTypeName) {
        return SymbolReference.unsolved();
    }
}
