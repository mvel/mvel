package org.mvel3.interpreter;

import org.antlr.v4.runtime.ParserRuleContext;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A class, record, enum or interface that a script declares, or an anonymous class. The JVM class has the fields,
 * constructors and methods of the declaration, so that it can extend any class and be used by any other code. Its code
 * is interpreted: each constructor and method calls {@link InterpretedObject.Code}.
 * <p>
 * The JVM class is made once for a declaration. An instance of this class goes with the variables that the code sees,
 * and so there is a new one each time the declaration is reached. The same holds for a type inside a class: one that is
 * not static sees the object around it, and has an instance of this class for each such object.
 * <p>
 * The types of one declaration refer to each other in any order. Their names are known first, and the {@link Loader}
 * makes each class when it is needed, as when another one extends it.
 */
public final class InterpretedClass implements InterpretedObject.Code {

    private record Parameter(String name, Type type, String text) {}

    private enum Kind {CLASS, RECORD, ENUM, INTERFACE}

    /** A constant of an enum, which can have a body of its own. */
    private record Constant(String name, Mvel3Parser.ArgumentsContext arguments, Mvel3Parser.ClassBodyContext body) {}

    /** A method or a constructor. It has either a body or is built in, as the accessor of a record is. */
    private static final class Member {
        final String          name;
        final List<Parameter> parameters;
        final Type            returnType;
        /** The return type as it is written, or null if it is not. */
        String                returnText;
        final int             access;
        final Mvel3Parser.BlockContext body;
        BiFunction<Object, Object[], Object> builtIn;
        /** Whether it is the constructor of a record that only has a body, and sets the fields after it. */
        boolean isCompact;
        /** The type parameters of a method or constructor that has its own, with their bounds. */
        Map<String, Type> generics = Map.of();
        /** A private method is not overridden. The method that is made for it is public, so that all code in the script can call it. */
        boolean isPrivate;

        Member(String name, List<Parameter> parameters, Type returnType, int access, Mvel3Parser.BlockContext body) {
            this.name       = name;
            this.parameters = parameters;
            this.returnType = returnType;
            this.access     = access;
            this.body       = body;
        }

        boolean isStatic() {
            return Modifier.isStatic(access);
        }

        String descriptor() {
            return Type.getMethodDescriptor(returnType, types());
        }

        Type[] types() {
            return parameters.stream().map(Parameter::type).toArray(Type[]::new);
        }
    }

    private record FieldDeclaration(String name, Type type, String text, boolean isStatic, boolean isFinal, boolean isConstant, Mvel3Parser.VariableInitializerContext value) {}

    private static final String CODE      = Type.getInternalName(InterpretedObject.Code.class);
    private static final String CODE_DESC = Type.getDescriptor(InterpretedObject.Code.class);
    private static final String FIELD     = "__code";
    private static final String STATICS   = "__statics";
    private static final String LOOKUP    = "__lookup";

    private static final java.util.concurrent.atomic.AtomicLong COUNTER = new java.util.concurrent.atomic.AtomicLong();

    /** What the constructor of an enum gets before its own arguments. No code can use these names. */
    private static final List<Parameter> NAME_AND_ORDINAL = List.of(new Parameter(" name", Type.getType(String.class), "String"),
                                                                    new Parameter(" ordinal", Type.INT_TYPE, "int"));

    private final String            expression;
    private final EvalContext       scope;
    private final Kind              kind;
    private final String            simpleName;
    private final String            internalName;
    private final boolean           isAnonymous;
    private final ParserRuleContext declaration;
    /** The class that this one is a member of, or null. */
    private final InterpretedClass  outerClass;
    /** Whether an object of this class belongs to one of the class around it. */
    private final boolean           isInner;
    private final Loader            loader;
    /** ACC_ABSTRACT and ACC_FINAL as the declaration says. */
    private int access;

    private final Map<String, Type>             typeParameters;
    private final Map<String, InterpretedClass> memberTypes;
    private final List<Member>                  constructors;
    private final List<Member>                  methods;
    private final List<FieldDeclaration>        fields;
    private final List<Parameter>               components;
    private final List<Constant>                constants;
    /** The field declarations and initializer blocks in their order: a FieldDeclaration or a ClassBodyDeclarationContext. */
    private final List<Object>                  initializers;

    /** For an anonymous class: what it extends or implements, and the code of that if it is an inner class of the script. */
    private Class<?>         parent;
    private InterpretedClass parentCode;

    private Class<?>               superType;
    private List<Class<?>>         interfaces;
    private List<InterpretedClass> parentCodes;
    private boolean                isBeingMade;

    private Class<?>             type;
    private MethodHandles.Lookup lookup;

    /**
     * @param fullName the name with its package if the class is declared in a file, or null
     * @param loader   the one of the other classes that are declared together with this one, or null
     */
    private InterpretedClass(Kind kind, String simpleName, InterpretedClass outerClass, boolean isInner, int access,
                             ParserRuleContext declaration, EvalContext scope, String expression, String fullName, Loader loader) {
        this.kind           = kind;
        this.scope          = outerClass == null ? scope : new ClassScope(outerClass.scope, outerClass, null);
        this.expression     = expression;
        this.simpleName     = simpleName;
        this.isAnonymous    = simpleName.isEmpty();
        this.declaration    = declaration;
        this.outerClass     = outerClass;
        this.isInner        = isInner;
        this.access         = access;
        this.typeParameters = new java.util.LinkedHashMap<>();
        this.memberTypes    = new java.util.LinkedHashMap<>();
        this.constructors   = new ArrayList<>();
        this.methods        = new ArrayList<>();
        this.fields         = new ArrayList<>();
        this.components     = new ArrayList<>();
        this.constants      = new ArrayList<>();
        this.initializers   = new ArrayList<>();
        if (outerClass != null) {
            this.loader  = outerClass.loader;
            internalName = outerClass.internalName + "$" + simpleName;
        } else {
            type         = scope.getClasses().get(declaration);
            this.loader  = type != null ? (Loader) type.getClassLoader() : loader != null ? loader : new Loader();
            internalName = type != null ? Type.getInternalName(type)
                                        : fullName != null ? fullName.replace('.', '/')
                                        : "org/mvel3/script" + COUNTER.incrementAndGet() + "/" + (isAnonymous ? "Anonymous" : simpleName);
        }
        this.loader.codes.putIfAbsent(getName(), this);
    }

    /** The code of an inner class for the object that it belongs to. */
    private InterpretedClass(InterpretedClass other, EvalContext scope) {
        this.scope          = scope;
        this.kind           = other.kind;
        this.expression     = other.expression;
        this.simpleName     = other.simpleName;
        this.internalName   = other.internalName;
        this.isAnonymous    = other.isAnonymous;
        this.declaration    = other.declaration;
        this.outerClass     = other.outerClass;
        this.isInner        = other.isInner;
        this.loader         = other.loader;
        this.access         = other.access;
        this.typeParameters = other.typeParameters;
        this.memberTypes    = other.memberTypes;
        this.constructors   = other.constructors;
        this.methods        = other.methods;
        this.fields         = other.fields;
        this.components     = other.components;
        this.constants      = other.constants;
        this.initializers   = other.initializers;
    }

    /**
     * A class that is declared in a file.
     *
     * @param name   the name of the class with its package
     * @param source what the file contains
     */
    public record InFile(String name, ParserRuleContext declaration, List<String> modifiers, String source) {}

    /**
     * Makes the classes of the files of a project, which may refer to each other in any order. They are declared in the
     * scope.
     */
    public static List<InterpretedClass> declareAll(List<InFile> written, EvalContext scope) {
        synchronized (scope.getClasses()) {
            List<InterpretedClass> result = new ArrayList<>();
            Loader                 loader = null;
            for (InFile file : written) {
                InterpretedClass declared = new InterpretedClass(file.declaration(), file.modifiers(), null, new EvalContext(scope),
                                                                 file.source(), file.name(), loader);
                loader = declared.loader;
                scope.declareClass(declared);
                result.add(declared);
            }
            // The JVM asks for the classes that one refers to as soon as it is used, so all of them have to be read before
            result.forEach(InterpretedClass::readMembers);
            result.forEach(InterpretedClass::makeDeclared);
            return result;
        }
    }

    /** The class for a declaration among the statements of a script. */
    static InterpretedClass declared(Mvel3Parser.LocalTypeDeclarationContext written, EvalContext scope, String expression) {
        List<String> modifiers = written.classOrInterfaceModifier().stream().map(ParserRuleContext::getText).toList();
        synchronized (scope.getClasses()) {
            ParserRuleContext declaration = written.getRuleContext(ParserRuleContext.class, written.classOrInterfaceModifier().size());
            return new InterpretedClass(declaration, modifiers, null, scope, expression, null, null).finish();
        }
    }

    /** @param parentCode the code of the class that it extends if that belongs to a certain object, or null */
    static InterpretedClass anonymous(Class<?> parent, InterpretedClass parentCode, Mvel3Parser.ClassBodyContext body,
                                      EvalContext scope, String expression) {
        synchronized (scope.getClasses()) {
            InterpretedClass result = new InterpretedClass(Kind.CLASS, "", null, false, 0, body, scope, expression, null, null);
            result.parent     = parent;
            result.parentCode = parentCode;
            result.readMemberTypes();
            return result.finish();
        }
    }

    private InterpretedClass(ParserRuleContext declaration, List<String> modifiers, InterpretedClass outerClass, EvalContext scope, String expression,
                             String fullName, Loader loader) {
        this(kindOf(declaration), declaration.getRuleContext(Mvel3Parser.IdentifierContext.class, 0).getText(), outerClass,
             outerClass != null && outerClass.kind != Kind.INTERFACE && kindOf(declaration) == Kind.CLASS && !modifiers.contains("static"),
             (modifiers.contains("abstract") ? Opcodes.ACC_ABSTRACT : 0)
             | (modifiers.contains("final") || kindOf(declaration) == Kind.RECORD ? Opcodes.ACC_FINAL : 0), declaration, scope, expression, fullName, loader);
        readMemberTypes();
    }

    private static Kind kindOf(ParserRuleContext declaration) {
        if (declaration instanceof Mvel3Parser.ClassDeclarationContext) {return Kind.CLASS;}
        if (declaration instanceof Mvel3Parser.RecordDeclarationContext) {return Kind.RECORD;}
        if (declaration instanceof Mvel3Parser.EnumDeclarationContext) {return Kind.ENUM;}
        if (declaration instanceof Mvel3Parser.InterfaceDeclarationContext) {return Kind.INTERFACE;}
        throw new IllegalArgumentException("Only a class, a record, an enum or an interface can be declared in a script");
    }

    private InterpretedClass finish() {
        readMembers();
        makeDeclared();
        return this;
    }

    private void makeDeclared() {
        if (type == null) {
            try {
                make();
            } catch (LinkageError e) { // such as a final method that is overridden
                throw new IllegalArgumentException(e.getMessage(), e);
            }
            scope.getClasses().put(declaration, type);
        }
    }

    private void make() {
        getType();
        if (kind != Kind.INTERFACE && (access & Opcodes.ACC_ABSTRACT) == 0) {checkImplemented();}
        memberTypes.values().forEach(InterpretedClass::make);
    }

    // ---- reading the declaration

    /** The types that this one extends and implements, as they are written. The first is the class, if there is one. */
    private List<Mvel3Parser.TypeTypeContext> writtenParents() {
        List<Mvel3Parser.TypeTypeContext> result = new ArrayList<>();
        if (declaration instanceof Mvel3Parser.ClassDeclarationContext written) {
            if (written.EXTENDS() != null) {result.add(written.typeType());}
            if (written.IMPLEMENTS() != null) {result.addAll(written.typeList(0).typeType());}
        } else if (declaration instanceof Mvel3Parser.RecordDeclarationContext written) {
            if (written.IMPLEMENTS() != null) {result.addAll(written.typeList().typeType());}
        } else if (declaration instanceof Mvel3Parser.EnumDeclarationContext written) {
            if (written.IMPLEMENTS() != null) {result.addAll(written.typeList().typeType());}
        } else if (declaration instanceof Mvel3Parser.InterfaceDeclarationContext written) {
            if (written.EXTENDS() != null) {result.addAll(written.typeList(0).typeType());}
        }
        return result;
    }

    /** The superclass, which is Object for an interface. */
    private Class<?> superType() {
        resolveParents();
        return superType;
    }

    private List<Class<?>> interfaces() {
        resolveParents();
        return interfaces;
    }

    private void resolveParents() {
        if (interfaces != null) {return;}
        List<Class<?>> all = new ArrayList<>();
        if (type != null) {
            all.addAll(List.of(type.getInterfaces()));
            all.remove(InterpretedObject.class);
            superType = type.getSuperclass() == null ? Object.class : type.getSuperclass();
        } else {
            if (parent != null) {all.add(parent);}
            writtenParents().forEach(written -> all.add(scope.resolveClass(InterpreterValidator.withoutGenerics(written.getText()))));
            boolean hasClass = parent != null ? !parent.isInterface()
                                              : declaration instanceof Mvel3Parser.ClassDeclarationContext written && written.EXTENDS() != null;
            superType = hasClass ? all.remove(0) : kind == Kind.RECORD ? Record.class : kind == Kind.ENUM ? Enum.class : Object.class;
        }
        interfaces = all;
    }

    /** Those of the parents that the script declares. */
    private List<InterpretedClass> parentCodes() {
        if (parentCodes == null) {
            List<InterpretedClass> found = new ArrayList<>();
            if (parent != null) {found.add(firstCodeOf(parent));}
            writtenParents().forEach(written -> found.add(scope.findLocal(InterpreterValidator.withoutGenerics(written.getText()))));
            found.removeIf(Objects::isNull);
            parentCodes = found;
        }
        return parentCodes;
    }

    /** Finds the names of the types in this one, before anything uses them. */
    private void readMemberTypes() {
        if (declaration instanceof Mvel3Parser.InterfaceDeclarationContext written) {
            for (Mvel3Parser.InterfaceBodyDeclarationContext member : written.interfaceBody().interfaceBodyDeclaration()) {
                if (member.interfaceMemberDeclaration() != null) {
                    addMemberType(member.interfaceMemberDeclaration().getRuleContext(ParserRuleContext.class, 0), member.modifier());
                }
            }
        } else {
            for (Mvel3Parser.ClassBodyDeclarationContext member : body()) {
                if (member.memberDeclaration() != null) {
                    addMemberType(member.memberDeclaration().getRuleContext(ParserRuleContext.class, 0), member.modifier());
                }
            }
        }
    }

    private void addMemberType(ParserRuleContext member, List<Mvel3Parser.ModifierContext> modifiers) {
        if (member instanceof Mvel3Parser.ClassDeclarationContext || member instanceof Mvel3Parser.RecordDeclarationContext
            || member instanceof Mvel3Parser.EnumDeclarationContext || member instanceof Mvel3Parser.InterfaceDeclarationContext) {
            InterpretedClass inner = new InterpretedClass(member, modifiers.stream().map(ParserRuleContext::getText).toList(), this, null, expression, null, null);
            if (memberTypes.put(inner.simpleName, inner) != null) {
                throw new IllegalArgumentException("Class " + inner.simpleName + " is already defined in class " + simpleName);
            }
        } else if (member instanceof Mvel3Parser.AnnotationTypeDeclarationContext) {
            throw new IllegalArgumentException("An annotation cannot be declared in a script: " + member.getText());
        }
    }

    private List<Mvel3Parser.ClassBodyDeclarationContext> body() {
        if (declaration instanceof Mvel3Parser.ClassDeclarationContext written) {return written.classBody().classBodyDeclaration();}
        if (declaration instanceof Mvel3Parser.RecordDeclarationContext written) {return written.recordBody().classBodyDeclaration();}
        if (declaration instanceof Mvel3Parser.EnumDeclarationContext written) {
            return written.enumBodyDeclarations() == null ? List.of() : written.enumBodyDeclarations().classBodyDeclaration();
        }
        return ((Mvel3Parser.ClassBodyContext) declaration).classBodyDeclaration();
    }

    private void readMembers() {
        if (declaration instanceof Mvel3Parser.InterfaceDeclarationContext written) {
            readTypeParameters(written.typeParameters(), typeParameters);
            readInterface(written.interfaceBody());
        } else if (declaration instanceof Mvel3Parser.RecordDeclarationContext written) {
            readTypeParameters(written.typeParameters(), typeParameters);
            if (written.recordHeader().recordComponentList() != null) {
                for (Mvel3Parser.RecordComponentContext component : written.recordHeader().recordComponentList().recordComponent()) {
                    String text = component.typeType().getText() + (component.ELLIPSIS() != null ? "[]" : "");
                    components.add(new Parameter(component.identifier().getText(), typeOf(text, Map.of()), text));
                }
            }
            components.forEach(component -> fields.add(new FieldDeclaration(component.name(), component.type(), component.text(), false, true, false, null)));
            readBody(body());
            addRecordMembers(written.recordBody());
        } else if (declaration instanceof Mvel3Parser.EnumDeclarationContext written) {
            if (written.enumConstants() != null) {
                for (Mvel3Parser.EnumConstantContext constant : written.enumConstants().enumConstant()) {
                    constants.add(new Constant(constant.identifier().getText(), constant.arguments(), constant.classBody()));
                }
            }
            if (!constants.isEmpty() && constants.stream().allMatch(constant -> constant.body() != null)) {
                access |= Opcodes.ACC_ABSTRACT; // it may leave methods to them
            }
            readBody(body());
            if (constructors.isEmpty()) {
                constructors.add(new Member("<init>", NAME_AND_ORDINAL, Type.VOID_TYPE, Opcodes.ACC_PUBLIC, null));
            }
            addEnumMembers();
        } else {
            if (declaration instanceof Mvel3Parser.ClassDeclarationContext written) {readTypeParameters(written.typeParameters(), typeParameters);}
            readBody(body());
            if (constructors.isEmpty() && !isAnonymous) {
                constructors.add(new Member("<init>", List.of(), Type.VOID_TYPE, Opcodes.ACC_PUBLIC, null));
            }
        }
        memberTypes.values().forEach(InterpretedClass::readMembers);
    }

    private void readInterface(Mvel3Parser.InterfaceBodyContext body) {
        for (Mvel3Parser.InterfaceBodyDeclarationContext written : body.interfaceBodyDeclaration()) {
            Mvel3Parser.InterfaceMemberDeclarationContext member = written.interfaceMemberDeclaration();
            if (member == null) {continue;}
            Set<String> modifiers = written.modifier().stream().map(ParserRuleContext::getText).collect(Collectors.toSet());
            if (member.constDeclaration() != null) {
                String type = member.constDeclaration().typeType().getText();
                for (Mvel3Parser.ConstantDeclaratorContext constant : member.constDeclaration().constantDeclarator()) {
                    String text = type + "[]".repeat(constant.LBRACK().size());
                    fields.add(new FieldDeclaration(constant.identifier().getText(), typeOf(text, Map.of()), text, true, true, false, constant.variableInitializer()));
                }
            } else if (member.interfaceMethodDeclaration() != null) {
                member.interfaceMethodDeclaration().interfaceMethodModifier().forEach(modifier -> modifiers.add(modifier.getText()));
                addInterfaceMethod(member.interfaceMethodDeclaration().interfaceCommonBodyDeclaration(), Map.of(), modifiers);
            } else if (member.genericInterfaceMethodDeclaration() != null) {
                member.genericInterfaceMethodDeclaration().interfaceMethodModifier().forEach(modifier -> modifiers.add(modifier.getText()));
                Map<String, Type> generics = new HashMap<>();
                readTypeParameters(member.genericInterfaceMethodDeclaration().typeParameters(), generics);
                addInterfaceMethod(member.genericInterfaceMethodDeclaration().interfaceCommonBodyDeclaration(), generics, modifiers);
            }
        }
    }

    private void addInterfaceMethod(Mvel3Parser.InterfaceCommonBodyDeclarationContext method, Map<String, Type> generics, Set<String> modifiers) {
        addMethod(method.identifier().getText(), method.typeTypeOrVoid(), method.LBRACK().size(), method.formalParameters(),
                  method.methodBody().block(), generics, modifiers.contains("static"), modifiers.contains("private"));
    }

    private void addEnumMembers() {
        Type self = Type.getObjectType(internalName);
        addBuiltIn("values", Type.getType("[" + self.getDescriptor()), List.of(), Opcodes.ACC_STATIC, (none, args) -> {
            Object result = java.lang.reflect.Array.newInstance(getType(), constants.size());
            for (int i = 0; i < constants.size(); i++) {
                java.lang.reflect.Array.set(result, i, read(null, constants.get(i).name()));
            }
            return result;
        });
        addBuiltIn("valueOf", self, List.of(new Parameter("name", Type.getType(String.class), "String")), Opcodes.ACC_STATIC,
                   (none, args) -> valueOf(getType(), (String) args[0]));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object valueOf(Class type, String name) {
        return Enum.valueOf(type, name);
    }

    private void readTypeParameters(Mvel3Parser.TypeParametersContext parameters, Map<String, Type> into) {
        if (parameters == null) {return;}
        for (Mvel3Parser.TypeParameterContext parameter : parameters.typeParameter()) {
            Type bound = parameter.typeBound() == null ? Type.getType(Object.class) : typeOf(parameter.typeBound().typeType(0).getText(), into);
            into.put(parameter.identifier().getText(), bound);
        }
    }

    private void readBody(List<Mvel3Parser.ClassBodyDeclarationContext> body) {
        for (Mvel3Parser.ClassBodyDeclarationContext declaration : body) {
            if (declaration.block() != null) {
                initializers.add(declaration);
                continue;
            }
            Mvel3Parser.MemberDeclarationContext member = declaration.memberDeclaration();
            if (member == null) {continue;}
            boolean isStatic  = declaration.modifier().stream().anyMatch(modifier -> modifier.getText().equals("static"));
            boolean isPrivate = declaration.modifier().stream().anyMatch(modifier -> modifier.getText().equals("private"));
            boolean isFinal   = declaration.modifier().stream().anyMatch(modifier -> modifier.getText().equals("final"));
            if (member.fieldDeclaration() != null) {
                String written = member.fieldDeclaration().typeType().getText();
                for (Mvel3Parser.VariableDeclaratorContext variable : member.fieldDeclaration().variableDeclarators().variableDeclarator()) {
                    String text = written + "[]".repeat(variable.variableDeclaratorId().LBRACK().size());
                    FieldDeclaration field = new FieldDeclaration(variable.variableDeclaratorId().identifier().getText(), typeOf(text, Map.of()),
                                                                  text, isStatic, isFinal, isFinal && isConstant(variable.variableInitializer()),
                                                                  variable.variableInitializer());
                    fields.add(field);
                    initializers.add(field);
                }
            } else if (member.methodDeclaration() != null) {
                addMethod(member.methodDeclaration(), Map.of(), isStatic, isPrivate);
            } else if (member.genericMethodDeclaration() != null) {
                Map<String, Type> generics = new HashMap<>();
                readTypeParameters(member.genericMethodDeclaration().typeParameters(), generics);
                addMethod(member.genericMethodDeclaration().methodDeclaration(), generics, isStatic, isPrivate);
            } else if (member.constructorDeclaration() != null) {
                addConstructor(member.constructorDeclaration(), Map.of());
            } else if (member.genericConstructorDeclaration() != null) {
                Map<String, Type> generics = new HashMap<>();
                readTypeParameters(member.genericConstructorDeclaration().typeParameters(), generics);
                addConstructor(member.genericConstructorDeclaration().constructorDeclaration(), generics);
            }
        }
    }

    /** Whether the value of a field is made of literals only. Java then knows it before the class is initialised. */
    private static boolean isConstant(Mvel3Parser.VariableInitializerContext value) {
        return value != null && value.expression() != null && isLiteral(value.expression());
    }

    /** Stands for a type of which nothing is known. */
    private static final java.lang.reflect.Type UNKNOWN = List.class.getTypeParameters()[0];

    /**
     * The type of a field, or what a method returns, as the script writes it. The JVM class only has it without
     * most type arguments.
     *
     * @param owner the type that has the member, whose type arguments stand for the type parameters
     * @return the type, or null if the member is not one that a script declares with a type
     */
    static java.lang.reflect.Type writtenType(java.lang.reflect.Member member, java.lang.reflect.Type owner) {
        InterpretedClass code = firstCodeOf(member.getDeclaringClass());
        if (code == null) {return null;}
        Set<String> generics = Set.of();
        String      text     = null;
        if (member instanceof Field) {
            text = code.fields.stream().filter(field -> field.name().equals(member.getName())).findFirst().map(FieldDeclaration::text).orElse(null);
        } else if (member instanceof Method method) {
            Member declared = code.methods.stream().filter(m -> m.name.equals(method.getName()) && m.descriptor().equals(Type.getMethodDescriptor(method)))
                                          .findFirst().orElse(null);
            if (declared != null) {
                generics = declared.generics.keySet();
                text     = declared.returnText;
            }
            if (text == null && method.getParameterCount() == 0) { // the accessor of a record
                text = code.components.stream().filter(component -> component.name().equals(method.getName())).findFirst().map(Parameter::text).orElse(null);
            }
        }
        return text == null ? null : code.resolveWritten(text, code.argumentsIn(owner), generics);
    }

    private java.lang.reflect.Type resolveWritten(String text, Map<String, java.lang.reflect.Type> arguments, Set<String> generics) {
        if (generics.contains(text)) {return UNKNOWN;} // Java infers it from the call
        if (arguments.containsKey(text)) {return arguments.get(text);}
        if (typeParameters.containsKey(text)) {
            Class<?> bound = classOf(typeParameters.get(text));
            return bound == Object.class ? UNKNOWN : bound;
        }
        try {
            return EvalContext.withTypeArguments(inside().resolveClassOrVariable(InterpreterValidator.withoutGenerics(text)), text,
                                                 argument -> resolveWritten(argument, arguments, generics));
        } catch (RuntimeException e) {
            return UNKNOWN;
        }
    }

    /** What the type parameters of this class stand for in a type that is this class, or extends it. */
    private Map<String, java.lang.reflect.Type> argumentsIn(java.lang.reflect.Type type) {
        Map<String, java.lang.reflect.Type> arguments = new HashMap<>();
        if (parentOf(type, getType()) instanceof FunctionalTypes.Parameterized parameterized && parameterized.arguments().size() == typeParameters.size()) {
            int i = 0;
            for (String name : typeParameters.keySet()) {arguments.put(name, parameterized.arguments().get(i++));}
        }
        return arguments;
    }

    /**
     * The type that a type extends or implements, with its type arguments. The JVM class of a script does not have them.
     *
     * @return the parent, or the first one on the way to it that no script declares
     */
    static java.lang.reflect.Type parentOf(java.lang.reflect.Type type, Class<?> parent) {
        InterpretedClass code = firstCodeOf(FunctionalTypes.rawClass(type));
        if (code == null || code.getType() == parent) {return type;}
        Map<String, java.lang.reflect.Type> arguments = code.argumentsIn(type);
        for (ParserRuleContext written : code.isAnonymous ? code.createdName() : code.writtenParents()) {
            java.lang.reflect.Type extended = code.resolveWritten(written.getText(), arguments, Set.of());
            if (parent.isAssignableFrom(FunctionalTypes.rawClass(extended))) {return parentOf(extended, parent);}
        }
        return type;
    }

    /** What an anonymous class extends, as it is written, or nothing if it is the body of a constant or of an inner class. */
    private List<ParserRuleContext> createdName() {
        return declaration.getParent() != null && declaration.getParent().getParent() instanceof Mvel3Parser.CreatorContext creator
               && creator.createdName() != null ? List.of(creator.createdName()) : List.of();
    }

    /** The fields whose value is a constant expression, as far as anything has asked. */
    private final Map<String, Boolean> constantFields = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether the field is a constant, which has a constant expression as its value. */
    boolean isConstant(String name) {
        Boolean known = constantFields.get(name);
        if (known != null) {return known;}
        constantFields.put(name, false); // in case it depends on itself
        boolean isConstant = fields.stream().anyMatch(
                field -> field.name().equals(name) && field.isFinal() && Constants.isConstantType(field.type().getClassName())
                         && field.value() != null && field.value().expression() != null
                         && Constants.isConstant(field.value().expression(), new ClassScope(scope, this, null)));
        constantFields.put(name, isConstant);
        return isConstant;
    }

    private static boolean isLiteral(ParserRuleContext expression) {
        return expression instanceof Mvel3Parser.LiteralContext
               || (expression instanceof Mvel3Parser.PrimaryExpressionContext || expression instanceof Mvel3Parser.PrimaryContext
                   || expression instanceof Mvel3Parser.UnaryOperatorExpressionContext || expression instanceof Mvel3Parser.BinaryOperatorExpressionContext)
                  && expression.getRuleContexts(ParserRuleContext.class).stream().allMatch(InterpretedClass::isLiteral)
                  && expression.getRuleContexts(ParserRuleContext.class).size() > 0;
    }

    private void addMethod(Mvel3Parser.MethodDeclarationContext method, Map<String, Type> generics, boolean isStatic, boolean isPrivate) {
        addMethod(method.identifier().getText(), method.typeTypeOrVoid(), method.LBRACK().size(), method.formalParameters(),
                  method.methodBody().block(), generics, isStatic, isPrivate);
    }

    private void addMethod(String name, Mvel3Parser.TypeTypeOrVoidContext written, int dimensions, Mvel3Parser.FormalParametersContext parameters,
                           Mvel3Parser.BlockContext body, Map<String, Type> generics, boolean isStatic, boolean isPrivate) {
        boolean isVoid = written.VOID() != null;
        String  type   = isVoid ? "void" : written.getText() + "[]".repeat(dimensions);
        int     access = (isPrivate && kind == Kind.INTERFACE ? Opcodes.ACC_PRIVATE : Opcodes.ACC_PUBLIC) | (isStatic ? Opcodes.ACC_STATIC : 0)
                         | varArgs(parameters) | (body == null ? Opcodes.ACC_ABSTRACT : 0);
        Member member = new Member(name, parameters(parameters, generics), isVoid ? Type.VOID_TYPE : typeOf(type, generics), access, body);
        member.returnText = isVoid ? null : type;
        member.generics   = generics;
        member.isPrivate  = isPrivate && kind != Kind.INTERFACE;
        methods.add(member);
    }

    private void addConstructor(Mvel3Parser.ConstructorDeclarationContext constructor, Map<String, Type> generics) {
        List<Parameter> parameters = parameters(constructor.formalParameters(), generics);
        if (kind == Kind.ENUM) {parameters = Stream.concat(NAME_AND_ORDINAL.stream(), parameters.stream()).toList();}
        Member member = new Member("<init>", parameters, Type.VOID_TYPE,
                                   Opcodes.ACC_PUBLIC | varArgs(constructor.formalParameters()), constructor.constructorBody);
        member.generics = generics;
        constructors.add(member);
    }

    private static List<Mvel3Parser.FormalParameterContext> formalParameters(Mvel3Parser.FormalParametersContext written) {
        List<Mvel3Parser.FormalParameterContext> result = new ArrayList<>();
        if (written.formalParameter() != null) {result.add(written.formalParameter());}
        if (written.formalParameterList() != null) {result.addAll(written.formalParameterList().formalParameter());}
        return result;
    }

    private static int varArgs(Mvel3Parser.FormalParametersContext written) {
        return formalParameters(written).stream().anyMatch(parameter -> parameter.ELLIPSIS() != null) ? Opcodes.ACC_VARARGS : 0;
    }

    private List<Parameter> parameters(Mvel3Parser.FormalParametersContext written, Map<String, Type> generics) {
        return formalParameters(written).stream().map(parameter -> {
            String text = parameter.typeType().getText() + "[]".repeat(parameter.variableDeclaratorId().LBRACK().size())
                          + (parameter.ELLIPSIS() != null ? "[]" : "");
            return new Parameter(parameter.variableDeclaratorId().identifier().getText(), typeOf(text, generics), text);
        }).toList();
    }

    private Type typeOf(String text, Map<String, Type> generics) {
        String name = InterpreterValidator.withoutGenerics(text);
        if (name.endsWith("[]")) {
            return Type.getType("[" + typeOf(name.substring(0, name.length() - 2), generics).getDescriptor());
        }
        if (generics.containsKey(name)) {return generics.get(name);}
        if (typeParameters.containsKey(name)) {return typeParameters.get(name);}
        InterpretedClass local = inside().findLocal(name); // whose class may not have been made yet
        if (local != null) {return Type.getObjectType(local.internalName);}
        for (InterpretedClass outer = outerClass; outer != null; outer = outer.outerClass) {
            if (outer.typeParameters.containsKey(name)) {return outer.typeParameters.get(name);}
        }
        return Type.getType(scope.resolveClassOrVariable(name)); // it may be a type parameter of a class around this one
    }

    /** What static code of this class sees. */
    private ClassScope inside() {
        return new ClassScope(scope, this, null);
    }

    /** The type with its type arguments, if it is a functional interface that has any, or null. */
    private java.lang.reflect.Type functionalType(String text) {
        if (text == null || text.indexOf('<') < 0) {return null;}
        try {
            return inside().resolveType(text) instanceof FunctionalTypes.Parameterized functional ? functional : null;
        } catch (IllegalArgumentException e) {
            return null; // such as the class itself, or an array
        }
    }

    /** The type as a class file describes it. With its type arguments, a lambda for it can take and return others. */
    private String signature(Type type, String text) {
        boolean isOfScript = text != null && inside().findLocal(InterpreterValidator.withoutGenerics(text)) != null;
        java.lang.reflect.Type functional = isOfScript ? null : functionalType(text);
        return functional == null ? type.getDescriptor() : signature(functional);
    }

    private static String signature(java.lang.reflect.Type type) {
        Class<?> raw = FunctionalTypes.rawClass(type);
        if (InterpretedObject.class.isAssignableFrom(raw)) {return "Ljava/lang/Object;";} // a class of the script has no name to find it by
        return type instanceof FunctionalTypes.Parameterized functional
               ? "L" + Type.getInternalName(raw) + "<" + functional.arguments().stream().map(InterpretedClass::signature).collect(Collectors.joining()) + ">;"
               : Type.getDescriptor(raw);
    }

    private String signature(Member member) {
        return "(" + (member.name.equals("<init>") ? CODE_DESC : "")
               + member.parameters.stream().map(parameter -> signature(parameter.type(), parameter.text())).collect(Collectors.joining())
               + ")" + signature(member.returnType, member.returnText);
    }

    private void addRecordMembers(Mvel3Parser.RecordBodyContext body) {
        Type[] types = components.stream().map(Parameter::type).toArray(Type[]::new);
        if (constructors.stream().noneMatch(constructor -> Arrays.equals(constructor.types(), types))) {
            Mvel3Parser.BlockContext code = body.compactConstructorDeclaration().isEmpty()
                                            ? null : body.compactConstructorDeclaration(0).constructorBody;
            Member canonical = new Member("<init>", List.copyOf(components), Type.VOID_TYPE, Opcodes.ACC_PUBLIC, code);
            canonical.isCompact = true;
            constructors.add(canonical);
        }
        for (Parameter component : components) {
            addBuiltIn(component.name(), component.type(), List.of(), (self, args) -> read(self, component.name()));
        }
        addBuiltIn("toString", Type.getType(String.class), List.of(), (self, args) -> components.stream()
                .map(component -> component.name() + "=" + read(self, component.name())).collect(Collectors.joining(", ", simpleName + "[", "]")));
        addBuiltIn("hashCode", Type.INT_TYPE, List.of(), (self, args) -> components.stream()
                .map(component -> Objects.hashCode(read(self, component.name()))).reduce(0, (hash, next) -> 31 * hash + next));
        addBuiltIn("equals", Type.BOOLEAN_TYPE, List.of(new Parameter("other", Type.getType(Object.class), "Object")), (self, args) ->
                getType().isInstance(args[0]) && components.stream().allMatch(
                        component -> Objects.equals(read(self, component.name()), read(args[0], component.name()))));
    }

    private void addBuiltIn(String name, Type returnType, List<Parameter> parameters, BiFunction<Object, Object[], Object> code) {
        addBuiltIn(name, returnType, parameters, 0, code);
    }

    private void addBuiltIn(String name, Type returnType, List<Parameter> parameters, int access, BiFunction<Object, Object[], Object> code) {
        Member member = new Member(name, parameters, returnType, Opcodes.ACC_PUBLIC | access, null);
        member.builtIn = code;
        if (methods.stream().noneMatch(method -> method.name.equals(name) && Arrays.equals(method.types(), member.types()))) {
            methods.add(member);
        }
    }

    private Object read(Object self, String field) {
        try {
            return getType().getField(field).get(self);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- making the class

    /** The name with its package. */
    public String getName() {
        return internalName.replace('/', '.');
    }

    /** The JVM class, which is made if there is none yet. */
    public Class<?> getType() {
        if (type == null) {
            try {
                type = loader.loadClass(getName());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }
        return type;
    }

    private MethodHandles.Lookup lookup() {
        if (lookup == null) {
            try {
                lookup = (MethodHandles.Lookup) getType().getMethod(LOOKUP).invoke(null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        return lookup;
    }

    /** The code for the static members of a class, which its static initializer asks for. */
    public static InterpretedObject.Code codeFor(Class<?> type) {
        return firstCodeOf(type);
    }

    /** What the class was made from, or null if it is not a class of a script. */
    static InterpretedClass firstCodeOf(Class<?> type) {
        return type.getClassLoader() instanceof Loader loader ? loader.codes.get(type.getName()) : null;
    }

    private void checkImplemented() {
        for (Method method : type.getMethods()) {
            if (Modifier.isAbstract(method.getModifiers())) {
                throw new IllegalArgumentException((isAnonymous ? "An anonymous class" : "Class " + simpleName) + " does not implement "
                                                   + method.getDeclaringClass().getName() + "." + method.getName());
            }
        }
    }

    /**
     * Makes the class of a declaration and of the types in it, and finds the classes that they refer to, which may come
     * from different class loaders.
     */
    private final class Loader extends ClassLoader {
        private final Set<ClassLoader>              loaders = new LinkedHashSet<>();
        private final Map<String, InterpretedClass> codes   = new java.util.concurrent.ConcurrentHashMap<>();

        Loader() {
            super(InterpretedClass.class.getClassLoader());
            loaders.add(scope.getClassLoader());
            scope.localClasses().map(local -> local.loader).forEach(loaders::add);
        }

        private Class<?> make(String name, InterpretedClass code) {
            if (code.isBeingMade) {throw new IllegalArgumentException("Class " + code.simpleName + " extends itself");}
            code.isBeingMade = true;
            try {
                Stream.concat(Stream.of(code.superType()), code.interfaces().stream()).map(Class::getClassLoader)
                      .filter(loader -> loader != null && loader != this).forEach(loaders::add);
                byte[] bytes = code.generate();
                return defineClass(name, bytes, 0, bytes.length);
            } finally {
                code.isBeingMade = false;
            }
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            InterpretedClass code = codes.get(name);
            if (code != null) {return make(name, code);}
            for (ClassLoader loader : loaders) {
                if (loader == null) {continue;}
                try {
                    return loader.loadClass(name);
                } catch (ClassNotFoundException e) {
                    // the next one may have it
                }
            }
            throw new ClassNotFoundException(name);
        }
    }

    private int accessFlags() {
        return Opcodes.ACC_PUBLIC | access | switch (kind) {
            case CLASS -> 0;
            case RECORD -> Opcodes.ACC_RECORD;
            case ENUM -> Opcodes.ACC_ENUM;
            case INTERFACE -> Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        };
    }

    /** Says which class this one is in, so that it has the simple name that it is declared with. */
    private void writeMemberType(ClassWriter writer) {
        int flags = accessFlags() & ~Opcodes.ACC_RECORD | (isInner ? 0 : Opcodes.ACC_STATIC);
        writer.visitInnerClass(internalName, outerClass.internalName, simpleName, flags);
    }

    private byte[] generate() {
        boolean isInterface = kind == Kind.INTERFACE;
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                return "java/lang/Object";
            }
        };
        String[] implemented = Stream.concat(interfaces().stream(), Stream.of(InterpretedObject.class)).distinct().map(Type::getInternalName).toArray(String[]::new);
        writer.visit(Opcodes.V17, accessFlags() | (isInterface ? 0 : Opcodes.ACC_SUPER), internalName, null,
                     Type.getInternalName(superType()), implemented);
        for (Parameter component : components) {
            writer.visitRecordComponent(component.name(), component.type().getDescriptor(), null).visitEnd();
        }
        if (isAnonymous) { // so that its simple name is empty
            writer.visitOuterClass(Type.getInternalName(InterpretedClass.class), null, null);
            writer.visitInnerClass(internalName, null, null, 0);
        } else if (outerClass != null) {
            writeMemberType(writer);
        } else {
            writer.visitOuterClass(Type.getInternalName(InterpretedClass.class), null, null);
            writer.visitInnerClass(internalName, null, simpleName, accessFlags() & ~Opcodes.ACC_RECORD);
        }
        memberTypes.values().forEach(member -> member.writeMemberType(writer));
        int constant = isInterface ? Opcodes.ACC_FINAL : 0;
        if (!isInterface) {writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, FIELD, CODE_DESC, null, null).visitEnd();}
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC | constant, STATICS, CODE_DESC, null, null).visitEnd();
        for (Constant value : constants) {
            writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_ENUM, value.name(), "L" + internalName + ";", null, null).visitEnd();
        }
        for (FieldDeclaration field : fields) {
            writer.visitField(Opcodes.ACC_PUBLIC | constant | (field.isStatic() ? Opcodes.ACC_STATIC : 0), field.name(), field.type().getDescriptor(),
                              signature(field.type(), field.text()), null).visitEnd();
        }
        writeLookup(writer);
        writeStaticInitializer(writer);
        if (isAnonymous) {
            writeConstructor(writer, 0, new Type[]{Type.getType(Object[].class)}, null, Opcodes.ACC_PUBLIC, false);
        }
        for (int i = 0; i < constructors.size(); i++) {
            writeConstructor(writer, i, constructors.get(i).types(), signature(constructors.get(i)), constructors.get(i).access, callsThis(constructors.get(i)));
        }
        Set<String> written = new java.util.HashSet<>();
        for (Member method : methods) {
            written.add(method.name + method.descriptor());
        }
        for (int i = 0; i < methods.size(); i++) {
            Member method = methods.get(i);
            writeMethod(writer, i, method, method.descriptor(), method.access);
            if (method.isStatic() || (method.access & Opcodes.ACC_PRIVATE) != 0) {continue;}
            for (Method overridden : overriddenBy(method)) {
                String descriptor = Type.getMethodDescriptor(overridden);
                if (written.add(method.name + descriptor)) {
                    writeMethod(writer, i, method, descriptor, Opcodes.ACC_PUBLIC | Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC);
                }
            }
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private void writeLookup(ClassWriter writer) {
        String        descriptor = Type.getMethodDescriptor(Type.getType(MethodHandles.Lookup.class));
        MethodVisitor code       = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, LOOKUP, descriptor, null, null);
        code.visitCode();
        code.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/invoke/MethodHandles", "lookup", descriptor, false);
        code.visitInsn(Opcodes.ARETURN);
        code.visitMaxs(0, 0);
        code.visitEnd();
    }

    private void writeStaticInitializer(ClassWriter writer) {
        MethodVisitor code = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        code.visitCode();
        code.visitLdcInsn(Type.getObjectType(internalName));
        code.visitMethodInsn(Opcodes.INVOKESTATIC, Type.getInternalName(InterpretedClass.class), "codeFor", "(Ljava/lang/Class;)" + CODE_DESC, false);
        code.visitFieldInsn(Opcodes.PUTSTATIC, internalName, STATICS, CODE_DESC);
        if (kind == Kind.INTERFACE) { // only this method can set its fields
            for (int i = 0; i < fields.size(); i++) {
                code.visitFieldInsn(Opcodes.GETSTATIC, internalName, STATICS, CODE_DESC);
                code.visitInsn(Opcodes.ACONST_NULL);
                push(code, methods.size() + i);
                loadArguments(code, new Type[0], 0);
                code.visitMethodInsn(Opcodes.INVOKEINTERFACE, CODE, "call", "(Ljava/lang/Object;I[Ljava/lang/Object;)Ljava/lang/Object;", true);
                unbox(code, fields.get(i).type());
                code.visitFieldInsn(Opcodes.PUTSTATIC, internalName, fields.get(i).name(), fields.get(i).type().getDescriptor());
            }
        } else {
            code.visitFieldInsn(Opcodes.GETSTATIC, internalName, STATICS, CODE_DESC);
            code.visitInsn(Opcodes.ACONST_NULL);
            code.visitMethodInsn(Opcodes.INVOKEINTERFACE, CODE, "initialize", "(Ljava/lang/Object;)V", true);
        }
        code.visitInsn(Opcodes.RETURN);
        code.visitMaxs(0, 0);
        code.visitEnd();
    }

    /** The arguments for super(...) are only known when the code runs, and so is which constructor they fit. */
    private void writeConstructor(ClassWriter writer, int number, Type[] parameters, String signature, int access, boolean callsThis) {
        Type[] all = Stream.concat(Stream.of(Type.getType(InterpretedObject.Code.class)), Stream.of(parameters)).toArray(Type[]::new);
        MethodVisitor code = writer.visitMethod(access, "<init>", Type.getMethodDescriptor(Type.VOID_TYPE, all), signature, null);
        code.visitCode();
        int arguments = Type.getArgumentsAndReturnSizes(Type.getMethodDescriptor(Type.VOID_TYPE, all)) >> 2;
        code.visitVarInsn(Opcodes.ALOAD, 0);
        code.visitVarInsn(Opcodes.ALOAD, 1);
        code.visitFieldInsn(Opcodes.PUTFIELD, internalName, FIELD, CODE_DESC);
        code.visitVarInsn(Opcodes.ALOAD, 1);
        push(code, number);
        loadArguments(code, parameters, 2);
        code.visitMethodInsn(Opcodes.INVOKEINTERFACE, CODE, "superArguments", "(I[Ljava/lang/Object;)[Ljava/lang/Object;", true);
        code.visitVarInsn(Opcodes.ASTORE, arguments);

        String       owner   = callsThis ? internalName : Type.getInternalName(superType());
        List<Type[]> targets = callsThis
                               ? constructors.stream().map(c -> Stream.concat(Stream.of(Type.getType(InterpretedObject.Code.class)), Stream.of(c.types())).toArray(Type[]::new)).toList()
                               : superConstructors().stream().map(c -> Type.getArgumentTypes(Type.getConstructorDescriptor(c))).toList();
        code.visitVarInsn(Opcodes.ALOAD, arguments);
        push(code, 0);
        code.visitInsn(Opcodes.AALOAD);
        unbox(code, Type.INT_TYPE);
        Label   none   = new Label();
        Label   end    = new Label();
        Label[] labels = targets.stream().map(target -> new Label()).toArray(Label[]::new);
        code.visitTableSwitchInsn(0, labels.length - 1, none, labels);
        for (int i = 0; i < labels.length; i++) {
            code.visitLabel(labels[i]);
            code.visitVarInsn(Opcodes.ALOAD, 0);
            for (int j = 0; j < targets.get(i).length; j++) {
                code.visitVarInsn(Opcodes.ALOAD, arguments);
                push(code, j + 1);
                code.visitInsn(Opcodes.AALOAD);
                unbox(code, targets.get(i)[j]);
            }
            code.visitMethodInsn(Opcodes.INVOKESPECIAL, owner, "<init>", Type.getMethodDescriptor(Type.VOID_TYPE, targets.get(i)), false);
            code.visitJumpInsn(Opcodes.GOTO, end);
        }
        code.visitLabel(none);
        code.visitInsn(Opcodes.ACONST_NULL);
        code.visitInsn(Opcodes.ATHROW);
        code.visitLabel(end);
        if (!callsThis) {
            code.visitVarInsn(Opcodes.ALOAD, 1);
            code.visitVarInsn(Opcodes.ALOAD, 0);
            code.visitMethodInsn(Opcodes.INVOKEINTERFACE, CODE, "initialize", "(Ljava/lang/Object;)V", true);
        }
        code.visitVarInsn(Opcodes.ALOAD, 1);
        code.visitVarInsn(Opcodes.ALOAD, 0);
        push(code, -1 - number);
        loadArguments(code, parameters, 2);
        code.visitMethodInsn(Opcodes.INVOKEINTERFACE, CODE, "call", "(Ljava/lang/Object;I[Ljava/lang/Object;)Ljava/lang/Object;", true);
        code.visitInsn(Opcodes.POP);
        code.visitInsn(Opcodes.RETURN);
        code.visitMaxs(0, 0);
        code.visitEnd();
    }

    private void writeMethod(ClassWriter writer, int number, Member method, String descriptor, int access) {
        String        signature = (access & Opcodes.ACC_BRIDGE) == 0 ? signature(method) : null;
        MethodVisitor code      = writer.visitMethod(access, method.name, descriptor, signature, null);
        if ((access & Opcodes.ACC_ABSTRACT) != 0) {
            code.visitEnd();
            return;
        }
        code.visitCode();
        if ((method.access & Opcodes.ACC_ABSTRACT) != 0) { // the method for other types calls the one that is still to be implemented
            Type[] types = Type.getArgumentTypes(descriptor);
            code.visitVarInsn(Opcodes.ALOAD, 0);
            for (int i = 0, slot = 1; i < types.length; slot += types[i++].getSize()) {
                code.visitVarInsn(types[i].getOpcode(Opcodes.ILOAD), slot);
                Type own = method.parameters.get(i).type();
                if (!own.equals(types[i])) {code.visitTypeInsn(Opcodes.CHECKCAST, own.getInternalName());}
            }
            boolean isInterface = kind == Kind.INTERFACE;
            code.visitMethodInsn(isInterface ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, internalName, method.name, method.descriptor(), isInterface);
            code.visitInsn(Type.getReturnType(descriptor).getOpcode(Opcodes.IRETURN));
            code.visitMaxs(0, 0);
            code.visitEnd();
            return;
        }
        if (method.isStatic()) {
            code.visitFieldInsn(Opcodes.GETSTATIC, internalName, STATICS, CODE_DESC);
            code.visitInsn(Opcodes.ACONST_NULL);
        } else if (kind == Kind.INTERFACE) {
            code.visitFieldInsn(Opcodes.GETSTATIC, internalName, STATICS, CODE_DESC);
            code.visitVarInsn(Opcodes.ALOAD, 0);
        } else {
            code.visitVarInsn(Opcodes.ALOAD, 0);
            code.visitFieldInsn(Opcodes.GETFIELD, internalName, FIELD, CODE_DESC);
            code.visitVarInsn(Opcodes.ALOAD, 0);
        }
        push(code, number);
        loadArguments(code, Type.getArgumentTypes(descriptor), method.isStatic() ? 0 : 1);
        code.visitMethodInsn(Opcodes.INVOKEINTERFACE, CODE, "call", "(Ljava/lang/Object;I[Ljava/lang/Object;)Ljava/lang/Object;", true);
        Type returnType = Type.getReturnType(descriptor);
        if (returnType == Type.VOID_TYPE) {
            code.visitInsn(Opcodes.POP);
        } else {
            unbox(code, returnType);
        }
        code.visitInsn(returnType.getOpcode(Opcodes.IRETURN));
        code.visitMaxs(0, 0);
        code.visitEnd();
    }

    private static void push(MethodVisitor code, int number) {
        code.visitLdcInsn(number);
    }

    private static void loadArguments(MethodVisitor code, Type[] types, int slot) {
        push(code, types.length);
        code.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
        for (int i = 0; i < types.length; i++) {
            code.visitInsn(Opcodes.DUP);
            push(code, i);
            code.visitVarInsn(types[i].getOpcode(Opcodes.ILOAD), slot);
            if (types[i].getSort() < Type.ARRAY) {
                String box = boxOf(types[i]);
                code.visitMethodInsn(Opcodes.INVOKESTATIC, box, "valueOf", "(" + types[i].getDescriptor() + ")L" + box + ";", false);
            }
            code.visitInsn(Opcodes.AASTORE);
            slot += types[i].getSize();
        }
    }

    private static void unbox(MethodVisitor code, Type type) {
        if (type.getSort() < Type.ARRAY) {
            String box = boxOf(type);
            code.visitTypeInsn(Opcodes.CHECKCAST, box);
            code.visitMethodInsn(Opcodes.INVOKEVIRTUAL, box, type.getClassName() + "Value", "()" + type.getDescriptor(), false);
        } else {
            code.visitTypeInsn(Opcodes.CHECKCAST, type.getInternalName());
        }
    }

    private static String boxOf(Type primitive) {
        return switch (primitive.getSort()) {
            case Type.INT -> "java/lang/Integer";
            case Type.CHAR -> "java/lang/Character";
            default -> "java/lang/" + Character.toUpperCase(primitive.getClassName().charAt(0)) + primitive.getClassName().substring(1);
        };
    }

    private List<Constructor<?>> superConstructors() {
        return Stream.of(superType().getDeclaredConstructors())
                     .filter(constructor -> (constructor.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) != 0).toList();
    }

    /** The methods with the name and with parameters of the same types, or of type variables that can be those types. */
    private List<Method> overriddenBy(Member member) {
        return superMethods(member.name).filter(method -> {
            if (method.getParameterCount() != member.parameters.size() || Modifier.isStatic(method.getModifiers())) {return false;}
            for (int i = 0; i < method.getParameterCount(); i++) {
                Class<?> parameter = method.getParameterTypes()[i];
                Type     written   = member.parameters.get(i).type();
                boolean  isGeneric = !(method.getGenericParameterTypes()[i] instanceof Class<?>)
                                     || isTypeVariable(method, i);
                if (!written.equals(Type.getType(parameter)) && !(isGeneric && written.getSort() >= Type.ARRAY && isAssignable(parameter, written))) {
                    return false;
                }
            }
            return true;
        }).toList();
    }

    /** Whether the method is one of the script and its parameter has the type of a type parameter. */
    private static boolean isTypeVariable(Method method, int number) {
        InterpretedClass code = firstCodeOf(method.getDeclaringClass());
        if (code == null) {return false;}
        return code.methods.stream().filter(member -> member.name.equals(method.getName()) && member.descriptor().equals(Type.getMethodDescriptor(method)))
                           .anyMatch(member -> {
                               String text = member.parameters.get(number).text().replace("[]", "");
                               return member.generics.containsKey(text) || code.typeParameters.containsKey(text);
                           });
    }

    private boolean isAssignable(Class<?> parameter, Type written) {
        if (parameter == Object.class || written.getInternalName().equals(internalName)) {return true;}
        InterpretedClass code = loader.codes.get(written.getClassName());
        if (code != null) {return code.isSubtypeOf(parameter);}
        try {
            return parameter.isAssignableFrom(Class.forName(written.getSort() == Type.ARRAY ? written.getDescriptor().replace('/', '.') : written.getClassName(),
                                                            false, loader));
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /** The answer without the class of this declaration, which may not have been made yet. */
    private boolean isSubtypeOf(Class<?> other) {
        if (type != null) {return other.isAssignableFrom(type);}
        if (other.getName().equals(internalName.replace('/', '.'))) {return true;}
        if (other == Record.class && kind == Kind.RECORD || other == Enum.class && kind == Kind.ENUM || other == Comparable.class && kind == Kind.ENUM) {return true;}
        for (Mvel3Parser.TypeTypeContext written : writtenParents()) {
            String           name = InterpreterValidator.withoutGenerics(written.getText());
            InterpretedClass code = scope.findLocal(name);
            if (code != null ? code.isSubtypeOf(other) : other.isAssignableFrom(scope.resolveClass(name))) {return true;}
        }
        return false;
    }

    /** The methods of that name in all superclasses and interfaces that the class can see. */
    private Stream<Method> superMethods(String name) {
        Set<Class<?>> types = new LinkedHashSet<>();
        for (Class<?> c = superType(); c != null; c = c.getSuperclass()) {
            types.add(c);
            addInterfaces(c.getInterfaces(), types);
        }
        addInterfaces(interfaces().toArray(Class<?>[]::new), types);
        return types.stream().flatMap(c -> Stream.of(c.getDeclaredMethods()))
                    .filter(method -> method.getName().equals(name) && (method.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) != 0);
    }

    private static void addInterfaces(Class<?>[] interfaces, Set<Class<?>> types) {
        for (Class<?> type : interfaces) {
            if (types.add(type)) {addInterfaces(type.getInterfaces(), types);}
        }
    }

    // ---- running the code

    String getSimpleName() {
        return simpleName;
    }

    boolean isInner() {
        return isInner;
    }

    /**
     * The type of that name in this class or one that it extends.
     *
     * @param self the object whose code asks, to which an inner class then belongs, or null for static code
     */
    InterpretedClass member(String name, Object self) {
        return member(name, self, new java.util.HashSet<>());
    }

    private InterpretedClass member(String name, Object self, Set<String> seen) {
        if (!seen.add(internalName)) {return null;}
        InterpretedClass own = memberTypes.get(name);
        if (own != null) {return own.belongingTo(this, self);}
        for (InterpretedClass parent : parentCodes()) {
            InterpretedClass code  = self == null || parent.kind == Kind.INTERFACE ? parent : codeOf(self, parent.getType());
            InterpretedClass found = (code == null ? parent : code).member(name, self, seen);
            if (found != null) {return found;}
        }
        return null;
    }

    private InterpretedClass belongingTo(InterpretedClass outer, Object self) {
        return !isInner || self == null ? this : new InterpretedClass(this, new ClassScope(outer.scope, outer, self));
    }

    /** The code with which the object was created, as one of that class or of one that extends it. */
    private static InterpretedClass codeOf(Object self, Class<?> type) {
        try {
            return (InterpretedClass) type.getField(FIELD).get(self);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The code for a class of the script as it can be used from the scope. */
    static InterpretedClass find(Class<?> type, EvalContext scope) {
        InterpretedClass first = firstCodeOf(type);
        if (first == null) {return null;}
        if (first.outerClass == null) {
            return scope.localClasses().filter(local -> local.internalName.equals(first.internalName)).findFirst().orElse(first);
        }
        Class<?> outer = first.outerClass.getType();
        if (first.isInner) {
            for (ClassScope inside = scope.getClassScope(); inside != null; inside = inside.getOuterClassScope()) {
                if (outer.isInstance(inside.getSelf())) {
                    return codeOf(inside.getSelf(), outer).member(first.simpleName, inside.getSelf());
                }
            }
            throw new IllegalArgumentException("An object of " + first.outerClass.simpleName + " is needed to create one of its inner class " + first.simpleName);
        }
        return first.outerClass.isInner ? first : find(outer, scope).memberTypes.get(first.simpleName);
    }

    /** The inner class of that name for an object of the script, or null, as in <code>order.new Line()</code>. */
    static InterpretedClass innerClassOf(Object self, String name) {
        for (Class<?> c = self.getClass(); c != null && InterpretedObject.class.isAssignableFrom(c); c = c.getSuperclass()) {
            if (firstCodeOf(c) != null) {return codeOf(self, c).member(name, self);}
        }
        return null;
    }

    /** Creates an anonymous object. */
    Object create(Object[] args) {
        return newInstance(getType(), new Object[]{this, args});
    }

    private static Object newInstance(Class<?> type, Object[] args) {
        try {
            return type.getConstructors()[0].newInstance(args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw MethodInvoker.sneaky(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public Object[] superArguments(int number, Object[] args) {
        Object[]                       values;
        List<? extends Constructor<?>> candidates;
        if (isAnonymous) {
            values     = (Object[]) args[0];
            candidates = superConstructors();
        } else {
            Member              constructor = constructors.get(number);
            var                 call        = explicitCall(constructor);
            EvalContext         context     = locals(null, constructor, args);
            values     = call == null ? new Object[0] : visitor().argumentsOf(call.arguments(), context);
            if (kind == Kind.ENUM) {values = Stream.concat(Stream.of(args[0], args[1]), Stream.of(values)).toArray();}
            candidates = call != null && call.THIS() != null ? ownConstructors() : superConstructors();
        }
        if (InterpretedObject.class.isAssignableFrom(candidates.get(0).getDeclaringClass())) {
            values = withCode(candidates.get(0).getDeclaringClass(), values, parentCode != null ? parentCode : this, scope);
        }
        var selected = MethodInvoker.Target.<Executable>select(new ArrayList<>(candidates), values);
        if (selected == null) {
            throw new IllegalArgumentException("No matching constructor for " + superType().getSimpleName() + " with " + values.length + " argument(s)");
        }
        Object[] converted = selected.arguments(values);
        Object[] result    = new Object[converted.length + 1];
        result[0] = candidates.indexOf(selected.executable());
        System.arraycopy(converted, 0, result, 1, converted.length);
        return result;
    }

    /** The arguments for a constructor of an interpreted class, which takes the code as its first argument. */
    static Object[] withCode(Class<?> type, Object[] args, InterpretedClass known, EvalContext scope) {
        InterpretedClass owner  = known != null && known.getType() == type ? known : find(type, scope);
        Object[]         result = new Object[args.length + 1];
        result[0] = owner;
        System.arraycopy(args, 0, result, 1, args.length);
        return result;
    }

    private List<? extends Constructor<?>> ownConstructors() {
        return constructors.stream().map(constructor -> {
            String descriptor = Type.getMethodDescriptor(Type.VOID_TYPE, Stream.concat(Stream.of(Type.getType(InterpretedObject.Code.class)), Stream.of(constructor.types())).toArray(Type[]::new));
            return Stream.of(getType().getConstructors()).filter(c -> Type.getConstructorDescriptor(c).equals(descriptor)).findFirst().orElseThrow();
        }).toList();
    }

    private static boolean callsThis(Member constructor) {
        var call = explicitCall(constructor);
        return call != null && call.THIS() != null;
    }

    /** The super(...) or this(...) that the constructor starts with, or null. */
    private static Mvel3Parser.MethodCallContext explicitCall(Member constructor) {
        if (constructor.body == null || constructor.body.blockStatement().isEmpty()) {return null;}
        Mvel3Parser.StatementContext first = constructor.body.blockStatement(0).statement();
        return first != null && first.statementExpression instanceof Mvel3Parser.MethodCallExpressionContext call
               && call.methodCall().identifier() == null ? call.methodCall() : null;
    }

    @Override
    public void initialize(Object self) {
        runInitializers(self);
    }

    private void runInitializers(Object self) {
        ClassScope inside = new ClassScope(scope, this, self);
        if (self == null) {
            fields.stream().filter(field -> field.isStatic() && field.isConstant()).forEach(
                    field -> inside.setVariable(field.name(), visitor().initializerValue(field.value(), classOf(field.type()), inside)));
        }
        if (self == null) {createConstants(inside);}
        for (Object initializer : initializers) {
            if (initializer instanceof FieldDeclaration field) {
                if (field.isStatic() == (self == null) && field.value() != null) {
                    inside.setVariable(field.name(), visitor().initializerValue(field.value(), classOf(field.type()), inside));
                }
            } else if (initializer instanceof Mvel3Parser.ClassBodyDeclarationContext block && (block.STATIC() != null) == (self == null)) {
                visitor().evaluate(block.block(), new EvalContext(inside));
            }
        }
    }

    /** Creates the constants of an enum. */
    private void createConstants(ClassScope inside) {
        for (int i = 0; i < constants.size(); i++) {
            Constant constant = constants.get(i);
            Object[] written  = constant.arguments() == null ? new Object[0]
                                                             : visitor().argumentsOf(constant.arguments(), new EvalContext(inside));
            Object[] args     = Stream.concat(Stream.of(constant.name(), i), Stream.of(written)).toArray();
            Object   value    = constant.body() != null ? anonymous(getType(), null, constant.body(), inside, expression).create(args)
                                                        : createConstant(args);
            try {
                getType().getField(constant.name()).set(null, value);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** Reflection creates no object of an enum, but a method handle does. */
    private Object createConstant(Object[] args) {
        Object[] all      = withCode(getType(), args, this, scope);
        var      selected = MethodInvoker.Target.<Constructor<?>>select(List.of(getType().getConstructors()), all);
        if (selected == null) {
            throw new IllegalArgumentException("No matching constructor for " + simpleName + " with " + (args.length - 2) + " argument(s)");
        }
        return access(() -> lookup().unreflectConstructor(selected.executable()).asFixedArity(), null, selected.arguments(all));
    }

    @Override
    public Object call(Object self, int number, Object[] args) {
        if (number >= methods.size()) { // the value of a field of an interface
            FieldDeclaration field = fields.get(number - methods.size());
            Class<?>         of    = classOf(field.type());
            java.lang.reflect.Type functional = functionalType(field.text());
            Object value = visitor().initializerValue(field.value(), of, inside());
            return Conversions.assign(MethodInvoker.asFunctional(value, functional == null ? of : functional), of);
        }
        if (number < 0) {
            if (!isAnonymous) {construct(self, constructors.get(-1 - number), args);}
            return null;
        }
        Member method = methods.get(number);
        if (method.builtIn != null) {
            return method.builtIn.apply(self, args);
        }
        Object result = null;
        try {
            visitor().evaluate(method.body, locals(self, method, args));
        } catch (ReturnValue returned) {
            result = returned.getValue();
        }
        if (method.returnType == Type.VOID_TYPE) {return null;}
        java.lang.reflect.Type functional = functionalType(method.returnText);
        Class<?>               returnType = classOf(method.returnType);
        return Conversions.assign(MethodInvoker.asFunctional(result, functional == null ? returnType : functional), returnType);
    }

    private void construct(Object self, Member constructor, Object[] args) {
        EvalContext locals = locals(self, constructor, args);
        if (constructor.body != null) {
            var statements = constructor.body.blockStatement();
            try {
                visitor().run(explicitCall(constructor) != null ? statements.subList(1, statements.size()) : statements, locals);
            } catch (ReturnValue returned) {
                // return; ends the constructor
            }
        }
        if (constructor.isCompact) {
            ClassScope inside = new ClassScope(scope, this, self);
            constructor.parameters.forEach(parameter -> inside.setVariable(parameter.name(), locals.getVariable(parameter.name())));
        }
    }

    private Mvel3InterpreterVisitor visitor() {
        return new Mvel3InterpreterVisitor(expression);
    }

    private EvalContext locals(Object self, Member member, Object[] args) {
        EvalContext locals = new EvalContext(new ClassScope(scope, this, self));
        locals.declareTypeVariables(classesOf(member.generics));
        for (int i = 0; i < args.length; i++) {
            Parameter parameter = member.parameters.get(i);
            locals.declareVariable(parameter.name(), classOf(parameter.type()), args[i]);
            locals.setTypeText(parameter.name(), parameter.text());
        }
        return locals;
    }

    private Map<String, Class<?>> classesOf(Map<String, Type> generics) {
        Map<String, Class<?>> result = new HashMap<>();
        generics.forEach((name, bound) -> result.put(name, classOf(bound)));
        return result;
    }

    private Class<?> classOf(Type of) {
        String descriptor = of.getDescriptor();
        if (of.getSort() == Type.OBJECT && of.getInternalName().equals(internalName) || of.getClassName().equals(getType().getName())) {return getType();}
        if (of.getSort() < Type.ARRAY) {return scope.resolveClass(of.getClassName());}
        try {
            return Class.forName(of.getSort() == Type.ARRAY ? descriptor.replace('/', '.') : of.getClassName(), false, loader);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- the members as the code in the class sees them

    /** The scope inside a class: its fields are variables, and its methods can be called without an object. */
    static final class ClassScope extends EvalContext {
        private final InterpretedClass owner;
        private final Object           self;
        private final EvalContext      outer;

        ClassScope(EvalContext outer, InterpretedClass owner, Object self) {
            super(outer);
            this.outer = outer;
            this.owner = owner;
            this.self  = self;
            if (!owner.isAnonymous) {declareClass(owner);} // its own code can name it before the script can
        }

        @Override
        Class<?> typeVariable(String name) {
            Type bound = owner.typeParameters.get(name);
            return bound == null ? null : owner.classOf(bound);
        }

        @Override
        InterpretedClass localType(String name) {
            InterpretedClass own = super.localType(name);
            return own != null ? own : owner.member(name, self);
        }

        Object getSelf() {
            return self;
        }

        InterpretedClass getOwner() {
            return owner;
        }

        @Override
        ClassScope getClassScope() {
            return this;
        }

        ClassScope getOuterClassScope() {
            return outer.getClassScope();
        }

        private Field field(String name) {
            Field field = owner.findField(name);
            return field != null && (self != null || Modifier.isStatic(field.getModifiers())) ? field : null;
        }

        @Override
        public boolean hasVariable(String name) {
            return field(name) != null || super.hasVariable(name);
        }

        @Override
        public Object getVariable(String name) {
            Field field = field(name);
            return field == null ? super.getVariable(name) : owner.access(() -> owner.lookup().unreflectGetter(field), isStatic(field) ? null : self);
        }

        @Override
        public Object setVariable(String name, Object value) {
            Field field = field(name);
            if (field == null) {return super.setVariable(name, value);}
            Object converted = Conversions.assign(value, field.getGenericType());
            owner.access(() -> owner.lookup().unreflectSetter(field), isStatic(field) ? null : self, converted);
            return converted;
        }

        @Override
        Class<?> getVariableType(String name) {
            Field field = field(name);
            return field == null ? super.getVariableType(name) : field.getType();
        }

        @Override
        Class<?> getStaticType(String name) {
            Field field = field(name);
            return field == null ? super.getStaticType(name) : field.getType();
        }

        @Override
        java.lang.reflect.Type getDeclaredType(String name) {
            Field field = field(name);
            return field == null ? super.getDeclaredType(name) : DeclaredTypes.typeOf(field, owner.getType());
        }

        @Override
        boolean isConstant(String name) {
            Field field = owner.findField(name);
            return field == null ? super.isConstant(name) : Constants.isConstant(field);
        }

        @Override
        Class<?> getElementType(String name) {
            if (field(name) == null) {return super.getElementType(name);}
            return owner.fields.stream().filter(field -> field.name().equals(name)).findFirst().map(field -> elementTypeOf(field.text())).orElse(null);
        }

        private static boolean isStatic(Field field) {
            return Modifier.isStatic(field.getModifiers());
        }

        /** Calls a method of the class by its name alone. */
        Object call(MethodInvoker.Target<Method> method, Object[] args) {
            return owner.access(() -> (owner.isPrivate(method.executable()) ? owner.lookup().unreflectSpecial(method.executable(), owner.getType())
                                                                            : owner.lookup().unreflect(method.executable())).asFixedArity(),
                                Modifier.isStatic(method.executable().getModifiers()) ? null : self, method.arguments(args));
        }

        /** The method of the class with that name for the arguments, or null. Without an object it must be a static one. */
        MethodInvoker.Target<Method> findMethod(String name, Object[] args) {
            List<Method> candidates = Stream.concat(owner.reachableMethods(),
                                                    owner.superMethods(name).filter(method -> Modifier.isProtected(method.getModifiers())))
                                            .filter(method -> method.getName().equals(name) && !method.isBridge()
                                                              && (self != null || Modifier.isStatic(method.getModifiers())))
                                            .distinct().toList();
            return MethodInvoker.Target.select(candidates, args);
        }

        boolean hasPrivateMethod(String name) {
            return owner.methods.stream().anyMatch(method -> method.isPrivate && method.name.equals(name));
        }

        /** Calls super.name(...), or Type.super.name(...) for the method of an interface. */
        Object callSuper(Class<?> from, String name, Object[] args) {
            Class<?> parent = from == null ? owner.superType() : from;
            List<Method> candidates = owner.superMethods(name).filter(method -> !Modifier.isAbstract(method.getModifiers())
                                                                                && method.getDeclaringClass().isAssignableFrom(parent)).toList();
            var method = MethodInvoker.Target.select(mostDerived(candidates), args);
            if (method == null) {
                throw new IllegalArgumentException("No method '" + name + "' on " + parent.getName() + " with " + args.length + " argument(s)");
            }
            boolean isStatic = Modifier.isStatic(method.executable().getModifiers());
            return owner.access(() -> (isStatic ? owner.lookup().unreflect(method.executable())
                                                : owner.lookup().unreflectSpecial(method.executable(), owner.getType())).asFixedArity(),
                                isStatic ? null : self, method.arguments(args));
        }

        /** What {@code super.name} is. */
        Object getSuperField(String name) {
            Field field = superField(name);
            return owner.access(() -> owner.lookup().unreflectGetter(field), isStatic(field) ? null : self);
        }

        Class<?> getSuperFieldType(String name) {
            return superField(name).getType();
        }

        void setSuperField(String name, Object value) {
            Field field = superField(name);
            owner.access(() -> owner.lookup().unreflectSetter(field), isStatic(field) ? null : self, value);
        }

        private Field superField(String name) {
            Field field = findField(owner.superType(), name);
            if (field == null) {
                throw new IllegalArgumentException("No field '" + name + "' in " + owner.superType().getSimpleName());
            }
            return field;
        }

        /** The candidates are ordered from the closest class to the furthest, so the first with the same parameters counts. */
        private static List<Method> mostDerived(List<Method> candidates) {
            Map<List<Class<?>>, Method> result = new java.util.LinkedHashMap<>();
            candidates.forEach(method -> result.putIfAbsent(List.of(method.getParameterTypes()), method));
            return new ArrayList<>(result.values());
        }
    }

    /** The field that comes before a getter of the same name, as it does in Java. Those of a record are private there. */
    static Field findOwnField(Class<?> type, String name) {
        return !InterpretedObject.class.isAssignableFrom(type) || type.isRecord() ? null
               : Stream.of(type.getFields()).filter(field -> field.getName().equals(name)).findFirst().orElse(null);
    }

    private Stream<Method> reachableMethods() {
        Stream<Method> all = Stream.of(getType().getMethods());
        return kind != Kind.INTERFACE ? all // for an interface these are neither its private methods nor those of Object
               : Stream.of(all, Stream.of(getType().getDeclaredMethods()), Stream.of(Object.class.getMethods())).flatMap(methods -> methods);
    }

    /** Whether a script declares the field as final. The one in the JVM class is not, since the code that sets it is not in there. */
    static boolean isFinal(Field field) {
        InterpretedClass code = firstCodeOf(field.getDeclaringClass());
        return code != null && (code.fields.stream().anyMatch(declared -> declared.isFinal() && declared.name().equals(field.getName()))
                                || code.constants.stream().anyMatch(constant -> constant.name().equals(field.getName())));
    }

    private boolean isPrivate(Method method) {
        return method.getDeclaringClass() == getType() && !Modifier.isStatic(method.getModifiers())
               && methods.stream().anyMatch(member -> member.isPrivate && member.name.equals(method.getName())
                                                      && member.descriptor().equals(Type.getMethodDescriptor(method)));
    }

    private Field findField(String name) {
        return findField(getType(), name);
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (field.getName().equals(name) && (field.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) != 0) {return field;}
            }
        }
        return Stream.of(type.getFields()).filter(field -> field.getName().equals(name)).findFirst().orElse(null);
    }

    private interface Finder {
        MethodHandle find() throws IllegalAccessException;
    }

    private Object access(Finder finder, Object self, Object... args) {
        try {
            MethodHandle handle = finder.find();
            return (self == null ? handle : handle.bindTo(self)).invokeWithArguments(args);
        } catch (Throwable e) {
            throw MethodInvoker.sneaky(e);
        }
    }
}
