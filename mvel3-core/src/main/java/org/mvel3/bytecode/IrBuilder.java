/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.bytecode;

import com.github.javaparser.ast.AccessSpecifier;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.InitializerDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.ArrayCreationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.CharLiteralExpr;
import com.github.javaparser.ast.expr.ClassExpr;
import com.github.javaparser.ast.expr.ConditionalExpr;
import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.InstanceOfExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.PatternExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.SuperExpr;
import com.github.javaparser.ast.expr.TextBlockLiteralExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.expr.TypeExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.BreakStmt;
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.ContinueStmt;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.EmptyStmt;
import com.github.javaparser.ast.stmt.ExplicitConstructorInvocationStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.IfStmt;
import com.github.javaparser.ast.stmt.LabeledStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.SwitchStmt;
import com.github.javaparser.ast.stmt.SynchronizedStmt;
import com.github.javaparser.ast.stmt.ThrowStmt;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.stmt.WhileStmt;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.UnionType;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.declarations.ResolvedConstructorDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedFieldDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodLikeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedValueDeclaration;
import com.github.javaparser.resolution.logic.FunctionalInterfaceLogic;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.mvel3.bytecode.JvmTypes.OBJECT;
import static org.mvel3.bytecode.JvmTypes.STRING;
import static org.mvel3.bytecode.JvmTypes.box;
import static org.mvel3.bytecode.JvmTypes.erase;
import static org.mvel3.bytecode.JvmTypes.internalName;
import static org.mvel3.bytecode.JvmTypes.isIntegral;
import static org.mvel3.bytecode.JvmTypes.isNull;
import static org.mvel3.bytecode.JvmTypes.isNumeric;
import static org.mvel3.bytecode.JvmTypes.isPrimitive;
import static org.mvel3.bytecode.JvmTypes.isReference;
import static org.mvel3.bytecode.JvmTypes.isString;
import static org.mvel3.bytecode.JvmTypes.unbox;
import static org.mvel3.bytecode.JvmTypes.unboxed;
import static org.mvel3.bytecode.JvmTypes.wrapper;

/**
 * Builds {@link Ir} from a compilation unit of plain Java, as the MVEL rewriter leaves it.
 *
 * <p>This is where every implicit step of the source becomes explicit. The symbol solver says what each
 * name, call and constructor refers to; the builder works out the conversions between the types involved
 * (boxing, unboxing, widening, casts that erasure makes necessary) and writes them into the IR.
 *
 * <p>Anything the builder cannot compile yet, and anything the solver cannot resolve, ends in an
 * {@link UnsupportedConstructException}. Nothing has been emitted at that point.
 */
public final class IrBuilder {

    private final ClassHierarchy hierarchy;
    private final String sourceFile;

    private Ir.ClassDef cls;
    private Type thisType;
    private ResolvedReferenceTypeDeclaration thisDeclaration;
    private String thisPackage;
    private int lambdaCount;
    private int tempCount;
    private MethodContext ctx;
    /** The nulls written as {@code null}, which unlike {@code (String) null} have no type of their own. */
    private final Set<Ir.Expr> nullLiterals = Collections.newSetFromMap(new IdentityHashMap<>());

    public IrBuilder(ClassHierarchy hierarchy, String sourceFile) {
        this.hierarchy = hierarchy;
        this.sourceFile = sourceFile;
    }

    // ------------------------------------------------------------------------------------- contexts

    private static final class Scope {
        final Scope parent;
        final Map<String, Ir.Local> locals = new HashMap<>();

        Scope(Scope parent) {
            this.parent = parent;
        }
    }

    /** The method being built: its slots, its names, and what break and continue refer to. */
    private static final class MethodContext {
        final String name;
        final boolean isStatic;
        final boolean isLambda;
        final Type returnType;
        Ir.Local thisLocal;
        int nextSlot;
        Scope scope = new Scope(null);
        final Deque<Ir.JumpTarget> breakTargets = new ArrayDeque<>();
        final Deque<Ir.JumpTarget> continueTargets = new ArrayDeque<>();
        final Map<String, Ir.JumpTarget> labels = new HashMap<>();
        /** The label of the statement about to be built, for a labelled loop. */
        String pendingLabel;

        MethodContext(String name, boolean isStatic, boolean isLambda, Type returnType) {
            this.name = name;
            this.isStatic = isStatic;
            this.isLambda = isLambda;
            this.returnType = returnType;
        }
    }

    /** Thrown inside a lambda body that was built as a static method and turned out to use {@code this}. */
    private static final class NeedsThis extends RuntimeException {
        NeedsThis() {
            super(null, null, false, false);
        }
    }

    private Ir.Local declare(String name, Type type) {
        if (lookup(name) != null) {
            // Java does not let a local hide another. The compiler that reports errors gets to say so.
            throw new UnsupportedConstructException("duplicate variable", name);
        }
        Ir.Local l = new Ir.Local(name, type, ctx.nextSlot, false);
        ctx.nextSlot += type.getSize();
        ctx.scope.locals.put(name, l);
        return l;
    }

    private Ir.Local temp(Type type) {
        Ir.Local l = new Ir.Local("$t" + tempCount++, type, ctx.nextSlot, true);
        ctx.nextSlot += type.getSize();
        return l;
    }

    private Ir.Local lookup(String name) {
        for (Scope s = ctx.scope; s != null; s = s.parent) {
            Ir.Local l = s.locals.get(name);
            if (l != null) {
                return l;
            }
        }
        return null;
    }

    private void pushScope() {
        ctx.scope = new Scope(ctx.scope);
    }

    private void popScope() {
        ctx.scope = ctx.scope.parent;
    }

    private static int line(Node n) {
        return n.getRange().map(r -> r.begin.line).orElse(0);
    }

    private static UnsupportedConstructException unsupported(Node n, String detail) {
        return new UnsupportedConstructException(n.getClass().getSimpleName(), detail);
    }

    private static UnsupportedConstructException unresolved(Node n, Throwable cause) {
        if (cause instanceof UnsupportedConstructException) {
            return (UnsupportedConstructException) cause;
        }
        return new UnsupportedConstructException("unresolved " + n.getClass().getSimpleName(),
                                                 n + " (" + cause.getClass().getSimpleName() + ": " + cause.getMessage() + ")", cause);
    }

    // -------------------------------------------------------------------------------------- classes

    public List<Ir.ClassDef> build(CompilationUnit unit) {
        List<Ir.ClassDef> result = new ArrayList<>();
        String pkg = unit.getPackageDeclaration().map(p -> p.getNameAsString()).orElse("");
        for (TypeDeclaration<?> type : unit.getTypes()) {
            if (!(type instanceof ClassOrInterfaceDeclaration) || ((ClassOrInterfaceDeclaration) type).isInterface()) {
                throw unsupported(type, "only classes");
            }
            result.add(buildClass((ClassOrInterfaceDeclaration) type, pkg));
        }
        return result;
    }

    private Ir.ClassDef buildClass(ClassOrInterfaceDeclaration decl, String pkg) {
        cls = new Ir.ClassDef();
        cls.name = (pkg.isEmpty() ? "" : pkg.replace('.', '/') + "/") + decl.getNameAsString();
        cls.access = Opcodes.ACC_SUPER | accessFlags(decl.getModifiers());
        cls.sourceFile = sourceFile;
        thisType = Type.getObjectType(cls.name);
        thisPackage = pkg;
        lambdaCount = 0;
        try {
            thisDeclaration = decl.resolve();
        } catch (RuntimeException e) {
            throw unresolved(decl, e);
        }

        if (!decl.getExtendedTypes().isEmpty()) {
            cls.superName = resolve(decl.getExtendedTypes(0)).getInternalName();
        }
        for (ClassOrInterfaceType i : decl.getImplementedTypes()) {
            cls.interfaces.add(resolve(i).getInternalName());
        }
        hierarchy.register(cls.name, cls.superName, false);

        List<BodyDeclaration<?>> instanceInits = new ArrayList<>();
        List<BodyDeclaration<?>> staticInits = new ArrayList<>();
        for (BodyDeclaration<?> member : decl.getMembers()) {
            if (member instanceof FieldDeclaration) {
                FieldDeclaration f = (FieldDeclaration) member;
                for (VariableDeclarator v : f.getVariables()) {
                    Ir.FieldDef def = new Ir.FieldDef();
                    def.access = accessFlags(f.getModifiers());
                    def.name = v.getNameAsString();
                    def.descriptor = resolve(v.getType()).getDescriptor();
                    cls.fields.add(def);
                }
                if (f.getVariables().stream().anyMatch(v -> v.getInitializer().isPresent())) {
                    (f.isStatic() ? staticInits : instanceInits).add(f);
                }
            } else if (member instanceof InitializerDeclaration) {
                (((InitializerDeclaration) member).isStatic() ? staticInits : instanceInits).add(member);
            } else if (!(member instanceof MethodDeclaration) && !(member instanceof ConstructorDeclaration)) {
                throw unsupported(member, "member of a class");
            }
        }

        if (decl.getConstructors().isEmpty()) {
            cls.methods.add(buildConstructor(null, decl, instanceInits));
        }
        for (ConstructorDeclaration c : decl.getConstructors()) {
            cls.methods.add(buildConstructor(c, decl, instanceInits));
        }
        if (!staticInits.isEmpty()) {
            cls.methods.add(buildStaticInitializer(staticInits));
        }
        for (MethodDeclaration m : decl.getMethods()) {
            cls.methods.add(buildMethod(m));
        }
        addBridges(decl);
        return cls;
    }

    private static int accessFlags(NodeList<Modifier> modifiers) {
        int flags = 0;
        for (Modifier m : modifiers) {
            switch (m.getKeyword()) {
                case PUBLIC: flags |= Opcodes.ACC_PUBLIC; break;
                case PROTECTED: flags |= Opcodes.ACC_PROTECTED; break;
                case PRIVATE: flags |= Opcodes.ACC_PRIVATE; break;
                case STATIC: flags |= Opcodes.ACC_STATIC; break;
                case FINAL: flags |= Opcodes.ACC_FINAL; break;
                case ABSTRACT: flags |= Opcodes.ACC_ABSTRACT; break;
                case SYNCHRONIZED: flags |= Opcodes.ACC_SYNCHRONIZED; break;
                case VOLATILE: flags |= Opcodes.ACC_VOLATILE; break;
                case TRANSIENT: flags |= Opcodes.ACC_TRANSIENT; break;
                case STRICTFP: break;
                default: throw new UnsupportedConstructException("modifier", m.getKeyword().asString());
            }
        }
        return flags;
    }

    /** {@code var}, which the parser hands over either as its own kind of type or as a class named var. */
    private static boolean isVar(com.github.javaparser.ast.type.Type t) {
        return t.isVarType() || (t.isClassOrInterfaceType() && t.asClassOrInterfaceType().getScope().isEmpty()
                                 && t.asClassOrInterfaceType().getNameAsString().equals("var"));
    }

    private Type resolve(com.github.javaparser.ast.type.Type t) {
        if (t.isPrimitiveType()) {
            // needs no solver, and so works for a node the rewriter made and did not attach
            switch (t.asPrimitiveType().getType()) {
                case BOOLEAN: return Type.BOOLEAN_TYPE;
                case CHAR: return Type.CHAR_TYPE;
                case BYTE: return Type.BYTE_TYPE;
                case SHORT: return Type.SHORT_TYPE;
                case INT: return Type.INT_TYPE;
                case LONG: return Type.LONG_TYPE;
                case FLOAT: return Type.FLOAT_TYPE;
                default: return Type.DOUBLE_TYPE;
            }
        }
        try {
            return accessible(erase(t.resolve()));
        } catch (RuntimeException | StackOverflowError e) {
            throw unresolved(t, e);
        }
    }

    /**
     * The backend does not report errors; javac does. So a program that javac would refuse must not get
     * past the backend, or it would run where it should not compile. Here: a class the generated class may
     * not name.
     */
    private Type accessible(Type t) {
        Type element = t;
        while (element.getSort() == Type.ARRAY) {
            element = Type.getType(element.getDescriptor().substring(1));
        }
        if (element.getSort() == Type.OBJECT && !element.equals(thisType)) {
            for (Class<?> c = hierarchy.load(element.getInternalName()); c != null; c = c.getEnclosingClass()) {
                int modifiers = c.getModifiers();
                boolean samePackage = c.getPackageName().equals(thisPackage);
                if (java.lang.reflect.Modifier.isPrivate(modifiers) || (!java.lang.reflect.Modifier.isPublic(modifiers) && !samePackage)) {
                    throw new UnsupportedConstructException("not accessible", element.getClassName());
                }
            }
        }
        return t;
    }

    /** As {@link #accessible(Type)}, for a method, constructor or field. */
    private void accessible(AccessSpecifier access, ResolvedTypeDeclaration declaring, String member) {
        if (access == AccessSpecifier.PUBLIC) {
            return;
        }
        boolean own = declaring.getQualifiedName().equals(thisDeclaration.getQualifiedName());
        boolean samePackage = String.valueOf(declaring.getPackageName()).equals(thisPackage);
        if (!own && (access == AccessSpecifier.PRIVATE || !samePackage)) {
            throw new UnsupportedConstructException("not accessible", declaring.getQualifiedName() + "." + member);
        }
    }

    private Type parameterType(Parameter p) {
        Type t = resolve(p.getType());
        return p.isVarArgs() ? Type.getType("[" + t.getDescriptor()) : t;
    }

    private String descriptorOf(NodeList<Parameter> params, Type returnType) {
        StringBuilder sb = new StringBuilder("(");
        for (Parameter p : params) {
            sb.append(parameterType(p).getDescriptor());
        }
        return sb.append(')').append(returnType.getDescriptor()).toString();
    }

    private MethodContext enter(Ir.MethodDef def, boolean isStatic, boolean isLambda) {
        MethodContext saved = ctx;
        ctx = new MethodContext(def.name, isStatic, isLambda, Type.getReturnType(def.descriptor));
        if (!isStatic) {
            ctx.thisLocal = new Ir.Local("this", thisType, 0, true);
            ctx.nextSlot = 1;
        }
        return saved;
    }

    private void declareParameters(Ir.MethodDef def, NodeList<Parameter> params) {
        for (Parameter p : params) {
            def.params.add(declare(p.getNameAsString(), parameterType(p)));
        }
    }

    private Ir.MethodDef buildMethod(MethodDeclaration m) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = m.getNameAsString();
        def.access = accessFlags(m.getModifiers());
        def.descriptor = descriptorOf(m.getParameters(), resolve(m.getType()));
        def.line = line(m);
        if (!m.getParameters().isEmpty() && m.getParameter(m.getParameters().size() - 1).isVarArgs()) {
            def.access |= Opcodes.ACC_VARARGS;
        }
        for (com.github.javaparser.ast.type.ReferenceType t : m.getThrownExceptions()) {
            def.exceptions.add(resolve(t).getInternalName());
        }
        if (m.getBody().isEmpty()) {
            def.access |= Opcodes.ACC_ABSTRACT;
            return def;
        }
        MethodContext saved = enter(def, m.isStatic(), false);
        try {
            declareParameters(def, m.getParameters());
            def.body = block(m.getBody().get());
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
        return def;
    }

    private Ir.MethodDef buildConstructor(ConstructorDeclaration c, ClassOrInterfaceDeclaration decl, List<BodyDeclaration<?>> instanceInits) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = "<init>";
        def.access = c == null ? (cls.access & Opcodes.ACC_PUBLIC) : accessFlags(c.getModifiers());
        def.descriptor = c == null ? "()V" : descriptorOf(c.getParameters(), Type.VOID_TYPE);
        def.line = c == null ? line(decl) : line(c);
        MethodContext saved = enter(def, false, false);
        try {
            Ir.Block body = new Ir.Block();
            List<Statement> statements = new ArrayList<>();
            if (c != null) {
                declareParameters(def, c.getParameters());
                for (com.github.javaparser.ast.type.ReferenceType t : c.getThrownExceptions()) {
                    def.exceptions.add(resolve(t).getInternalName());
                }
                statements.addAll(c.getBody().getStatements());
            }
            boolean callsThis = false;
            if (!statements.isEmpty() && statements.get(0) instanceof ExplicitConstructorInvocationStmt) {
                ExplicitConstructorInvocationStmt call = (ExplicitConstructorInvocationStmt) statements.remove(0);
                if (call.getExpression().isPresent()) {
                    throw unsupported(call, "qualified constructor call");
                }
                callsThis = call.isThis();
                ResolvedConstructorDeclaration target;
                try {
                    target = call.resolve();
                } catch (RuntimeException e) {
                    throw unresolved(call, e);
                }
                String descriptor = JvmTypes.descriptor(target, Type.VOID_TYPE);
                List<Ir.Expr> args = arguments(target, descriptor, call.getArguments());
                body.add(new Ir.ExprStmt(new Ir.Call(Ir.CallKind.SPECIAL, callsThis ? cls.name : cls.superName, "<init>",
                                                     descriptor, false, thisRef(call), args).at(line(call))).at(line(call)));
            } else {
                body.add(new Ir.ExprStmt(new Ir.Call(Ir.CallKind.SPECIAL, cls.superName, "<init>", "()V", false,
                                                     new Ir.LocalLoad(ctx.thisLocal), List.of())));
            }
            if (!callsThis) {
                initializers(instanceInits, body, false);
            }
            for (Statement s : statements) {
                body.add(statement(s));
            }
            def.body = body;
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
        return def;
    }

    private Ir.MethodDef buildStaticInitializer(List<BodyDeclaration<?>> staticInits) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = "<clinit>";
        def.access = Opcodes.ACC_STATIC;
        def.descriptor = "()V";
        MethodContext saved = enter(def, true, false);
        try {
            def.body = new Ir.Block();
            initializers(staticInits, def.body, true);
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
        return def;
    }

    private void initializers(List<BodyDeclaration<?>> inits, Ir.Block into, boolean isStatic) {
        for (BodyDeclaration<?> init : inits) {
            if (init instanceof InitializerDeclaration) {
                into.add(block(((InitializerDeclaration) init).getBody()));
                continue;
            }
            for (VariableDeclarator v : ((FieldDeclaration) init).getVariables()) {
                if (v.getInitializer().isEmpty()) {
                    continue;
                }
                Type type = resolve(v.getType());
                Ir.Expr value = initializer(v.getInitializer().get(), type);
                Ir.Expr receiver = isStatic ? null : new Ir.LocalLoad(ctx.thisLocal);
                into.add(new Ir.ExprStmt(new Ir.FieldStore(cls.name, v.getNameAsString(), type, receiver, value)).at(line(v)));
            }
        }
    }

    /**
     * A method that overrides one whose erased descriptor differs needs a bridge with that descriptor, or
     * the JVM does not see it as an override: {@code Double eval(Map)} does not override
     * {@code Object eval(Object)} until a bridge says so.
     */
    private void addBridges(ClassOrInterfaceDeclaration decl) {
        List<ResolvedReferenceType> ancestors;
        try {
            ancestors = thisDeclaration.getAllAncestors();
        } catch (RuntimeException e) {
            throw unresolved(decl, e);
        }
        Set<String> existing = new LinkedHashSet<>();
        for (Ir.MethodDef m : cls.methods) {
            existing.add(m.name + m.descriptor);
        }
        List<Ir.MethodDef> bridges = new ArrayList<>();
        for (Ir.MethodDef m : new ArrayList<>(cls.methods)) {
            if (m.name.startsWith("<") || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0) {
                continue;
            }
            Type[] params = Type.getArgumentTypes(m.descriptor);
            for (ResolvedReferenceType ancestor : ancestors) {
                Optional<ResolvedReferenceTypeDeclaration> ancestorDecl = ancestor.getTypeDeclaration();
                if (ancestorDecl.isEmpty()) {
                    continue;
                }
                for (ResolvedMethodDeclaration inherited : ancestorDecl.get().getDeclaredMethods()) {
                    if (!inherited.getName().equals(m.name) || inherited.getNumberOfParams() != params.length || inherited.isStatic()) {
                        continue;
                    }
                    boolean overrides = true;
                    for (int i = 0; i < params.length && overrides; i++) {
                        Type seen = erase(ancestor.useThisTypeParametersOnTheGivenType(inherited.getParam(i).getType()));
                        overrides = seen.equals(params[i]);
                    }
                    if (!overrides) {
                        continue;
                    }
                    String descriptor = JvmTypes.descriptor(inherited, erase(inherited.getReturnType()));
                    if (existing.add(m.name + descriptor)) {
                        bridges.add(bridge(m, descriptor));
                    }
                }
            }
        }
        cls.methods.addAll(bridges);
    }

    private Ir.MethodDef bridge(Ir.MethodDef target, String descriptor) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = target.name;
        def.access = (target.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC;
        def.descriptor = descriptor;
        def.line = target.line;
        MethodContext saved = enter(def, false, false);
        try {
            Type[] from = Type.getArgumentTypes(descriptor);
            Type[] to = Type.getArgumentTypes(target.descriptor);
            List<Ir.Expr> args = new ArrayList<>();
            for (int i = 0; i < from.length; i++) {
                Ir.Local p = new Ir.Local("p" + i, from[i], ctx.nextSlot, true);
                ctx.nextSlot += from[i].getSize();
                def.params.add(p);
                args.add(coerce(new Ir.LocalLoad(p), to[i]));
            }
            Ir.Expr call = new Ir.Call(Ir.CallKind.VIRTUAL, cls.name, target.name, target.descriptor, false,
                                       new Ir.LocalLoad(ctx.thisLocal), args);
            def.body = new Ir.Block();
            if (call.type.getSort() == Type.VOID) {
                def.body.add(new Ir.ExprStmt(call));
                def.body.add(new Ir.Return(null));
            } else {
                def.body.add(new Ir.Return(coerce(call, Type.getReturnType(descriptor))));
            }
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
        return def;
    }

    // ----------------------------------------------------------------------------------- statements

    private Ir.Block block(BlockStmt b) {
        Ir.Block result = new Ir.Block();
        result.at(line(b));
        pushScope();
        try {
            for (Statement s : b.getStatements()) {
                result.add(statement(s));
            }
        } finally {
            popScope();
        }
        return result;
    }

    /** A statement in a scope of its own, as the body of an if or a loop is. */
    private Ir.Stmt scoped(Statement s) {
        if (s instanceof BlockStmt) {
            return block((BlockStmt) s);
        }
        pushScope();
        try {
            return new Ir.Block().add(statement(s));
        } finally {
            popScope();
        }
    }

    private Ir.Stmt statement(Statement s) {
        String label = ctx.pendingLabel;
        ctx.pendingLabel = null;
        int line = line(s);
        if (s instanceof BlockStmt) {
            return block((BlockStmt) s);
        } else if (s instanceof ExpressionStmt) {
            Expression e = ((ExpressionStmt) s).getExpression();
            if (e instanceof VariableDeclarationExpr) {
                return declarations((VariableDeclarationExpr) e).at(line);
            }
            return new Ir.ExprStmt(expression(e)).at(line);
        } else if (s instanceof IfStmt) {
            IfStmt i = (IfStmt) s;
            pushScope();
            try {
                Ir.Expr condition = condition(i.getCondition());
                Ir.Stmt then = scoped(i.getThenStmt());
                Ir.Stmt otherwise = i.getElseStmt().isPresent() ? scoped(i.getElseStmt().get()) : null;
                return new Ir.If(condition, then, otherwise).at(line);
            } finally {
                popScope();
            }
        } else if (s instanceof WhileStmt) {
            WhileStmt w = (WhileStmt) s;
            Ir.JumpTarget target = loopTarget(label);
            try {
                Ir.Expr condition = condition(w.getCondition());
                return new Ir.Loop(List.of(), condition, List.of(), scoped(w.getBody()), true, target).at(line);
            } finally {
                leaveLoop(label);
            }
        } else if (s instanceof DoStmt) {
            DoStmt d = (DoStmt) s;
            Ir.JumpTarget target = loopTarget(label);
            try {
                Ir.Stmt body = scoped(d.getBody());
                return new Ir.Loop(List.of(), condition(d.getCondition()), List.of(), body, false, target).at(line);
            } finally {
                leaveLoop(label);
            }
        } else if (s instanceof ForStmt) {
            return forLoop((ForStmt) s, label).at(line);
        } else if (s instanceof ForEachStmt) {
            return forEach((ForEachStmt) s, label).at(line);
        } else if (s instanceof ReturnStmt) {
            ReturnStmt r = (ReturnStmt) s;
            if (r.getExpression().isEmpty()) {
                return new Ir.Return(null).at(line);
            }
            if (ctx.returnType.getSort() == Type.VOID) {
                // only in a lambda whose body is an expression and whose interface method returns nothing
                return new Ir.Block().add(new Ir.ExprStmt(expression(r.getExpression().get())).at(line)).add(new Ir.Return(null).at(line));
            }
            return new Ir.Return(initializer(r.getExpression().get(), ctx.returnType)).at(line);
        } else if (s instanceof ThrowStmt) {
            return new Ir.Throw(coerce(expression(((ThrowStmt) s).getExpression()), JvmTypes.THROWABLE)).at(line);
        } else if (s instanceof BreakStmt) {
            BreakStmt b = (BreakStmt) s;
            Ir.JumpTarget target = b.getLabel().isPresent() ? ctx.labels.get(b.getLabel().get().asString()) : ctx.breakTargets.peek();
            if (target == null) {
                throw unsupported(s, "break without a target");
            }
            return new Ir.Break(target).at(line);
        } else if (s instanceof ContinueStmt) {
            ContinueStmt c = (ContinueStmt) s;
            Ir.JumpTarget target = c.getLabel().isPresent() ? ctx.labels.get(c.getLabel().get().asString()) : ctx.continueTargets.peek();
            if (target == null) {
                throw unsupported(s, "continue without a target");
            }
            return new Ir.Continue(target).at(line);
        } else if (s instanceof LabeledStmt) {
            return labeled((LabeledStmt) s).at(line);
        } else if (s instanceof TryStmt) {
            return tryStatement((TryStmt) s).at(line);
        } else if (s instanceof SwitchStmt) {
            return switchStatement((SwitchStmt) s).at(line);
        } else if (s instanceof SynchronizedStmt) {
            SynchronizedStmt sy = (SynchronizedStmt) s;
            Ir.Expr lock = expression(sy.getExpression());
            return new Ir.Synchronized(lock, temp(OBJECT), block(sy.getBody())).at(line);
        } else if (s instanceof EmptyStmt) {
            return new Ir.Block();
        }
        throw unsupported(s, "");
    }

    private Ir.JumpTarget loopTarget(String label) {
        Ir.JumpTarget target = new Ir.JumpTarget(label);
        ctx.breakTargets.push(target);
        ctx.continueTargets.push(target);
        if (label != null) {
            ctx.labels.put(label, target);
        }
        return target;
    }

    private void leaveLoop(String label) {
        ctx.breakTargets.pop();
        ctx.continueTargets.pop();
        if (label != null) {
            ctx.labels.remove(label);
        }
    }

    private Ir.Stmt labeled(LabeledStmt l) {
        String name = l.getLabel().asString();
        Statement body = l.getStatement();
        if (body instanceof WhileStmt || body instanceof DoStmt || body instanceof ForStmt || body instanceof ForEachStmt) {
            // The loop takes the label, so that continue can name it.
            ctx.pendingLabel = name;
            return statement(body);
        }
        Ir.JumpTarget target = new Ir.JumpTarget(name);
        ctx.labels.put(name, target);
        try {
            return new Ir.Labeled(target, statement(body));
        } finally {
            ctx.labels.remove(name);
        }
    }

    private Ir.Stmt declarations(VariableDeclarationExpr d) {
        Ir.Block result = null;
        Ir.Stmt single = null;
        for (VariableDeclarator v : d.getVariables()) {
            Ir.Expr init = null;
            Type type;
            if (isVar(v.getType())) {
                if (v.getInitializer().isEmpty()) {
                    throw unsupported(v, "var without an initial value");
                }
                init = expression(v.getInitializer().get());
                if (nullLiterals.contains(init) || init.type.getSort() == Type.VOID) {
                    throw unsupported(v, "var without a type to take");
                }
                type = init.type;
            } else {
                type = resolve(v.getType());
                if (v.getInitializer().isPresent()) {
                    init = initializer(v.getInitializer().get(), type);
                }
            }
            Ir.Stmt decl = new Ir.LocalDecl(declare(v.getNameAsString(), type), init).at(line(v));
            if (single == null && result == null) {
                single = decl;
            } else {
                if (result == null) {
                    result = new Ir.Block().add(single);
                }
                result.add(decl);
            }
        }
        if (result != null) {
            // Several declarations in one statement: the variables belong to the enclosing block, not to this one.
            return new Ir.Group(result.statements);
        }
        return single;
    }

    /** A value for a variable, field or return of the given type; an array initializer takes its type from it. */
    private Ir.Expr initializer(Expression e, Type type) {
        if (e instanceof ArrayInitializerExpr) {
            return arrayInitializer((ArrayInitializerExpr) e, type);
        }
        return coerce(expression(e), type);
    }

    private Ir.Expr arrayInitializer(ArrayInitializerExpr e, Type arrayType) {
        if (arrayType.getSort() != Type.ARRAY) {
            throw unsupported(e, "array initializer for " + arrayType.getClassName());
        }
        Type element = Type.getType(arrayType.getDescriptor().substring(1));
        List<Ir.Expr> values = new ArrayList<>();
        for (Expression v : e.getValues()) {
            values.add(initializer(v, element));
        }
        return new Ir.ArrayInit(arrayType, values).at(line(e));
    }

    private Ir.Stmt forLoop(ForStmt f, String label) {
        pushScope();
        Ir.JumpTarget target = loopTarget(label);
        try {
            List<Ir.Stmt> init = new ArrayList<>();
            for (Expression e : f.getInitialization()) {
                if (e instanceof VariableDeclarationExpr) {
                    Ir.Stmt d = declarations((VariableDeclarationExpr) e);
                    init.add(d);
                } else {
                    init.add(new Ir.ExprStmt(expression(e)).at(line(e)));
                }
            }
            Ir.Expr condition = f.getCompare().isPresent() ? condition(f.getCompare().get()) : null;
            List<Ir.Stmt> update = new ArrayList<>();
            for (Expression e : f.getUpdate()) {
                update.add(new Ir.ExprStmt(expression(e)).at(line(e)));
            }
            return new Ir.Loop(init, condition, update, scoped(f.getBody()), true, target);
        } finally {
            leaveLoop(label);
            popScope();
        }
    }

    private Ir.Stmt forEach(ForEachStmt f, String label) {
        pushScope();
        Ir.JumpTarget target = loopTarget(label);
        try {
            VariableDeclarator v = f.getVariable().getVariable(0);
            Ir.Expr iterable = expression(f.getIterable());
            List<Ir.Stmt> init = new ArrayList<>();
            Ir.Block body = new Ir.Block();

            if (iterable.type.getSort() == Type.ARRAY) {
                Type element = Type.getType(iterable.type.getDescriptor().substring(1));
                Type variableType = isVar(v.getType()) ? element : resolve(v.getType());
                Ir.Local array = temp(iterable.type);
                Ir.Local length = temp(Type.INT_TYPE);
                Ir.Local index = temp(Type.INT_TYPE);
                init.add(new Ir.LocalDecl(array, iterable));
                init.add(new Ir.LocalDecl(length, new Ir.ArrayLength(new Ir.LocalLoad(array))));
                init.add(new Ir.LocalDecl(index, new Ir.Const(0, Type.INT_TYPE)));
                Ir.Expr condition = new Ir.Compare(Ir.CompareOp.LT, new Ir.LocalLoad(index), new Ir.LocalLoad(length));
                Ir.Local variable = declare(v.getNameAsString(), variableType);
                body.add(new Ir.LocalDecl(variable, coerce(new Ir.ArrayLoad(new Ir.LocalLoad(array), new Ir.LocalLoad(index), element), variableType)).at(line(v)));
                body.add(scoped(f.getBody()));
                List<Ir.Stmt> update = List.of(new Ir.ExprStmt(new Ir.LocalInc(index, 1, false)));
                return new Ir.Loop(init, condition, update, body, true, target);
            }

            Type variableType;
            if (isVar(v.getType())) {
                Type solved = v.getType().isVarType() ? staticType(v.getType()) : null;
                variableType = solved != null && isReference(solved) ? solved : OBJECT;
            } else {
                variableType = resolve(v.getType());
            }
            Type iteratorType = Type.getObjectType("java/util/Iterator");
            Ir.Local iterator = temp(iteratorType);
            Ir.Expr receiver = coerce(iterable, Type.getObjectType("java/lang/Iterable"));
            init.add(new Ir.LocalDecl(iterator, new Ir.Call(Ir.CallKind.INTERFACE, "java/lang/Iterable", "iterator",
                                                           "()Ljava/util/Iterator;", true, receiver, List.of()).at(line(f.getIterable()))));
            Ir.Expr condition = new Ir.Call(Ir.CallKind.INTERFACE, "java/util/Iterator", "hasNext", "()Z", true,
                                            new Ir.LocalLoad(iterator), List.of());
            Ir.Expr next = new Ir.Call(Ir.CallKind.INTERFACE, "java/util/Iterator", "next", "()Ljava/lang/Object;", true,
                                       new Ir.LocalLoad(iterator), List.of());
            Ir.Local variable = declare(v.getNameAsString(), variableType);
            body.add(new Ir.LocalDecl(variable, coerce(next, variableType)).at(line(v)));
            body.add(scoped(f.getBody()));
            return new Ir.Loop(init, condition, List.of(), body, true, target);
        } finally {
            leaveLoop(label);
            popScope();
        }
    }

    private Ir.Stmt tryStatement(TryStmt t) {
        if (!t.getResources().isEmpty()) {
            throw unsupported(t, "try with resources");
        }
        Ir.Block body = block(t.getTryBlock());
        List<Ir.Catch> catches = new ArrayList<>();
        for (CatchClause c : t.getCatchClauses()) {
            pushScope();
            try {
                Parameter p = c.getParameter();
                List<String> types = new ArrayList<>();
                Type variableType;
                if (p.getType() instanceof UnionType) {
                    for (com.github.javaparser.ast.type.ReferenceType alternative : ((UnionType) p.getType()).getElements()) {
                        types.add(resolve(alternative).getInternalName());
                    }
                    variableType = JvmTypes.THROWABLE;
                    for (String type : types) {
                        variableType = types.indexOf(type) == 0 ? Type.getObjectType(type)
                                                               : Type.getObjectType(hierarchy.commonSuperClass(variableType.getInternalName(), type));
                    }
                } else {
                    variableType = resolve(p.getType());
                    types.add(variableType.getInternalName());
                }
                Ir.Local variable = declare(p.getNameAsString(), variableType);
                catches.add(new Ir.Catch(types, variable, block(c.getBody())));
            } finally {
                popScope();
            }
        }
        Ir.Block finallyBlock = t.getFinallyBlock().isPresent() ? block(t.getFinallyBlock().get()) : null;
        return new Ir.Try(body, catches, finallyBlock);
    }

    private Ir.Stmt switchStatement(SwitchStmt s) {
        Ir.Expr selector = expression(s.getSelector());
        Type selectorType = unboxed(selector.type) != null ? unboxed(selector.type) : selector.type;
        if (!isIntegral(selectorType) || selectorType.getSort() == Type.LONG) {
            throw unsupported(s, "switch on " + selector.type.getClassName());
        }
        Ir.JumpTarget target = new Ir.JumpTarget(null);
        ctx.breakTargets.push(target);
        pushScope();
        try {
            List<Ir.SwitchCase> cases = new ArrayList<>();
            for (SwitchEntry entry : s.getEntries()) {
                boolean arrow = entry.getType() != SwitchEntry.Type.STATEMENT_GROUP;
                if (entry.getGuard().isPresent()) {
                    throw unsupported(entry, "guard");
                }
                List<Integer> keys = new ArrayList<>();
                for (Expression label : entry.getLabels()) {
                    Object value = constant(label);
                    if (value instanceof Character) {
                        value = (int) (Character) value;
                    }
                    if (!(value instanceof Integer)) {
                        throw unsupported(entry, "case label " + label);
                    }
                    keys.add((Integer) value);
                }
                List<Ir.Stmt> body = new ArrayList<>();
                for (Statement st : entry.getStatements()) {
                    body.add(statement(st));
                }
                if (arrow) {
                    body.add(new Ir.Break(target));
                }
                cases.add(new Ir.SwitchCase(keys, body));
            }
            return new Ir.Switch(coerce(selector, Type.INT_TYPE), cases, target);
        } finally {
            popScope();
            ctx.breakTargets.pop();
        }
    }

    /** The value of a constant expression as far as case labels need it, or null. */
    private Object constant(Expression e) {
        if (e instanceof EnclosedExpr) {
            return constant(((EnclosedExpr) e).getInner());
        }
        if (e instanceof IntegerLiteralExpr) {
            Number n = ((IntegerLiteralExpr) e).asNumber();
            return n instanceof Integer ? n : null;
        }
        if (e instanceof CharLiteralExpr) {
            return ((CharLiteralExpr) e).asChar();
        }
        if (e instanceof UnaryExpr && ((UnaryExpr) e).getOperator() == UnaryExpr.Operator.MINUS) {
            Object v = constant(((UnaryExpr) e).getExpression());
            return v instanceof Integer ? -(Integer) v : null;
        }
        return null;
    }

    // ------------------------------------------------------------------------------------ expressions

    private Ir.Expr condition(Expression e) {
        return coerce(expression(e), Type.BOOLEAN_TYPE);
    }

    private Ir.Expr expression(Expression e) {
        Ir.Expr result = expression0(e);
        if (result.line == 0) {
            result.line = line(e);
        }
        return result;
    }

    private Ir.Expr expression0(Expression e) {
        if (e instanceof EnclosedExpr) {
            return expression(((EnclosedExpr) e).getInner());
        } else if (e instanceof IntegerLiteralExpr) {
            Number n = ((IntegerLiteralExpr) e).asNumber();
            if (!(n instanceof Integer)) {
                throw unsupported(e, "integer literal out of range");
            }
            return new Ir.Const(n, Type.INT_TYPE);
        } else if (e instanceof LongLiteralExpr) {
            Number n = ((LongLiteralExpr) e).asNumber();
            if (!(n instanceof Long)) {
                throw unsupported(e, "long literal out of range");
            }
            return new Ir.Const(n, Type.LONG_TYPE);
        } else if (e instanceof DoubleLiteralExpr) {
            String text = ((DoubleLiteralExpr) e).getValue().replace("_", "");
            if (text.endsWith("f") || text.endsWith("F")) {
                return new Ir.Const(Float.parseFloat(text.substring(0, text.length() - 1)), Type.FLOAT_TYPE);
            }
            return new Ir.Const(((DoubleLiteralExpr) e).asDouble(), Type.DOUBLE_TYPE);
        } else if (e instanceof BooleanLiteralExpr) {
            return new Ir.Const(((BooleanLiteralExpr) e).getValue() ? 1 : 0, Type.BOOLEAN_TYPE);
        } else if (e instanceof CharLiteralExpr) {
            return new Ir.Const((int) ((CharLiteralExpr) e).asChar(), Type.CHAR_TYPE);
        } else if (e instanceof StringLiteralExpr) {
            return new Ir.Const(((StringLiteralExpr) e).asString(), STRING);
        } else if (e instanceof TextBlockLiteralExpr) {
            return new Ir.Const(((TextBlockLiteralExpr) e).asString(), STRING);
        } else if (e instanceof NullLiteralExpr) {
            Ir.Expr literal = new Ir.Const(null, OBJECT);
            nullLiterals.add(literal);
            return literal;
        } else if (e instanceof NameExpr) {
            return name((NameExpr) e);
        } else if (e instanceof ThisExpr) {
            if (((ThisExpr) e).getTypeName().isPresent()) {
                throw unsupported(e, "qualified this");
            }
            return thisRef(e);
        } else if (e instanceof FieldAccessExpr) {
            return fieldAccess((FieldAccessExpr) e);
        } else if (e instanceof ArrayAccessExpr) {
            ArrayAccessExpr a = (ArrayAccessExpr) e;
            Ir.Expr array = expression(a.getName());
            if (array.type.getSort() != Type.ARRAY) {
                throw unsupported(e, "index into " + array.type.getClassName());
            }
            return new Ir.ArrayLoad(array, coerce(expression(a.getIndex()), Type.INT_TYPE), Type.getType(array.type.getDescriptor().substring(1)));
        } else if (e instanceof ArrayCreationExpr) {
            return arrayCreation((ArrayCreationExpr) e);
        } else if (e instanceof AssignExpr) {
            return assign((AssignExpr) e);
        } else if (e instanceof UnaryExpr) {
            return unary((UnaryExpr) e);
        } else if (e instanceof BinaryExpr) {
            return binary((BinaryExpr) e);
        } else if (e instanceof ConditionalExpr) {
            return conditional((ConditionalExpr) e);
        } else if (e instanceof CastExpr) {
            CastExpr c = (CastExpr) e;
            if (c.getType().isIntersectionType()) {
                throw unsupported(e, "cast to an intersection type");
            }
            return cast(expression(c.getExpression()), resolve(c.getType()));
        } else if (e instanceof InstanceOfExpr) {
            return instanceOf((InstanceOfExpr) e);
        } else if (e instanceof MethodCallExpr) {
            return call((MethodCallExpr) e);
        } else if (e instanceof ObjectCreationExpr) {
            return creation((ObjectCreationExpr) e);
        } else if (e instanceof ClassExpr) {
            return classLiteral((ClassExpr) e);
        } else if (e instanceof LambdaExpr) {
            return lambda((LambdaExpr) e);
        } else if (e instanceof MethodReferenceExpr) {
            return methodReference((MethodReferenceExpr) e);
        }
        throw unsupported(e, "");
    }

    private Ir.Expr thisRef(Node at) {
        if (ctx.isStatic) {
            if (ctx.isLambda) {
                throw new NeedsThis();
            }
            throw unsupported(at, "this in a static method");
        }
        return new Ir.LocalLoad(ctx.thisLocal);
    }

    /** The type the solver gives an expression, erased; the fallback when it cannot say. */
    private Type staticType(Expression e, Type fallback) {
        try {
            Type t = erase(e.calculateResolvedType());
            return t.getSort() == Type.VOID ? fallback : t;
        } catch (RuntimeException | StackOverflowError ex) {
            return fallback;
        }
    }

    /** The type the solver gives a {@code var}, erased, or null when it cannot say. */
    private Type staticType(com.github.javaparser.ast.type.Type t) {
        try {
            return erase(t.resolve());
        } catch (RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    /** Narrows a value of an erased type to the type the expression has in the source, where they differ. */
    private Ir.Expr narrow(Ir.Expr value, Expression source) {
        if (!isReference(value.type)) {
            return value;
        }
        Type t = staticType(source, value.type);
        if (!isReference(t) || isAssignable(value.type, t)) {
            return value;
        }
        return new Ir.Cast(value, t).at(value.line);
    }

    private Ir.Expr name(NameExpr n) {
        Ir.Local local = lookup(n.getNameAsString());
        if (local != null) {
            return new Ir.LocalLoad(local);
        }
        ResolvedValueDeclaration d;
        try {
            d = n.resolve();
        } catch (RuntimeException e) {
            throw unresolved(n, e);
        }
        return narrow(field(d, null, n), n);
    }

    /** Loads a field or an enum constant. {@code scope} is the expression before the dot, if there is one. */
    private Ir.Expr field(ResolvedValueDeclaration d, Expression scope, Expression at) {
        if (d.isEnumConstant()) {
            Type type = accessible(erase(d.asEnumConstant().getType()));
            return new Ir.FieldLoad(type.getInternalName(), d.getName(), type, null);
        }
        if (!d.isField()) {
            throw unsupported(at, "not a field: " + d.getName());
        }
        ResolvedFieldDeclaration f = d.asField();
        Type type = erase(f.getType());
        String owner = internalName(f.declaringType().asReferenceType());
        accessible(f.accessSpecifier(), f.declaringType(), f.getName());
        accessible(Type.getObjectType(owner));
        if (f.isStatic()) {
            return new Ir.FieldLoad(owner, f.getName(), type, null);
        }
        Ir.Expr receiver = scope == null ? thisRef(at) : coerce(expression(scope), Type.getObjectType(owner));
        return new Ir.FieldLoad(owner, f.getName(), type, receiver);
    }

    private Ir.Expr fieldAccess(FieldAccessExpr f) {
        ResolvedValueDeclaration d = null;
        try {
            d = f.resolve();
        } catch (RuntimeException | StackOverflowError e) {
            // an array length, or a field the solver does not find
        }
        if (d != null && (d.isField() || d.isEnumConstant())) {
            Expression scope = f.getScope();
            if (scope instanceof ThisExpr || scope instanceof SuperExpr) {
                scope = null;
            }
            return narrow(field(d, scope, f), f);
        }
        Ir.Expr scope = expression(f.getScope());
        if (scope.type.getSort() == Type.ARRAY && f.getNameAsString().equals("length")) {
            return new Ir.ArrayLength(scope);
        }
        throw unsupported(f, "cannot resolve " + f);
    }

    private Ir.Expr classLiteral(ClassExpr c) {
        Type t = c.getType().isVoidType() ? Type.VOID_TYPE : resolve(c.getType());
        if (isReference(t)) {
            return new Ir.Const(t, Type.getObjectType("java/lang/Class"));
        }
        String holder = t.getSort() == Type.VOID ? "java/lang/Void" : wrapper(t).getInternalName();
        return new Ir.FieldLoad(holder, "TYPE", Type.getObjectType("java/lang/Class"), null);
    }

    private Ir.Expr arrayCreation(ArrayCreationExpr a) {
        Type arrayType = Type.getType("[".repeat(a.getLevels().size()) + resolve(a.getElementType()).getDescriptor());
        if (a.getInitializer().isPresent()) {
            return arrayInitializer(a.getInitializer().get(), arrayType);
        }
        List<Ir.Expr> dimensions = new ArrayList<>();
        for (com.github.javaparser.ast.ArrayCreationLevel level : a.getLevels()) {
            if (level.getDimension().isPresent()) {
                dimensions.add(coerce(expression(level.getDimension().get()), Type.INT_TYPE));
            }
        }
        return new Ir.NewArray(arrayType, dimensions);
    }

    // ---------------------------------------------------------------------------------- conversions

    /** Whether a value of one JVM type may be used as another without a cast, as far as is known. */
    private boolean isAssignable(Type from, Type to) {
        if (from.equals(to)) {
            return true;
        }
        if (!isReference(from) || !isReference(to)) {
            return false;
        }
        if (to.equals(OBJECT)) {
            return true;
        }
        if (from.getSort() == Type.ARRAY) {
            if (to.getSort() == Type.ARRAY) {
                Type fe = Type.getType(from.getDescriptor().substring(1));
                Type te = Type.getType(to.getDescriptor().substring(1));
                return isReference(fe) && isReference(te) && isAssignable(fe, te);
            }
            String name = to.getInternalName();
            return name.equals("java/lang/Cloneable") || name.equals("java/io/Serializable");
        }
        if (to.getSort() == Type.ARRAY) {
            return false;
        }
        return hierarchy.isSubtype(from.getInternalName(), to.getInternalName());
    }

    /**
     * Converts a value to the type that an assignment, an argument or a return expects: widening, boxing,
     * unboxing, and for references a cast where erasure has lost what the source knows.
     */
    private Ir.Expr coerce(Ir.Expr e, Type target) {
        Type source = e.type;
        if (target.getSort() == Type.VOID || source.equals(target)) {
            return e;
        }
        if (source.getSort() == Type.VOID) {
            throw new UnsupportedConstructException("void value", "a call that returns nothing is used as a value");
        }
        if (isPrimitive(source) && isPrimitive(target)) {
            if (!widens(source, target) && !fitsAsConstant(e, target)) {
                // Not a conversion Java makes by itself. The compiler that reports errors gets to say so.
                throw new UnsupportedConstructException("conversion", source.getClassName() + " to " + target.getClassName());
            }
            return new Ir.Cast(e, target).at(e.line);
        }
        if (isPrimitive(source)) {
            Type targetPrimitive = unboxed(target);
            if (targetPrimitive != null && !targetPrimitive.equals(source)) {
                return box(coerce(e, targetPrimitive));
            }
            return box(e);
        }
        if (isPrimitive(target)) {
            if (isNull(e)) {
                throw new UnsupportedConstructException("conversion", "null to " + target.getClassName());
            }
            Type sourcePrimitive = unboxed(source);
            if (sourcePrimitive != null) {
                return coerce(unbox(e), target);
            }
            return unbox(new Ir.Cast(e, wrapper(target)).at(e.line));
        }
        if (isNull(e)) {
            return new Ir.Const(null, target).at(e.line);
        }
        if (isAssignable(source, target)) {
            return e;
        }
        return new Ir.Cast(e, target).at(e.line);
    }

    private static int rank(Type t) {
        switch (t.getSort()) {
            case Type.BYTE: return 1;
            case Type.SHORT: return 2;
            case Type.CHAR: return 2;
            case Type.INT: return 3;
            case Type.LONG: return 4;
            case Type.FLOAT: return 5;
            case Type.DOUBLE: return 6;
            default: return 0;
        }
    }

    /** Whether Java widens one primitive type to another without being asked (JLS 5.1.2). */
    private static boolean widens(Type from, Type to) {
        if (from.getSort() == Type.BOOLEAN || to.getSort() == Type.BOOLEAN) {
            return false;
        }
        if (to.getSort() == Type.CHAR || (from.getSort() == Type.CHAR && to.getSort() == Type.SHORT)) {
            return false;
        }
        return rank(from) < rank(to);
    }

    /** An int constant may be assigned to a byte, short or char that can hold it (JLS 5.2). */
    private static boolean fitsAsConstant(Ir.Expr e, Type to) {
        if (!(e instanceof Ir.Const) || !(((Ir.Const) e).value instanceof Integer) || e.type.getSort() == Type.BOOLEAN) {
            return false;
        }
        int v = (Integer) ((Ir.Const) e).value;
        switch (to.getSort()) {
            case Type.BYTE: return v >= Byte.MIN_VALUE && v <= Byte.MAX_VALUE;
            case Type.SHORT: return v >= Short.MIN_VALUE && v <= Short.MAX_VALUE;
            case Type.CHAR: return v >= Character.MIN_VALUE && v <= Character.MAX_VALUE;
            default: return false;
        }
    }

    /** A cast written in the source. */
    private Ir.Expr cast(Ir.Expr e, Type target) {
        Type source = e.type;
        if (isPrimitive(source) && isPrimitive(target)) {
            return source.equals(target) ? e : new Ir.Cast(e, target).at(e.line);
        }
        if (isReference(source) && isReference(target)) {
            if (isNull(e)) {
                return new Ir.Const(null, target).at(e.line);
            }
            return isAssignable(source, target) ? retype(e, target) : new Ir.Cast(e, target).at(e.line);
        }
        return coerce(e, target);
    }

    /** Gives a reference the type of a supertype, so that what uses the value sees the type that was written. */
    private static Ir.Expr retype(Ir.Expr e, Type target) {
        return e.type.equals(target) ? e : new Ir.Cast(e, target).at(e.line);
    }

    /** A number or a boolean out of its wrapper, if it is in one. */
    private static Ir.Expr primitive(Ir.Expr e) {
        return unboxed(e.type) != null ? unbox(e) : e;
    }

    private Ir.Expr numeric(Ir.Expr e, Node at) {
        Ir.Expr p = primitive(e);
        if (!isNumeric(p.type)) {
            throw unsupported(at, "not a number: " + e.type.getClassName());
        }
        return p;
    }

    // ------------------------------------------------------------------------------------- operators

    private Ir.Expr unary(UnaryExpr u) {
        switch (u.getOperator()) {
            case PLUS: {
                Ir.Expr v = numeric(expression(u.getExpression()), u);
                return coerce(v, JvmTypes.unaryPromotion(v.type));
            }
            case MINUS: {
                Expression operand = u.getExpression();
                if (operand instanceof IntegerLiteralExpr && ((IntegerLiteralExpr) operand).getValue().replace("_", "").equals("2147483648")) {
                    return new Ir.Const(Integer.MIN_VALUE, Type.INT_TYPE);
                }
                if (operand instanceof LongLiteralExpr) {
                    String text = ((LongLiteralExpr) operand).getValue().replace("_", "");
                    if (text.substring(0, text.length() - 1).equals("9223372036854775808")) {
                        return new Ir.Const(Long.MIN_VALUE, Type.LONG_TYPE);
                    }
                }
                Ir.Expr v = numeric(expression(operand), u);
                v = coerce(v, JvmTypes.unaryPromotion(v.type));
                if (v instanceof Ir.Const) {
                    Object c = ((Ir.Const) v).value;
                    if (c instanceof Integer) return new Ir.Const(-(Integer) c, v.type);
                    if (c instanceof Long) return new Ir.Const(-(Long) c, v.type);
                    if (c instanceof Float) return new Ir.Const(-(Float) c, v.type);
                    if (c instanceof Double) return new Ir.Const(-(Double) c, v.type);
                }
                return new Ir.Unary(Ir.UnaryOp.NEG, v);
            }
            case BITWISE_COMPLEMENT: {
                Ir.Expr v = numeric(expression(u.getExpression()), u);
                if (!isIntegral(v.type)) {
                    throw unsupported(u, "~ on " + v.type.getClassName());
                }
                return new Ir.Unary(Ir.UnaryOp.BIT_NOT, coerce(v, JvmTypes.unaryPromotion(v.type)));
            }
            case LOGICAL_COMPLEMENT:
                return new Ir.Not(condition(u.getExpression()));
            case PREFIX_INCREMENT:
                return increment(u.getExpression(), 1, false, u);
            case PREFIX_DECREMENT:
                return increment(u.getExpression(), -1, false, u);
            case POSTFIX_INCREMENT:
                return increment(u.getExpression(), 1, true, u);
            default:
                return increment(u.getExpression(), -1, true, u);
        }
    }

    /** Something that can be assigned to: a local, a field or an array element, with its operands evaluated once. */
    private abstract static class Place {
        final Type type;
        final List<Ir.Stmt> setup = new ArrayList<>();

        Place(Type type) {
            this.type = type;
        }

        abstract Ir.Expr load();

        abstract Ir.Expr store(Ir.Expr value);
    }

    /**
     * @param reused whether the place is both read and written, so that what it is made of (the object of a
     *               field, the array and the index of an element) must be evaluated once and kept
     */
    private Place place(Expression target, boolean reused) {
        if (target instanceof EnclosedExpr) {
            return place(((EnclosedExpr) target).getInner(), reused);
        }
        if (target instanceof NameExpr) {
            Ir.Local local = lookup(((NameExpr) target).getNameAsString());
            if (local != null) {
                return new Place(local.type) {
                    @Override Ir.Expr load() { return new Ir.LocalLoad(local); }
                    @Override Ir.Expr store(Ir.Expr value) { return new Ir.LocalStore(local, value); }
                };
            }
        }
        if (target instanceof NameExpr || target instanceof FieldAccessExpr) {
            ResolvedValueDeclaration d;
            try {
                d = target instanceof NameExpr ? ((NameExpr) target).resolve() : ((FieldAccessExpr) target).resolve();
            } catch (RuntimeException e) {
                throw unresolved(target, e);
            }
            if (!d.isField()) {
                throw unsupported(target, "cannot assign to " + target);
            }
            ResolvedFieldDeclaration f = d.asField();
            Type type = erase(f.getType());
            String owner = internalName(f.declaringType().asReferenceType());
            String name = f.getName();
            accessible(f.accessSpecifier(), f.declaringType(), name);
            accessible(Type.getObjectType(owner));
            if (!ctx.name.startsWith("<") && isFinalField(owner, name)) {
                throw unsupported(target, "assignment to a final field");
            }
            if (f.isStatic()) {
                return new Place(type) {
                    @Override Ir.Expr load() { return new Ir.FieldLoad(owner, name, type, null); }
                    @Override Ir.Expr store(Ir.Expr value) { return new Ir.FieldStore(owner, name, type, null, value); }
                };
            }
            Expression scope = target instanceof FieldAccessExpr ? ((FieldAccessExpr) target).getScope() : null;
            Ir.Expr receiver = scope == null || scope instanceof ThisExpr ? thisRef(target) : coerce(expression(scope), Type.getObjectType(owner));
            List<Ir.Stmt> setup = new ArrayList<>();
            Ir.Expr kept = keep(receiver, reused, setup);
            Place p = new Place(type) {
                @Override Ir.Expr load() { return new Ir.FieldLoad(owner, name, type, kept); }
                @Override Ir.Expr store(Ir.Expr value) { return new Ir.FieldStore(owner, name, type, kept, value); }
            };
            p.setup.addAll(setup);
            return p;
        }
        if (target instanceof ArrayAccessExpr) {
            ArrayAccessExpr a = (ArrayAccessExpr) target;
            Ir.Expr array = expression(a.getName());
            if (array.type.getSort() != Type.ARRAY) {
                throw unsupported(target, "index into " + array.type.getClassName());
            }
            Ir.Expr index = coerce(expression(a.getIndex()), Type.INT_TYPE);
            Type element = Type.getType(array.type.getDescriptor().substring(1));
            List<Ir.Stmt> setup = new ArrayList<>();
            Ir.Expr keptArray = keep(array, reused, setup);
            Ir.Expr keptIndex = keep(index, reused, setup);
            Place p = new Place(element) {
                @Override Ir.Expr load() { return new Ir.ArrayLoad(keptArray, keptIndex, element); }
                @Override Ir.Expr store(Ir.Expr value) { return new Ir.ArrayStore(keptArray, keptIndex, value, element); }
            };
            p.setup.addAll(setup);
            return p;
        }
        throw unsupported(target, "cannot assign to " + target);
    }

    private boolean isFinalField(String owner, String name) {
        Class<?> c = hierarchy.load(owner);
        if (c == null) {
            return false;
        }
        try {
            return java.lang.reflect.Modifier.isFinal(c.getDeclaredField(name).getModifiers());
        } catch (NoSuchFieldException | LinkageError e) {
            return false;
        }
    }

    /**
     * What to use for an operand of a place. An operand that is used twice is evaluated once, into a
     * temporary that the set-up fills.
     */
    private Ir.Expr keep(Ir.Expr operand, boolean reused, List<Ir.Stmt> setup) {
        boolean simple = operand instanceof Ir.LocalLoad || operand instanceof Ir.Const;
        if (!reused || simple) {
            return operand;
        }
        Ir.Local t = temp(operand.type);
        setup.add(new Ir.LocalDecl(t, operand));
        return new Ir.LocalLoad(t);
    }

    private static Ir.Expr withSetup(Place p, Ir.Expr result) {
        return p.setup.isEmpty() ? result : new Ir.Seq(p.setup, result);
    }

    private Ir.Expr increment(Expression target, int delta, boolean post, Node at) {
        Place p = place(target, true);
        Type primitive = unboxed(p.type) != null ? unboxed(p.type) : p.type;
        if (!isNumeric(primitive)) {
            throw unsupported(at, "++ or -- on " + p.type.getClassName());
        }
        if (p.setup.isEmpty() && p.type.getSort() == Type.INT && p.load() instanceof Ir.LocalLoad) {
            return new Ir.LocalInc(((Ir.LocalLoad) p.load()).local, delta, post);
        }
        Type op = JvmTypes.unaryPromotion(primitive);
        Ir.Expr one = oneOf(op);
        Ir.BinaryOp operator = delta > 0 ? Ir.BinaryOp.ADD : Ir.BinaryOp.SUB;
        if (!post) {
            Ir.Expr changed = new Ir.Binary(operator, coerce(primitive(p.load()), op), one, op);
            return withSetup(p, p.store(backTo(changed, p.type)));
        }
        Ir.Local old = temp(p.type);
        List<Ir.Stmt> statements = new ArrayList<>(p.setup);
        statements.add(new Ir.LocalDecl(old, p.load()));
        Ir.Expr changed = new Ir.Binary(operator, coerce(primitive(new Ir.LocalLoad(old)), op), one, op);
        statements.add(new Ir.ExprStmt(p.store(backTo(changed, p.type))));
        return new Ir.Seq(statements, new Ir.LocalLoad(old));
    }

    private static Ir.Expr oneOf(Type t) {
        switch (t.getSort()) {
            case Type.LONG: return new Ir.Const(1L, t);
            case Type.FLOAT: return new Ir.Const(1f, t);
            case Type.DOUBLE: return new Ir.Const(1d, t);
            default: return new Ir.Const(1, t);
        }
    }

    /** The result of a compound operation, narrowed (and boxed) back to the type of what it is assigned to. */
    private Ir.Expr backTo(Ir.Expr value, Type target) {
        Type primitive = unboxed(target);
        if (primitive != null) {
            return box(value.type.equals(primitive) ? value : new Ir.Cast(value, primitive));
        }
        if (isPrimitive(target)) {
            return value.type.equals(target) ? value : new Ir.Cast(value, target);
        }
        return coerce(value, target);
    }

    private Ir.Expr assign(AssignExpr a) {
        if (a.getOperator() == AssignExpr.Operator.ASSIGN) {
            Place p = place(a.getTarget(), false);
            return withSetup(p, p.store(initializer(a.getValue(), p.type)));
        }
        Place p = place(a.getTarget(), true);
        Ir.Expr value = expression(a.getValue());
        Ir.Expr result;
        if (a.getOperator() == AssignExpr.Operator.PLUS && isString(p.type)) {
            result = concat(p.load(), value);
        } else {
            result = backTo(arithmetic(operatorOf(a.getOperator()), p.load(), value, a), p.type);
        }
        return withSetup(p, p.store(result));
    }

    private static BinaryExpr.Operator operatorOf(AssignExpr.Operator op) {
        switch (op) {
            case PLUS: return BinaryExpr.Operator.PLUS;
            case MINUS: return BinaryExpr.Operator.MINUS;
            case MULTIPLY: return BinaryExpr.Operator.MULTIPLY;
            case DIVIDE: return BinaryExpr.Operator.DIVIDE;
            case REMAINDER: return BinaryExpr.Operator.REMAINDER;
            case BINARY_AND: return BinaryExpr.Operator.BINARY_AND;
            case BINARY_OR: return BinaryExpr.Operator.BINARY_OR;
            case XOR: return BinaryExpr.Operator.XOR;
            case LEFT_SHIFT: return BinaryExpr.Operator.LEFT_SHIFT;
            case SIGNED_RIGHT_SHIFT: return BinaryExpr.Operator.SIGNED_RIGHT_SHIFT;
            case UNSIGNED_RIGHT_SHIFT: return BinaryExpr.Operator.UNSIGNED_RIGHT_SHIFT;
            default: throw new IllegalArgumentException(op.toString());
        }
    }

    private static Ir.Expr concat(Ir.Expr left, Ir.Expr right) {
        List<Ir.Expr> parts = new ArrayList<>();
        if (left instanceof Ir.Concat) {
            parts.addAll(((Ir.Concat) left).parts);
        } else {
            parts.add(left);
        }
        if (right instanceof Ir.Concat) {
            parts.addAll(((Ir.Concat) right).parts);
        } else {
            parts.add(right);
        }
        return new Ir.Concat(parts);
    }

    private Ir.Expr binary(BinaryExpr b) {
        BinaryExpr.Operator op = b.getOperator();
        if (op == BinaryExpr.Operator.AND) {
            return new Ir.And(condition(b.getLeft()), condition(b.getRight()));
        }
        if (op == BinaryExpr.Operator.OR) {
            return new Ir.Or(condition(b.getLeft()), condition(b.getRight()));
        }
        Ir.Expr left = expression(b.getLeft());
        Ir.Expr right = expression(b.getRight());
        switch (op) {
            case EQUALS:
            case NOT_EQUALS:
                return equality(op == BinaryExpr.Operator.EQUALS ? Ir.CompareOp.EQ : Ir.CompareOp.NE, left, right, b);
            case LESS:
                return relational(Ir.CompareOp.LT, left, right, b);
            case LESS_EQUALS:
                return relational(Ir.CompareOp.LE, left, right, b);
            case GREATER:
                return relational(Ir.CompareOp.GT, left, right, b);
            case GREATER_EQUALS:
                return relational(Ir.CompareOp.GE, left, right, b);
            case PLUS:
                if (isString(left.type) || isString(right.type)) {
                    if (left.type.getSort() == Type.VOID || right.type.getSort() == Type.VOID) {
                        throw unsupported(b, "void in a concatenation");
                    }
                    return concat(left, right);
                }
                return arithmetic(op, left, right, b);
            default:
                return arithmetic(op, left, right, b);
        }
    }

    private Ir.Expr relational(Ir.CompareOp op, Ir.Expr left, Ir.Expr right, Node at) {
        left = numeric(left, at);
        right = numeric(right, at);
        Type t = JvmTypes.binaryPromotion(left.type, right.type);
        return new Ir.Compare(op, coerce(left, t), coerce(right, t));
    }

    private Ir.Expr equality(Ir.CompareOp op, Ir.Expr left, Ir.Expr right, Node at) {
        boolean leftPrimitive = isPrimitive(left.type);
        boolean rightPrimitive = isPrimitive(right.type);
        if (leftPrimitive || rightPrimitive) {
            Ir.Expr l = primitive(left);
            Ir.Expr r = primitive(right);
            if (!isPrimitive(l.type) || !isPrimitive(r.type)) {
                throw unsupported(at, "== between " + left.type.getClassName() + " and " + right.type.getClassName());
            }
            if (l.type.getSort() == Type.BOOLEAN || r.type.getSort() == Type.BOOLEAN) {
                if (l.type.getSort() != r.type.getSort()) {
                    throw unsupported(at, "== between " + left.type.getClassName() + " and " + right.type.getClassName());
                }
                return new Ir.Compare(op, l, r);
            }
            Type t = JvmTypes.binaryPromotion(l.type, r.type);
            return new Ir.Compare(op, coerce(l, t), coerce(r, t));
        }
        return new Ir.Compare(op, left, right);
    }

    private Ir.Expr arithmetic(BinaryExpr.Operator op, Ir.Expr left, Ir.Expr right, Node at) {
        Ir.Expr l = primitive(left);
        Ir.Expr r = primitive(right);
        boolean logical = op == BinaryExpr.Operator.BINARY_AND || op == BinaryExpr.Operator.BINARY_OR || op == BinaryExpr.Operator.XOR;
        if (logical && l.type.getSort() == Type.BOOLEAN && r.type.getSort() == Type.BOOLEAN) {
            return new Ir.Binary(binaryOp(op), l, r, Type.BOOLEAN_TYPE);
        }
        if (!isNumeric(l.type) || !isNumeric(r.type)) {
            throw unsupported(at, op.asString() + " between " + left.type.getClassName() + " and " + right.type.getClassName());
        }
        boolean shift = op == BinaryExpr.Operator.LEFT_SHIFT || op == BinaryExpr.Operator.SIGNED_RIGHT_SHIFT || op == BinaryExpr.Operator.UNSIGNED_RIGHT_SHIFT;
        if (shift) {
            if (!isIntegral(l.type) || !isIntegral(r.type)) {
                throw unsupported(at, "shift of " + l.type.getClassName());
            }
            Type t = JvmTypes.unaryPromotion(l.type);
            return new Ir.Binary(binaryOp(op), coerce(l, t), coerce(r, Type.INT_TYPE), t);
        }
        Type t = JvmTypes.binaryPromotion(l.type, r.type);
        if (logical && !isIntegral(t)) {
            throw unsupported(at, op.asString() + " on " + t.getClassName());
        }
        return new Ir.Binary(binaryOp(op), coerce(l, t), coerce(r, t), t);
    }

    private static Ir.BinaryOp binaryOp(BinaryExpr.Operator op) {
        switch (op) {
            case PLUS: return Ir.BinaryOp.ADD;
            case MINUS: return Ir.BinaryOp.SUB;
            case MULTIPLY: return Ir.BinaryOp.MUL;
            case DIVIDE: return Ir.BinaryOp.DIV;
            case REMAINDER: return Ir.BinaryOp.REM;
            case BINARY_AND: return Ir.BinaryOp.AND;
            case BINARY_OR: return Ir.BinaryOp.OR;
            case XOR: return Ir.BinaryOp.XOR;
            case LEFT_SHIFT: return Ir.BinaryOp.SHL;
            case SIGNED_RIGHT_SHIFT: return Ir.BinaryOp.SHR;
            case UNSIGNED_RIGHT_SHIFT: return Ir.BinaryOp.USHR;
            default: throw new IllegalArgumentException(op.toString());
        }
    }

    private Ir.Expr conditional(ConditionalExpr c) {
        Ir.Expr condition = condition(c.getCondition());
        Ir.Expr a = expression(c.getThenExpr());
        Ir.Expr b = expression(c.getElseExpr());
        Type type = conditionalType(a, b, c);
        return new Ir.Conditional(condition, coerce(a, type), coerce(b, type), type);
    }

    /** The type of {@code c ? a : b} (JLS 15.25), without the special cases for constants. */
    private Type conditionalType(Ir.Expr a, Ir.Expr b, ConditionalExpr at) {
        if (a.type.equals(b.type)) {
            return a.type;
        }
        Type pa = isPrimitive(a.type) ? a.type : unboxed(a.type);
        Type pb = isPrimitive(b.type) ? b.type : unboxed(b.type);
        if (pa != null && pb != null) {
            if (pa.getSort() == Type.BOOLEAN && pb.getSort() == Type.BOOLEAN) {
                return Type.BOOLEAN_TYPE;
            }
            if (isNumeric(pa) && isNumeric(pb)) {
                return pa.equals(pb) ? pa : JvmTypes.binaryPromotion(pa, pb);
            }
        }
        Type ra = isPrimitive(a.type) ? wrapper(a.type) : a.type;
        Type rb = isPrimitive(b.type) ? wrapper(b.type) : b.type;
        if (isNull(a)) {
            return rb;
        }
        if (isNull(b)) {
            return ra;
        }
        if (isAssignable(ra, rb)) {
            return rb;
        }
        if (isAssignable(rb, ra)) {
            return ra;
        }
        Type solved = staticType(at, OBJECT);
        if (isReference(solved) && isAssignable(ra, solved) && isAssignable(rb, solved)) {
            return solved;
        }
        return OBJECT;
    }

    private Ir.Expr instanceOf(InstanceOfExpr i) {
        Ir.Expr operand = expression(i.getExpression());
        if (isPrimitive(operand.type)) {
            throw unsupported(i, "instanceof on " + operand.type.getClassName());
        }
        Ir.Local binding = null;
        Type type;
        if (i.getPattern().isPresent()) {
            PatternExpr pattern = i.getPattern().get();
            if (!(pattern instanceof TypePatternExpr)) {
                throw unsupported(pattern, "");
            }
            TypePatternExpr typePattern = (TypePatternExpr) pattern;
            type = resolve(typePattern.getType());
            binding = declare(typePattern.getNameAsString(), type);
        } else {
            type = resolve(i.getType());
        }
        if (!isReference(type)) {
            throw unsupported(i, "instanceof " + type.getClassName());
        }
        return new Ir.InstanceOf(operand, type, binding);
    }

    // ----------------------------------------------------------------------------------------- calls

    private List<Ir.Expr> arguments(ResolvedMethodLikeDeclaration target, String descriptor, NodeList<Expression> args) {
        Type[] params = Type.getArgumentTypes(descriptor);
        List<Ir.Expr> values = new ArrayList<>();
        for (Expression a : args) {
            values.add(expression(a));
        }
        return arguments(params, target.hasVariadicParameter(), values);
    }

    private List<Ir.Expr> arguments(Type[] params, boolean variadic, List<Ir.Expr> values) {
        List<Ir.Expr> result = new ArrayList<>();
        int fixed = variadic ? params.length - 1 : params.length;
        if (values.size() < fixed || (!variadic && values.size() != params.length)) {
            throw new UnsupportedConstructException("call", values.size() + " arguments for " + params.length + " parameters");
        }
        for (int i = 0; i < fixed; i++) {
            result.add(coerce(values.get(i), params[i]));
        }
        if (variadic) {
            Type arrayType = params[fixed];
            // A bare null is the array itself; a null with a type, as in (String) null, is its one element.
            if (values.size() == params.length && (nullLiterals.contains(values.get(fixed)) || isAssignable(values.get(fixed).type, arrayType))) {
                result.add(coerce(values.get(fixed), arrayType));
            } else {
                Type element = Type.getType(arrayType.getDescriptor().substring(1));
                List<Ir.Expr> rest = new ArrayList<>();
                for (int i = fixed; i < values.size(); i++) {
                    rest.add(coerce(values.get(i), element));
                }
                result.add(new Ir.ArrayInit(arrayType, rest));
            }
        }
        return result;
    }

    private boolean isInterface(Type owner, ResolvedReferenceTypeDeclaration fallback) {
        Boolean known = hierarchy.isInterface(owner.getInternalName());
        if (known != null) {
            return known;
        }
        return fallback != null && fallback.isInterface();
    }

    private Ir.Expr call(MethodCallExpr c) {
        ResolvedMethodDeclaration m;
        try {
            m = c.resolve();
        } catch (RuntimeException | StackOverflowError e) {
            throw unresolved(c, e);
        }
        ResolvedReferenceTypeDeclaration declaring = m.declaringType();
        Type declaringType = Type.getObjectType(internalName(declaring));
        String descriptor = JvmTypes.descriptor(m, erase(m.getReturnType()));
        accessible(m.accessSpecifier(), declaring, m.getName());
        Optional<Expression> scope = c.getScope();
        int line = c.getName().getRange().map(r -> r.begin.line).orElse(line(c));

        Ir.Expr call;
        if (m.isStatic()) {
            List<Ir.Expr> args = arguments(m, descriptor, c.getArguments());
            accessible(declaringType);
            call = new Ir.Call(Ir.CallKind.STATIC, declaringType.getInternalName(), m.getName(), descriptor, declaring.isInterface(), null, args);
        } else if (scope.isPresent() && scope.get() instanceof SuperExpr) {
            if (((SuperExpr) scope.get()).getTypeName().isPresent()) {
                throw unsupported(c, "qualified super");
            }
            Ir.Expr receiver = thisRef(c);
            List<Ir.Expr> args = arguments(m, descriptor, c.getArguments());
            call = new Ir.Call(Ir.CallKind.SPECIAL, cls.superName, m.getName(), descriptor, false, receiver, args);
        } else if (scope.isEmpty() || scope.get() instanceof ThisExpr) {
            Ir.Expr receiver = thisRef(c);
            List<Ir.Expr> args = arguments(m, descriptor, c.getArguments());
            call = new Ir.Call(Ir.CallKind.VIRTUAL, cls.name, m.getName(), descriptor, false, receiver, args);
        } else {
            Ir.Expr receiver = expression(scope.get());
            if (isPrimitive(receiver.type)) {
                throw unsupported(c, "call on " + receiver.type.getClassName());
            }
            // The owner named in the call is the type of the receiver, as javac has it: the class that
            // declares the method may not be accessible where a subclass is.
            Type owner = staticType(scope.get(), receiver.type);
            if (!isReference(owner)) {
                owner = receiver.type;
            }
            if (owner.getSort() == Type.ARRAY) {
                if (!m.getName().equals("clone")) {
                    owner = OBJECT;
                }
            } else if (owner.equals(OBJECT) && !declaringType.equals(OBJECT)) {
                owner = declaringType;
            }
            accessible(owner);
            boolean itf = owner.getSort() != Type.ARRAY && isInterface(owner, owner.equals(declaringType) ? declaring : null);
            receiver = coerce(receiver, owner);
            List<Ir.Expr> args = arguments(m, descriptor, c.getArguments());
            call = new Ir.Call(itf ? Ir.CallKind.INTERFACE : Ir.CallKind.VIRTUAL, owner.getInternalName(), m.getName(), descriptor, itf, receiver, args);
        }
        call.at(line);
        return call.type.getSort() == Type.VOID || isPrimitive(call.type) ? call : narrow(call, c);
    }

    private Ir.Expr creation(ObjectCreationExpr o) {
        if (o.getAnonymousClassBody().isPresent()) {
            throw unsupported(o, "anonymous class");
        }
        if (o.getScope().isPresent()) {
            throw unsupported(o, "inner class creation");
        }
        ResolvedConstructorDeclaration target;
        try {
            target = o.resolve();
        } catch (RuntimeException | StackOverflowError e) {
            throw unresolved(o, e);
        }
        String owner = internalName(target.declaringType());
        accessible(target.accessSpecifier(), target.declaringType(), "<init>");
        accessible(Type.getObjectType(owner));
        Class<?> loaded = hierarchy.load(owner);
        if (loaded != null && (loaded.isInterface() || java.lang.reflect.Modifier.isAbstract(loaded.getModifiers()))) {
            throw unsupported(o, "creation of an abstract class");
        }
        if (loaded != null && loaded.isMemberClass() && !java.lang.reflect.Modifier.isStatic(loaded.getModifiers())) {
            throw unsupported(o, "inner class creation");
        }
        String descriptor = JvmTypes.descriptor(target, Type.VOID_TYPE);
        return new Ir.New(owner, descriptor, arguments(target, descriptor, o.getArguments()));
    }

    // --------------------------------------------------------------------------------------- lambdas

    private static final Handle LAMBDA_METAFACTORY = new Handle(
            Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
            + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)"
            + "Ljava/lang/invoke/CallSite;", false);

    /** The interface a lambda or method reference implements, and the one method of it. */
    private static final class FunctionalTarget {
        Type interfaceType;
        String methodName;
        /** As the interface declares it, erased. */
        String declaredDescriptor;
        /** With the type arguments of this use. */
        Type[] parameterTypes;
        Type returnType;
    }

    /**
     * The type a lambda sees where the interface is used with a wildcard: for {@code Predicate<? super Order>}
     * the parameter is an Order (JLS 9.9).
     */
    private static ResolvedType withoutWildcard(ResolvedType t) {
        return t.isWildcard() && t.asWildcard().isBounded() ? t.asWildcard().getBoundedType() : t;
    }

    private FunctionalTarget functionalTarget(Expression e) {
        try {
            ResolvedType type = e.calculateResolvedType();
            MethodUsage method = FunctionalInterfaceLogic.getFunctionalMethod(type)
                    .orElseThrow(() -> unsupported(e, "not a functional interface: " + type.describe()));
            // The method may be inherited, as apply is by UnaryOperator; its types are in terms of the
            // interface that declares it.
            ResolvedReferenceType owner = type.asReferenceType();
            String declaring = method.declaringType().getQualifiedName();
            if (!owner.getQualifiedName().equals(declaring)) {
                for (ResolvedReferenceType ancestor : owner.getAllAncestors()) {
                    if (ancestor.getQualifiedName().equals(declaring)) {
                        owner = ancestor;
                        break;
                    }
                }
            }
            FunctionalTarget t = new FunctionalTarget();
            t.interfaceType = erase(type);
            t.methodName = method.getName();
            t.declaredDescriptor = JvmTypes.descriptor(method.getDeclaration(), erase(method.getDeclaration().getReturnType()));
            Type[] declared = Type.getArgumentTypes(t.declaredDescriptor);
            t.parameterTypes = new Type[method.getNoParams()];
            for (int i = 0; i < t.parameterTypes.length; i++) {
                Type p = erase(withoutWildcard(owner.useThisTypeParametersOnTheGivenType(method.getParamType(i))));
                // A primitive stays as declared; a reference may be more specific than the declaration.
                t.parameterTypes[i] = isPrimitive(declared[i]) || !isReference(p) ? declared[i] : p;
            }
            Type declaredReturn = Type.getReturnType(t.declaredDescriptor);
            Type r = erase(withoutWildcard(owner.useThisTypeParametersOnTheGivenType(method.returnType())));
            t.returnType = isReference(declaredReturn) && isReference(r) ? r : declaredReturn;
            return t;
        } catch (RuntimeException | StackOverflowError ex) {
            throw unresolved(e, ex);
        }
    }

    private Ir.Expr lambda(LambdaExpr l) {
        FunctionalTarget target = functionalTarget(l);
        if (target.parameterTypes.length != l.getParameters().size()) {
            throw unsupported(l, "parameter count");
        }
        Type[] parameterTypes = target.parameterTypes.clone();
        for (int i = 0; i < parameterTypes.length; i++) {
            Parameter p = l.getParameter(i);
            if (!p.getType().isUnknownType() && !isVar(p.getType())) {
                parameterTypes[i] = parameterType(p);
            }
        }

        // What the body uses of the enclosing method is passed in as leading parameters.
        Set<String> parameterNames = new LinkedHashSet<>();
        l.getParameters().forEach(p -> parameterNames.add(p.getNameAsString()));
        Map<String, Ir.Local> captured = new LinkedHashMap<>();
        for (NameExpr n : l.getBody().findAll(NameExpr.class)) {
            String name = n.getNameAsString();
            if (!parameterNames.contains(name) && !captured.containsKey(name)) {
                Ir.Local outer = lookup(name);
                if (outer != null) {
                    captured.put(name, outer);
                }
            }
        }

        int savedMethods = cls.methods.size();
        int savedCount = lambdaCount;
        Ir.MethodDef body;
        boolean usesThis = false;
        try {
            body = lambdaBody(l, target, parameterTypes, captured, true);
        } catch (NeedsThis retry) {
            while (cls.methods.size() > savedMethods) {
                cls.methods.remove(cls.methods.size() - 1);
            }
            lambdaCount = savedCount;
            usesThis = true;
            thisRef(l); // an enclosing lambda that was built without this is rebuilt in its turn
            body = lambdaBody(l, target, parameterTypes, captured, false);
        }
        cls.methods.add(body);

        List<Ir.Expr> args = new ArrayList<>();
        StringBuilder site = new StringBuilder("(");
        if (usesThis) {
            args.add(thisRef(l));
            site.append(thisType.getDescriptor());
        }
        for (Ir.Local c : captured.values()) {
            args.add(new Ir.LocalLoad(c));
            site.append(c.type.getDescriptor());
        }
        site.append(')').append(target.interfaceType.getDescriptor());

        Handle implementation = new Handle(usesThis ? Opcodes.H_INVOKESPECIAL : Opcodes.H_INVOKESTATIC, cls.name, body.name, body.descriptor, false);
        Type instantiated = Type.getMethodType(target.returnType, parameterTypes);
        return new Ir.Dynamic(target.methodName, site.toString(), LAMBDA_METAFACTORY,
                              new Object[] {Type.getMethodType(target.declaredDescriptor), implementation, instantiated}, args);
    }

    private Ir.MethodDef lambdaBody(LambdaExpr l, FunctionalTarget target, Type[] parameterTypes, Map<String, Ir.Local> captured, boolean isStatic) {
        Ir.MethodDef def = new Ir.MethodDef();
        String host = ctx.name.startsWith("lambda$") ? ctx.name.substring("lambda$".length(), ctx.name.lastIndexOf('$'))
                                                     : ctx.name.equals("<init>") ? "new" : ctx.name.equals("<clinit>") ? "static" : ctx.name;
        def.name = "lambda$" + host + "$" + lambdaCount++;
        def.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0);
        def.line = line(l);
        StringBuilder descriptor = new StringBuilder("(");
        for (Ir.Local c : captured.values()) {
            descriptor.append(c.type.getDescriptor());
        }
        for (Type p : parameterTypes) {
            descriptor.append(p.getDescriptor());
        }
        def.descriptor = descriptor.append(')').append(target.returnType.getDescriptor()).toString();

        MethodContext saved = enter(def, isStatic, true);
        try {
            for (Ir.Local c : captured.values()) {
                def.params.add(declare(c.name, c.type));
            }
            for (int i = 0; i < parameterTypes.length; i++) {
                def.params.add(declare(l.getParameter(i).getNameAsString(), parameterTypes[i]));
            }
            Statement body = l.getBody();
            if (body instanceof ExpressionStmt) {
                Expression value = ((ExpressionStmt) body).getExpression();
                def.body = new Ir.Block();
                if (target.returnType.getSort() == Type.VOID) {
                    def.body.add(new Ir.ExprStmt(expression(value)).at(line(value)));
                } else {
                    def.body.add(new Ir.Return(initializer(value, target.returnType)).at(line(value)));
                }
            } else {
                def.body = block((BlockStmt) body);
            }
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
        return def;
    }

    /**
     * The types the interface method has for one use of a method reference. Where the types of the use say
     * less than the method needs, as with a raw type, the types of the method stand in: the JVM then casts.
     */
    private Type instantiated(FunctionalTarget target, Type[] implementation, Node at) {
        if (implementation.length != target.parameterTypes.length) {
            throw unsupported(at, "parameter count");
        }
        Type[] declared = Type.getArgumentTypes(target.declaredDescriptor);
        Type[] params = new Type[implementation.length];
        for (int i = 0; i < params.length; i++) {
            Type wanted = isPrimitive(implementation[i]) ? wrapper(implementation[i]) : implementation[i];
            if (isPrimitive(declared[i])) {
                params[i] = declared[i];
            } else if (isAssignable(target.parameterTypes[i], wanted)) {
                params[i] = target.parameterTypes[i];
            } else {
                params[i] = wanted;
            }
        }
        return Type.getMethodType(target.returnType, params);
    }

    private Ir.Expr methodReference(MethodReferenceExpr r) {
        FunctionalTarget target = functionalTarget(r);
        Expression scope = r.getScope();
        String name = r.getIdentifier();
        Type instantiated = Type.getMethodType(target.returnType, target.parameterTypes);
        Type declared = Type.getMethodType(target.declaredDescriptor);

        if (name.equals("new")) {
            throw unsupported(r, "constructor reference");
        }
        ResolvedMethodDeclaration m;
        try {
            m = r.resolve();
        } catch (RuntimeException | StackOverflowError e) {
            throw unresolved(r, e);
        }
        if (m.hasVariadicParameter()) {
            throw unsupported(r, "reference to a method with variable arguments");
        }
        ResolvedReferenceTypeDeclaration declaring = m.declaringType();
        String descriptor = JvmTypes.descriptor(m, erase(m.getReturnType()));
        String owner = internalName(declaring);
        boolean itf = declaring.isInterface();
        accessible(m.accessSpecifier(), declaring, m.getName());
        accessible(Type.getObjectType(owner));
        Type[] implementation = Type.getArgumentTypes(descriptor);

        if (m.isStatic()) {
            Handle h = new Handle(Opcodes.H_INVOKESTATIC, owner, m.getName(), descriptor, itf);
            return new Ir.Dynamic(target.methodName, "()" + target.interfaceType.getDescriptor(), LAMBDA_METAFACTORY,
                                  new Object[] {declared, h, instantiated(target, implementation, r)}, List.of());
        }
        Handle h = new Handle(itf ? Opcodes.H_INVOKEINTERFACE : Opcodes.H_INVOKEVIRTUAL, owner, m.getName(), descriptor, itf);
        if (scope instanceof TypeExpr) {
            // Type::method, the receiver is the first argument
            Type[] withReceiver = new Type[implementation.length + 1];
            withReceiver[0] = Type.getObjectType(owner);
            System.arraycopy(implementation, 0, withReceiver, 1, implementation.length);
            return new Ir.Dynamic(target.methodName, "()" + target.interfaceType.getDescriptor(), LAMBDA_METAFACTORY,
                                  new Object[] {declared, h, instantiated(target, withReceiver, r)}, List.of());
        }
        instantiated = instantiated(target, implementation, r);
        if (scope instanceof SuperExpr) {
            throw unsupported(r, "super::method");
        }
        Ir.Expr receiver = coerce(expression(scope), Type.getObjectType(owner));
        Ir.Expr checked = new Ir.Cast(new Ir.Call(Ir.CallKind.STATIC, "java/util/Objects", "requireNonNull",
                                                  "(Ljava/lang/Object;)Ljava/lang/Object;", false, null, List.of(receiver)),
                                      Type.getObjectType(owner));
        return new Ir.Dynamic(target.methodName, "(L" + owner + ";)" + target.interfaceType.getDescriptor(), LAMBDA_METAFACTORY,
                              new Object[] {declared, h, instantiated}, List.of(checked));
    }
}
