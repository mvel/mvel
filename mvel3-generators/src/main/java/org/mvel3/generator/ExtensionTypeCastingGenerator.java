package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.JavaParserMetaModel;
import com.github.javaparser.utils.SourceRoot;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public class ExtensionTypeCastingGenerator extends ExtensionGenerator {

    private final String outputPackage;
    private final String className;
    private final List<BaseNodeMetaModel> extensionNodes;

    public ExtensionTypeCastingGenerator(
            SourceRoot sourceRoot,
            SourceRoot outputSourceRoot,
            String outputPackage,
            String className,
            List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot, outputSourceRoot);
        this.outputPackage = outputPackage;
        this.className = className;
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(Optional.class);
        cu.addImport(Consumer.class);
        cu.addImport("com.github.javaparser.utils.CodeGenerationUtils.f", true, false);

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true).setFinal(true);
        clazz.addConstructor().setPrivate(true);

        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;

            String baseType = resolveBaseType(node);
            if (baseType == null) continue;

            String typeName = node.getTypeName();
            cu.addImport(node.getPackageName() + "." + typeName);
            cu.addImport("com.github.javaparser.ast.expr.Expression");
            cu.addImport("com.github.javaparser.ast.stmt.Statement");
            cu.addImport("com.github.javaparser.ast.body.BodyDeclaration");

            clazz.addMember(parseBodyDeclaration(f(
                    "public static boolean is%s(%s e) { return e instanceof %s; }",
                    typeName, baseType, typeName)));

            clazz.addMember(parseBodyDeclaration(f(
                    "public static %s as%s(%s e) { if (!(e instanceof %s)) { throw new IllegalStateException(f(\"%%s is not %s, it is %%s\", e, e.getClass().getSimpleName())); } return (%s) e; }",
                    typeName, typeName, baseType, typeName, typeName, typeName)));

            clazz.addMember(parseBodyDeclaration(f(
                    "public static Optional<%s> to%s(%s e) { return e instanceof %s ? Optional.of((%s) e) : Optional.empty(); }",
                    typeName, typeName, baseType, typeName, typeName)));

            clazz.addMember(parseBodyDeclaration(f(
                    "public static void if%s(%s e, Consumer<%s> action) { if (e instanceof %s) action.accept((%s) e); }",
                    typeName, baseType, typeName, typeName, typeName)));
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private String resolveBaseType(BaseNodeMetaModel node) {
        if (node.isInstanceOfMetaModel(JavaParserMetaModel.expressionMetaModel)) {
            return "Expression";
        }
        if (node.isInstanceOfMetaModel(JavaParserMetaModel.statementMetaModel)) {
            return "Statement";
        }
        if (node.isInstanceOfMetaModel(JavaParserMetaModel.bodyDeclarationMetaModel)) {
            return "BodyDeclaration";
        }
        return null;
    }
}
