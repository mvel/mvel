package org.mvel3.generator;

import static com.github.javaparser.ast.NodeList.toNodeList;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithAnnotations;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;

import java.util.List;

public abstract class ExtensionGenerator {

    protected final SourceRoot sourceRoot;
    protected final SourceRoot outputSourceRoot;


    protected ExtensionGenerator(SourceRoot sourceRoot) {
        this(sourceRoot, sourceRoot);
    }

    protected ExtensionGenerator(SourceRoot sourceRoot, SourceRoot outputSourceRoot) {
        this.sourceRoot       = sourceRoot;
        this.outputSourceRoot = outputSourceRoot;
    }


    public abstract void generate() throws Exception;

    protected Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolveClass(BaseNodeMetaModel nodeMetaModel) {
        CompilationUnit cu = sourceRoot.parse(nodeMetaModel.getPackageName(), nodeMetaModel.getTypeName() + ".java");
        ClassOrInterfaceDeclaration coid = cu.getClassByName(nodeMetaModel.getTypeName())
                .orElseThrow(() -> new AssertionError("Can't find class " + nodeMetaModel.getTypeName()));
        return new Pair<>(cu, coid);
    }

    protected <T extends Node & NodeWithAnnotations<?>> void annotateGenerated(T node) {
        annotate(node, Generated.class, new StringLiteralExpr(getClass().getName()));
    }

    protected void annotateOverridden(MethodDeclaration method) {
        annotate(method, Override.class, null);
    }

    /**
     * Adds a method, or replaces the one that was generated before. A method without {@code @Generated} was written by
     * hand, and stays as it is.
     */
    protected void addOrReplaceWhenSameSignature(
            ClassOrInterfaceDeclaration containingClass, CallableDeclaration<?> callable) {
        List<CallableDeclaration<?>> existing = containingClass.getCallablesWithSignature(callable.getSignature());
        if (existing.isEmpty()) {
            annotateGenerated(callable);
            containingClass.addMember(callable);
            return;
        }
        if (existing.size() > 1) {
            throw new AssertionError("Multiple methods with signature " + callable.getSignature());
        }
        CallableDeclaration<?> old = existing.get(0);
        if (!old.isAnnotationPresent(Generated.class)) {
            return;
        }
        callable.setJavadocComment(callable.getJavadocComment()
                .orElseGet(() -> old.getJavadocComment().orElse(null)));
        annotateGenerated(callable);
        containingClass.getMembers().replace(old, callable);
    }

    protected void removeMethodWithSameSignature(
            ClassOrInterfaceDeclaration containingClass, CallableDeclaration<?> callable) {
        for (CallableDeclaration<?> existing : containingClass.getCallablesWithSignature(callable.getSignature())) {
            if (existing.isAnnotationPresent(Generated.class)) {
                containingClass.remove(existing);
            }
        }
    }

    private <T extends Node & NodeWithAnnotations<?>> void annotate(T node, Class<?> annotation, Expression content) {
        node.setAnnotations(node.getAnnotations().stream()
                .filter(a -> !a.getNameAsString().equals(annotation.getSimpleName()))
                .collect(toNodeList()));
        if (content != null) {
            node.addSingleMemberAnnotation(annotation.getSimpleName(), content);
        } else {
            node.addMarkerAnnotation(annotation.getSimpleName());
        }
        node.tryAddImportToParentCompilationUnit(annotation);
    }
}
