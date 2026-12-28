package org.mvel3.transpiler;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFacade;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFactory;
import org.mvel3.parser.ast.expr.LocalEnumDeclarationStmt;

import java.util.HashMap;
import java.util.Map;

/**
 * Finds the enums that are declared among the statements of a script. The solver of JavaParser finds a class or a record
 * there, but not an enum. It asks for a name in the package of the generated class before it tries the packages that are
 * imported, and that is when this answers.
 */
final class LocalEnumSolver implements TypeSolver {

    private final TypeSolver                   others;
    private final Map<String, EnumDeclaration> enums = new HashMap<>();
    private String     packagePrefix = "";
    private TypeSolver parent;

    LocalEnumSolver(TypeSolver others) {
        this.others = others;
        others.setParent(this);
    }

    void addAll(Node code, String packageName) {
        packagePrefix = packageName + ".";
        code.findAll(LocalEnumDeclarationStmt.class).forEach(
                local -> enums.putIfAbsent(local.getEnumDeclaration().getNameAsString(), local.getEnumDeclaration()));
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
        if (!enums.isEmpty()) {
            String          simple      = name.startsWith(packagePrefix) ? name.substring(packagePrefix.length()) : name;
            int             dot         = simple.indexOf('.');
            EnumDeclaration declaration = enums.get(dot < 0 ? simple : simple.substring(0, dot));
            if (declaration != null) {
                if (dot < 0) {return SymbolReference.solved(JavaParserFacade.get(getRoot()).getTypeDeclaration(declaration));}
                SymbolReference<ResolvedTypeDeclaration> member = JavaParserFactory.getContext(declaration, getRoot()).solveType(simple.substring(dot + 1));
                if (member.isSolved() && member.getCorrespondingDeclaration().isReferenceType()) {
                    return SymbolReference.solved(member.getCorrespondingDeclaration().asReferenceType());
                }
            }
        }
        return others.tryToSolveType(name);
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveTypeInModule(String module, String name) {
        return others.tryToSolveTypeInModule(module, name);
    }
}
