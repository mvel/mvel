package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;

import java.util.List;

public class ExtensionNodeMethodsGenerator extends ExtensionGenerator {

    private final List<BaseNodeMetaModel> extensionNodes;
    private final String metaModelClassName;

    public ExtensionNodeMethodsGenerator(
            SourceRoot sourceRoot,
            List<BaseNodeMetaModel> extensionNodes,
            String metaModelClassName) {
        super(sourceRoot);
        this.extensionNodes = extensionNodes;
        this.metaModelClassName = metaModelClassName;
    }

    @Override
    public void generate() throws Exception {
        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolved = resolveClass(node);
            generateGetMetaModel(node, resolved.a, resolved.b);
            generateClone(node, resolved.a, resolved.b);
        }
    }

    private void generateGetMetaModel(BaseNodeMetaModel node, CompilationUnit cu, ClassOrInterfaceDeclaration clazz) {
        String metaModelFieldName = node.getMetaModelFieldName();
        String metaModelTypeName = node.getClass().getSimpleName();
        MethodDeclaration method = (MethodDeclaration) parseBodyDeclaration(f(
                "@Override public %s getMetaModel() { return %s.%s; }",
                metaModelTypeName, metaModelClassName, metaModelFieldName));
        addOrReplaceWhenSameSignature(clazz, method);
        cu.addImport(Generated.class);
        cu.addImport(node.getClass().getName());
        cu.addImport(node.getClass().getPackageName() + "." + metaModelClassName);
    }

    private void generateClone(BaseNodeMetaModel node, CompilationUnit cu, ClassOrInterfaceDeclaration clazz) {
        cu.addImport(CloneVisitor.class);
        cu.addImport(Generated.class);
        MethodDeclaration method = (MethodDeclaration) parseBodyDeclaration(f(
                "@Override public %s clone() { return (%s) accept(CloneVisitor.create(), null); }",
                node.getTypeNameGenerified(), node.getTypeNameGenerified()));
        addOrReplaceWhenSameSignature(clazz, method);
    }
}
