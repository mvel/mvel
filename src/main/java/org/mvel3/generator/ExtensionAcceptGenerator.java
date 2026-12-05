package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;

import java.util.List;

public class ExtensionAcceptGenerator extends ExtensionGenerator {

    private final List<BaseNodeMetaModel> extensionNodes;

    private static final MethodDeclaration GENERIC_ACCEPT = parseBodyDeclaration(
            "@Override public <R, A> R accept(final GenericVisitor<R, A> v, final A arg) { return v.visitExtensionNode(this, arg); }")
            .asMethodDeclaration();

    private static final MethodDeclaration VOID_ACCEPT = parseBodyDeclaration(
            "@Override public <A> void accept(final VoidVisitor<A> v, final A arg) { v.visitExtensionNode(this, arg); }")
            .asMethodDeclaration();

    public ExtensionAcceptGenerator(SourceRoot sourceRoot, List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolved = resolveClass(node);
            resolved.a.addImport(GenericVisitor.class);
            resolved.a.addImport(VoidVisitor.class);
            addOrReplaceWhenSameSignature(resolved.b, GENERIC_ACCEPT.clone());
            addOrReplaceWhenSameSignature(resolved.b, VOID_ACCEPT.clone());
        }
    }
}
