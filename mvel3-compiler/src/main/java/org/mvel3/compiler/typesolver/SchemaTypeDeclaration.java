package org.mvel3.compiler.typesolver;

import com.github.javaparser.ast.AccessSpecifier;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.declarations.ResolvedConstructorDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedFieldDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedParameterDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeParameterDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeDeclaration;
import com.github.javaparser.resolution.model.typesystem.ReferenceTypeImpl;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.resolution.types.ResolvedVoidType;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TypeDescriptor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class SchemaTypeDeclaration implements ResolvedReferenceTypeDeclaration {

    private final TypeDescriptor typeDescriptor;
    private final MetaModel metaModel;
    private final MetaModelTypeSolver typeSolver;

    public SchemaTypeDeclaration(TypeDescriptor typeDescriptor, MetaModel metaModel,
                                 MetaModelTypeSolver typeSolver) {
        this.typeDescriptor = typeDescriptor;
        this.metaModel = metaModel;
        this.typeSolver = typeSolver;
    }

    @Override
    public String getName() {
        String fqn = typeDescriptor.name();
        int lastDot = fqn.lastIndexOf('.');
        return lastDot >= 0 ? fqn.substring(lastDot + 1) : fqn;
    }

    @Override
    public String getPackageName() {
        String fqn = typeDescriptor.name();
        int lastDot = fqn.lastIndexOf('.');
        return lastDot >= 0 ? fqn.substring(0, lastDot) : "";
    }

    @Override
    public String getClassName() {
        return getName();
    }

    @Override
    public String getQualifiedName() {
        return typeDescriptor.name();
    }

    @Override
    public boolean isInterface() {
        return true;
    }

    @Override
    public Optional<ResolvedReferenceTypeDeclaration> containerType() {
        return Optional.empty();
    }

    @Override
    public List<ResolvedReferenceType> getAncestors(boolean acceptIncompleteList) {
        List<ResolvedReferenceType> ancestors = new ArrayList<>();
        for (String supertypeName : typeDescriptor.supertypes()) {
            TypeDescriptor superTd = metaModel.getType(supertypeName);
            if (superTd != null) {
                SchemaTypeDeclaration superDecl = new SchemaTypeDeclaration(superTd, metaModel, typeSolver);
                ancestors.add(new ReferenceTypeImpl(superDecl));
            }
        }
        return ancestors;
    }

    @Override
    public List<ResolvedFieldDeclaration> getAllFields() {
        List<ResolvedFieldDeclaration> fields = new ArrayList<>();
        collectAllFields(typeDescriptor, fields, new HashSet<>());
        return fields;
    }

    private void collectAllFields(TypeDescriptor td, List<ResolvedFieldDeclaration> fields,
                                  Set<String> visited) {
        if (!visited.add(td.name())) return;
        for (String supertypeName : td.supertypes()) {
            TypeDescriptor superTd = metaModel.getType(supertypeName);
            if (superTd != null) {
                collectAllFields(superTd, fields, visited);
            }
        }
        SchemaTypeDeclaration declaringType = td.name().equals(typeDescriptor.name())
                ? this
                : new SchemaTypeDeclaration(td, metaModel, typeSolver);
        for (PropertyDescriptor prop : td.properties().values()) {
            fields.add(new SchemaFieldDeclaration(prop, declaringType));
        }
    }

    @Override
    public Set<ResolvedMethodDeclaration> getDeclaredMethods() {
        Set<ResolvedMethodDeclaration> methods = new LinkedHashSet<>();
        for (PropertyDescriptor prop : typeDescriptor.properties().values()) {
            methods.add(new SchemaGetterDeclaration(prop, this));
            if (prop.writable()) {
                methods.add(new SchemaSetterDeclaration(prop, this));
            }
        }
        return methods;
    }

    @Override
    public Set<MethodUsage> getAllMethods() {
        Set<MethodUsage> methods = new LinkedHashSet<>();
        collectAllMethods(typeDescriptor, methods, new HashSet<>());
        return methods;
    }

    private void collectAllMethods(TypeDescriptor td, Set<MethodUsage> methods, Set<String> visited) {
        if (!visited.add(td.name())) return;
        for (String supertypeName : td.supertypes()) {
            TypeDescriptor superTd = metaModel.getType(supertypeName);
            if (superTd != null) {
                collectAllMethods(superTd, methods, visited);
            }
        }
        SchemaTypeDeclaration declaringType = td.name().equals(typeDescriptor.name())
                ? this
                : new SchemaTypeDeclaration(td, metaModel, typeSolver);
        for (PropertyDescriptor prop : td.properties().values()) {
            methods.add(new MethodUsage(new SchemaGetterDeclaration(prop, declaringType)));
            if (prop.writable()) {
                methods.add(new MethodUsage(new SchemaSetterDeclaration(prop, declaringType)));
            }
        }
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
        if (other.getQualifiedName().equals(getQualifiedName())) return true;
        for (ResolvedReferenceType ancestor : other.getAllAncestors()) {
            if (ancestor.getQualifiedName().equals(getQualifiedName())) return true;
        }
        return false;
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
        if (!(o instanceof SchemaTypeDeclaration that)) return false;
        return typeDescriptor.name().equals(that.typeDescriptor.name());
    }

    @Override
    public int hashCode() {
        return typeDescriptor.name().hashCode();
    }

    @Override
    public String toString() {
        return "SchemaTypeDeclaration{" + typeDescriptor.name() + "}";
    }

    // --- Resolved type helpers ---

    static ResolvedType resolvedTypeFor(PropertyDescriptor prop) {
        return switch (prop.cardinality()) {
            case SINGLE -> new DescriptiveType(prop.typeName());
            case LIST -> new DescriptiveType("java.util.List<" + prop.typeName() + ">");
            case SET -> new DescriptiveType("java.util.Set<" + prop.typeName() + ">");
            case MAP -> new DescriptiveType("java.util.Map<java.lang.String, " + prop.typeName() + ">");
        };
    }

    static String getterName(PropertyDescriptor prop) {
        String name = prop.name();
        return "get" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    static String setterName(PropertyDescriptor prop) {
        String name = prop.name();
        return "set" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    // --- Inner type implementations ---

    private record SchemaFieldDeclaration(
            PropertyDescriptor prop,
            SchemaTypeDeclaration owner
    ) implements ResolvedFieldDeclaration {

        @Override
        public String getName() {
            return prop.name();
        }

        @Override
        public ResolvedType getType() {
            return resolvedTypeFor(prop);
        }

        @Override
        public boolean isStatic() {
            return false;
        }

        @Override
        public boolean isVolatile() {
            return false;
        }

        @Override
        public ResolvedTypeDeclaration declaringType() {
            return owner;
        }

        @Override
        public AccessSpecifier accessSpecifier() {
            return AccessSpecifier.PUBLIC;
        }
    }

    private record SchemaGetterDeclaration(
            PropertyDescriptor prop,
            SchemaTypeDeclaration owner
    ) implements ResolvedMethodDeclaration {

        @Override
        public String getName() {
            return getterName(prop);
        }

        @Override
        public ResolvedType getReturnType() {
            return resolvedTypeFor(prop);
        }

        @Override
        public boolean isAbstract() {
            return true;
        }

        @Override
        public boolean isDefaultMethod() {
            return false;
        }

        @Override
        public boolean isStatic() {
            return false;
        }

        @Override
        public String toDescriptor() {
            return "()" + typeDescriptor(resolvedTypeFor(prop));
        }

        @Override
        public ResolvedReferenceTypeDeclaration declaringType() {
            return owner;
        }

        @Override
        public int getNumberOfParams() {
            return 0;
        }

        @Override
        public ResolvedParameterDeclaration getParam(int i) {
            throw new IndexOutOfBoundsException("Getter has no parameters");
        }

        @Override
        public int getNumberOfSpecifiedExceptions() {
            return 0;
        }

        @Override
        public ResolvedType getSpecifiedException(int index) {
            throw new IndexOutOfBoundsException("No specified exceptions");
        }

        @Override
        public AccessSpecifier accessSpecifier() {
            return AccessSpecifier.PUBLIC;
        }

        @Override
        public List<ResolvedTypeParameterDeclaration> getTypeParameters() {
            return Collections.emptyList();
        }
    }

    private record SchemaSetterDeclaration(
            PropertyDescriptor prop,
            SchemaTypeDeclaration owner
    ) implements ResolvedMethodDeclaration {

        @Override
        public String getName() {
            return setterName(prop);
        }

        @Override
        public ResolvedType getReturnType() {
            return ResolvedVoidType.INSTANCE;
        }

        @Override
        public boolean isAbstract() {
            return true;
        }

        @Override
        public boolean isDefaultMethod() {
            return false;
        }

        @Override
        public boolean isStatic() {
            return false;
        }

        @Override
        public String toDescriptor() {
            return "(" + typeDescriptor(resolvedTypeFor(prop)) + ")V";
        }

        @Override
        public ResolvedReferenceTypeDeclaration declaringType() {
            return owner;
        }

        @Override
        public int getNumberOfParams() {
            return 1;
        }

        @Override
        public ResolvedParameterDeclaration getParam(int i) {
            if (i != 0) throw new IndexOutOfBoundsException("Setter has exactly 1 parameter");
            return new SchemaParameterDeclaration(prop);
        }

        @Override
        public int getNumberOfSpecifiedExceptions() {
            return 0;
        }

        @Override
        public ResolvedType getSpecifiedException(int index) {
            throw new IndexOutOfBoundsException("No specified exceptions");
        }

        @Override
        public AccessSpecifier accessSpecifier() {
            return AccessSpecifier.PUBLIC;
        }

        @Override
        public List<ResolvedTypeParameterDeclaration> getTypeParameters() {
            return Collections.emptyList();
        }
    }

    private record SchemaParameterDeclaration(
            PropertyDescriptor prop
    ) implements ResolvedParameterDeclaration {

        @Override
        public String getName() {
            return prop.name();
        }

        @Override
        public ResolvedType getType() {
            return resolvedTypeFor(prop);
        }

        @Override
        public boolean isVariadic() {
            return false;
        }
    }

    private static String typeDescriptor(ResolvedType type) {
        String desc = type.describe();
        return "L" + desc.replace('.', '/') + ";";
    }

    static class DescriptiveType implements ResolvedType {
        private final String description;

        DescriptiveType(String description) {
            this.description = description;
        }

        @Override
        public String describe() {
            return description;
        }

        @Override
        public boolean isAssignableBy(ResolvedType other) {
            return description.equals(other.describe());
        }

        @Override
        public boolean isReferenceType() {
            return true;
        }

        @Override
        public String toString() {
            return "DescriptiveType{" + description + "}";
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof DescriptiveType that)) return false;
            return description.equals(that.description);
        }

        @Override
        public int hashCode() {
            return description.hashCode();
        }
    }
}
