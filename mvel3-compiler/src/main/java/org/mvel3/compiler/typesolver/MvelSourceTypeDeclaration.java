package org.mvel3.compiler.typesolver;

import com.github.javaparser.ast.AccessSpecifier;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.declarations.ResolvedConstructorDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedFieldDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedParameterDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeParameterDeclaration;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class MvelSourceTypeDeclaration implements ResolvedReferenceTypeDeclaration {

    private final String fqn;
    private final ClassOrInterfaceDeclaration declaration;

    public MvelSourceTypeDeclaration(String fqn, ClassOrInterfaceDeclaration declaration) {
        this.fqn = fqn;
        this.declaration = declaration;
    }

    @Override
    public String getName() {
        return declaration.getNameAsString();
    }

    @Override
    public String getPackageName() {
        int lastDot = fqn.lastIndexOf('.');
        return lastDot >= 0 ? fqn.substring(0, lastDot) : "";
    }

    @Override
    public String getClassName() {
        return getName();
    }

    @Override
    public String getQualifiedName() {
        return fqn;
    }

    @Override
    public boolean isClass() {
        return !declaration.isInterface();
    }

    @Override
    public boolean isInterface() {
        return declaration.isInterface();
    }

    @Override
    public Optional<ResolvedReferenceTypeDeclaration> containerType() {
        return Optional.empty();
    }

    @Override
    public List<ResolvedReferenceType> getAncestors(boolean acceptIncompleteList) {
        return Collections.emptyList();
    }

    @Override
    public List<ResolvedFieldDeclaration> getAllFields() {
        List<ResolvedFieldDeclaration> fields = new ArrayList<>();
        for (FieldDeclaration fieldDecl : declaration.getFields()) {
            for (VariableDeclarator var : fieldDecl.getVariables()) {
                fields.add(new SourceFieldDeclaration(var, fieldDecl, this));
            }
        }
        return fields;
    }

    @Override
    public Set<ResolvedMethodDeclaration> getDeclaredMethods() {
        Set<ResolvedMethodDeclaration> methods = new LinkedHashSet<>();
        for (MethodDeclaration method : declaration.getMethods()) {
            methods.add(new SourceMethodDeclaration(method, this));
        }
        return methods;
    }

    @Override
    public Set<MethodUsage> getAllMethods() {
        Set<MethodUsage> methods = new LinkedHashSet<>();
        for (ResolvedMethodDeclaration m : getDeclaredMethods()) {
            methods.add(new MethodUsage(m));
        }
        return methods;
    }

    @Override
    public boolean isAssignableBy(ResolvedType type) {
        if (type.isReferenceType()) {
            return type.asReferenceType().getTypeDeclaration()
                    .map(this::isAssignableBy)
                    .orElse(false);
        }
        return false;
    }

    @Override
    public boolean isAssignableBy(ResolvedReferenceTypeDeclaration other) {
        return other.getQualifiedName().equals(getQualifiedName());
    }

    @Override
    public boolean hasDirectlyAnnotation(String qualifiedName) {
        return false;
    }

    @Override
    public boolean isFunctionalInterface() {
        return false;
    }

    @Override
    public List<ResolvedTypeParameterDeclaration> getTypeParameters() {
        return Collections.emptyList();
    }

    @Override
    public List<ResolvedConstructorDeclaration> getConstructors() {
        return Collections.emptyList();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MvelSourceTypeDeclaration that)) return false;
        return fqn.equals(that.fqn);
    }

    @Override
    public int hashCode() {
        return fqn.hashCode();
    }

    @Override
    public String toString() {
        return "MvelSourceTypeDeclaration{" + fqn + "}";
    }

    // --- Inner type implementations ---

    private record SourceFieldDeclaration(
            VariableDeclarator variable,
            FieldDeclaration fieldDeclaration,
            MvelSourceTypeDeclaration owner
    ) implements ResolvedFieldDeclaration {

        @Override
        public String getName() {
            return variable.getNameAsString();
        }

        @Override
        public ResolvedType getType() {
            return new SchemaTypeDeclaration.DescriptiveType(variable.getTypeAsString());
        }

        @Override
        public boolean isStatic() {
            return fieldDeclaration.isStatic();
        }

        @Override
        public boolean isVolatile() {
            return fieldDeclaration.getModifiers().stream()
                    .anyMatch(m -> m.getKeyword() == com.github.javaparser.ast.Modifier.Keyword.VOLATILE);
        }

        @Override
        public ResolvedTypeDeclaration declaringType() {
            return owner;
        }

        @Override
        public AccessSpecifier accessSpecifier() {
            return fieldDeclaration.getAccessSpecifier();
        }
    }

    private record SourceMethodDeclaration(
            MethodDeclaration method,
            MvelSourceTypeDeclaration owner
    ) implements ResolvedMethodDeclaration {

        @Override
        public String getName() {
            return method.getNameAsString();
        }

        @Override
        public ResolvedType getReturnType() {
            return new SchemaTypeDeclaration.DescriptiveType(method.getTypeAsString());
        }

        @Override
        public boolean isAbstract() {
            return method.isAbstract() || owner.isInterface();
        }

        @Override
        public boolean isDefaultMethod() {
            return method.isDefault();
        }

        @Override
        public boolean isStatic() {
            return method.isStatic();
        }

        @Override
        public String toDescriptor() {
            StringBuilder sb = new StringBuilder("(");
            for (var param : method.getParameters()) {
                sb.append("L").append(param.getTypeAsString().replace('.', '/')).append(";");
            }
            sb.append(")");
            sb.append("L").append(method.getTypeAsString().replace('.', '/')).append(";");
            return sb.toString();
        }

        @Override
        public ResolvedReferenceTypeDeclaration declaringType() {
            return owner;
        }

        @Override
        public int getNumberOfParams() {
            return method.getParameters().size();
        }

        @Override
        public ResolvedParameterDeclaration getParam(int i) {
            var param = method.getParameter(i);
            return new SourceParameterDeclaration(param);
        }

        @Override
        public int getNumberOfSpecifiedExceptions() {
            return method.getThrownExceptions().size();
        }

        @Override
        public ResolvedType getSpecifiedException(int index) {
            return new SchemaTypeDeclaration.DescriptiveType(
                    method.getThrownException(index).asString());
        }

        @Override
        public AccessSpecifier accessSpecifier() {
            return method.getAccessSpecifier();
        }

        @Override
        public List<ResolvedTypeParameterDeclaration> getTypeParameters() {
            return Collections.emptyList();
        }
    }

    private record SourceParameterDeclaration(
            com.github.javaparser.ast.body.Parameter param
    ) implements ResolvedParameterDeclaration {

        @Override
        public String getName() {
            return param.getNameAsString();
        }

        @Override
        public ResolvedType getType() {
            return new SchemaTypeDeclaration.DescriptiveType(param.getTypeAsString());
        }

        @Override
        public boolean isVariadic() {
            return param.isVarArgs();
        }
    }
}
