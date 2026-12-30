package org.mvel3.compiler;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

public record MvelCompilationUnit(
        Path mvelFile,
        String packageName,
        CompilationUnit ast,
        Set<String> referencedSchemaTypes,
        Set<String> referencedMvelSourceTypes,
        String abiHash
) {

    public Set<String> outputClassNames() {
        Set<String> names = new HashSet<>();
        String prefix = packageName.isEmpty() ? "" : packageName + ".";
        for (TypeDeclaration<?> td : ast.getTypes()) {
            collectTypeNames(names, td, prefix);
        }
        return names;
    }

    private static void collectTypeNames(Set<String> names, TypeDeclaration<?> td, String prefix) {
        String fqn = prefix + td.getNameAsString();
        names.add(fqn);
        for (BodyDeclaration<?> member : td.getMembers()) {
            if (member instanceof TypeDeclaration<?> nested) {
                collectTypeNames(names, nested, fqn + "$");
            }
        }
    }
}
