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
 * A class or record that a script declares, or an anonymous class. The JVM class has the fields, constructors and
 * methods of the declaration, so that it can extend any class and be used by any other code. Its code is interpreted:
 * each constructor and method calls {@link InterpretedObject.Code}.
 * <p>
 * The JVM class is made once for a declaration. An instance of this class goes with the variables that the code sees,
 * and so there is a new one each time the declaration is reached.
 */
public final class InterpretedClass implements InterpretedObject.Code {

    private record Parameter(String name, Type type, String text) {}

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

    private record FieldDeclaration(String name, Type type, String text, boolean isStatic, boolean isConstant, Mvel3Parser.VariableInitializerContext value) {}

    private static final String CODE      = Type.getInternalName(InterpretedObject.Code.class);
    private static final String CODE_DESC = Type.getDescriptor(InterpretedObject.Code.class);
    private static final String FIELD     = "__code";
    private static final String STATICS   = "__statics";
    private static final String LOOKUP    = "__lookup";

    private static final java.util.concurrent.atomic.AtomicLong COUNTER = new java.util.concurrent.atomic.AtomicLong();

    private final String      expression;
    private final EvalContext scope;
    private final String      simpleName;
    private final String      internalName;
    private final boolean     isAnonymous;
    private final boolean     isRecord;
    private final Class<?>    superType;
    private final List<Class<?>> interfaces;
    private final Map<String, Type> typeParameters = new HashMap<>();

    private final List<Member>           constructors = new ArrayList<>();
    private final List<Member>           methods      = new ArrayList<>();
    private final List<FieldDeclaration> fields       = new ArrayList<>();
    private final List<Parameter>        components   = new ArrayList<>();
    /** The field declarations and initializer blocks in their order: a FieldDeclaration or a ClassBodyDeclarationContext. */
    private final List<Object>           initializers = new ArrayList<>();

    private Class<?>             type;
    private MethodHandles.Lookup lookup;

    /** An anonymous class. */
    InterpretedClass(Class<?> parent, Mvel3Parser.ClassBodyContext body, EvalContext scope, String expression) {
        this(null, "", false, parent.isInterface() ? Object.class : parent, parent.isInterface() ? List.of(parent) : List.of(), scope, expression);
        readBody(body.classBodyDeclaration());
        define(body, 0);
    }

    InterpretedClass(Mvel3Parser.ClassDeclarationContext declaration, boolean isAbstract, EvalContext scope, String expression) {
        this(declaration.typeParameters(), declaration.identifier().getText(), false,
             declaration.EXTENDS() == null ? Object.class : resolve(scope, declaration.typeType()),
             declaration.IMPLEMENTS() == null ? List.of() : resolveAll(scope, declaration.typeList(0)), scope, expression);
        readBody(declaration.classBody().classBodyDeclaration());
        if (constructors.isEmpty()) {
            constructors.add(new Member("<init>", List.of(), Type.VOID_TYPE, Opcodes.ACC_PUBLIC, null));
        }
        define(declaration, isAbstract ? Opcodes.ACC_ABSTRACT : 0);
    }

    InterpretedClass(Mvel3Parser.RecordDeclarationContext declaration, EvalContext scope, String expression) {
        this(declaration.typeParameters(), declaration.identifier().getText(), true, Record.class,
             declaration.IMPLEMENTS() == null ? List.of() : resolveAll(scope, declaration.typeList()), scope, expression);
        if (declaration.recordHeader().recordComponentList() != null) {
            for (Mvel3Parser.RecordComponentContext component : declaration.recordHeader().recordComponentList().recordComponent()) {
                String text = component.typeType().getText() + (component.ELLIPSIS() != null ? "[]" : "");
                components.add(new Parameter(component.identifier().getText(), typeOf(text, Map.of()), text));
            }
        }
        components.forEach(component -> fields.add(new FieldDeclaration(component.name(), component.type(), component.text(), false, false, null)));
        readBody(declaration.recordBody().classBodyDeclaration());
        addRecordMembers(declaration.recordBody());
        define(declaration, Opcodes.ACC_FINAL);
    }

    private InterpretedClass(Mvel3Parser.TypeParametersContext parameters, String simpleName, boolean isRecord, Class<?> superType,
                             List<Class<?>> interfaces, EvalContext scope, String expression) {
        this.scope        = scope;
        this.expression   = expression;
        this.simpleName   = simpleName;
        this.isAnonymous  = simpleName.isEmpty();
        this.isRecord     = isRecord;
        this.superType    = superType;
        this.interfaces   = interfaces;
        this.internalName = "org/mvel3/script" + COUNTER.incrementAndGet() + "/" + (isAnonymous ? "Anonymous" : simpleName);
        readTypeParameters(parameters, typeParameters);
    }

    private static Class<?> resolve(EvalContext scope, Mvel3Parser.TypeTypeContext type) {
        return scope.resolveClass(InterpreterValidator.withoutGenerics(type.getText()));
    }

    private static List<Class<?>> resolveAll(EvalContext scope, Mvel3Parser.TypeListContext types) {
        List<Class<?>> result = new ArrayList<>();
        types.typeType().forEach(type -> result.add(resolve(scope, type)));
        return result;
    }

    // ---- reading the declaration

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
                                                                  text, isStatic, isFinal && isConstant(variable.variableInitializer()),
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
            } else {
                throw new IllegalArgumentException("A type inside a class cannot be interpreted: " + member.getText());
            }
        }
    }

    /** Whether the value of a field is made of literals only. Java then knows it before the class is initialised. */
    private static boolean isConstant(Mvel3Parser.VariableInitializerContext value) {
        return value != null && value.expression() != null && isLiteral(value.expression());
    }

    private static boolean isLiteral(ParserRuleContext expression) {
        return expression instanceof Mvel3Parser.LiteralContext
               || (expression instanceof Mvel3Parser.PrimaryExpressionContext || expression instanceof Mvel3Parser.PrimaryContext
                   || expression instanceof Mvel3Parser.UnaryOperatorExpressionContext || expression instanceof Mvel3Parser.BinaryOperatorExpressionContext)
                  && expression.getRuleContexts(ParserRuleContext.class).stream().allMatch(InterpretedClass::isLiteral)
                  && expression.getRuleContexts(ParserRuleContext.class).size() > 0;
    }

    private void addMethod(Mvel3Parser.MethodDeclarationContext method, Map<String, Type> generics, boolean isStatic, boolean isPrivate) {
        boolean isVoid = method.typeTypeOrVoid().VOID() != null;
        String  type   = isVoid ? "void" : method.typeTypeOrVoid().getText() + "[]".repeat(method.LBRACK().size());
        int     access = Opcodes.ACC_PUBLIC | (isStatic ? Opcodes.ACC_STATIC : 0) | varArgs(method.formalParameters())
                         | (method.methodBody().block() == null ? Opcodes.ACC_ABSTRACT : 0);
        Member member = new Member(method.identifier().getText(), parameters(method.formalParameters(), generics),
                                   isVoid ? Type.VOID_TYPE : typeOf(type, generics), access, method.methodBody().block());
        member.returnText = isVoid ? null : type;
        member.generics   = generics;
        member.isPrivate  = isPrivate;
        methods.add(member);
    }

    private void addConstructor(Mvel3Parser.ConstructorDeclarationContext constructor, Map<String, Type> generics) {
        Member member = new Member("<init>", parameters(constructor.formalParameters(), generics), Type.VOID_TYPE,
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
        if (name.equals(simpleName)) {return Type.getObjectType(internalName);}
        return Type.getType(scope.resolveClassOrVariable(name)); // it may be a type parameter of a class around this one
    }

    /** The type with its type arguments, if it is a functional interface that has any, or null. */
    private java.lang.reflect.Type functionalType(String text) {
        if (text == null || text.indexOf('<') < 0) {return null;}
        try {
            return scope.resolveType(text) instanceof FunctionalTypes.Parameterized functional ? functional : null;
        } catch (IllegalArgumentException e) {
            return null; // such as the class itself, or an array
        }
    }

    /** The type as a class file describes it. With its type arguments, a lambda for it can take and return others. */
    private String signature(Type type, String text) {
        java.lang.reflect.Type functional = functionalType(text);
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
                type.isInstance(args[0]) && components.stream().allMatch(
                        component -> Objects.equals(read(self, component.name()), read(args[0], component.name()))));
    }

    private void addBuiltIn(String name, Type returnType, List<Parameter> parameters, BiFunction<Object, Object[], Object> code) {
        Member member = new Member(name, parameters, returnType, Opcodes.ACC_PUBLIC, null);
        member.builtIn = code;
        if (methods.stream().noneMatch(method -> method.name.equals(name) && Arrays.equals(method.types(), member.types()))) {
            methods.add(member);
        }
    }

    private Object read(Object self, String field) {
        try {
            return type.getField(field).get(self);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- making the class

    private void define(ParserRuleContext declaration, int access) {
        Map<ParserRuleContext, Class<?>> classes = scope.getClasses();
        synchronized (classes) {
            type = classes.get(declaration);
            if (type == null) {
                try {
                    type = new Loader().define(internalName.replace('/', '.'), generate(access));
                    lookup();
                    if ((access & Opcodes.ACC_ABSTRACT) == 0) {checkImplemented();}
                } catch (LinkageError e) { // such as a final method that is overridden
                    throw new IllegalArgumentException(e.getMessage(), e);
                }
                classes.put(declaration, type);
                write(STATICS, this);
                runInitializers(null);
            }
        }
        lookup();
    }

    private void lookup() {
        try {
            lookup = (MethodHandles.Lookup) type.getMethod(LOOKUP).invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void write(String staticField, Object value) {
        try {
            type.getField(staticField).set(null, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void checkImplemented() {
        for (Method method : type.getMethods()) {
            if (Modifier.isAbstract(method.getModifiers())) {
                throw new IllegalArgumentException((isAnonymous ? "An anonymous class" : "Class " + simpleName) + " does not implement "
                                                   + method.getDeclaringClass().getName() + "." + method.getName());
            }
        }
    }

    /** Finds the classes that the generated class refers to, which may come from different class loaders. */
    private final class Loader extends ClassLoader {
        private final Set<ClassLoader> loaders = new LinkedHashSet<>();

        Loader() {
            super(InterpretedClass.class.getClassLoader());
            Stream.concat(Stream.of(superType), interfaces.stream()).map(Class::getClassLoader).filter(Objects::nonNull).forEach(loaders::add);
            loaders.add(scope.getClassLoader());
            scope.localClasses().map(local -> local.type.getClassLoader()).forEach(loaders::add);
        }

        Class<?> define(String name, byte[] code) {
            return defineClass(name, code, 0, code.length);
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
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

    private byte[] generate(int access) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                return "java/lang/Object";
            }
        };
        String[] implemented = Stream.concat(interfaces.stream(), Stream.of(InterpretedObject.class)).distinct().map(Type::getInternalName).toArray(String[]::new);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | access | (isRecord ? Opcodes.ACC_RECORD : 0), internalName, null,
                     Type.getInternalName(superType), implemented);
        for (Parameter component : components) {
            writer.visitRecordComponent(component.name(), component.type().getDescriptor(), null).visitEnd();
        }
        if (isAnonymous) { // so that its simple name is empty
            writer.visitOuterClass(Type.getInternalName(InterpretedClass.class), null, null);
            writer.visitInnerClass(internalName, null, null, 0);
        }
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, FIELD, CODE_DESC, null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, STATICS, CODE_DESC, null, null).visitEnd();
        for (FieldDeclaration field : fields) {
            writer.visitField(Opcodes.ACC_PUBLIC | (field.isStatic() ? Opcodes.ACC_STATIC : 0), field.name(), field.type().getDescriptor(),
                              signature(field.type(), field.text()), null).visitEnd();
        }
        writeLookup(writer);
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
            if (method.isStatic()) {continue;}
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

        String       owner   = callsThis ? internalName : Type.getInternalName(superType);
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
        if (method.isStatic()) {
            code.visitFieldInsn(Opcodes.GETSTATIC, internalName, STATICS, CODE_DESC);
            code.visitInsn(Opcodes.ACONST_NULL);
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
        return Stream.of(superType.getDeclaredConstructors())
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
                                     || InterpretedObject.class.isAssignableFrom(method.getDeclaringClass()) && parameter == Object.class;
                if (!written.equals(Type.getType(parameter)) && !(isGeneric && written.getSort() >= Type.ARRAY && isAssignable(parameter, written))) {
                    return false;
                }
            }
            return true;
        }).toList();
    }

    private boolean isAssignable(Class<?> parameter, Type written) {
        if (parameter == Object.class || written.getInternalName().equals(internalName)) {return true;}
        try {
            return parameter.isAssignableFrom(scope.resolveClass(written.getClassName()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** The methods of that name in all superclasses and interfaces that the class can see. */
    private Stream<Method> superMethods(String name) {
        Set<Class<?>> types = new LinkedHashSet<>();
        for (Class<?> c = superType; c != null; c = c.getSuperclass()) {
            types.add(c);
            addInterfaces(c.getInterfaces(), types);
        }
        addInterfaces(interfaces.toArray(Class<?>[]::new), types);
        return types.stream().flatMap(c -> Stream.of(c.getDeclaredMethods()))
                    .filter(method -> method.getName().equals(name) && (method.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) != 0);
    }

    private static void addInterfaces(Class<?>[] interfaces, Set<Class<?>> types) {
        for (Class<?> type : interfaces) {
            if (types.add(type)) {addInterfaces(type.getInterfaces(), types);}
        }
    }

    // ---- running the code

    Class<?> getType() {
        return type;
    }

    String getSimpleName() {
        return simpleName;
    }

    /** Creates an anonymous object. */
    Object create(Object[] args) {
        return newInstance(type, new Object[]{this, args});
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
            candidates = call != null && call.THIS() != null ? ownConstructors() : superConstructors();
        }
        if (InterpretedObject.class.isAssignableFrom(candidates.get(0).getDeclaringClass())) {
            values = withCode(candidates.get(0).getDeclaringClass(), values, this, scope);
        }
        var selected = MethodInvoker.Target.<Executable>select(new ArrayList<>(candidates), values);
        if (selected == null) {
            throw new IllegalArgumentException("No matching constructor for " + superType.getSimpleName() + " with " + values.length + " argument(s)");
        }
        Object[] converted = selected.arguments(values);
        Object[] result    = new Object[converted.length + 1];
        result[0] = candidates.indexOf(selected.executable());
        System.arraycopy(converted, 0, result, 1, converted.length);
        return result;
    }

    /** The arguments for a constructor of an interpreted class, which takes the code as its first argument. */
    static Object[] withCode(Class<?> type, Object[] args, InterpretedClass known, EvalContext scope) {
        InterpretedClass owner  = known != null && known.type == type ? known : scope.findLocalClass(type);
        Object[]         result = new Object[args.length + 1];
        result[0] = owner;
        System.arraycopy(args, 0, result, 1, args.length);
        return result;
    }

    private List<? extends Constructor<?>> ownConstructors() {
        return constructors.stream().map(constructor -> {
            String descriptor = Type.getMethodDescriptor(Type.VOID_TYPE, Stream.concat(Stream.of(Type.getType(InterpretedObject.Code.class)), Stream.of(constructor.types())).toArray(Type[]::new));
            return Stream.of(type.getConstructors()).filter(c -> Type.getConstructorDescriptor(c).equals(descriptor)).findFirst().orElseThrow();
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

    @Override
    public Object call(Object self, int number, Object[] args) {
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
        if (of.getSort() == Type.OBJECT && of.getInternalName().equals(internalName) || of.getClassName().equals(type.getName())) {return type;}
        if (of.getSort() < Type.ARRAY) {return scope.resolveClass(of.getClassName());}
        try {
            return Class.forName(of.getSort() == Type.ARRAY ? descriptor.replace('/', '.') : of.getClassName(), false, type.getClassLoader());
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
            declareTypeVariables(owner.classesOf(owner.typeParameters));
            if (!owner.isAnonymous) {declareClass(owner);} // its own code can name it before the script can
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
            return field == null ? super.getVariable(name) : owner.access(() -> owner.lookup.unreflectGetter(field), isStatic(field) ? null : self);
        }

        @Override
        public Object setVariable(String name, Object value) {
            Field field = field(name);
            if (field == null) {return super.setVariable(name, value);}
            Object converted = Conversions.assign(value, field.getGenericType());
            owner.access(() -> owner.lookup.unreflectSetter(field), isStatic(field) ? null : self, converted);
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
        Class<?> getElementType(String name) {
            if (field(name) == null) {return super.getElementType(name);}
            return owner.fields.stream().filter(field -> field.name().equals(name)).findFirst().map(field -> elementTypeOf(field.text())).orElse(null);
        }

        private static boolean isStatic(Field field) {
            return Modifier.isStatic(field.getModifiers());
        }

        /** Calls a method of the class by its name alone. */
        Object call(MethodInvoker.Target<Method> method, Object[] args) {
            return owner.access(() -> (owner.isPrivate(method.executable()) ? owner.lookup.unreflectSpecial(method.executable(), owner.type)
                                                                            : owner.lookup.unreflect(method.executable())).asFixedArity(),
                                Modifier.isStatic(method.executable().getModifiers()) ? null : self, method.arguments(args));
        }

        /** The method of the class with that name for the arguments, or null. Without an object it must be a static one. */
        MethodInvoker.Target<Method> findMethod(String name, Object[] args) {
            List<Method> candidates = Stream.concat(Stream.of(owner.type.getMethods()),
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
            Class<?> parent = from == null ? owner.superType : from;
            List<Method> candidates = owner.superMethods(name).filter(method -> !Modifier.isAbstract(method.getModifiers())
                                                                                && method.getDeclaringClass().isAssignableFrom(parent)).toList();
            var method = MethodInvoker.Target.select(mostDerived(candidates), args);
            if (method == null) {
                throw new IllegalArgumentException("No method '" + name + "' on " + parent.getName() + " with " + args.length + " argument(s)");
            }
            boolean isStatic = Modifier.isStatic(method.executable().getModifiers());
            return owner.access(() -> (isStatic ? owner.lookup.unreflect(method.executable())
                                                : owner.lookup.unreflectSpecial(method.executable(), owner.type)).asFixedArity(),
                                isStatic ? null : self, method.arguments(args));
        }

        /** What {@code super.name} is. */
        Object getSuperField(String name) {
            Field field = superField(name);
            return owner.access(() -> owner.lookup.unreflectGetter(field), isStatic(field) ? null : self);
        }

        Class<?> getSuperFieldType(String name) {
            return superField(name).getType();
        }

        void setSuperField(String name, Object value) {
            Field field = superField(name);
            owner.access(() -> owner.lookup.unreflectSetter(field), isStatic(field) ? null : self, value);
        }

        private Field superField(String name) {
            Field field = findField(owner.superType, name);
            if (field == null) {
                throw new IllegalArgumentException("No field '" + name + "' in " + owner.superType.getSimpleName());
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

    private boolean isPrivate(Method method) {
        return method.getDeclaringClass() == type && !Modifier.isStatic(method.getModifiers())
               && methods.stream().anyMatch(member -> member.isPrivate && member.name.equals(method.getName())
                                                      && member.descriptor().equals(Type.getMethodDescriptor(method)));
    }

    private Field findField(String name) {
        return findField(type, name);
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
