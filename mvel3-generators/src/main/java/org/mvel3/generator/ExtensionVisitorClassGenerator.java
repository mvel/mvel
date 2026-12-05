package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;
import static com.github.javaparser.ast.Modifier.Keyword.PUBLIC;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.JavaParserMetaModel;
import com.github.javaparser.metamodel.PropertyMetaModel;
import com.github.javaparser.utils.SeparatedItemStringBuilder;
import com.github.javaparser.utils.SourceRoot;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class ExtensionVisitorClassGenerator extends ExtensionGenerator {

    private final String outputPackage;
    private final String prefix;
    private final String parentPrefix;
    private final List<BaseNodeMetaModel> extensionNodes;

    public ExtensionVisitorClassGenerator(
            SourceRoot sourceRoot,
            SourceRoot outputSourceRoot,
            String outputPackage,
            String prefix,
            String parentPrefix,
            List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot, outputSourceRoot);
        this.outputPackage = outputPackage;
        this.prefix = prefix;
        this.parentPrefix = parentPrefix;
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        List<BaseNodeMetaModel> concreteNodes = extensionNodes.stream()
                .filter(n -> !n.isAbstract())
                .toList();

        String pp = parentPrefix.isEmpty() ? "" : parentPrefix;
        generateInterface(prefix + "GenericVisitor", pp + "GenericVisitor", "R", "A", concreteNodes);
        generateInterface(prefix + "VoidVisitor", pp + "VoidVisitor", "void", "A", concreteNodes);
        generateCloneVisitor(prefix + "CloneVisitor", pp + "CloneVisitor", prefix + "GenericVisitor", concreteNodes);
        generateVoidVisitorAdapter(prefix + "VoidVisitorAdapter", pp + "VoidVisitorAdapter", prefix + "VoidVisitor", concreteNodes);
        generateGenericVisitorAdapter(prefix + "GenericVisitorAdapter", pp + "GenericVisitorAdapter", prefix + "GenericVisitor", concreteNodes);
        generateGenericVisitorWithDefaults(prefix + "GenericVisitorWithDefaults", pp + "GenericVisitorWithDefaults", prefix + "GenericVisitor", concreteNodes);
        generateVoidVisitorWithDefaults(prefix + "VoidVisitorWithDefaults", pp + "VoidVisitorWithDefaults", prefix + "VoidVisitor", concreteNodes);
        generateEqualsVisitor(prefix + "EqualsVisitor", pp + "EqualsVisitor", prefix + "GenericVisitor", concreteNodes);
        generateHashCodeVisitor(prefix + "HashCodeVisitor", pp + "HashCodeVisitor", prefix + "GenericVisitor", concreteNodes);
        generateModifierVisitor(prefix + "ModifierVisitor", pp + "ModifierVisitor", prefix + "GenericVisitor", concreteNodes);
    }

    private String resolveBaseImport(String baseClass) {
        if (parentPrefix.isEmpty()) {
            return "com.github.javaparser.ast.visitor." + baseClass;
        }
        return outputPackage + "." + baseClass;
    }

    private void addPropertyTypeImports(CompilationUnit cu, BaseNodeMetaModel node) {
        for (PropertyMetaModel field : node.getAllPropertyMetaModels()) {
            field.getNodeReference().ifPresent(ref ->
                    cu.addImport(ref.getPackageName() + "." + ref.getTypeName()));
        }
    }

    private void addVisitExtensionNodeDispatch(CompilationUnit cu, ClassOrInterfaceDeclaration clazz,
                                               String returnType, String argType,
                                               List<BaseNodeMetaModel> nodes,
                                               boolean isVoid) {
        cu.addImport("com.github.javaparser.ast.Node");
        MethodDeclaration method = clazz.addMethod("visitExtensionNode", PUBLIC)
                                        .addAnnotation("Override")
                                        .addTypeParameter("N extends Node")
                                        .addParameter("N", "n")
                                        .addParameter(argType, "arg");

        if (isVoid) {
            method.setType("void");
        } else {
            method.setType(returnType);
        }

        BlockStmt body = new BlockStmt();
        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            if (isVoid) {
                body.addStatement(f("if (n instanceof %s) { visit((%s) n, arg); return; }",
                                    node.getTypeName(), node.getTypeName()));
            } else {
                body.addStatement(f("if (n instanceof %s) {return visit((%s) n, arg);}",
                                    node.getTypeName(), node.getTypeName()));
            }
        }
        if (isVoid) {
            body.addStatement("super.visitExtensionNode(n, arg);");
        } else {
            body.addStatement("return super.visitExtensionNode(n, arg);");
        }
        method.setBody(body);
    }


    private void generateInterface(String className, String baseInterface,
                                   String returnType, String argType,
                                   List<BaseNodeMetaModel> nodes) {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(resolveBaseImport(baseInterface));

        boolean isVoid = "void".equals(returnType);
        String typeParams = isVoid ? "<" + argType + ">" : "<" + returnType + ", " + argType + ">";

        ClassOrInterfaceDeclaration iface = cu.addInterface(className);
        if (isVoid) {
            iface.addTypeParameter(argType);
        } else {
            iface.addTypeParameter(returnType);
            iface.addTypeParameter(argType);
        }
        iface.addExtendedType(baseInterface + typeParams);

        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            if (isVoid) {
                iface.addMember(parseBodyDeclaration(
                        f("void visit(%s n, %s arg);", node.getTypeName(), argType)));
            } else {
                iface.addMember(parseBodyDeclaration(
                        f("%s visit(%s n, %s arg);", returnType, node.getTypeName(), argType)));
            }
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private void generateCloneVisitor(String className, String baseClass,
                                      String implementsInterface,
                                      List<BaseNodeMetaModel> nodes) {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(resolveBaseImport(baseClass));
        cu.addImport("com.github.javaparser.ast.visitor.Visitable");
        cu.addImport("com.github.javaparser.ast.Node");
        cu.addImport("com.github.javaparser.ast.NodeList");
        cu.addImport("com.github.javaparser.ast.comments.Comment");

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true);
        clazz.addExtendedType(baseClass);
        clazz.addImplementedType(implementsInterface + "<Visitable, Object>");
        addVisitExtensionNodeDispatch(cu, clazz, "Visitable", "Object", nodes, false);

        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            addPropertyTypeImports(cu, node);
            MethodDeclaration method = clazz.addMethod("visit", PUBLIC)
                    .addAnnotation("Override")
                    .setType("Visitable")
                    .addParameter(node.getTypeName(), "n")
                    .addParameter("Object", "arg");

            BlockStmt body = new BlockStmt();

            for (PropertyMetaModel field : node.getAllPropertyMetaModels()) {
                String getter = field.getGetterMethodName() + "()";
                if (field.getNodeReference().isPresent()) {
                    if (field.isOptional() && field.isNodeList()) {
                        body.addStatement(f("NodeList<%s> %s = cloneList(n.%s.orElse(null), arg);",
                                field.getTypeNameGenerified(), field.getName(), getter));
                    } else if (field.isNodeList()) {
                        body.addStatement(f("NodeList<%s> %s = cloneList(n.%s, arg);",
                                field.getTypeNameGenerified(), field.getName(), getter));
                    } else {
                        body.addStatement(f("%s %s = cloneNode(n.%s, arg);",
                                field.getTypeNameGenerified(), field.getName(), getter));
                    }
                }
            }

            SeparatedItemStringBuilder builder = new SeparatedItemStringBuilder(
                    f("%s r = new %s(", node.getTypeNameGenerified(), node.getTypeNameGenerified()), ",", ");");
            builder.append("n.getTokenRange().orElse(null)");
            for (PropertyMetaModel field : node.getConstructorParameters()) {
                if ("comment".equals(field.getName())) continue;
                if (field.getNodeReference().isPresent()) {
                    builder.append(field.getName());
                } else {
                    builder.append(f("n.%s()", field.getGetterMethodName()));
                }
            }
            body.addStatement(builder.toString());
            body.addStatement("r.setComment(comment);");
            body.addStatement("n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);");
            body.addStatement("copyData(n, r);");
            body.addStatement("return r;");

            method.setBody(body);
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private void generateVoidVisitorAdapter(String className, String baseClass,
                                            String implementsInterface,
                                            List<BaseNodeMetaModel> nodes) {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(resolveBaseImport(baseClass));
        cu.addImport("com.github.javaparser.ast.visitor.VoidVisitor");

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true);
        clazz.addTypeParameter("A");
        clazz.addExtendedType(baseClass + "<A>");
        clazz.addImplementedType(implementsInterface + "<A>");

        clazz.addMember(parseBodyDeclaration("protected VoidVisitor<A> wrapped;"));
        clazz.addMember(parseBodyDeclaration(f("public %s() {}", className)));
        clazz.addMember(parseBodyDeclaration(f("public %s(VoidVisitor<A> wrapped) { this.wrapped = wrapped; }", className)));
        addVisitExtensionNodeDispatch(cu, clazz, "void", "A", nodes, true);

        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            MethodDeclaration method = clazz.addMethod("visit", PUBLIC)
                    .addAnnotation("Override")
                    .setType("void")
                    .addParameter(node.getTypeName(), "n")
                    .addParameter("A", "arg");

            BlockStmt body = new BlockStmt();
            for (PropertyMetaModel field : node.getAllPropertyMetaModels()) {
                String getter = field.getGetterMethodName() + "()";
                if (field.getNodeReference().isPresent()) {
                    if (field.isOptional() && field.isNodeList()) {
                        body.addStatement(f("n.%s.ifPresent( l -> l.forEach( v -> v.accept(this, arg)));", getter));
                    } else if (field.isOptional()) {
                        body.addStatement(f("n.%s.ifPresent(l -> l.accept(this, arg));", getter));
                    } else if (field.isNodeList()) {
                        body.addStatement(f("n.%s.forEach(p -> p.accept(this, arg));", getter));
                    } else {
                        body.addStatement(f("n.%s.accept(this, arg);", getter));
                    }
                }
            }
            method.setBody(body);
        }

        Set<String> extensionNodeNames = nodes.stream()
                .map(BaseNodeMetaModel::getTypeName)
                .collect(Collectors.toSet());
        for (BaseNodeMetaModel node : JavaParserMetaModel.getNodeMetaModels()) {
            if (node.isAbstract()) continue;
            if (extensionNodeNames.contains(node.getTypeName())) continue;
            cu.addImport(node.getPackageName() + "." + node.getTypeName());
            MethodDeclaration method = clazz.addMethod("visit", PUBLIC)
                    .addAnnotation("Override")
                    .setType("void")
                    .addParameter(node.getTypeName(), "n")
                    .addParameter("A", "arg");
            method.setBody(new BlockStmt()
                    .addStatement("if (wrapped != null) { wrapped.visit(n, arg); return; }")
                    .addStatement("super.visit(n, arg);"));
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private void generateGenericVisitorAdapter(String className, String baseClass,
                                               String implementsInterface,
                                               List<BaseNodeMetaModel> nodes) {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(resolveBaseImport(baseClass));

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true);
        clazz.addTypeParameter("R");
        clazz.addTypeParameter("A");
        clazz.addExtendedType(baseClass + "<R, A>");
        clazz.addImplementedType(implementsInterface + "<R, A>");
        addVisitExtensionNodeDispatch(cu, clazz, "R", "A", nodes, false);

        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            MethodDeclaration method = clazz.addMethod("visit", PUBLIC)
                    .addAnnotation("Override")
                    .setType("R")
                    .addParameter(node.getTypeName(), "n")
                    .addParameter("A", "arg");

            BlockStmt body = new BlockStmt();
            body.addStatement("R result;");
            String resultCheck = "if (result != null) return result;";
            for (PropertyMetaModel field : node.getAllPropertyMetaModels()) {
                String getter = field.getGetterMethodName() + "()";
                if (field.getNodeReference().isPresent()) {
                    if (field.isOptional()) {
                        body.addStatement(f("if (n.%s.isPresent()) { result = n.%s.get().accept(this, arg); %s }",
                                getter, getter, resultCheck));
                    } else {
                        body.addStatement(f("{ result = n.%s.accept(this, arg); %s }", getter, resultCheck));
                    }
                }
            }
            body.addStatement("return null;");
            method.setBody(body);
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private void generateGenericVisitorWithDefaults(String className, String baseClass,
                                                    String implementsInterface,
                                                    List<BaseNodeMetaModel> nodes) {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(resolveBaseImport(baseClass));

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true).setAbstract(true);
        clazz.addTypeParameter("R");
        clazz.addTypeParameter("A");
        clazz.addExtendedType(baseClass + "<R, A>");
        clazz.addImplementedType(implementsInterface + "<R, A>");

        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            MethodDeclaration method = clazz.addMethod("visit", PUBLIC)
                    .addAnnotation("Override")
                    .setType("R")
                    .addParameter(node.getTypeName(), "n")
                    .addParameter("A", "arg");
            method.setBody(new BlockStmt().addStatement("return defaultAction(n, arg);"));
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private void generateVoidVisitorWithDefaults(String className, String baseClass,
                                                 String implementsInterface,
                                                 List<BaseNodeMetaModel> nodes) {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(resolveBaseImport(baseClass));

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true).setAbstract(true);
        clazz.addTypeParameter("A");
        clazz.addExtendedType(baseClass + "<A>");
        clazz.addImplementedType(implementsInterface + "<A>");

        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            MethodDeclaration method = clazz.addMethod("visit", PUBLIC)
                    .addAnnotation("Override")
                    .setType("void")
                    .addParameter(node.getTypeName(), "n")
                    .addParameter("A", "arg");
            method.setBody(new BlockStmt().addStatement("defaultAction(n, arg);"));
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private void generateEqualsVisitor(String className, String baseClass,
                                       String implementsInterface,
                                       List<BaseNodeMetaModel> nodes) {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(resolveBaseImport(baseClass));
        cu.addImport("com.github.javaparser.ast.visitor.Visitable");

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true);
        clazz.addExtendedType(baseClass);
        clazz.addImplementedType(implementsInterface + "<Boolean, Visitable>");
        addVisitExtensionNodeDispatch(cu, clazz, "Boolean", "Visitable", nodes, false);

        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            MethodDeclaration method = clazz.addMethod("visit", PUBLIC)
                    .addAnnotation("Override")
                    .setType("Boolean")
                    .addParameter(node.getTypeName(), "n")
                    .addParameter("Visitable", "arg");

            BlockStmt body = new BlockStmt();
            body.addStatement(f("final %s n2 = (%s) arg;", node.getTypeName(), node.getTypeName()));
            for (PropertyMetaModel field : node.getAllPropertyMetaModels()) {
                String getter = field.getGetterMethodName() + "()";
                if (field.getNodeReference().isPresent()) {
                    if (field.isNodeList()) {
                        body.addStatement(f("if (!nodesEquals(n.%s, n2.%s)) return false;", getter, getter));
                    } else {
                        body.addStatement(f("if (!nodeEquals(n.%s, n2.%s)) return false;", getter, getter));
                    }
                } else {
                    body.addStatement(f("if (!objEquals(n.%s, n2.%s)) return false;", getter, getter));
                }
            }
            body.addStatement("return true;");
            method.setBody(body);
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private void generateHashCodeVisitor(String className, String baseClass,
                                         String implementsInterface,
                                         List<BaseNodeMetaModel> nodes) {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(resolveBaseImport(baseClass));

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true);
        clazz.addExtendedType(baseClass);
        clazz.addImplementedType(implementsInterface + "<Integer, Void>");
        addVisitExtensionNodeDispatch(cu, clazz, "Integer", "Void", nodes, false);

        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            MethodDeclaration method = clazz.addMethod("visit", PUBLIC)
                    .addAnnotation("Override")
                    .setType("Integer")
                    .addParameter(node.getTypeName(), "n")
                    .addParameter("Void", "arg");

            SeparatedItemStringBuilder builder = new SeparatedItemStringBuilder("return ", "* 31 +", ";");
            List<PropertyMetaModel> props = node.getAllPropertyMetaModels();
            if (props.isEmpty()) {
                builder.append("0");
            } else {
                for (PropertyMetaModel field : props) {
                    String getter = field.getGetterMethodName() + "()";
                    if (field.getNodeReference().isPresent()) {
                        if (field.isOptional()) {
                            builder.append(f("(n.%s.isPresent()? n.%s.get().accept(this, arg):0)", getter, getter));
                        } else {
                            builder.append(f("(n.%s.accept(this, arg))", getter));
                        }
                    } else {
                        Class<?> type = field.getType();
                        if (type.equals(boolean.class)) {
                            builder.append(f("(n.%s?1:0)", getter));
                        } else if (type.equals(int.class)) {
                            builder.append(f("n.%s", getter));
                        } else {
                            builder.append(f("(n.%s.hashCode())", getter));
                        }
                    }
                }
            }
            method.setBody(new BlockStmt().addStatement(builder.toString()));
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private void generateModifierVisitor(String className, String baseClass,
                                         String implementsInterface,
                                         List<BaseNodeMetaModel> nodes) {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(resolveBaseImport(baseClass));
        cu.addImport("com.github.javaparser.ast.visitor.Visitable");
        cu.addImport("com.github.javaparser.ast.Node");
        cu.addImport("com.github.javaparser.ast.NodeList");

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true);
        clazz.addTypeParameter("A");
        clazz.addExtendedType(baseClass + "<A>");
        clazz.addImplementedType(implementsInterface + "<Visitable, A>");
        addVisitExtensionNodeDispatch(cu, clazz, "Visitable", "A", nodes, false);

        for (BaseNodeMetaModel node : nodes) {
            cu.addImport(node.getType().getName());
            addPropertyTypeImports(cu, node);
            MethodDeclaration method = clazz.addMethod("visit", PUBLIC)
                    .addAnnotation("Override")
                    .setType("Visitable")
                    .addParameter(node.getTypeName(), "n")
                    .addParameter("A", "arg");

            BlockStmt body = new BlockStmt();
            for (PropertyMetaModel field : node.getAllPropertyMetaModels()) {
                String getter = field.getGetterMethodName() + "()";
                String setter = field.getSetterMethodName();
                if (field.getNodeReference().isPresent()) {
                    if (field.isNodeList()) {
                        body.addStatement(f("NodeList<%s> %s = modifyList(n.%s, arg);",
                                field.getTypeNameGenerified(), field.getName(), getter));
                        body.addStatement(f("n.%s(%s);", setter, field.getName()));
                    } else if (field.isOptional()) {
                        body.addStatement(f("if (n.%s.isPresent()) { n.%s((%s) n.%s.get().accept(this, arg)); }",
                                getter, setter, field.getTypeNameGenerified(), getter));
                    } else {
                        body.addStatement(f("n.%s((%s) n.%s.accept(this, arg));",
                                setter, field.getTypeNameGenerified(), getter));
                    }
                }
            }
            body.addStatement("return n;");
            method.setBody(body);
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }
}
