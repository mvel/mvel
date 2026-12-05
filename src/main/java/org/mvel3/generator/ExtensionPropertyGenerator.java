package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseType;
import static com.github.javaparser.ast.Modifier.Keyword.FINAL;
import static com.github.javaparser.ast.Modifier.Keyword.PUBLIC;
import static com.github.javaparser.ast.Modifier.createModifierList;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.observer.ObservableProperty;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.PropertyMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class ExtensionPropertyGenerator extends ExtensionGenerator {

    private final List<BaseNodeMetaModel> extensionNodes;
    private final Set<String> knownObservableProperties;

    public ExtensionPropertyGenerator(SourceRoot sourceRoot, List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.extensionNodes = extensionNodes;
        this.knownObservableProperties = Arrays.stream(ObservableProperty.values())
                .map(Enum::name)
                .collect(Collectors.toSet());
    }

    @Override
    public void generate() throws Exception {
        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolved = resolveClass(node);
            for (PropertyMetaModel property : node.getDeclaredPropertyMetaModels()) {
                generateGetter(resolved.b, property);
                generateSetter(node, resolved.a, resolved.b, property);
            }
        }
    }

    private void generateGetter(ClassOrInterfaceDeclaration clazz, PropertyMetaModel property) {
        MethodDeclaration getter = new MethodDeclaration(
                createModifierList(PUBLIC), parseType(property.getTypeNameForGetter()), property.getGetterMethodName());
        BlockStmt body = getter.getBody().get();
        body.getStatements().clear();
        if (property.isOptional()) {
            clazz.findCompilationUnit().ifPresent(cu -> cu.addImport(Optional.class));
            body.addStatement(f("return Optional.ofNullable(%s);", property.getName()));
        } else {
            body.addStatement(f("return %s;", property.getName()));
        }
        addOrReplaceWhenSameSignature(clazz, getter);
    }

    private void generateSetter(
            BaseNodeMetaModel nodeMetaModel, CompilationUnit cu, ClassOrInterfaceDeclaration clazz,
            PropertyMetaModel property) {
        String name = property.getName();
        String returnType = nodeMetaModel.getTypeNameGenerified();

        MethodDeclaration setter = new MethodDeclaration(
                createModifierList(PUBLIC), parseType(returnType), property.getSetterMethodName());
        setter.addAndGetParameter(property.getTypeNameForSetter(), name).addModifier(FINAL);

        BlockStmt body = setter.getBody().get();
        body.getStatements().clear();

        Class<?> type = property.getType();
        if (property.isRequired()) {
            if (property.isNonEmpty() && property.isSingular()) {
                cu.addImport("com.github.javaparser.utils.Utils.assertNonEmpty", true, false);
                body.addStatement(f("assertNonEmpty(%s);", name));
            } else if (type != boolean.class && type != int.class) {
                cu.addImport("com.github.javaparser.utils.Utils.assertNotNull", true, false);
                body.addStatement(f("assertNotNull(%s);", name));
            }
        }

        if (type.equals(String.class)) {
            body.addStatement(f("if (%s.equals(this.%s)) { return this; }", name, name));
        } else {
            body.addStatement(f("if (%s == this.%s) { return this; }", name, name));
        }

        String observableName = camelCaseToScreaming(name.startsWith("is") ? name.substring(2) : name);
        if (knownObservableProperties.contains(observableName)) {
            cu.addImport(ObservableProperty.class);
            body.addStatement(f("notifyPropertyChange(ObservableProperty.%s, this.%s, %s);", observableName, name, name));
        }

        if (property.isNode()) {
            body.addStatement(f("if (this.%s != null) this.%s.setParentNode(null);", name, name));
        }
        body.addStatement(f("this.%s = %s;", name, name));
        if (property.isNode()) {
            body.addStatement(f("setAsParentNodeOf(%s);", name));
        }
        body.addStatement("return this;");

        addOrReplaceWhenSameSignature(clazz, setter);
    }

    static String camelCaseToScreaming(String s) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isUpperCase(c) && i > 0) {
                result.append('_');
            }
            result.append(Character.toUpperCase(c));
        }
        return result.toString();
    }
}
