package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.PropertyMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;

import java.util.List;

public class ExtensionReplaceMethodGenerator extends ExtensionGenerator {

    private final List<BaseNodeMetaModel> extensionNodes;

    public ExtensionReplaceMethodGenerator(SourceRoot sourceRoot, List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolved = resolveClass(node);
            generateReplace(node, resolved.a, resolved.b);
        }
    }

    private void generateReplace(BaseNodeMetaModel nodeMetaModel, CompilationUnit cu, ClassOrInterfaceDeclaration clazz) {
        MethodDeclaration method = (MethodDeclaration) parseBodyDeclaration(
                "@Override public boolean replace(Node node, Node replacementNode) {}");
        cu.addImport(Node.class);

        BlockStmt body = method.getBody().get();
        body.addStatement("if (node == null) { return false; }");

        int nodePropertyCount = 0;
        for (PropertyMetaModel property : nodeMetaModel.getDeclaredPropertyMetaModels()) {
            if (!property.isNode()) continue;

            String check;
            if (property.isNodeList()) {
                check = f("for (int i = 0; i < %s.size(); i++) { if (%s.get(i) == node) { %s.set(i, (%s) replacementNode); return true; } }",
                        property.getName(), property.getName(), property.getName(), property.getTypeNameGenerified());
            } else {
                check = f("if (node == %s) { %s((%s) replacementNode); return true; }",
                        property.getName(), property.getSetterMethodName(), property.getTypeNameGenerified());
            }

            if (property.isOptional()) {
                check = f("if (%s != null) { %s }", property.getName(), check);
            }
            body.addStatement(check);
            nodePropertyCount++;
        }

        body.addStatement("return super.replace(node, replacementNode);");

        if (nodePropertyCount == 0) {
            removeMethodWithSameSignature(clazz, method);
        } else {
            addOrReplaceWhenSameSignature(clazz, method);
        }
    }
}
