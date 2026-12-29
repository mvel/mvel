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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class ExtensionPropertyGenerator extends ExtensionGenerator {

    /**
     * What to notify for the properties whose name JavaParser does not know: the constant that is closest in meaning.
     */
    private static final Map<String, ObservableProperty> CLOSEST_PROPERTIES = Map.ofEntries(
            Map.entry("arg1", ObservableProperty.ARGUMENTS),
            Map.entry("arg2", ObservableProperty.ARGUMENTS),
            Map.entry("arg3", ObservableProperty.ARGUMENTS),
            Map.entry("arg4", ObservableProperty.ARGUMENTS),
            Map.entry("assignments", ObservableProperty.ELEMENTS),
            Map.entry("backReferencesCount", ObservableProperty.OPERATOR),
            Map.entry("bind", ObservableProperty.NAME),
            Map.entry("chunks", ObservableProperty.ELEMENTS),
            Map.entry("elementTypes", ObservableProperty.ARGUMENTS),
            Map.entry("enumDeclaration", ObservableProperty.CLASS_DECLARATION),
            Map.entry("expr", ObservableProperty.EXPRESSION),
            Map.entry("expressions", ObservableProperty.ELEMENTS),
            Map.entry("field", ObservableProperty.NAME),
            Map.entry("imperfect", ObservableProperty.OPERATOR),
            Map.entry("inclusive", ObservableProperty.OPERATOR),
            Map.entry("inlineCast", ObservableProperty.TYPE),
            Map.entry("items", ObservableProperty.ELEMENTS),
            Map.entry("key", ObservableProperty.EXPRESSION),
            Map.entry("negated", ObservableProperty.OPERATOR),
            Map.entry("numericLiteral", ObservableProperty.EXPRESSION),
            Map.entry("operand", ObservableProperty.EXPRESSION),
            Map.entry("passive", ObservableProperty.OPERATOR),
            Map.entry("root", ObservableProperty.SCOPE),
            Map.entry("ruleBody", ObservableProperty.BODY),
            Map.entry("singleValue", ObservableProperty.OPERATOR),
            Map.entry("step", ObservableProperty.VALUE),
            Map.entry("tag", ObservableProperty.NAME),
            Map.entry("unitName", ObservableProperty.NAME));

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

        cu.addImport(ObservableProperty.class);
        body.addStatement(f("notifyPropertyChange(ObservableProperty.%s, this.%s, %s);",
                observableProperty(nodeMetaModel.getTypeName(), name), name, name));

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

    /**
     * Without a notification, observers do not see the change, and types that depend on it stay in the cache. So a
     * property that is not known is an error.
     */
    String observableProperty(String nodeName, String propertyName) {
        String ownName = camelCaseToScreaming(propertyName.startsWith("is") ? propertyName.substring(2) : propertyName);
        if (knownObservableProperties.contains(ownName)) {
            return ownName;
        }
        ObservableProperty closest = CLOSEST_PROPERTIES.get(propertyName);
        if (closest == null) {
            throw new IllegalStateException(f(
                    "%s.%s: ObservableProperty has no %s. Add the closest constant to CLOSEST_PROPERTIES in %s.",
                    nodeName, propertyName, ownName, ExtensionPropertyGenerator.class.getSimpleName()));
        }
        return closest.name();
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
