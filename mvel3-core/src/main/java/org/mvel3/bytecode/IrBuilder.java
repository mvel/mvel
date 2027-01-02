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
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.CompactConstructorDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.InitializerDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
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
import com.github.javaparser.ast.expr.LiteralExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.PatternExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.SuperExpr;
import com.github.javaparser.ast.expr.SwitchExpr;
import com.github.javaparser.ast.expr.TextBlockLiteralExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.expr.TypeExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.nodeTypes.SwitchNode;
import com.github.javaparser.ast.stmt.AssertStmt;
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
import com.github.javaparser.ast.stmt.LocalClassDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalEnumDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalRecordDeclarationStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.SwitchStmt;
import com.github.javaparser.ast.stmt.SynchronizedStmt;
import com.github.javaparser.ast.stmt.ThrowStmt;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.stmt.WhileStmt;
import com.github.javaparser.ast.stmt.YieldStmt;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.UnionType;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.Resolvable;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.declarations.ResolvedConstructorDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedFieldDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodLikeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeParameterDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedValueDeclaration;
import com.github.javaparser.resolution.logic.FunctionalInterfaceLogic;
import com.github.javaparser.resolution.model.typesystem.ReferenceTypeImpl;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.symbolsolver.javaparsermodel.declarations.JavaParserTypeParameter;
import org.mvel3.bytecode.ir.Ir;
import org.mvel3.javacompiler.JavaConfiguration;
import org.mvel3.transpiler.Reachability;
import org.mvel3.util.JavaLiterals;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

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

    /** The class being built, with what is known of it; {@code cls} and {@code thisType} are parts of it. */
    private ClassContext current;
    private Ir.ClassDef cls;
    private Type thisType;
    private String thisPackage;
    private int lambdaCount;
    private int tempCount;
    private boolean usesAssertions;
    private MethodContext ctx;
    /** Everything built so far, by name. A class in a lambda or in an initializer may be built more than once. */
    private final Map<String, Ir.ClassDef> built = new LinkedHashMap<>();
    /** The names of the classes that are declared in methods; one of them may not be meant before it is declared. */
    private final Set<String> namesOfLocalClasses = new HashSet<>();
    /** Whether there are classes in methods. Only then do the classes being compiled have stubs. */
    private boolean isNest;
    /** Whether a class or method being compiled has type parameters. */
    private boolean hasOwnVariables;
    /** For a copy that a lambda or a class has of a variable, that variable. */
    private final Map<Ir.Local, Ir.Local> copiedFrom = new IdentityHashMap<>();
    /** The nulls written as {@code null}, which unlike {@code (String) null} have no type of their own. */
    private final Set<Ir.Expr> nullLiterals = Collections.newSetFromMap(new IdentityHashMap<>());
    /**
     * Values and variables whose type is known only as far as erasure leaves it, because nothing here could
     * work out a type variable: {@code box.get()} is an Object, but javac may know it to be a String. Such a
     * value may be passed on, but nothing may be decided by its type; see {@link #isVague}.
     */
    private final Set<Ir.Expr> vagueValues = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Values of a conditional between unrelated types, for which there is no single class. */
    private final Set<Ir.Expr> unionValues = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Ir.Local> vagueLocals = Collections.newSetFromMap(new IdentityHashMap<>());
    /** The methods that the calls built so far go to. */
    private final Map<MethodCallExpr, Executable> calledMethods = new IdentityHashMap<>();
    /** The values that a switch expression can have. */
    private final Map<SwitchExpr, List<Expression>> switchResults = new IdentityHashMap<>();
    /** The final fields of the classes built here that are constants, by class and name. */
    private final Map<String, Ir.Const> fieldConstants = new HashMap<>();
    /** Those that may be one, but whose value is not known. */
    private final Set<String> undecidedConstants = new HashSet<>();
    private final Set<String> withKnownConstants = new HashSet<>();
    /** Variables whose type is written out in the source, type arguments included. */
    private final Set<Ir.Local> exactLocals = Collections.newSetFromMap(new IdentityHashMap<>());
    private CompilationUnit unit;
    /** Finds methods and constructors where the symbol solver cannot. */
    private final Overloads overloads = new Overloads(this::isAssignable);
    /**
     * For a lambda or method reference passed as an argument: the interface the parameter asks for, worked
     * out from the method that was chosen. Used when the solver cannot type the argument itself.
     */
    private final Map<Expression, Supplier<FunctionalTarget>> expectedTargets = new IdentityHashMap<>();

    public IrBuilder(ClassHierarchy hierarchy, String sourceFile) {
        this.hierarchy = hierarchy;
        this.sourceFile = sourceFile;
    }

    // ------------------------------------------------------------------------------------- contexts

    private static final class Scope {
        final Scope parent;
        final Map<String, Ir.Local> locals = new HashMap<>();
        final Map<String, ClassContext> classes = new HashMap<>();

        Scope(Scope parent) {
            this.parent = parent;
        }
    }

    /** The method being built: its slots, its names, and what break and continue refer to. */
    private static final class MethodContext {
        final String name;
        final boolean isStatic;
        final boolean isLambda;
        /** False in a lambda whose result is for Java to infer, as for {@code map}: what the lambda returns then has a say in it. */
        boolean isResultWritten = true;
        /** The type of the result before erasure, or null if there is none or it is not known. */
        ResolvedType writtenReturn;
        final Type returnType;
        Ir.Local thisLocal;
        int nextSlot;
        Scope scope = new Scope(null);
        final Deque<Ir.JumpTarget> breakTargets = new ArrayDeque<>();
        final Deque<Ir.JumpTarget> continueTargets = new ArrayDeque<>();
        final Map<String, Ir.JumpTarget> labels = new HashMap<>();
        /** The label of the statement about to be built, for a labelled loop. */
        String pendingLabel;
        /** The switch expression that a {@code yield} gives its value to, or null outside of one. */
        SwitchResult switchResult;
        /** For the body of a lambda, the method around it. */
        MethodContext enclosing;
        /** In a constructor: the parameters with the object around the class and the variables it uses. */
        Ir.Local outerInstance;
        Ir.Local enumName;
        Ir.Local enumOrdinal;

        final Map<Ir.Local, Ir.Local> passed = new IdentityHashMap<>();
        /** While the arguments for another constructor are built: there is no object yet. */
        boolean isBeforeSuper;
        /** While an initializer is built: the fields that are declared after it, or by it. */
        Set<String> laterFields;
        /** The constructor of a record without parameters of its own. */
        boolean isCompact;
        String descriptor;

        MethodContext(String name, boolean isStatic, boolean isLambda, Type returnType) {
            this.name = name;
            this.isStatic = isStatic;
            this.isLambda = isLambda;
            this.returnType = returnType;
        }

        /** For a lambda, the method that it stands in. */
        MethodContext outermost() {
            return enclosing == null ? this : enclosing.outermost();
        }
    }

    /** A class being built: the one of the unit, or one that is declared in a method. */
    private static final class ClassContext {
        final Ir.ClassDef def;
        final Type type;
        /** The name in the source, or null for an anonymous class. */
        final String name;
        /** The class around it, and the method it stands in; null for the class of the unit. */
        final ClassContext outer;
        final MethodContext around;
        /** Whether its objects belong to one of the class around it. */
        boolean hasOuterInstance;
        /** Whether this is an enum class (constructors get name/ordinal prepended). */
        boolean isEnum;
        /** The variables of the methods around it that it uses, each with the name of the field that has its value. */
        final Map<Ir.Local, String> captured = new LinkedHashMap<>();
        /** The class without its code, or null if the unit has only one class. */
        Class<?> stub;
        /** The components of a record; otherwise null. */
        NodeList<Parameter> components;
        /** All that it extends and implements, with their type arguments. */
        List<ResolvedReferenceType> ancestors = List.of();
        /** For an anonymous class, the constructor that it calls of the class it extends. */
        String superDescriptor;
        List<String> superExceptions;
        /** Which constructor calls which other one with {@code this(..)}. */
        final Map<String, String> constructorCalls = new HashMap<>();

        ClassContext(Ir.ClassDef def, String name, ClassContext outer, MethodContext around) {
            this.def = def;
            this.type = Type.getObjectType(def.name);
            this.name = name;
            this.outer = outer;
            this.around = around;
        }

        /** The captured variables that an object has to be given. The value of a constant one is known. */
        List<Ir.Local> passed() {
            return captured.keySet().stream().filter(l -> l.constant == null).toList();
        }

        /** The descriptor of a constructor with the parameters that are not in the source, which come first. */
        String withPassed(String descriptor) {
            StringBuilder sb = new StringBuilder("(");
            if (isEnum) {
                sb.append("Ljava/lang/String;I");
            }
            if (hasOuterInstance) {
                sb.append(outer.type.getDescriptor());
            }
            passed().forEach(l -> sb.append(l.type.getDescriptor()));
            return sb.append(descriptor.substring(1)).toString();
        }
    }

    private static final String OUTER_INSTANCE = "this$0";

    /** What a switch expression yields. Its type is only known once all the values are. */
    private static final class SwitchResult {
        final SwitchExpr of;
        /** What the values are assigned to, or null if the switch has the type of its values. */
        final Type target;
        Ir.JumpTarget end;
        final List<Expression> written = new ArrayList<>();
        final List<Ir.Expr> values = new ArrayList<>();
        /** For each value, where it is stored: to be filled in. */
        final List<List<Ir.Stmt>> stores = new ArrayList<>();

        SwitchResult(SwitchExpr of, Type target) {
            this.of = of;
            this.target = target;
        }
    }

    /** Thrown inside a lambda body that was built as a static method and turned out to use {@code this}. */
    private static final class NeedsThis extends RuntimeException {
        NeedsThis() {
            super(null, null, false, false);
        }
    }

    private Ir.Local declare(String name, Type type) {
        if (lookup(name) != null || isLocalAround(name)) {
            // Java does not let a local hide another. The compiler that reports errors gets to say so.
            throw new UnsupportedConstructException("duplicate variable", name);
        }
        return newLocal(name, type);
    }

    /** Whether a lambda stands in the scope of a local with this name. */
    private boolean isLocalAround(String name) {
        for (MethodContext c = ctx.enclosing; c != null; c = c.enclosing) {
            if (lookup(name, c) != null) {
                return true;
            }
        }
        return false;
    }

    private Ir.Local newLocal(String name, Type type) {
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
        return lookup(name, ctx);
    }

    private static Ir.Local lookup(String name, MethodContext in) {
        for (Scope s = in.scope; s != null; s = s.parent) {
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

    /**
     * Whether the type of a value is known only as far as erasure leaves it. javac may know more, and choose
     * another overload, conversion or operator by it, so whatever depends on the type is left to javac.
     */
    private boolean isVague(Ir.Expr e) {
        if (vagueValues.contains(e)) {
            return true;
        }
        if (e instanceof Ir.LocalLoad) {
            return vagueLocals.contains(((Ir.LocalLoad) e).local);
        }
        if (e instanceof Ir.LocalStore) {
            return vagueLocals.contains(((Ir.LocalStore) e).local);
        }
        if (e instanceof Ir.ArrayLoad) {
            return isVague(((Ir.ArrayLoad) e).array);
        }
        if (e instanceof Ir.Conditional) {
            return isVague(((Ir.Conditional) e).whenTrue) || isVague(((Ir.Conditional) e).whenFalse);
        }
        return e instanceof Ir.Seq && isVague(((Ir.Seq) e).result);
    }

    /**
     * Whether the solver's type for an expression can be taken at its word, type arguments included: it
     * follows from types that are written out, with nothing inferred on the way. Then an Object is an Object,
     * as it is for a raw type, and not a type variable the solver gave up on.
     */
    private boolean isExact(Expression e) {
        e = unwrap(e);
        try {
            if (e instanceof NameExpr) {
                Ir.Local local = variableInSight(((NameExpr) e).getNameAsString());
                return local != null ? exactLocals.contains(local) : variableOf((NameExpr) e).isField();
            }
            if (e instanceof ObjectCreationExpr) {
                return !((ObjectCreationExpr) e).getType().isUsingDiamondOperator();
            }
            if (e instanceof FieldAccessExpr) {
                ResolvedValueDeclaration d = ((FieldAccessExpr) e).resolve();
                return !mentionsTypeVariable(d.getType()) || isExact(((FieldAccessExpr) e).getScope());
            }
            if (e instanceof MethodCallExpr) {
                MethodCallExpr c = (MethodCallExpr) e;
                ResolvedMethodDeclaration m = c.resolve();
                if (!mentionsTypeVariable(m.getReturnType())) {
                    return true;
                }
                return m.getTypeParameters().isEmpty() && c.getScope().isPresent() && isExact(c.getScope().get());
            }
            return e instanceof ThisExpr || e instanceof CastExpr || e instanceof ArrayCreationExpr || e.isLiteralExpr();
        } catch (RuntimeException | StackOverflowError unknown) {
            return false;
        }
    }

    static boolean mentionsTypeVariable(ResolvedType t) {
        if (t.isTypeVariable()) {
            return true;
        }
        if (t.isArray()) {
            return mentionsTypeVariable(t.asArrayType().getComponentType());
        }
        if (t.isWildcard()) {
            return t.asWildcard().isBounded() && mentionsTypeVariable(t.asWildcard().getBoundedType());
        }
        if (t.isReferenceType()) {
            for (ResolvedType argument : t.asReferenceType().typeParametersValues()) {
                if (mentionsTypeVariable(argument)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a declared type is a type variable, or an array of one, so that erasure hides what it stands for. */
    private static boolean isVariable(ResolvedType t) {
        return t.isTypeVariable() || (t.isArray() && isVariable(t.asArrayType().getComponentType()));
    }

    private static boolean isVariable(java.lang.reflect.Type t) {
        return t instanceof java.lang.reflect.TypeVariable
               || (t instanceof java.lang.reflect.GenericArrayType && isVariable(((java.lang.reflect.GenericArrayType) t).getGenericComponentType()));
    }

    /** The type of the elements of an Iterable, if the solver knows it. */
    private Type elementType(Expression iterable) {
        try {
            ResolvedReferenceType t = viewedAs(iterable.calculateResolvedType().asReferenceType(), "java.lang.Iterable");
            List<ResolvedType> arguments = t.typeParametersValues();
            if (arguments.size() != 1 || !t.getQualifiedName().equals("java.lang.Iterable")) {
                return null;
            }
            return erase(withoutWildcard(arguments.get(0)));
        } catch (RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    /**
     * Refuses a choice between overloads that hangs on a value whose type is not fully known.
     *
     * @param site   the class the method is looked up in, or null if it cannot be loaded
     * @param values the arguments; one that is null is a lambda, which has no type of its own
     */
    private void decidable(Class<?> site, String name, List<Ir.Expr> values, Node at) {
        if (values.stream().noneMatch(value -> value != null && isVague(value))) {
            return;
        }
        List<Executable> candidates = List.of();
        if (site != null) {
            List<Type> known = new ArrayList<>();
            for (Ir.Expr value : values) {
                known.add(value == null || isVague(value) || isNull(value) ? null : value.type);
            }
            candidates = overloads.possible(name.equals("<init>") ? Overloads.constructors(site) : Overloads.named(site, name), known);
        }
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) != null && isVague(values.get(i)) && (site == null || Overloads.dependsOn(candidates, values.size(), i))) {
                throw unsupported(at, "choice of " + name + " by an argument of unknown type");
            }
        }
    }

    /**
     * Refuses a choice between overloads that the solver and {@link Overloads} make differently. The solver
     * at times passes over the better method, for example when an argument is the parameter of a lambda.
     */
    private void agreed(Class<?> site, String name, Type[] params, NodeList<Expression> args, List<Ir.Expr> values, Node at) {
        List<? extends Executable> candidates = name.equals("<init>") ? Overloads.constructors(site) : Overloads.named(site, name);
        if (candidates.size() < 2) {
            return;
        }
        List<Overloads.Argument> arguments = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            Expression a = unwrap(args.get(i));
            Ir.Expr value = values.get(i);
            arguments.add(a instanceof LambdaExpr ? Overloads.Argument.lambda(((LambdaExpr) a).getParameters().size())
                          : a instanceof MethodReferenceExpr ? Overloads.Argument.methodReference()
                          : nullLiterals.contains(value) ? Overloads.Argument.ofNull() : Overloads.Argument.of(value.type));
        }
        Executable chosen = overloads.choose(candidates, arguments);
        if (chosen == null) {
            return; // the solver may know more, such as what a lambda returns
        }
        Class<?>[] parameters = chosen.getParameterTypes();
        boolean same = parameters.length == params.length;
        for (int i = 0; same && i < params.length; i++) {
            same = Type.getType(parameters[i]).equals(params[i]);
        }
        if (!same) {
            throw unsupported(at, "choice of " + name + ": " + chosen + " or " + java.util.Arrays.toString(params));
        }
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
        this.unit = unit;
        String pkg = unit.getPackageDeclaration().map(p -> p.getNameAsString()).orElse("");
        thisPackage = pkg;
        hasOwnVariables = unit.findFirst(com.github.javaparser.ast.type.TypeParameter.class).isPresent();
        for (TypeDeclaration<?> type : unit.getTypes()) {
            String name = (pkg.isEmpty() ? "" : pkg.replace('.', '/') + "/") + type.getNameAsString();
            if (type instanceof com.github.javaparser.ast.body.EnumDeclaration) {
                nameClasses(type, name, new HashSet<>());
                buildEnum((com.github.javaparser.ast.body.EnumDeclaration) type, name);
            } else if (type instanceof ClassOrInterfaceDeclaration) {
                ClassOrInterfaceDeclaration cid = (ClassOrInterfaceDeclaration) type;
                nameClasses(type, name, new HashSet<>());
                if (isNest && unit.getTypes().size() > 1) {
                    throw unsupported(type, "classes in methods, and more than one class");
                }
                if (cid.isInterface()) {
                    buildInterface(cid, name);
                } else {
                    buildClass(cid, name);
                }
            } else if (type instanceof RecordDeclaration) {
                nameClasses(type, name, new HashSet<>());
                buildRecord((RecordDeclaration) type, name);
            } else {
                throw unsupported(type, "only classes, interfaces, enums, and records");
            }
        }
        if (!isNest) {
            return new ArrayList<>(built.values());
        }
        List<Ir.ClassDef> nest = new ArrayList<>(List.of(current.def));
        built.values().stream().filter(c -> c != current.def).forEach(nest::add);
        return nest;
    }

    /** Gives every class in a method the name that javac gives it: {@code Host$1Order}, or {@code Host$1} without a name.
     *  Member types get {@code Outer$Inner} (no number). */
    private void nameClasses(Node node, String around, Set<String> taken) {
        String inside = around;
        // Member types: Outer$Inner (no number), declared at class level
        if (node instanceof ClassOrInterfaceDeclaration && node.getParentNode().orElse(null) instanceof TypeDeclaration) {
            inside = around + "$" + ((ClassOrInterfaceDeclaration) node).getNameAsString();
            node.setData(JvmTypes.NAME_OF_CLASS, inside);
            isNest = true;
        } else if (node instanceof com.github.javaparser.ast.body.EnumDeclaration && node.getParentNode().orElse(null) instanceof TypeDeclaration
                   && !(node.getParentNode().get() instanceof CompilationUnit)) {
            inside = around + "$" + ((com.github.javaparser.ast.body.EnumDeclaration) node).getNameAsString();
            node.setData(JvmTypes.NAME_OF_CLASS, inside);
            isNest = true;
        } else if (node instanceof RecordDeclaration && node.getParentNode().orElse(null) instanceof TypeDeclaration
                   && !(node.getParentNode().get() instanceof CompilationUnit)) {
            inside = around + "$" + ((RecordDeclaration) node).getNameAsString();
            node.setData(JvmTypes.NAME_OF_CLASS, inside);
            isNest = true;
        } else {
            // Local/anonymous classes: Host$1Name (numbered)
            String simple = node instanceof LocalClassDeclarationStmt ? ((LocalClassDeclarationStmt) node).getClassDeclaration().getNameAsString()
                            : node instanceof LocalRecordDeclarationStmt ? ((LocalRecordDeclarationStmt) node).getRecordDeclaration().getNameAsString()
                            : node instanceof LocalEnumDeclarationStmt ? ((LocalEnumDeclarationStmt) node).getEnumDeclaration().getNameAsString()
                            : node instanceof ObjectCreationExpr && ((ObjectCreationExpr) node).getAnonymousClassBody().isPresent() ? ""
                            : node instanceof com.github.javaparser.ast.body.EnumConstantDeclaration && !((com.github.javaparser.ast.body.EnumConstantDeclaration) node).getClassBody().isEmpty() ? "" : null;
            if (simple != null) {
                int number = 1;
                while (!taken.add(around + "$" + number + simple)) {
                    number++;
                }
                inside = around + "$" + number + simple;
                Node declaration = node instanceof LocalClassDeclarationStmt ? ((LocalClassDeclarationStmt) node).getClassDeclaration()
                                   : node instanceof LocalRecordDeclarationStmt ? ((LocalRecordDeclarationStmt) node).getRecordDeclaration()
                                   : node instanceof LocalEnumDeclarationStmt ? ((LocalEnumDeclarationStmt) node).getEnumDeclaration() : node;
                declaration.setData(JvmTypes.NAME_OF_CLASS, inside);
                isNest = true;
                if (!simple.isEmpty() && !namesOfLocalClasses.add(simple)) {
                    throw unsupported(declaration, "two classes of one name, which the solver confuses");
                }
            }
        }
        for (Node child : node.getChildNodes()) {
            // the arguments of an anonymous class (or enum constant) do not belong to it
            boolean isInside = (!(node instanceof ObjectCreationExpr) && !(node instanceof com.github.javaparser.ast.body.EnumConstantDeclaration)) || child instanceof BodyDeclaration;
            nameClasses(child, isInside ? inside : around, taken);
        }
    }

    private void buildClass(ClassOrInterfaceDeclaration decl, String name) {
        Ir.ClassDef def = new Ir.ClassDef();
        def.name   = name;
        def.access = Opcodes.ACC_SUPER | accessFlags(decl.getModifiers());
        ClassContext host = new ClassContext(def, decl.getNameAsString(), null, null);
        enter(host);
        if (!decl.getExtendedTypes().isEmpty()) {
            cls.superName = resolve(decl.getExtendedTypes(0)).getInternalName();
        }
        for (ClassOrInterfaceType i : decl.getImplementedTypes()) {
            cls.interfaces.add(resolve(i).getInternalName());
        }
        permittedSubclasses(decl, def);
        if (!isNest) {
            hierarchy.register(cls.name, cls.superName, false);
        }
        List<ResolvedReferenceType> ancestors;
        try {
            ancestors = decl.resolve().getAllAncestors();
        } catch (RuntimeException e) {
            throw unresolved(decl, e);
        }
        buildMembers(decl, decl.getMembers(), ancestors);
    }

    private void buildRecord(RecordDeclaration decl, String name) {
        Ir.ClassDef def = new Ir.ClassDef();
        def.name      = name;
        def.access    = Opcodes.ACC_RECORD | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | accessFlags(decl.getModifiers());
        def.superName = Records.RECORD;
        ClassContext host = new ClassContext(def, decl.getNameAsString(), null, null);
        host.components = decl.getParameters();
        enter(host);
        for (ClassOrInterfaceType i : decl.getImplementedTypes()) {
            cls.interfaces.add(resolve(i).getInternalName());
        }
        if (!isNest) {
            hierarchy.register(cls.name, cls.superName, false);
        }
        List<ResolvedReferenceType> ancestors;
        try {
            ancestors = allAncestors(decl.resolve());
        } catch (RuntimeException e) {
            throw unresolved(decl, e);
        }
        buildMembers(decl, decl.getMembers(), ancestors);
    }


    private void buildInterface(ClassOrInterfaceDeclaration decl, String name) {
        Ir.ClassDef def = new Ir.ClassDef();
        def.name   = name;
        def.access = Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT | accessFlags(decl.getModifiers());
        ClassContext host = new ClassContext(def, decl.getNameAsString(), null, null);
        enter(host);
        for (ClassOrInterfaceType i : decl.getExtendedTypes()) {
            cls.interfaces.add(resolve(i).getInternalName());
        }
        permittedSubclasses(decl, def);
        hierarchy.register(cls.name, cls.superName, true);
        List<ResolvedReferenceType> ancestors;
        try {
            ancestors = decl.resolve().getAllAncestors();
        } catch (RuntimeException e) {
            throw unresolved(decl, e);
        }
        buildMembers(decl, decl.getMembers(), ancestors);
    }

    private void buildEnum(com.github.javaparser.ast.body.EnumDeclaration decl, String name) {
        boolean hasClassBodies = decl.getEntries().stream().anyMatch(e -> !e.getClassBody().isEmpty());
        Ir.ClassDef def = new Ir.ClassDef();
        def.name      = name;
        int enumFlags = Opcodes.ACC_ENUM | Opcodes.ACC_SUPER | accessFlags(decl.getModifiers());
        def.access    = hasClassBodies ? enumFlags : enumFlags | Opcodes.ACC_FINAL;
        def.superName = Enums.ENUM;
        ClassContext host = new ClassContext(def, decl.getNameAsString(), null, null);
        host.isEnum = true;
        enter(host);
        for (ClassOrInterfaceType i : decl.getImplementedTypes()) {
            cls.interfaces.add(resolve(i).getInternalName());
        }
        List<String> constantNames = new ArrayList<>();
        for (com.github.javaparser.ast.body.EnumConstantDeclaration entry : decl.getEntries()) {
            String cName = entry.getNameAsString();
            constantNames.add(cName);
            Ir.FieldDef field = new Ir.FieldDef();
            field.access     = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_ENUM;
            field.name       = cName;
            field.descriptor = "L" + name + ";";
            cls.fields.add(field);
        }
        hierarchy.registerUnit(cls.name, new ClassHierarchy.ClassInfo(cls.access, cls.superName, cls.interfaces, null));
        boolean hasConstructors = decl.getMembers().stream().anyMatch(m -> m instanceof ConstructorDeclaration);
        if (!hasConstructors) {
            Ir.MethodDef init = new Ir.MethodDef();
            init.name       = "<init>";
            init.access     = Opcodes.ACC_PRIVATE;
            init.descriptor = "(Ljava/lang/String;I)V";
            init.body       = new Ir.Block();
            Ir.Local self      = new Ir.Local("this", Type.getObjectType(name), 0, true);
            Ir.Local nameParam = new Ir.Local("$name", Type.getObjectType("java/lang/String"), 1, true);
            Ir.Local ordParam  = new Ir.Local("$ordinal", Type.INT_TYPE, 2, true);
            init.params.add(nameParam);
            init.params.add(ordParam);
            init.firstFreeSlot = 3;
            init.body.add(new Ir.ExprStmt(new Ir.Call(Ir.CallKind.SPECIAL, Enums.ENUM, "<init>",
                                                      "(Ljava/lang/String;I)V", false, new Ir.LocalLoad(self),
                                                      List.of(new Ir.LocalLoad(nameParam), new Ir.LocalLoad(ordParam)))));
            init.body.add(new Ir.Return(null));
            cls.methods.add(init);
        }
        List<ResolvedReferenceType> ancestors;
        try {
            ancestors = decl.resolve().getAllAncestors();
        } catch (RuntimeException e) {
            throw unresolved(decl, e);
        }
        buildMembers(decl, decl.getMembers(), ancestors);
        buildEnumClinit(decl, constantNames);
    }

    /** Builds the {@code <clinit>} of an enum: creates each constant and fills the {@code $VALUES} array. */
    private void buildEnumClinit(com.github.javaparser.ast.body.EnumDeclaration decl, List<String> constantNames) {
        Type enumType = Type.getObjectType(cls.name);
        Type arrayType = Type.getType("[L" + cls.name + ";");
        Enums.addValuesField(cls, arrayType);
        Enums.addValuesMethod(cls, enumType, arrayType);
        Enums.addValueOfMethod(cls, enumType);

        boolean hasArgs = decl.getEntries().stream().anyMatch(e -> !e.getArguments().isEmpty());
        boolean hasClassBodies = decl.getEntries().stream().anyMatch(e -> !e.getClassBody().isEmpty());
        if (!hasArgs && !hasClassBodies) {
            Enums.addClinit(cls, enumType, arrayType, constantNames);
            return;
        }

        String constructorDescriptor = cls.methods.stream()
                .filter(m -> "<init>".equals(m.name))
                .findFirst()
                .map(m -> m.descriptor)
                .orElse("(Ljava/lang/String;I)V");

        if (hasClassBodies) {
            for (com.github.javaparser.ast.body.EnumConstantDeclaration entry : decl.getEntries()) {
                if (!entry.getClassBody().isEmpty()) {
                    buildEnumConstantBody(entry, constructorDescriptor);
                }
            }
        }

        Ir.MethodDef clinit = Enums.findOrCreateClinit(cls);
        Ir.Block block = clinit.body;
        MethodContext saved = enter(clinit, true, false);
        try {
            List<Ir.Expr> arrayElements = new ArrayList<>();
            List<com.github.javaparser.ast.body.EnumConstantDeclaration> entries = decl.getEntries();
            for (int i = 0; i < entries.size(); i++) {
                com.github.javaparser.ast.body.EnumConstantDeclaration entry = entries.get(i);
                String cName = entry.getNameAsString();
                String owner = !entry.getClassBody().isEmpty() ? entry.getData(JvmTypes.NAME_OF_CLASS) : cls.name;
                List<Ir.Expr> args = new ArrayList<>();
                args.add(new Ir.Const(cName, Type.getObjectType("java/lang/String")));
                args.add(new Ir.Const(i, Type.INT_TYPE));
                for (Expression arg : entry.getArguments()) {
                    args.add(expression(arg));
                }
                Ir.New newConst = new Ir.New(owner, constructorDescriptor, args);
                Ir.FieldStore store = new Ir.FieldStore(cls.name, cName, enumType, null, newConst);
                block.statements.add(i, new Ir.ExprStmt(store));
                arrayElements.add(new Ir.FieldLoad(cls.name, cName, enumType, null));
            }
            Ir.ArrayInit init = new Ir.ArrayInit(arrayType, arrayElements);
            Ir.FieldStore storeValues = new Ir.FieldStore(cls.name, "$VALUES", arrayType, null, init);
            block.statements.add(entries.size(), new Ir.ExprStmt(storeValues));
        } finally {
            ctx = saved;
        }
    }

    /** Builds the anonymous subclass for an enum constant with a class body. */
    private void buildEnumConstantBody(com.github.javaparser.ast.body.EnumConstantDeclaration entry, String superDescriptor) {
        String anonName = entry.getData(JvmTypes.NAME_OF_CLASS);
        Ir.ClassDef def = new Ir.ClassDef();
        def.name = anonName;
        def.access = Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_ENUM;
        def.innerAccess = 0;
        def.simpleName = null;
        def.outerName = cls.name;
        def.superName = cls.name;

        ClassContext context = new ClassContext(def, null, current, null);
        classesInMethods.put(def.name, context);

        def.interfaces.addAll(cls.interfaces);

        Ir.MethodDef init = new Ir.MethodDef();
        init.name = "<init>";
        init.access = Opcodes.ACC_PRIVATE;
        init.descriptor = superDescriptor;
        init.body = new Ir.Block();
        int slot = 0;
        Ir.Local self = new Ir.Local("this", Type.getObjectType(anonName), slot++, true);
        Type[] argTypes = Type.getArgumentTypes(superDescriptor);
        List<Ir.Local> params = new ArrayList<>();
        List<Ir.Expr> superArgs = new ArrayList<>();
        for (Type argType : argTypes) {
            Ir.Local p = new Ir.Local("$p" + slot, argType, slot, true);
            params.add(p);
            superArgs.add(new Ir.LocalLoad(p));
            slot += argType.getSize();
        }
        params.forEach(init.params::add);
        init.firstFreeSlot = slot;
        init.body.add(new Ir.ExprStmt(new Ir.Call(Ir.CallKind.SPECIAL, cls.name, "<init>",
                superDescriptor, false, new Ir.LocalLoad(self), superArgs)));
        init.body.add(new Ir.Return(null));
        def.methods.add(init);

        List<ResolvedReferenceType> ancestors = new ArrayList<>(current.ancestors);
        NodeList<BodyDeclaration<?>> members = entry.getClassBody();
        build(context, entry, members, ancestors);
    }


    private void enter(ClassContext context) {
        current = context;
        cls = context.def;
        cls.sourceFile = sourceFile;
        thisType = context.type;
        lambdaCount = 0;
        usesAssertions = false;
        ctx = null;
    }

    /** Builds what stands in the class being built, and checks it. */
    private void buildMembers(Node decl, NodeList<BodyDeclaration<?>> members, List<ResolvedReferenceType> ancestors) {
        boolean isInMethod = current.outer != null && current.around != null;
        current.ancestors = ancestors;
        boolean isRecord = current.components != null;
        CompactConstructorDeclaration compact = null;
        if (isRecord) {
            declareComponents(decl);
        }
        List<BodyDeclaration<?>> instanceInits = new ArrayList<>();
        List<BodyDeclaration<?>> staticInits = new ArrayList<>();
        List<ConstructorDeclaration> constructors = new ArrayList<>();
        List<MethodDeclaration> methods = new ArrayList<>();
        List<ClassOrInterfaceDeclaration> memberTypes = new ArrayList<>();
        List<com.github.javaparser.ast.body.EnumDeclaration> memberEnums = new ArrayList<>();
        List<RecordDeclaration> memberRecords = new ArrayList<>();
        for (BodyDeclaration<?> member : members) {
            if (isInMethod) {
                ClassRules.annotations(member.getAnnotations(), member instanceof MethodDeclaration);
            }
            if (member instanceof FieldDeclaration) {
                FieldDeclaration f = (FieldDeclaration) member;
                if (isRecord && !f.isStatic()) {
                    throw unsupported(f, "a field of a record");
                }
                for (VariableDeclarator v : f.getVariables()) {
                    Ir.FieldDef def = new Ir.FieldDef();
                    def.access = (cls.access & Opcodes.ACC_INTERFACE) != 0 ? Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL
                                 : isInMethod ? ClassRules.modifiers(f.getModifiers(), FIELD_MODIFIERS) : accessFlags(f.getModifiers());
                    def.name = v.getNameAsString();
                    def.descriptor = resolve(v.getType()).getDescriptor();
                    def.signature = signature(v.getType(), decl, f.isStatic(), List.of());
                    if (isInMethod && f.isStatic() && f.isFinal() && v.getInitializer().isEmpty()) {
                        throw unsupported(v, "static final field without a value");
                    }
                    cls.fields.add(def);
                }
                if (f.getVariables().stream().anyMatch(v -> v.getInitializer().isPresent())) {
                    (f.isStatic() ? staticInits : instanceInits).add(f);
                }
            } else if (member instanceof InitializerDeclaration) {
                boolean isStatic = ((InitializerDeclaration) member).isStatic();
                if (isRecord && !isStatic) {
                    throw unsupported(member, "an initializer of a record");
                }
                (isStatic ? staticInits : instanceInits).add(member);
            } else if (member instanceof MethodDeclaration) {
                methods.add((MethodDeclaration) member);
            } else if (member instanceof ConstructorDeclaration) {
                constructors.add((ConstructorDeclaration) member);
            } else if (member instanceof CompactConstructorDeclaration && compact == null && isRecord) {
                compact = (CompactConstructorDeclaration) member;
            } else if (member instanceof ClassOrInterfaceDeclaration) {
                memberTypes.add((ClassOrInterfaceDeclaration) member);
            } else if (member instanceof com.github.javaparser.ast.body.EnumDeclaration) {
                memberEnums.add((com.github.javaparser.ast.body.EnumDeclaration) member);
            } else if (member instanceof RecordDeclaration) {
                memberRecords.add((RecordDeclaration) member);
            } else {
                throw unsupported(member, "member of a class");
            }
        }

        // What can be known of the class before any of its code is looked at.
        Map<ConstructorDeclaration, Ir.MethodDef> constructorDefs = new LinkedHashMap<>();
        Map<Ir.MethodDef, MethodDeclaration> methodDefs = new LinkedHashMap<>();
        boolean isAnonymous = decl instanceof ObjectCreationExpr || (decl instanceof com.github.javaparser.ast.body.EnumConstantDeclaration && !((com.github.javaparser.ast.body.EnumConstantDeclaration) decl).getClassBody().isEmpty());
        boolean isEnum = Enums.ENUM.equals(cls.superName);
        boolean isInterface = (cls.access & Opcodes.ACC_INTERFACE) != 0;
        if (constructors.isEmpty() && !isAnonymous && !isRecord && !isEnum && !isInterface) {
            cls.methods.add(declareConstructor(null, decl));
        }
        for (ConstructorDeclaration c : constructors) {
            if (isAnonymous || !c.getNameAsString().equals(current.name)) {
                throw unsupported(c, "constructor of another class");
            }
            Ir.MethodDef def = declareConstructor(c, decl);
            constructorDefs.put(c, def);
            cls.methods.add(def);
        }
        Ir.MethodDef canonical = isRecord ? canonicalConstructor(constructorDefs, compact, decl) : null;
        for (MethodDeclaration m : methods) {
            Ir.MethodDef def = declareMethod(m, decl);
            methodDefs.put(def, m);
            cls.methods.add(def);
        }
        if (isRecord) {
            Records.addMethods(cls, methodDefs);
        }
        ClassRules rules = new ClassRules(hierarchy, this::isAssignable, cls, thisPackage);
        List<ClassRules.Bridge> bridges = rules.bridges(methodDefs, ancestors, isInMethod);
        if (isNest) {
            rules.checkNames();
            List<Ir.MethodDef> headers = new ArrayList<>(cls.methods);
            for (ClassRules.Bridge b : bridges) {
                Ir.MethodDef header = new Ir.MethodDef();
                header.name = b.target().name;
                header.access = bridgeAccess(b.target());
                header.descriptor = b.descriptor();
                cls.methods.add(header);
            }
            if (isInMethod) {
                rules.checkIsComplete();
            }
            try {
                // A class in a lambda may be built a second time, from the same source.
                if (!built.containsKey(cls.name)) {
                    hierarchy.defineStub(cls.name, ClassStubs.write(cls));
                }
                current.stub = hierarchy.load(cls.name);
            } catch (LinkageError e) {
                throw new UnsupportedConstructException("class that breaks a rule", String.valueOf(e.getMessage()), e);
            }
            cls.methods.clear();
            cls.methods.addAll(headers);
            addPassedFields();
        }

        for (ClassOrInterfaceDeclaration nested : memberTypes) {
            if (nested.isInterface()) {
                memberInterface(nested);
            } else {
                memberClass(nested);
            }
        }
        for (com.github.javaparser.ast.body.EnumDeclaration nested : memberEnums) {
            memberEnum(nested);
        }
        for (RecordDeclaration nested : memberRecords) {
            memberRecord(nested);
        }

        findConstants(members);
        if (decl instanceof ObjectCreationExpr) {
            cls.methods.add(anonymousConstructor((ObjectCreationExpr) decl, members, instanceInits));
        } else if (isAnonymous) {
            // enum constant body — constructor pre-built in buildEnumConstantBody()
        } else if (canonical != null) {
            buildCanonicalConstructor(canonical, compact);
        } else if (constructors.isEmpty() && !isEnum && !isInterface) {
            buildConstructor(cls.methods.get(0), null, members, instanceInits);
        }
        constructorDefs.forEach((c, def) -> buildConstructor(def, c, members, instanceInits));
        checkConstructorsEnd();
        if (!staticInits.isEmpty()) {
            cls.methods.add(buildStaticInitializer(members, staticInits));
        }
        methodDefs.forEach((def, m) -> buildMethod(def, m));
        for (ClassRules.Bridge b : bridges) {
            cls.methods.add(bridge(b.target(), b.descriptor()));
        }
        if (usesAssertions) {
            addAssertionFlag();
        }
        new Flow(hierarchy).check(cls);
        built.put(cls.name, cls);
    }

    /** The fields of a record. */
    private void declareComponents(Node decl) {
        cls.components = new ArrayList<>();
        for (Parameter p : current.components) {
            ClassRules.annotations(p.getAnnotations(), false);
            if (!p.getModifiers().isEmpty() || Records.CANNOT_BE_COMPONENTS.contains(p.getNameAsString())) {
                throw unsupported(p, "component of a record");
            }
            Ir.FieldDef field = new Ir.FieldDef();
            field.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL;
            field.name = p.getNameAsString();
            field.descriptor = parameterType(p).getDescriptor();
            ResolvedType type = p.getType().isPrimitiveType() ? null : p.getType().resolve();
            field.signature = type != null && Signatures.isGeneric(type) ? (p.isVarArgs() ? "[" : "") + signatures(decl, false, List.of()).of(type) : null;
            cls.components.add(field);
            cls.fields.add(field);
        }
    }

    /**
     * Checks the constructors of a record, and declares the one that takes the components if it is not written out.
     *
     * @return the constructor that is still to be made, or null
     */
    private Ir.MethodDef canonicalConstructor(Map<ConstructorDeclaration, Ir.MethodDef> constructors, CompactConstructorDeclaration compact, Node decl) {
        String descriptor = descriptorOf(current.components, Type.VOID_TYPE);
        boolean isWritten = false;
        for (Map.Entry<ConstructorDeclaration, Ir.MethodDef> e : constructors.entrySet()) {
            ConstructorDeclaration c = e.getKey();
            Statement first = c.getBody().getStatements().getFirst().orElse(null);
            boolean callsOther = first instanceof ExplicitConstructorInvocationStmt;
            if (!e.getValue().descriptor.equals(descriptor)) {
                if (!callsOther || !((ExplicitConstructorInvocationStmt) first).isThis()) {
                    throw unsupported(c, "a constructor of a record that does not call another one");
                }
                continue;
            }
            isWritten = true;
            if (compact != null || callsOther || c.isPrivate() || !c.getThrownExceptions().isEmpty() || !Records.areSame(c.getParameters(), current.components)) {
                throw unsupported(c, "canonical constructor");
            }
        }
        if (isWritten) {
            return null;
        }
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = "<init>";
        def.descriptor = descriptor;
        def.line = compact == null ? line(decl) : line(compact);
        def.access = cls.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE);
        if (compact != null) {
            ClassRules.annotations(compact.getAnnotations(), false);
            def.access = ClassRules.modifiers(compact.getModifiers(), CONSTRUCTOR_MODIFIERS);
            if (!compact.getNameAsString().equals(current.name) || compact.isPrivate() || !compact.getThrownExceptions().isEmpty() || !compact.getTypeParameters().isEmpty()) {
                throw unsupported(compact, "canonical constructor");
            }
        }
        if (current.components.getLast().filter(Parameter::isVarArgs).isPresent()) {
            def.access |= Opcodes.ACC_VARARGS;
        }
        cls.methods.add(def);
        return def;
    }

    /** The constructor that sets each field to the parameter of the same name, once the code of a compact one has run. */
    private void buildCanonicalConstructor(Ir.MethodDef def, CompactConstructorDeclaration compact) {
        MethodContext saved = enter(def, false, false);
        try {
            declareParameters(def, current.components);
            def.params.forEach(p -> p.isFinal = false); // the components are, the parameters are not
            def.body = new Ir.Block().add(implicitSuperCall(def));
            if (compact != null) {
                ctx.isCompact = true;
                compact.getBody().getStatements().forEach(s -> def.body.add(statement(s)));
                ctx.isCompact = false;
            }
            for (int i = 0; i < def.params.size(); i++) {
                Ir.Local p = def.params.get(i);
                def.body.add(new Ir.ExprStmt(new Ir.FieldStore(cls.name, cls.components.get(i).name, p.type, new Ir.LocalLoad(ctx.thisLocal), new Ir.LocalLoad(p))).at(def.line));
            }
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
    }

    private static final String ASSERTIONS_DISABLED = "$assertionsDisabled";

    /** The field that says whether the class was loaded with assertions off, set before anything else runs. */
    private void addAssertionFlag() {
        Ir.FieldDef flag = new Ir.FieldDef();
        flag.access = Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC;
        flag.name = ASSERTIONS_DISABLED;
        flag.descriptor = "Z";
        cls.fields.add(flag);
        ClassContext outermost = current;
        while (outermost.outer != null) {
            outermost = outermost.outer;
        }
        Ir.Expr enabled = new Ir.Call(Ir.CallKind.VIRTUAL, "java/lang/Class", "desiredAssertionStatus", "()Z", false,
                                      new Ir.Const(outermost.type, Type.getObjectType("java/lang/Class")), List.of());
        Ir.Stmt set = new Ir.ExprStmt(new Ir.FieldStore(cls.name, ASSERTIONS_DISABLED, Type.BOOLEAN_TYPE, null, new Ir.Not(enabled)));
        Ir.MethodDef initializer = null;
        for (Ir.MethodDef m : cls.methods) {
            if (m.name.equals("<clinit>")) {
                initializer = m;
            }
        }
        if (initializer == null) {
            initializer = buildStaticInitializer(new NodeList<>(), List.of());
            cls.methods.add(initializer);
        }
        initializer.body.statements.add(0, set);
    }

    private static final Modifier.Keyword[] FIELD_MODIFIERS = {
            Modifier.Keyword.PUBLIC, Modifier.Keyword.PROTECTED, Modifier.Keyword.PRIVATE, Modifier.Keyword.STATIC, Modifier.Keyword.FINAL,
            Modifier.Keyword.VOLATILE, Modifier.Keyword.TRANSIENT};
    private static final Modifier.Keyword[] METHOD_MODIFIERS = {
            Modifier.Keyword.PUBLIC, Modifier.Keyword.PROTECTED, Modifier.Keyword.PRIVATE, Modifier.Keyword.STATIC, Modifier.Keyword.FINAL,
            Modifier.Keyword.ABSTRACT, Modifier.Keyword.SYNCHRONIZED};
    private static final Modifier.Keyword[] CONSTRUCTOR_MODIFIERS = {
            Modifier.Keyword.PUBLIC, Modifier.Keyword.PROTECTED, Modifier.Keyword.PRIVATE};

    private static int accessFlags(NodeList<Modifier> modifiers) {
        int flags = 0;
        for (Modifier m : modifiers) {
            flags |= accessFlag(m);
        }
        return flags;
    }

    static int accessFlag(Modifier m) {
        switch (m.getKeyword()) {
            case PUBLIC:
                return Opcodes.ACC_PUBLIC;
            case PROTECTED:
                return Opcodes.ACC_PROTECTED;
            case PRIVATE:
                return Opcodes.ACC_PRIVATE;
            case STATIC:
                return Opcodes.ACC_STATIC;
            case FINAL:
                return Opcodes.ACC_FINAL;
            case ABSTRACT:
                return Opcodes.ACC_ABSTRACT;
            case SYNCHRONIZED:
                return Opcodes.ACC_SYNCHRONIZED;
            case VOLATILE:
                return Opcodes.ACC_VOLATILE;
            case TRANSIENT:
                return Opcodes.ACC_TRANSIENT;
            case STRICTFP:
                return 0;
            case SEALED:
                return 0;
            case NON_SEALED:
                return 0;
            default:
                throw new UnsupportedConstructException("modifier", m.getKeyword().asString());
        }
    }

    private void permittedSubclasses(ClassOrInterfaceDeclaration decl, Ir.ClassDef def) {
        if (decl.getPermittedTypes().isEmpty()) {
            return;
        }
        def.permittedSubclasses = new ArrayList<>();
        for (ClassOrInterfaceType permitted : decl.getPermittedTypes()) {
            def.permittedSubclasses.add(JvmTypes.internalName(permitted.resolve().asReferenceType().getTypeDeclaration().orElseThrow()));
        }
    }


    /** {@code var}, which the parser hands over either as its own kind of type or as a class named var. */
    private static boolean isVar(com.github.javaparser.ast.type.Type t) {
        return t.isVarType() || (t.isClassOrInterfaceType() && t.asClassOrInterfaceType().getScope().isEmpty()
                                 && t.asClassOrInterfaceType().getNameAsString().equals("var"));
    }

    private Type resolve(com.github.javaparser.ast.type.Type t) {
        if (t instanceof ClassOrInterfaceType) {
            for (com.github.javaparser.ast.type.Type argument : ((ClassOrInterfaceType) t).getTypeArguments().orElse(new NodeList<>())) {
                if (argument.isPrimitiveType()) {
                    throw unsupported(t, "a primitive type as a type argument");
                }
            }
        }
        if (!namesOfLocalClasses.isEmpty()) {
            t.walk(ClassOrInterfaceType.class, this::declaredByNow);
        }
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
            ResolvedType resolved = t.resolve();
            if (resolved.isTypeVariable() && resolved.asTypeParameter() instanceof JavaParserTypeParameter && ctx != null && !variablesInSight(t).contains(t.asString())) {
                throw unsupported(t, "type variable of an object in a static context");
            }
            return accessible(erase(resolved));
        } catch (RuntimeException | StackOverflowError e) {
            throw unresolved(t, e);
        }
    }

    /** Refuses the name of a class that is declared further down. The solver finds it all the same. */
    private void declaredByNow(ClassOrInterfaceType t) {
        if (t.getScope().isEmpty() && namesOfLocalClasses.contains(t.getNameAsString()) && classNamedInMethod(t.getNameAsString()) == null) {
            throw unsupported(t, "not declared yet");
        }
    }

    /** The same for a name before a dot, as in {@code Point.count}. */
    private void declaredByNow(Expression scope) {
        if (scope instanceof TypeExpr && ((TypeExpr) scope).getType() instanceof ClassOrInterfaceType) {
            declaredByNow((ClassOrInterfaceType) ((TypeExpr) scope).getType());
        }
        if (scope instanceof NameExpr && namesOfLocalClasses.contains(((NameExpr) scope).getNameAsString())) {
            String name = ((NameExpr) scope).getNameAsString();
            if (lookup(name) == null && variableInSight(name) == null && classNamedInMethod(name) == null) {
                throw unsupported(scope, "not declared yet");
            }
        }
    }

    /** The class with the name that is declared in the methods around the code, or null. */
    private ClassContext classNamedInMethod(String name) {
        MethodContext method = ctx;
        for (ClassContext c = current; c != null; method = c.around, c = c.outer) {
            for (MethodContext m = method; m != null; m = m.enclosing) {
                for (Scope s = m.scope; s != null; s = s.parent) {
                    if (s.classes.containsKey(name)) {
                        return s.classes.get(name);
                    }
                }
            }
            if (name.equals(c.name)) {
                return c;
            }
        }
        return null;
    }

    /** The class being compiled that has the internal name, or null. */
    private ClassContext inNest(String internalName) {
        for (ClassContext c = current; c != null; c = c.outer) {
            if (c.def.name.equals(internalName)) {
                return c;
            }
        }
        return classesInMethods.get(internalName);
    }

    /** The classes in methods that have been declared so far, by internal name. */
    private final Map<String, ClassContext> classesInMethods = new HashMap<>();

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
        if (element.getSort() == Type.OBJECT && inNest(element.getInternalName()) == null) {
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
        boolean own = declaring.isReferenceType() && inNest(internalName(declaring.asReferenceType())) != null;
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
        ctx.descriptor = def.descriptor;
        ctx.enclosing = isLambda ? saved : null;
        if (!isStatic) {
            ctx.thisLocal = new Ir.Local("this", thisType, 0, true);
            ctx.nextSlot = 1;
        }
        return saved;
    }

    private void declareParameters(Ir.MethodDef def, NodeList<Parameter> params) {
        for (Parameter p : params) {
            Ir.Local parameter = declare(p.getNameAsString(), parameterType(p));
            parameter.isFinal = p.isFinal();
            exactLocals.add(parameter);
            def.params.add(parameter);
        }
    }

    /** A method without its body. */
    private Ir.MethodDef declareMethod(MethodDeclaration m, Node decl) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = m.getNameAsString();
        def.descriptor = descriptorOf(m.getParameters(), resolve(m.getType()));
        def.line = line(m);
        if (current.outer == null) {
            def.access = accessFlags(m.getModifiers());
        } else {
            def.access = ClassRules.modifiers(m.getModifiers(), METHOD_MODIFIERS);
            if (m.isAbstract() == m.getBody().isPresent()) {
                throw unsupported(m, "a body that should not be there, or one that should");
            }
        }
        if ((cls.access & Opcodes.ACC_INTERFACE) != 0 && (def.access & Opcodes.ACC_PRIVATE) == 0) {
            def.access |= Opcodes.ACC_PUBLIC;
        }
        def.signature = signatureOf(m, decl);
        if (!m.getParameters().isEmpty() && m.getParameter(m.getParameters().size() - 1).isVarArgs()) {
            def.access |= Opcodes.ACC_VARARGS;
        }
        for (com.github.javaparser.ast.type.ReferenceType t : m.getThrownExceptions()) {
            def.exceptions.add(resolve(t).getInternalName());
        }
        if (m.getBody().isEmpty()) {
            def.access |= Opcodes.ACC_ABSTRACT;
        }
        return def;
    }

    private void buildMethod(Ir.MethodDef def, MethodDeclaration m) {
        if (m.getBody().isEmpty()) {
            return;
        }
        MethodContext saved = enter(def, m.isStatic(), false);
        ctx.writtenReturn = m.getType().isClassOrInterfaceType() && (hasOwnVariables || m.getType().asClassOrInterfaceType().getTypeArguments().isPresent())
                            ? resolvedOrNull(m.getType()) : null;
        try {
            declareParameters(def, m.getParameters());
            def.body = block(m.getBody().get());
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
    }

    /** @param c the constructor in the source, or null if there is none */
    private Ir.MethodDef declareConstructor(ConstructorDeclaration c, Node decl) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = "<init>";
        def.access = c == null ? (cls.access & Opcodes.ACC_PUBLIC)
                     : current.isEnum ? Opcodes.ACC_PRIVATE
                     : current.outer == null ? accessFlags(c.getModifiers()) : ClassRules.modifiers(c.getModifiers(), CONSTRUCTOR_MODIFIERS);
        def.descriptor = c == null ? "()V" : descriptorOf(c.getParameters(), Type.VOID_TYPE);
        def.line = c == null ? line(decl) : line(c);
        if (c != null) {
            if (current.outer != null && !c.getTypeParameters().isEmpty()) {
                throw unsupported(c, "type parameters of a constructor");
            }
            if (!c.getParameters().isEmpty() && c.getParameter(c.getParameters().size() - 1).isVarArgs()) {
                def.access |= Opcodes.ACC_VARARGS;
            }
            for (com.github.javaparser.ast.type.ReferenceType t : c.getThrownExceptions()) {
                def.exceptions.add(resolve(t).getInternalName());
            }
        }
        return def;
    }

    private void buildConstructor(Ir.MethodDef def, ConstructorDeclaration c, NodeList<BodyDeclaration<?>> members, List<BodyDeclaration<?>> instanceInits) {
        String declared = def.descriptor;
        def.descriptor = current.withPassed(declared);
        MethodContext saved = enter(def, false, false);
        try {
            Ir.Block body = new Ir.Block();
            declarePassed(def);
            List<Statement> statements = new ArrayList<>();
            if (c != null) {
                declareParameters(def, c.getParameters());
                statements.addAll(c.getBody().getStatements());
            }
            boolean callsThis = false;
            if (!statements.isEmpty() && statements.get(0) instanceof ExplicitConstructorInvocationStmt) {
                ExplicitConstructorInvocationStmt call = (ExplicitConstructorInvocationStmt) statements.remove(0);
                callsThis = call.isThis();
                if (!callsThis) {
                    storePassed(body);
                }
                body.add(constructorCall(call, declared));
            } else {
                storePassed(body);
                body.add(implicitSuperCall(def));
            }
            if (!callsThis) {
                initializers(members, instanceInits, body, false);
            }
            for (Statement s : statements) {
                body.add(statement(s));
            }
            def.body = body;
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
    }

    /** The parameters of a constructor that are not in the source: the object around the class, and the variables it uses. */
    private void declarePassed(Ir.MethodDef def) {
        if (current.isEnum) {
            ctx.enumName = temp(Type.getObjectType("java/lang/String"));
            ctx.enumOrdinal = temp(Type.INT_TYPE);
            def.params.add(ctx.enumName);
            def.params.add(ctx.enumOrdinal);
        }
        if (current.hasOuterInstance) {
            ctx.outerInstance = temp(current.outer.type);
            def.params.add(ctx.outerInstance);
        }
        for (Ir.Local variable : current.passed()) {
            Ir.Local parameter = temp(variable.type);
            ctx.passed.put(variable, parameter);
            def.params.add(parameter);
        }
    }

    /** Keeps them in fields. This comes before the call of the other constructor, which may call a method that uses them. */
    private void storePassed(Ir.Block body) {
        Ir.Expr receiver = new Ir.LocalLoad(ctx.thisLocal);
        if (ctx.outerInstance != null) {
            body.add(new Ir.ExprStmt(new Ir.FieldStore(cls.name, OUTER_INSTANCE, ctx.outerInstance.type, receiver, new Ir.LocalLoad(ctx.outerInstance))));
        }
        for (Ir.Local variable : current.passed()) {
            body.add(new Ir.ExprStmt(new Ir.FieldStore(cls.name, current.captured.get(variable), variable.type, receiver, new Ir.LocalLoad(ctx.passed.get(variable)))));
        }
    }

    private void addPassedFields() {
        if (current.hasOuterInstance) {
            addPassedField(OUTER_INSTANCE, current.outer.type);
        }
        current.passed().forEach(variable -> addPassedField(current.captured.get(variable), variable.type));
    }

    private void addPassedField(String name, Type type) {
        Ir.FieldDef field = new Ir.FieldDef();
        field.access = Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC;
        field.name = name;
        field.descriptor = type.getDescriptor();
        cls.fields.add(field);
    }

    /** {@code this(..)} or {@code super(..)}. */
    private Ir.Stmt constructorCall(ExplicitConstructorInvocationStmt call, String caller) {
        if (call.getExpression().isPresent()) {
            throw unsupported(call, "qualified constructor call");
        }
        ResolvedConstructorDeclaration target;
        try {
            target = call.resolve();
        } catch (RuntimeException e) {
            throw unresolved(call, e);
        }
        String owner = call.isThis() ? cls.name : cls.superName;
        if (!internalName(target.declaringType()).equals(owner)) {
            throw unsupported(call, "constructor of " + target.declaringType().getQualifiedName());
        }
        if (target.accessSpecifier() != AccessSpecifier.PROTECTED) {
            accessible(target.accessSpecifier(), target.declaringType(), "<init>");
        }
        String descriptor = JvmTypes.descriptor(target, Type.VOID_TYPE);
        ctx.isBeforeSuper = true;
        List<Ir.Expr> args = new ArrayList<>(passedTo(call.isThis() ? current : inNest(owner), call));
        if (hasOwnVariables) {
            keepOwnVariables(target, ofThis(target.declaringType()), call.getArguments());
        }
        args.addAll(arguments(target, descriptor, call.getArguments(), null));
        ctx.isBeforeSuper = false;
        if (call.isThis()) {
            current.constructorCalls.put(caller, descriptor);
        }
        Ir.Call constructor = new Ir.Call(Ir.CallKind.SPECIAL, owner, "<init>", withPassed(owner, descriptor), false, thisRef(call), args);
        constructor.exceptions = exceptions(hierarchy.load(owner), "<init>", descriptor, call.getArguments(), target);
        return new Ir.ExprStmt(constructor.at(line(call))).at(line(call));
    }

    private Ir.Stmt implicitSuperCall(Ir.MethodDef def) {
        if (current.isEnum) {
            Ir.Call call = new Ir.Call(Ir.CallKind.SPECIAL, Enums.ENUM, "<init>",
                    "(Ljava/lang/String;I)V", false, new Ir.LocalLoad(ctx.thisLocal),
                    List.of(new Ir.LocalLoad(ctx.enumName), new Ir.LocalLoad(ctx.enumOrdinal)));
            return new Ir.ExprStmt(call.at(def.line)).at(def.line);
        }
        List<String> exceptions = List.of();
        if (!cls.superName.equals(OBJECT.getInternalName())) {
            Class<?> parent = hierarchy.load(cls.superName);
            Executable constructor = parent == null ? null : Overloads.find(parent, "<init>", "()V");
            if (constructor == null) {
                throw new UnsupportedConstructException("constructor", "none without parameters in " + cls.superName);
            }
            int modifiers = constructor.getModifiers();
            boolean isOwn = inNest(cls.superName) != null || parent.getPackageName().equals(thisPackage);
            if (!java.lang.reflect.Modifier.isPublic(modifiers) && !java.lang.reflect.Modifier.isProtected(modifiers)
                && (!isOwn || (java.lang.reflect.Modifier.isPrivate(modifiers) && inNest(cls.superName) == null))) {
                throw new UnsupportedConstructException("not accessible", "constructor of " + cls.superName);
            }
            exceptions = exceptions(parent, "<init>", "()V", new NodeList<>(), null);
        }
        ctx.isBeforeSuper = true;
        List<Ir.Expr> args = passedTo(inNest(cls.superName), null);
        ctx.isBeforeSuper = false;
        Ir.Call call = new Ir.Call(Ir.CallKind.SPECIAL, cls.superName, "<init>", withPassed(cls.superName, "()V"), false, new Ir.LocalLoad(ctx.thisLocal), args);
        call.exceptions = exceptions;
        return new Ir.ExprStmt(call.at(def.line)).at(def.line);
    }

    /** The constructor of an anonymous class: it hands what it gets to the one of the class it extends. */
    private Ir.MethodDef anonymousConstructor(ObjectCreationExpr o, NodeList<BodyDeclaration<?>> members, List<BodyDeclaration<?>> instanceInits) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = "<init>";
        def.descriptor = current.withPassed(current.superDescriptor);
        def.exceptions.addAll(current.superExceptions);
        def.line = line(o);
        MethodContext saved = enter(def, false, false);
        try {
            declarePassed(def);
            def.body = new Ir.Block();
            storePassed(def.body);
            ctx.isBeforeSuper = true;
            List<Ir.Expr> args = new ArrayList<>(passedTo(inNest(cls.superName), o));
            ctx.isBeforeSuper = false;
            for (Type t : Type.getArgumentTypes(current.superDescriptor)) {
                Ir.Local parameter = temp(t);
                def.params.add(parameter);
                args.add(new Ir.LocalLoad(parameter));
            }
            Ir.Call call = new Ir.Call(Ir.CallKind.SPECIAL, cls.superName, "<init>", withPassed(cls.superName, current.superDescriptor), false,
                                       new Ir.LocalLoad(ctx.thisLocal), args);
            call.exceptions = current.superExceptions;
            def.body.add(new Ir.ExprStmt(call.at(def.line)).at(def.line));
            initializers(members, instanceInits, def.body, false);
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
        return def;
    }

    /** Refuses constructors that call each other in a circle. */
    private void checkConstructorsEnd() {
        for (String start : current.constructorCalls.keySet()) {
            String at = start;
            for (int i = 0; at != null; i++) {
                if (i > current.constructorCalls.size()) {
                    throw new UnsupportedConstructException("constructor", "calls itself");
                }
                at = current.constructorCalls.get(at);
            }
        }
    }

    private Ir.MethodDef buildStaticInitializer(NodeList<BodyDeclaration<?>> members, List<BodyDeclaration<?>> staticInits) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = "<clinit>";
        def.access = Opcodes.ACC_STATIC;
        def.descriptor = "()V";
        MethodContext saved = enter(def, true, false);
        try {
            def.body = new Ir.Block();
            initializers(members, staticInits, def.body, true);
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
        return def;
    }

    private void initializers(NodeList<BodyDeclaration<?>> members, List<BodyDeclaration<?>> inits, Ir.Block into, boolean isStatic) {
        Set<String> later = new LinkedHashSet<>();
        for (BodyDeclaration<?> member : members) {
            if (member instanceof FieldDeclaration && ((FieldDeclaration) member).isStatic() == isStatic) {
                ((FieldDeclaration) member).getVariables().forEach(v -> later.add(v.getNameAsString()));
            }
        }
        ctx.laterFields = later;
        for (BodyDeclaration<?> init : members) {
            if (init instanceof InitializerDeclaration && inits.contains(init)) {
                into.add(block(((InitializerDeclaration) init).getBody()));
                into.add(new Ir.Block()); // is never reached if the one before never ends, which Java does not allow
            }
            if (!(init instanceof FieldDeclaration) || ((FieldDeclaration) init).isStatic() != isStatic) {
                continue;
            }
            for (VariableDeclarator v : ((FieldDeclaration) init).getVariables()) {
                if (v.getInitializer().isPresent()) {
                    Type type = resolve(v.getType());
                    Ir.Expr value = initializer(v.getInitializer().get(), type);
                    if (current.outer != null) {
                        sameTypeArguments(v.getType(), v.getInitializer().get());
                    }
                    Ir.Expr receiver = isStatic ? null : new Ir.LocalLoad(ctx.thisLocal);
                    into.add(new Ir.ExprStmt(new Ir.FieldStore(cls.name, v.getNameAsString(), type, receiver, value)).at(line(v)));
                }
                later.remove(v.getNameAsString());
            }
        }
        ctx.laterFields = null;
    }

    // ------------------------------------------------------------------------------------- classes in methods

    /** The type with its type arguments as a class file has it, or null if the descriptor says it all. */
    private static String signature(com.github.javaparser.ast.type.Type t, Node decl, boolean isStatic, List<String> ofMethod) {
        if (t.isVoidType() || t.isPrimitiveType()) {
            return null;
        }
        ResolvedType type = t.resolve();
        return Signatures.isGeneric(type) ? signatures(decl, isStatic, ofMethod).of(type) : null;
    }

    private static Signatures signatures(Node decl, boolean isStatic, List<String> ofMethod) {
        Set<String> variables = new HashSet<>(ofMethod);
        if (!isStatic) {
            variables.addAll(variablesInSight(decl));
        }
        return new Signatures(variables);
    }

    /** The type parameters of a class and of the methods and classes around it, as far as an object of the class can name them. */
    private static Set<String> variablesInSight(Node decl) {
        Set<String> names = new HashSet<>();
        for (Node node = decl; node != null; node = node.getParentNode().orElse(null)) {
            names.addAll(typeParameters(node));
            boolean isStatic = node instanceof RecordDeclaration || (node instanceof MethodDeclaration && ((MethodDeclaration) node).isStatic())
                               || (node instanceof InitializerDeclaration && ((InitializerDeclaration) node).isStatic())
                               || (node instanceof FieldDeclaration && ((FieldDeclaration) node).isStatic());
            if (isStatic) {
                break;
            }
        }
        return names;
    }

    private static List<String> typeParameters(Node decl) {
        List<String> names = new ArrayList<>();
        if (decl instanceof com.github.javaparser.ast.nodeTypes.NodeWithTypeParameters) {
            for (com.github.javaparser.ast.type.TypeParameter p : ((com.github.javaparser.ast.nodeTypes.NodeWithTypeParameters<?>) decl).getTypeParameters()) {
                if (names.contains(p.getNameAsString())) {
                    throw unsupported(p, "duplicate type parameter " + p.getNameAsString());
                }
                names.add(p.getNameAsString());
            }
        }
        return names;
    }

    private static List<com.github.javaparser.ast.type.TypeParameter> rawTypeParameters(Node decl) {
        if (decl instanceof com.github.javaparser.ast.nodeTypes.NodeWithTypeParameters) {
            return ((com.github.javaparser.ast.nodeTypes.NodeWithTypeParameters<?>) decl).getTypeParameters();
        }
        return List.of();
    }

    private static String signatureOf(MethodDeclaration m, Node decl) {
        List<String> own = typeParameters(m);
        List<com.github.javaparser.ast.type.TypeParameter> rawOwn = rawTypeParameters(m);
        Signatures signatures = signatures(decl, m.isStatic(), own);
        boolean isGeneric = !own.isEmpty();
        boolean hasBounds = rawOwn.stream().anyMatch(p -> !p.getTypeBound().isEmpty());
        StringBuilder sb = new StringBuilder(hasBounds ? Signatures.parametersWithBounds(rawOwn, signatures) : Signatures.parameters(own)).append('(');
        for (Parameter p : m.getParameters()) {
            ResolvedType type = p.getType().resolve();
            isGeneric |= Signatures.isGeneric(type);
            sb.append(p.isVarArgs() ? "[" : "").append(signatures.of(type));
        }
        sb.append(')');
        if (m.getType().isVoidType()) {
            sb.append('V');
        } else {
            ResolvedType type = m.getType().resolve();
            isGeneric |= Signatures.isGeneric(type);
            sb.append(signatures.of(type));
        }
        return isGeneric ? sb.toString() : null;
    }

    private Ir.Stmt localClass(ClassOrInterfaceDeclaration decl) {
        if (decl.isInterface()) {
            return localInterface(decl);
        }
        ClassRules.annotations(decl.getAnnotations(), false);
        int          modifiers = ClassRules.modifiers(decl.getModifiers(), Modifier.Keyword.FINAL, Modifier.Keyword.ABSTRACT);
        ClassContext context   = declareClass(decl, decl.getNameAsString(), modifiers, modifiers);
        context.hasOuterInstance = belongsToObject();
        permittedSubclasses(decl, context.def);
        List<String>                                       parameters = typeParameters(decl);
        List<com.github.javaparser.ast.type.TypeParameter> rawParams  = rawTypeParameters(decl);
        ClassOrInterfaceType                               parent     = decl.getExtendedTypes().isEmpty() ? null : decl.getExtendedTypes(0);
        inherit(context, parent, decl.getImplementedTypes(), parameters, rawParams, variablesInSight(decl));
        if (!parameters.isEmpty() && hierarchy.isSubtype(context.def.superName, "java/lang/Throwable")) {
            throw unsupported(decl, "generic exception");
        }
        capture(context, decl, decl.getMembers());
        build(context, decl, decl.getMembers(), allAncestors(decl.resolve()));
        return new Ir.LocalClass(copiesInMethod(context));
    }

    /** A record does not see the variables around it, nor the object. */
    private Ir.Stmt localRecord(RecordDeclaration decl) {
        ClassRules.annotations(decl.getAnnotations(), false);
        ClassRules.modifiers(decl.getModifiers(), Modifier.Keyword.FINAL);
        ClassContext context = declareClass(decl, decl.getNameAsString(), Opcodes.ACC_FINAL, Opcodes.ACC_FINAL | Opcodes.ACC_STATIC);
        context.def.superName = Records.RECORD;
        context.components = decl.getParameters();
        inherit(context, null, decl.getImplementedTypes(), typeParameters(decl), variablesInSight(decl));
        capture(context, decl, decl.getMembers());
        if (!context.captured.isEmpty()) {
            throw unsupported(decl, "a variable of the method around a record");
        }
        build(context, decl, decl.getMembers(), allAncestors(decl.resolve()));
        return new Ir.LocalClass(List.of());
    }

    private Ir.Stmt localEnum(com.github.javaparser.ast.body.EnumDeclaration decl) {
        ClassRules.annotations(decl.getAnnotations(), false);
        boolean hasClassBodies = decl.getEntries().stream().anyMatch(e -> !e.getClassBody().isEmpty());
        int enumFlags = Opcodes.ACC_ENUM;
        int modifiers = hasClassBodies ? enumFlags | Opcodes.ACC_ABSTRACT : enumFlags | Opcodes.ACC_FINAL;
        ClassContext context = declareClass(decl, decl.getNameAsString(), modifiers, modifiers | Opcodes.ACC_STATIC);
        context.def.superName = Enums.ENUM;
        context.isEnum = true;
        inherit(context, null, decl.getImplementedTypes(), List.of(), variablesInSight(decl));
        List<String> constantNames = new ArrayList<>();
        for (com.github.javaparser.ast.body.EnumConstantDeclaration entry : decl.getEntries()) {
            String name = entry.getNameAsString();
            constantNames.add(name);
            Ir.FieldDef field = new Ir.FieldDef();
            field.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_ENUM;
            field.name = name;
            field.descriptor = "L" + context.def.name + ";";
            context.def.fields.add(field);
        }
        hierarchy.registerUnit(context.def.name, new ClassHierarchy.ClassInfo(context.def.access, context.def.superName, context.def.interfaces, null));
        boolean hasConstructors = decl.getMembers().stream().anyMatch(m -> m instanceof ConstructorDeclaration);
        if (!hasConstructors) {
            Ir.MethodDef init = new Ir.MethodDef();
            init.name = "<init>";
            init.access = Opcodes.ACC_PRIVATE;
            init.descriptor = "(Ljava/lang/String;I)V";
            init.body = new Ir.Block();
            Ir.Local self = new Ir.Local("this", Type.getObjectType(context.def.name), 0, true);
            Ir.Local nameParam = new Ir.Local("$name", Type.getObjectType("java/lang/String"), 1, true);
            Ir.Local ordParam = new Ir.Local("$ordinal", Type.INT_TYPE, 2, true);
            init.params.add(nameParam);
            init.params.add(ordParam);
            init.firstFreeSlot = 3;
            init.body.add(new Ir.ExprStmt(new Ir.Call(Ir.CallKind.SPECIAL, Enums.ENUM, "<init>",
                    "(Ljava/lang/String;I)V", false, new Ir.LocalLoad(self),
                    List.of(new Ir.LocalLoad(nameParam), new Ir.LocalLoad(ordParam)))));
            init.body.add(new Ir.Return(null));
            context.def.methods.add(init);
        }
        capture(context, decl, decl.getMembers());
        if (!context.captured.isEmpty()) {
            throw unsupported(decl, "a variable of the method around an enum");
        }
        ClassContext savedClass = current;
        MethodContext savedMethod = ctx;
        int savedLambdas = lambdaCount;
        boolean savedAssertions = usesAssertions;
        enter(context);
        try {
            buildMembers(decl, decl.getMembers(), allAncestors(decl.resolve()));
            buildEnumClinit(decl, constantNames);
        } finally {
            enter(savedClass);
            ctx = savedMethod;
            lambdaCount = savedLambdas;
            usesAssertions = savedAssertions;
        }
        return new Ir.LocalClass(List.of());
    }

    private Ir.Stmt localInterface(ClassOrInterfaceDeclaration decl) {
        ClassRules.annotations(decl.getAnnotations(), false);
        int          modifiers = Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        ClassContext context   = declareClass(decl, decl.getNameAsString(), modifiers, modifiers | Opcodes.ACC_STATIC);
        permittedSubclasses(decl, context.def);
        List<String>                                       parameters = typeParameters(decl);
        List<com.github.javaparser.ast.type.TypeParameter> rawParams  = rawTypeParameters(decl);
        inherit(context, null, decl.getExtendedTypes(), parameters, rawParams, variablesInSight(decl));
        capture(context, decl, decl.getMembers());
        if (!context.captured.isEmpty()) {
            throw unsupported(decl, "a variable of the method around an interface");
        }
        build(context, decl, decl.getMembers(), allAncestors(decl.resolve()));
        return new Ir.LocalClass(List.of());
    }

    private void memberClass(ClassOrInterfaceDeclaration decl) {
        String  name      = decl.getData(JvmTypes.NAME_OF_CLASS);
        int     modifiers = accessFlags(decl.getModifiers());
        boolean isStatic  = decl.isStatic();

        Ir.ClassDef def = new Ir.ClassDef();
        def.name        = name;
        def.access      = Opcodes.ACC_SUPER | modifiers;
        def.innerAccess = modifiers;
        def.simpleName  = decl.getNameAsString();
        def.outerName   = cls.name;
        def.isMember    = true;

        ClassContext context = new ClassContext(def, decl.getNameAsString(), current, null);
        context.hasOuterInstance = !isStatic;
        classesInMethods.put(def.name, context);

        permittedSubclasses(decl, def);
        List<String>                                       parameters = typeParameters(decl);
        List<com.github.javaparser.ast.type.TypeParameter> rawParams  = rawTypeParameters(decl);
        ClassOrInterfaceType                               parent     = decl.getExtendedTypes().isEmpty() ? null : decl.getExtendedTypes(0);
        inherit(context, parent, decl.getImplementedTypes(), parameters, rawParams, variablesInSight(decl));

        build(context, decl, decl.getMembers(), allAncestors(decl.resolve()));
    }

    private void memberInterface(ClassOrInterfaceDeclaration decl) {
        String name      = decl.getData(JvmTypes.NAME_OF_CLASS);
        int    modifiers = Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT | accessFlags(decl.getModifiers());

        Ir.ClassDef def = new Ir.ClassDef();
        def.name        = name;
        def.access      = modifiers;
        def.innerAccess = modifiers | Opcodes.ACC_STATIC;
        def.simpleName  = decl.getNameAsString();
        def.outerName   = cls.name;
        def.isMember    = true;

        ClassContext context = new ClassContext(def, decl.getNameAsString(), current, null);
        classesInMethods.put(def.name, context);

        permittedSubclasses(decl, def);
        List<String>                                       parameters = typeParameters(decl);
        List<com.github.javaparser.ast.type.TypeParameter> rawParams  = rawTypeParameters(decl);
        inherit(context, null, decl.getExtendedTypes(), parameters, rawParams, variablesInSight(decl));

        build(context, decl, decl.getMembers(), allAncestors(decl.resolve()));
    }

    private void memberEnum(com.github.javaparser.ast.body.EnumDeclaration decl) {
        boolean hasClassBodies = decl.getEntries().stream().anyMatch(e -> !e.getClassBody().isEmpty());
        if (hasClassBodies) {
            throw unsupported(decl, "enum constants with class bodies");
        }
        String name      = decl.getData(JvmTypes.NAME_OF_CLASS);
        int    modifiers = Opcodes.ACC_FINAL | Opcodes.ACC_ENUM | accessFlags(decl.getModifiers());

        Ir.ClassDef def = new Ir.ClassDef();
        def.name        = name;
        def.access      = modifiers;
        def.innerAccess = modifiers | Opcodes.ACC_STATIC;
        def.simpleName  = decl.getNameAsString();
        def.outerName   = cls.name;
        def.isMember    = true;
        def.superName   = Enums.ENUM;

        ClassContext context = new ClassContext(def, decl.getNameAsString(), current, null);
        context.isEnum = true;
        classesInMethods.put(def.name, context);

        inherit(context, null, decl.getImplementedTypes(), List.of(), variablesInSight(decl));

        List<String> constantNames = new ArrayList<>();
        for (com.github.javaparser.ast.body.EnumConstantDeclaration entry : decl.getEntries()) {
            if (!entry.getArguments().isEmpty()) {
                throw unsupported(entry, "enum constant with arguments");
            }
            String eName = entry.getNameAsString();
            constantNames.add(eName);
            Ir.FieldDef field = new Ir.FieldDef();
            field.access     = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_ENUM;
            field.name       = eName;
            field.descriptor = "L" + def.name + ";";
            def.fields.add(field);
        }
        hierarchy.registerUnit(def.name, new ClassHierarchy.ClassInfo(def.access, def.superName, def.interfaces, null));

        Ir.MethodDef init = new Ir.MethodDef();
        init.name       = "<init>";
        init.access     = Opcodes.ACC_PRIVATE;
        init.descriptor = "(Ljava/lang/String;I)V";
        init.body       = new Ir.Block();
        Ir.Local self      = new Ir.Local("this", Type.getObjectType(def.name), 0, true);
        Ir.Local nameParam = new Ir.Local("$name", Type.getObjectType("java/lang/String"), 1, true);
        Ir.Local ordParam  = new Ir.Local("$ordinal", Type.INT_TYPE, 2, true);
        init.params.add(nameParam);
        init.params.add(ordParam);
        init.firstFreeSlot = 3;
        init.body.add(new Ir.ExprStmt(new Ir.Call(Ir.CallKind.SPECIAL, Enums.ENUM, "<init>",
                                                  "(Ljava/lang/String;I)V", false, new Ir.LocalLoad(self),
                                                  List.of(new Ir.LocalLoad(nameParam), new Ir.LocalLoad(ordParam)))));
        init.body.add(new Ir.Return(null));
        def.methods.add(init);

        build(context, decl, decl.getMembers(), allAncestors(decl.resolve()));
        Enums.addSynthetics(def, constantNames);
    }

    private void memberRecord(RecordDeclaration decl) {
        String name      = decl.getData(JvmTypes.NAME_OF_CLASS);
        int    modifiers = Opcodes.ACC_RECORD | Opcodes.ACC_FINAL | accessFlags(decl.getModifiers());

        Ir.ClassDef def = new Ir.ClassDef();
        def.name        = name;
        def.access      = Opcodes.ACC_SUPER | modifiers;
        def.innerAccess = modifiers | Opcodes.ACC_STATIC;
        def.simpleName  = decl.getNameAsString();
        def.outerName   = cls.name;
        def.isMember    = true;
        def.superName   = Records.RECORD;

        ClassContext context = new ClassContext(def, decl.getNameAsString(), current, null);
        context.components = decl.getParameters();
        classesInMethods.put(def.name, context);

        List<String>                                       parameters = typeParameters(decl);
        List<com.github.javaparser.ast.type.TypeParameter> rawParams  = rawTypeParameters(decl);
        inherit(context, null, decl.getImplementedTypes(), parameters, rawParams, variablesInSight(decl));

        build(context, decl, decl.getMembers(), allAncestors(decl.resolve()));
    }


    /** The class with its name, which can be used from here on, in the class itself as well. */
    private ClassContext declareClass(Node decl, String name, int access, int innerAccess) {
        if (name != null && classNamedInMethod(name) != null) {
            throw unsupported(decl, "class with the name of another");
        }
        Ir.ClassDef def = new Ir.ClassDef();
        def.name = decl.getData(JvmTypes.NAME_OF_CLASS);
        def.access = ((access & Opcodes.ACC_INTERFACE) != 0 ? 0 : Opcodes.ACC_SUPER) | access;
        def.innerAccess = innerAccess;
        def.simpleName = name;
        def.outerName = cls.name;
        MethodContext method = ctx.outermost();
        if (method.laterFields == null && !method.name.equals("<clinit>")) {
            def.outerMethod = method.name;
            def.outerDescriptor = method.descriptor;
        }
        ClassContext context = new ClassContext(def, name, current, ctx);
        classesInMethods.put(def.name, context);
        if (name != null) {
            ctx.scope.classes.put(name, context);
        }
        return context;
    }

    /** Whether the code runs for an object of the class. */
    private boolean belongsToObject() {
        MethodContext method = ctx.outermost();
        return !method.isStatic && !method.isBeforeSuper;
    }

    private void inherit(ClassContext context, ClassOrInterfaceType parent, List<ClassOrInterfaceType> interfaces, List<String> parameters, Set<String> inSight) {
        inherit(context, parent, interfaces, parameters, List.of(), inSight);
    }

    private void inherit(ClassContext context, ClassOrInterfaceType parent, List<ClassOrInterfaceType> interfaces, List<String> parameters, List<com.github.javaparser.ast.type.TypeParameter> rawParams, Set<String> inSight) {
        List<ClassOrInterfaceType> all = new ArrayList<>(interfaces);
        if (parent != null) {
            all.add(0, parent);
        }
        for (ClassOrInterfaceType t : all) {
            if (t.getTypeArguments().orElse(new NodeList<>()).stream().anyMatch(com.github.javaparser.ast.type.Type::isWildcardType)) {
                throw unsupported(t, "wildcard in what a class extends");
            }
        }
        Signatures sigHelper = new Signatures(inSight);
        boolean hasBounds = rawParams.stream().anyMatch(p -> !p.getTypeBound().isEmpty());
        StringBuilder signature = new StringBuilder(hasBounds ? Signatures.parametersWithBounds(rawParams, sigHelper) : Signatures.parameters(parameters));
        Signatures signatures = new Signatures(inSight);
        boolean isGeneric = !parameters.isEmpty();
        if (parent != null) {
            context.def.superName = resolve(parent).getInternalName();
            if (context.def.superName.equals("java/lang/Enum") || context.def.superName.equals("java/lang/Record")) {
                throw unsupported(parent, "as the superclass");
            }
            Class<?> c = hierarchy.load(context.def.superName);
            if (c == null || c.isInterface() || (c.isMemberClass() && !java.lang.reflect.Modifier.isStatic(c.getModifiers()))) {
                throw unsupported(parent, "as the superclass");
            }
            isGeneric |= Signatures.isGeneric(parent.resolve());
            signature.append(signatures.of(parent.resolve()));
        } else {
            signature.append(Type.getObjectType(context.def.superName).getDescriptor());
        }
        for (ClassOrInterfaceType i : interfaces) {
            context.def.interfaces.add(resolve(i).getInternalName());
            isGeneric |= Signatures.isGeneric(i.resolve());
            signature.append(signatures.of(i.resolve()));
        }
        context.def.signature = isGeneric ? signature.toString() : null;
    }

    private static List<ResolvedReferenceType> allAncestors(ResolvedReferenceTypeDeclaration declaration) {
        return consistent(declaration.getAllAncestors());
    }

    /** Refuses a class that is one interface with two different type arguments. */
    private static List<ResolvedReferenceType> consistent(List<ResolvedReferenceType> ancestors) {
        Map<String, String> seen = new HashMap<>();
        for (ResolvedReferenceType t : ancestors) {
            String before = seen.putIfAbsent(t.getQualifiedName(), t.describe());
            if (before != null && !before.equals(t.describe())) {
                throw new UnsupportedConstructException("class that breaks a rule", "it is " + before + " and " + t.describe());
            }
        }
        return ancestors;
    }

    /**
     * Finds the variables of the methods around a class that its code uses, or that a class needs which it creates. The
     * class is not built yet, so for some that it only seems to use nobody asks later.
     */
    private void capture(ClassContext context, Node decl, NodeList<BodyDeclaration<?>> members) {
        Set<Ir.Local> found = new LinkedHashSet<>();
        for (BodyDeclaration<?> member : members) {
            for (NameExpr n : member.findAll(NameExpr.class)) {
                Ir.Local l = variableInSight(n.getNameAsString());
                if (l != null && !isDeclaredInside(n, decl)) {
                    found.add(l);
                }
            }
            for (ClassOrInterfaceType t : member.findAll(ClassOrInterfaceType.class)) {
                capturedBy(t).forEach(found::add);
            }
        }
        ClassContext parent = classesInMethods.get(context.def.superName);
        if (parent != null) {
            found.addAll(parent.captured.keySet());
        }
        Set<String> names = new HashSet<>();
        for (Ir.Local l : found) {
            Ir.Local variable = original(l);
            String name = "val$" + variable.name;
            while (!context.captured.containsKey(variable) && !names.add(name)) {
                name += "$";
            }
            context.captured.putIfAbsent(variable, name);
        }
    }

    private Set<Ir.Local> capturedBy(ClassOrInterfaceType t) {
        ClassContext used = t.getScope().isEmpty() && namesOfLocalClasses.contains(t.getNameAsString()) ? classNamedInMethod(t.getNameAsString()) : null;
        return used == null ? Set.of() : used.captured.keySet();
    }

    private Ir.Local original(Ir.Local l) {
        return copiedFrom.getOrDefault(l, l);
    }

    /** The variable that a name means here, in this method or in those around the classes; null if it is a field or nothing at all. */
    private Ir.Local variableInSight(String name) {
        MethodContext method = ctx;
        for (ClassContext c = current; c != null; method = c.around, c = c.outer) {
            for (MethodContext m = method; m != null; m = m.enclosing) {
                Ir.Local l = lookup(name, m);
                if (l != null) {
                    return l;
                }
            }
            if (c.stub == null || fieldOf(c.stub, name) != null) {
                return null;
            }
        }
        return null;
    }

    /**
     * @return the variable, field or enum constant that a name stands for
     * @throws UnsolvedSymbolException if there is none, also if it is the name of a type
     */
    static ResolvedValueDeclaration variableOf(NameExpr name) {
        if (name.resolve() instanceof ResolvedValueDeclaration variable) {
            return variable;
        }
        throw new UnsolvedSymbolException(name.getNameAsString());
    }

    private static boolean isDeclaredInside(NameExpr n, Node decl) {
        try {
            ResolvedValueDeclaration d = variableOf(n);
            Node declaration = d.isField() ? null : d.toAst().orElse(null);
            return d.isField() || (declaration != null && decl.isAncestorOf(declaration));
        } catch (RuntimeException | StackOverflowError unknown) {
            return false;
        }
    }

    private void build(ClassContext context, Node decl, NodeList<BodyDeclaration<?>> members, List<ResolvedReferenceType> ancestors) {
        ClassContext savedClass = current;
        MethodContext savedMethod = ctx;
        int savedLambdas = lambdaCount;
        boolean savedAssertions = usesAssertions;
        enter(context);
        try {
            buildMembers(decl, members, ancestors);
        } finally {
            enter(savedClass);
            ctx = savedMethod;
            lambdaCount = savedLambdas;
            usesAssertions = savedAssertions;
        }
    }

    /** The variables or parameters that hold in this method what a class uses. */
    private List<Ir.Local> copiesInMethod(ClassContext context) {
        return context.captured.keySet().stream().map(this::copyInMethod).filter(java.util.Objects::nonNull).toList();
    }

    private Ir.Local copyInMethod(Ir.Local variable) {
        for (Scope s = ctx.scope; s != null; s = s.parent) {
            for (Ir.Local l : s.locals.values()) {
                if (original(l) == variable) {
                    return l;
                }
            }
        }
        return ctx.passed.get(variable);
    }

    /** The value of a variable of a method around the class. */
    private Ir.Expr captured(Ir.Local variable, Node at) {
        String field = current.captured.get(variable);
        if (field == null) {
            throw unsupported(at, variable.name + " of the method around it");
        }
        Ir.Local copy = copyInMethod(variable);
        Ir.Expr value;
        if (copy != null) {
            value = new Ir.LocalLoad(copy);
        } else {
            Ir.Expr receiver = thisRef(at);
            value = variable.constant != null ? new Ir.Const(variable.constant.value, variable.type) : new Ir.FieldLoad(cls.name, field, variable.type, receiver);
        }
        if (vagueLocals.contains(variable)) {
            vagueValues.add(value);
        }
        return value;
    }

    /** What the constructor of a class gets besides its arguments. Nothing for a class that is not being compiled. */
    private List<Ir.Expr> passedTo(ClassContext context, Node at) {
        List<Ir.Expr> values = new ArrayList<>();
        if (context != null && context.isEnum && ctx != null && ctx.enumName != null) {
            values.add(new Ir.LocalLoad(ctx.enumName));
            values.add(new Ir.LocalLoad(ctx.enumOrdinal));
        }
        if (context != null && context.hasOuterInstance) {
            values.add(outerInstance(context.outer, at == null ? unit : at));
        }
        for (Ir.Local variable : context == null ? List.<Ir.Local>of() : context.passed()) {
            Ir.Local copy = copyInMethod(variable);
            values.add(copy != null ? new Ir.LocalLoad(copy) : captured(variable, at == null ? unit : at));
        }
        return values;
    }

    private String withPassed(String owner, String descriptor) {
        ClassContext context = inNest(owner);
        return context == null ? descriptor : context.withPassed(descriptor);
    }

    /** The object of a class around the code. */
    private Ir.Expr outerInstance(ClassContext wanted, Node at) {
        if (wanted == current) {
            return thisRef(at);
        }
        Ir.Expr instance = null;
        for (ClassContext c = current; c != wanted; c = c.outer) {
            if (c == null || !c.hasOuterInstance) {
                throw unsupported(at, "an object from a static context");
            }
            if (instance == null) {
                instance = ctx.outerInstance != null ? new Ir.LocalLoad(ctx.outerInstance)
                                                     : new Ir.FieldLoad(c.def.name, OUTER_INSTANCE, c.outer.type, thisRef(at));
            } else {
                instance = new Ir.FieldLoad(c.def.name, OUTER_INSTANCE, c.outer.type, instance);
            }
        }
        return instance;
    }

    /** The field that a class has under a name, its own or an inherited one; null if there is none. */
    private java.lang.reflect.Field fieldOf(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                int modifiers = f.getModifiers();
                if (f.getName().equals(name) && (c == type || java.lang.reflect.Modifier.isPublic(modifiers) || java.lang.reflect.Modifier.isProtected(modifiers)
                                                 || (!java.lang.reflect.Modifier.isPrivate(modifiers) && c.getPackageName().equals(thisPackage)))) {
                    return f;
                }
            }
        }
        for (java.lang.reflect.Field f : type.getFields()) {
            if (f.getName().equals(name)) {
                return f;
            }
        }
        return null;
    }

    /** The class that declares a field. The solver has the one around it for a field of an anonymous class. */
    private static String ownerOf(ResolvedFieldDeclaration f) {
        Node node = f.toAst().orElse(null);
        while (node != null && !(node instanceof TypeDeclaration)) {
            if (node.containsData(JvmTypes.NAME_OF_CLASS)) {
                return node.getData(JvmTypes.NAME_OF_CLASS);
            }
            node = node.getParentNode().orElse(null);
        }
        return internalName(f.declaringType().asReferenceType());
    }

    /** The class whose field a name means: the first one from the inside out that has it. Null for one that is imported. */
    private ClassContext classWithField(String name, ResolvedFieldDeclaration f, Node at) {
        String owner = ownerOf(f);
        for (ClassContext c = current; c != null; c = c.outer) {
            java.lang.reflect.Field field = fieldOf(c.stub, name);
            if (field != null) {
                if (!Type.getInternalName(field.getDeclaringClass()).equals(owner)) {
                    throw unsupported(at, "field of " + owner + " or " + field.getDeclaringClass().getName());
                }
                return c;
            }
        }
        if (!f.isStatic()) {
            throw unsupported(at, "field of " + owner);
        }
        return null;
    }

    /**
     * A field that a class in the script inherits, which the solver does not always find; null if there is none, or if
     * its type is a type variable.
     */
    private Place inheritedField(String name, Node at, boolean isAssigned) {
        for (ClassContext c = current; c != null; c = c.outer) {
            java.lang.reflect.Field f = fieldOf(c.stub, name);
            if (f == null) {
                continue;
            }
            boolean isStatic = java.lang.reflect.Modifier.isStatic(f.getModifiers());
            boolean isFinal = java.lang.reflect.Modifier.isFinal(f.getModifiers());
            if (f.getGenericType() != f.getType() || f.getDeclaringClass() == c.stub || (isFinal && (isAssigned || isStatic))) {
                return null;
            }
            String owner = Type.getInternalName(f.getDeclaringClass());
            Type type = Type.getType(f.getType());
            Ir.Expr receiver = isStatic ? null : outerInstance(c, at);
            return new Place(type) {
                @Override Ir.Expr load() {
                    resolveExternalConstants(owner);
                    Ir.Const constant = fieldConstants.get(owner + "." + name);
                    if (constant != null) {
                        return new Ir.Const(constant.value, constant.type);
                    }
                    Ir.FieldLoad load = new Ir.FieldLoad(owner, name, type, receiver);
                    load.mayBeConstant = isFinal && mayBeConstant(owner, name, type);
                    return load;
                }
                @Override Ir.Expr store(Ir.Expr value) { return new Ir.FieldStore(owner, name, type, receiver, value); }
            };
        }
        return null;
    }

    /** The object whose field a name means, or null for a static field. */
    private Ir.Expr receiverOf(ResolvedFieldDeclaration f, Node at) {
        String name = f.getName();
        ClassContext owner = isNest ? classWithField(name, f, at) : current;
        Set<String> later = ctx.outermost().laterFields;
        if (owner == current && later != null && later.contains(name)) {
            throw unsupported(at, "field that is declared later");
        }
        return f.isStatic() ? null : outerInstance(owner, at);
    }

    private static boolean hasMethod(Class<?> type, String name, String packageName) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                int modifiers = m.getModifiers();
                if (m.getName().equals(name) && (c == type || java.lang.reflect.Modifier.isPublic(modifiers) || java.lang.reflect.Modifier.isProtected(modifiers)
                                                 || (!java.lang.reflect.Modifier.isPrivate(modifiers) && c.getPackageName().equals(packageName)))) {
                    return true;
                }
            }
        }
        for (Method m : type.getMethods()) {
            if (m.getName().equals(name) && !(m.getDeclaringClass().isInterface() && java.lang.reflect.Modifier.isStatic(m.getModifiers()))) {
                return true;
            }
        }
        return false;
    }

    /** The class that a call without a receiver looks in: the first one from the inside out that has a method of the name (JLS 15.12.1). */
    private ClassContext classWithMethod(String name) {
        for (ClassContext c = current; c != null; c = c.outer) {
            if (c.stub == null || hasMethod(c.stub, name, thisPackage)) {
                return c;
            }
        }
        return null;
    }

    private Ir.Expr anonymousClass(ObjectCreationExpr o) {
        ClassOrInterfaceType written = o.getType();
        if (o.getScope().isPresent() || written.isUsingDiamondOperator() || o.getTypeArguments().isPresent()) {
            throw unsupported(o, "anonymous class whose type is not all written out");
        }
        Type type = resolve(written);
        Class<?> parent = hierarchy.load(type.getInternalName());
        if (parent == null) {
            throw unsupported(o, "anonymous class of the unknown " + type.getClassName());
        }
        String descriptor = "()V";
        List<Ir.Expr> args = List.of();
        List<String> exceptions = List.of();
        if (parent.isInterface()) {
            if (!o.getArguments().isEmpty()) {
                throw unsupported(o, "arguments for an interface");
            }
        } else {
            ResolvedConstructorDeclaration target;
            try {
                target = o.resolve();
            } catch (RuntimeException | StackOverflowError e) {
                throw unresolved(o, e);
            }
            if (!internalName(target.declaringType()).equals(type.getInternalName())) {
                throw unsupported(o, "constructor of " + target.declaringType().getQualifiedName());
            }
            if (target.accessSpecifier() != AccessSpecifier.PROTECTED) {
                accessible(target.accessSpecifier(), target.declaringType(), "<init>");
            }
            descriptor = JvmTypes.descriptor(target, Type.VOID_TYPE);
            if (hasOwnVariables) {
                keepOwnVariables(target, written.resolve().asReferenceType(), o.getArguments());
            }
            args = arguments(target, descriptor, o.getArguments(), null);
            exceptions = exceptions(parent, "<init>", descriptor, o.getArguments(), target);
        }
        ClassContext context = declareClass(o, null, 0, 0);
        context.hasOuterInstance = belongsToObject();
        context.superDescriptor = descriptor;
        context.superExceptions = exceptions;
        inherit(context, parent.isInterface() ? null : written, parent.isInterface() ? List.of(written) : List.of(), List.of(), variablesInSight(o));
        NodeList<BodyDeclaration<?>> members = o.getAnonymousClassBody().get();
        capture(context, o, members);
        ResolvedReferenceType resolved = written.resolve().asReferenceType();
        List<ResolvedReferenceType> ancestors = new ArrayList<>(List.of(resolved));
        ancestors.addAll(resolved.getAllAncestors());
        if (ancestors.stream().noneMatch(ResolvedReferenceType::isJavaLangObject)) {
            ((ClassOrInterfaceDeclaration) unit.getType(0)).resolve().getAllAncestors().stream().filter(ResolvedReferenceType::isJavaLangObject).forEach(ancestors::add);
        }
        List<Ir.Expr> all = new ArrayList<>(passedTo(context, o));
        all.addAll(args);
        build(context, o, members, consistent(ancestors));
        Ir.New created = new Ir.New(context.def.name, context.withPassed(descriptor), all);
        created.exceptions = exceptions;
        created.captured = copiesInMethod(context);
        return created;
    }

    /** Creates an object, with what a class that is being compiled needs besides the arguments. */
    private Ir.New create(String owner, String descriptor, List<Ir.Expr> args, List<String> exceptions, Node at) {
        ClassContext context = inNest(owner);
        List<Ir.Expr> all = new ArrayList<>(passedTo(context, at));
        all.addAll(args);
        Ir.New created = new Ir.New(owner, withPassed(owner, descriptor), all);
        created.exceptions = exceptions;
        return created;
    }

    private static int bridgeAccess(Ir.MethodDef target) {
        return (target.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC;
    }

    private Ir.MethodDef bridge(Ir.MethodDef target, String descriptor) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = target.name;
        def.access = bridgeAccess(target);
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
            boolean itf = (cls.access & Opcodes.ACC_INTERFACE) != 0;
            Ir.Expr call = new Ir.Call(itf ? Ir.CallKind.INTERFACE : Ir.CallKind.VIRTUAL, cls.name, target.name, target.descriptor, itf,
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
            return new Ir.ExprStmt(statementExpression(e)).at(line);
        } else if (s instanceof IfStmt) {
            IfStmt i = (IfStmt) s;
            Scope ifScope = null;
            pushScope();
            try {
                ifScope = ctx.scope;
                Ir.Expr condition = condition(i.getCondition());
                Ir.Stmt then = scoped(i.getThenStmt());
                Ir.Stmt otherwise = i.getElseStmt().isPresent() ? scoped(i.getElseStmt().get()) : null;
                return new Ir.If(condition, then, otherwise).at(line);
            } finally {
                popScope();
                if (i.getElseStmt().isEmpty() && Reachability.isEnd(i.getThenStmt())) {
                    // if (!(x instanceof String s)) { return; } has s in what follows
                    for (String name : boundBy(i.getCondition(), false)) {
                        Ir.Local local = ifScope.locals.get(name);
                        if (local != null) {
                            ctx.scope.locals.put(name, local);
                        }
                    }
                }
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
            if (ctx.switchResult != null || ctx.laterFields != null || ctx.isCompact) {
                throw unsupported(r, "return out of a switch expression or an initializer");
            }
            if (r.getExpression().isPresent() == (ctx.returnType.getSort() == Type.VOID)) {
                throw unsupported(r, "a value where none is returned, or none where one is");
            }
            if (r.getExpression().isEmpty()) {
                return new Ir.Return(null).at(line);
            }
            Ir.Expr result = initializer(r.getExpression().get(), ctx.returnType);
            sameTypeArguments(ctx.writtenReturn, r.getExpression().get());
            return new Ir.Return(result).at(line);
        } else if (s instanceof ThrowStmt) {
            return new Ir.Throw(assigned(expression(((ThrowStmt) s).getExpression()), JvmTypes.THROWABLE)).at(line);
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
        } else if (s instanceof YieldStmt) {
            return yielded(((YieldStmt) s).getExpression(), s).at(line);
        } else if (s instanceof SynchronizedStmt) {
            SynchronizedStmt sy = (SynchronizedStmt) s;
            Ir.Expr lock = expression(sy.getExpression());
            if (!isReference(lock.type) || nullLiterals.contains(lock)) {
                throw unsupported(s, "lock on " + lock.type.getClassName());
            }
            return new Ir.Synchronized(lock, temp(OBJECT), block(sy.getBody())).at(line);
        } else if (s instanceof AssertStmt) {
            return assertion((AssertStmt) s).at(line);
        } else if (s instanceof LocalRecordDeclarationStmt) {
            return localRecord(((LocalRecordDeclarationStmt) s).getRecordDeclaration()).at(line);
        } else if (s instanceof LocalClassDeclarationStmt) {
            return localClass(((LocalClassDeclarationStmt) s).getClassDeclaration()).at(line);
        } else if (s instanceof LocalEnumDeclarationStmt) {
            return localEnum(((LocalEnumDeclarationStmt) s).getEnumDeclaration()).at(line);
        } else if (s instanceof EmptyStmt) {
            return new Ir.Block().at(line);
        }
        throw unsupported(s, "");
    }

    /** An expression that stands as a statement: of those, Java allows only the ones that do something (JLS 14.8). */
    private Ir.Expr statementExpression(Expression e) {
        boolean allowed = e instanceof MethodCallExpr || e instanceof AssignExpr || e instanceof ObjectCreationExpr;
        if (e instanceof UnaryExpr) {
            switch (((UnaryExpr) e).getOperator()) {
                case PREFIX_INCREMENT:
                case PREFIX_DECREMENT:
                case POSTFIX_INCREMENT:
                case POSTFIX_DECREMENT:
                    allowed = true;
                    break;
                default:
            }
        }
        if (!allowed) {
            throw unsupported(e, "as a statement");
        }
        return expression(e);
    }

    /** {@code assert c : message} is {@code if (!$assertionsDisabled && !c) throw new AssertionError(message)} (JLS 14.10). */
    private Ir.Stmt assertion(AssertStmt a) {
        usesAssertions = true;
        int line = line(a);
        Ir.Expr disabled = new Ir.FieldLoad(cls.name, ASSERTIONS_DISABLED, Type.BOOLEAN_TYPE, null);
        Ir.Expr failed = new Ir.And(new Ir.Not(disabled), new Ir.Not(condition(a.getCheck())));
        String descriptor = "()V";
        List<Ir.Expr> args = new ArrayList<>();
        if (a.getMessage().isPresent()) {
            Ir.Expr message = expression(a.getMessage().get());
            Type parameter;
            switch (message.type.getSort()) {
                case Type.VOID:
                    throw unsupported(a, "a message without a value");
                case Type.BYTE:
                case Type.SHORT:
                    parameter = Type.INT_TYPE;
                    break;
                case Type.OBJECT:
                case Type.ARRAY:
                    parameter = OBJECT;
                    break;
                default:
                    parameter = message.type;
            }
            descriptor = "(" + parameter.getDescriptor() + ")V";
            args.add(coerce(message, parameter));
        }
        Ir.Expr error = new Ir.New("java/lang/AssertionError", descriptor, args).at(line);
        return new Ir.If(failed, new Ir.Throw(error).at(line), null);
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
            Ir.Local variable = declare(v.getNameAsString(), type);
            variable.isFinal = d.isFinal();
            if (init != null && d.isFinal() && (isPrimitive(type) || isString(type))) {
                variable.constant = Constants.of(init);
            }
            if (!isVar(v.getType()) && init != null) {
                sameTypeArguments(v.getType(), v.getInitializer().get());
            }
            if (isVar(v.getType()) && isVague(init)) {
                vagueLocals.add(variable);
            }
            if (!isVar(v.getType()) || isExact(v.getInitializer().get())) {
                exactLocals.add(variable);
            }
            Ir.Stmt decl = new Ir.LocalDecl(variable, init).at(line(v));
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
        Expression value = unwrap(e);
        if (value instanceof SwitchExpr) {
            return switchExpression((SwitchExpr) value, type);
        }
        if (value instanceof ConditionalExpr && (ctx.isResultWritten || !isResult(value)) && isSurelyGenericResult(value)) {
            // Not a conditional of numbers, whatever the method returns this time: each side is assigned by
            // itself, so that Object o = rush ? Depot.same(5) : 2.5 is an Integer (JLS 15.25).
            ConditionalExpr c = (ConditionalExpr) value;
            Ir.Expr condition = condition(c.getCondition());
            return new Ir.Conditional(condition, initializer(c.getThenExpr(), type), initializer(c.getElseExpr(), type), type).at(line(c));
        }
        return assigned(expression(e), type);
    }

    /** Whether an expression is what a method or lambda returns. */
    private static boolean isResult(Expression e) {
        Node user = e.getParentNode().orElse(null);
        while (user instanceof EnclosedExpr || user instanceof ConditionalExpr) {
            user = user.getParentNode().orElse(null);
        }
        return user instanceof ReturnStmt || user instanceof ExpressionStmt;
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

    /** The names of the patterns that have matched if the condition has the given outcome (JLS 6.3.1). */
    private static List<String> boundBy(Expression condition, boolean outcome) {
        Expression e = unwrap(condition);
        if (e instanceof UnaryExpr && ((UnaryExpr) e).getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
            return boundBy(((UnaryExpr) e).getExpression(), !outcome);
        }
        if (e instanceof BinaryExpr && ((BinaryExpr) e).getOperator() == (outcome ? BinaryExpr.Operator.AND : BinaryExpr.Operator.OR)) {
            List<String> names = new ArrayList<>(boundBy(((BinaryExpr) e).getLeft(), outcome));
            names.addAll(boundBy(((BinaryExpr) e).getRight(), outcome));
            return names;
        }
        if (outcome && e instanceof InstanceOfExpr && ((InstanceOfExpr) e).getPattern().orElse(null) instanceof TypePatternExpr) {
            return List.of(((TypePatternExpr) ((InstanceOfExpr) e).getPattern().get()).getNameAsString());
        }
        return List.of();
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
                    init.add(new Ir.ExprStmt(statementExpression(e)).at(line(e)));
                }
            }
            Ir.Expr condition = f.getCompare().isPresent() ? condition(f.getCompare().get()) : null;
            List<Ir.Stmt> update = new ArrayList<>();
            for (Expression e : f.getUpdate()) {
                update.add(new Ir.ExprStmt(statementExpression(e)).at(line(e)));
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
                variable.isFinal = f.getVariable().isFinal();
                body.add(new Ir.LocalDecl(variable, assigned(new Ir.ArrayLoad(new Ir.LocalLoad(array), new Ir.LocalLoad(index), element), variableType)).at(line(v)));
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
            Type iterableType = Type.getObjectType("java/lang/Iterable");
            if (!isAssignable(iterable.type, iterableType)) {
                // Not an Iterable as far as is known here; it might be an array.
                throw unsupported(f, "over " + iterable.type.getClassName());
            }
            Type iteratorType = Type.getObjectType("java/util/Iterator");
            Ir.Local iterator = temp(iteratorType);
            Ir.Expr receiver = coerce(iterable, iterableType);
            init.add(new Ir.LocalDecl(iterator, new Ir.Call(Ir.CallKind.INTERFACE, "java/lang/Iterable", "iterator",
                                                           "()Ljava/util/Iterator;", true, receiver, List.of()).at(line(f.getIterable()))));
            Ir.Expr condition = new Ir.Call(Ir.CallKind.INTERFACE, "java/util/Iterator", "hasNext", "()Z", true,
                                            new Ir.LocalLoad(iterator), List.of());
            Ir.Expr next = new Ir.Call(Ir.CallKind.INTERFACE, "java/util/Iterator", "next", "()Ljava/lang/Object;", true,
                                       new Ir.LocalLoad(iterator), List.of());
            Ir.Local variable = declare(v.getNameAsString(), variableType);
            variable.isFinal = f.getVariable().isFinal();
            if (!isVar(v.getType())) {
                exactLocals.add(variable);
                Type element = elementType(f.getIterable());
                if (isReference(variableType) && isExact(f.getIterable()) && !isAssignable(element == null ? OBJECT : element, variableType)
                    || !elementsFit(f.getIterable(), v.getType())) {
                    throw unsupported(f, "elements of another type than " + variableType.getClassName());
                }
                if (isPrimitive(variableType)) {
                    if (element == null || unboxed(element) == null) {
                        throw unsupported(f, "elements of unknown type as " + variableType.getClassName());
                    }
                    next = new Ir.Cast(next, element);
                }
            } else if (variableType.equals(OBJECT) && !isExact(f.getIterable())) {
                vagueLocals.add(variable);
            }
            body.add(new Ir.LocalDecl(variable, coerce(next, variableType)).at(line(v)));
            body.add(scoped(f.getBody()));
            return new Ir.Loop(init, condition, List.of(), body, true, target);
        } finally {
            leaveLoop(label);
            popScope();
        }
    }

    private Ir.Stmt tryStatement(TryStmt t) {
        Ir.Block body = t.getResources().isEmpty() ? block(t.getTryBlock()) : new Ir.Block().add(withResources(t, 0));
        if (t.getCatchClauses().isEmpty() && t.getFinallyBlock().isEmpty()) {
            return body;
        }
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
                for (String type : types) {
                    if (!hierarchy.isSubtype(type, JvmTypes.THROWABLE.getInternalName())) {
                        throw unsupported(c, "not an exception: " + type);
                    }
                }
                Ir.Local variable = declare(p.getNameAsString(), variableType);
                variable.isFinal = p.isFinal() || p.getType() instanceof UnionType;
                exactLocals.add(variable);
                catches.add(new Ir.Catch(types, variable, block(c.getBody())));
            } finally {
                popScope();
            }
        }
        Ir.Block finallyBlock = t.getFinallyBlock().isPresent() ? block(t.getFinallyBlock().get()) : null;
        return new Ir.Try(body, catches, finallyBlock);
    }

    /**
     * The block of a try statement with its resources from the given one on (JLS 14.20.3.1):
     * <pre>
     * final R r = ...;
     * Throwable primary = null;
     * try { ... }
     * catch (Throwable t) { primary = t; throw t; }
     * finally {
     *     if (r != null) {
     *         if (primary == null) r.close();
     *         else try { r.close(); } catch (Throwable x) { primary.addSuppressed(x); }
     *     }
     * }
     * </pre>
     */
    private Ir.Stmt withResources(TryStmt t, int index) {
        if (index == t.getResources().size()) {
            return block(t.getTryBlock());
        }
        Expression resource = t.getResources().get(index);
        int line = line(resource);
        pushScope();
        try {
            Ir.Block result = new Ir.Block();
            result.at(line);
            Ir.Local variable;
            if (resource instanceof VariableDeclarationExpr) {
                Ir.Stmt declaration = declarations((VariableDeclarationExpr) resource);
                result.add(declaration.at(line));
                variable = ((Ir.LocalDecl) declaration).local;
                variable.isFinal = true;
            } else {
                Ir.Expr opened = expression(resource);
                if (!(opened instanceof Ir.LocalLoad)) {
                    throw unsupported(t, "a resource that is not a variable");
                }
                Ir.Local outside = ((Ir.LocalLoad) opened).local;
                outside.isEffectivelyFinal = true;
                variable = temp(outside.type);
                result.add(new Ir.LocalDecl(variable, opened).at(line));
            }
            Class<?> type = variable.type.getSort() == Type.OBJECT ? hierarchy.load(variable.type.getInternalName()) : null;
            if (type == null || !AutoCloseable.class.isAssignableFrom(type)) {
                throw unsupported(t, "not a resource: " + variable.type.getClassName());
            }
            Ir.Local primary = temp(JvmTypes.THROWABLE);
            result.add(new Ir.LocalDecl(primary, new Ir.Const(null, JvmTypes.THROWABLE)));

            Ir.Block body = new Ir.Block().add(withResources(t, index + 1));
            Ir.Local thrown = temp(JvmTypes.THROWABLE);
            Ir.Block onThrow = new Ir.Block()
                    .add(new Ir.ExprStmt(new Ir.LocalStore(primary, new Ir.LocalLoad(thrown))))
                    .add(new Ir.Throw(new Ir.LocalLoad(thrown)));
            Ir.Local suppressed = temp(JvmTypes.THROWABLE);
            Ir.Expr addSuppressed = new Ir.Call(Ir.CallKind.VIRTUAL, "java/lang/Throwable", "addSuppressed", "(Ljava/lang/Throwable;)V", false,
                                                new Ir.LocalLoad(primary), List.of(new Ir.LocalLoad(suppressed)));
            Ir.Stmt closeQuietly = new Ir.Try(new Ir.Block().add(close(variable, type, line)),
                                              List.of(new Ir.Catch(List.of("java/lang/Throwable"), suppressed, new Ir.Block().add(new Ir.ExprStmt(addSuppressed)))),
                                              null);
            Ir.Stmt close = new Ir.If(isNullTest(new Ir.LocalLoad(primary)), close(variable, type, line), closeQuietly);
            Ir.Block atEnd = new Ir.Block().add(new Ir.If(new Ir.Not(isNullTest(new Ir.LocalLoad(variable))), close, null));
            result.add(new Ir.Try(body, List.of(new Ir.Catch(List.of("java/lang/Throwable"), thrown, onThrow)), atEnd));
            return result;
        } finally {
            popScope();
        }
    }

    private static Ir.Expr isNullTest(Ir.Expr value) {
        return new Ir.Compare(Ir.CompareOp.EQ, value, new Ir.Const(null, value.type));
    }

    private Ir.Stmt close(Ir.Local resource, Class<?> type, int line) {
        Ir.Call call = new Ir.Call(type.isInterface() ? Ir.CallKind.INTERFACE : Ir.CallKind.VIRTUAL, Type.getInternalName(type),
                                   "close", "()V", type.isInterface(), new Ir.LocalLoad(resource), List.of());
        call.exceptions = exceptions(type, "close", "()V", new NodeList<>(), null);
        return new Ir.ExprStmt(call.at(line)).at(line);
    }

    /** A switch statement, or the statement in a switch expression that sets its value. */
    private Ir.Stmt switchStatement(SwitchNode node) {
        Node s = (Node) node;
        Ir.Expr selector = expression(node.getSelector());
        Type selectorType = unboxed(selector.type) != null ? unboxed(selector.type) : selector.type;
        if (isIntegral(selectorType) && selectorType.getSort() != Type.LONG) {
            return switchOn(coerce(unboxed(selector.type) != null ? unbox(selector) : selector, Type.INT_TYPE), node, label -> {
                Ir.Const value = Constants.of(expression(label));
                if (value == null || !isIntegral(value.type) || value.type.getSort() == Type.LONG
                    || !(value.type.equals(selectorType) || widens(value.type, selectorType) || fitsAsConstant(value, selectorType))) {
                    throw unsupported(s, "case label " + label);
                }
                return (Integer) value.value;
            });
        }
        if (isVague(selector)) {
            throw unsupported(s, "switch on a value of unknown type");
        }
        // For the other kinds each label gets a number, and the value is translated to that of its label.
        List<Object> labels = new ArrayList<>();
        Ir.Local value = temp(selector.type);
        Ir.Local number = temp(Type.INT_TYPE);
        List<Ir.Stmt> statements = new ArrayList<>();
        statements.add(new Ir.LocalDecl(value, selector).at(line(s)));
        if (isString(selector.type)) {
            Ir.Stmt body = switchOn(new Ir.LocalLoad(number), node, label -> {
                Ir.Const text = Constants.of(expression(label));
                if (text == null || !isString(text.type)) {
                    throw unsupported(s, "case label " + label);
                }
                return numbered(text.value, labels, s);
            });
            statements.addAll(numberOfString(value, number, labels, s));
            statements.add(body.at(line(s)));
            return new Ir.Block().add(new Ir.Group(statements));
        }
        if (hasPatternLabels(node)) {
            return patternSwitch(selector, node);
        }
        Class<?> type = selector.type.getSort() == Type.OBJECT ? hierarchy.load(selector.type.getInternalName()) : null;
        if (type == null || !type.isEnum()) {
            throw unsupported(s, "switch on " + selector.type.getClassName());
        }
        Ir.Stmt body = switchOn(new Ir.LocalLoad(number), node, label -> {
            if (!(label instanceof NameExpr) || !isEnumConstant(type, ((NameExpr) label).getNameAsString())) {
                throw unsupported(s, "case label " + label);
            }
            return numbered(((NameExpr) label).getNameAsString(), labels, s);
        });
        Object[] enumConstants = type.getEnumConstants();
        if (s instanceof SwitchExpr && node.getEntries().stream().noneMatch(e -> e.getLabels().isEmpty())
            && (enumConstants == null || Arrays.stream(enumConstants).allMatch(c -> labels.contains(((Enum<?>) c).name())))) {
            // For a constant that the class has when the program runs, but not now
            ((Ir.Switch) body).cases.add(new Ir.SwitchCase(List.of(), List.of(new Ir.Throw(new Ir.New(
                    "java/lang/IncompatibleClassChangeError", "()V", List.of())).at(line(s)))));
        }
        // Compared one by one rather than by ordinal, which may be another in the class that is there at run time.
        Ir.Expr found = new Ir.Const(-1, Type.INT_TYPE);
        for (int i = labels.size() - 1; i >= 0; i--) {
            Ir.Expr constant = new Ir.FieldLoad(selector.type.getInternalName(), (String) labels.get(i), selector.type, null);
            found = new Ir.Conditional(new Ir.Compare(Ir.CompareOp.EQ, new Ir.LocalLoad(value), constant),
                                       new Ir.Const(i, Type.INT_TYPE), found, Type.INT_TYPE);
        }
        statements.add(new Ir.ExprStmt(new Ir.Call(Ir.CallKind.STATIC, "java/util/Objects", "requireNonNull",
                                                   "(Ljava/lang/Object;)Ljava/lang/Object;", false, null, List.of(new Ir.LocalLoad(value))).at(line(s))));
        statements.add(new Ir.LocalDecl(number, found));
        statements.add(body.at(line(s)));
        return new Ir.Block().add(new Ir.Group(statements));
    }

    /** The number of a label, which is its place in the list. */
    private static int numbered(Object label, List<Object> labels, Node s) {
        if (labels.contains(label)) {
            throw unsupported(s, "a label twice: " + label);
        }
        labels.add(label);
        return labels.size() - 1;
    }

    private static boolean isEnumConstant(Class<?> type, String name) {
        try {
            return type.getField(name).isEnumConstant();
        } catch (NoSuchFieldException | LinkageError e) {
            return false;
        }
    }

    /** Sets {@code number} to the place of a string among the labels, or to -1: by its hash code first, as javac does. */
    private List<Ir.Stmt> numberOfString(Ir.Local value, Ir.Local number, List<Object> labels, Node s) {
        Map<Integer, Ir.Stmt> byHash = new LinkedHashMap<>();
        for (int i = labels.size() - 1; i >= 0; i--) {
            Ir.Expr equal = new Ir.Call(Ir.CallKind.VIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false,
                                        new Ir.LocalLoad(value), List.of(new Ir.Const(labels.get(i), STRING)));
            Ir.Stmt set = new Ir.ExprStmt(new Ir.LocalStore(number, new Ir.Const(i, Type.INT_TYPE)));
            byHash.merge(labels.get(i).hashCode(), new Ir.If(equal, set, null), (other, mine) -> new Ir.If(((Ir.If) mine).condition, ((Ir.If) mine).thenStmt, other));
        }
        Ir.JumpTarget target = new Ir.JumpTarget(null);
        List<Ir.SwitchCase> cases = new ArrayList<>();
        byHash.forEach((hash, test) -> cases.add(new Ir.SwitchCase(List.of(hash), List.of(test, new Ir.Break(target)))));
        Ir.Expr hash = new Ir.Call(Ir.CallKind.VIRTUAL, "java/lang/String", "hashCode", "()I", false, new Ir.LocalLoad(value), List.of()).at(line(s));
        return List.of(new Ir.LocalDecl(number, new Ir.Const(-1, Type.INT_TYPE)), new Ir.Switch(hash, cases, target).at(line(s)));
    }

    /** A switch on an int, with the number that each label stands for. */
    private Ir.Stmt switchOn(Ir.Expr selector, SwitchNode s, ToIntFunction<Expression> number) {
        Ir.JumpTarget target = new Ir.JumpTarget(null);
        boolean isExpression = s instanceof SwitchExpr;
        if (isExpression) {
            ctx.switchResult.end = target;
        } else {
            ctx.breakTargets.push(target);
        }
        pushScope();
        try {
            List<Ir.SwitchCase> cases = new ArrayList<>();
            Set<Object> seen = new HashSet<>();
            for (SwitchEntry entry : s.getEntries()) {
                boolean arrow = entry.getType() != SwitchEntry.Type.STATEMENT_GROUP;
                if (entry.getGuard().isPresent()) {
                    throw unsupported(entry, "guard");
                }
                if (arrow != (s.getEntry(0).getType() != SwitchEntry.Type.STATEMENT_GROUP)) {
                    throw unsupported(entry, "cases with an arrow next to others");
                }
                List<Integer> keys = new ArrayList<>();
                for (Expression label : entry.getLabels()) {
                    int key = number.applyAsInt(label);
                    keys.add(key);
                    if (!seen.add(key)) {
                        throw unsupported(entry, "a label twice");
                    }
                }
                if (keys.isEmpty() && !seen.add("default")) {
                    throw unsupported(entry, "a second default");
                }
                List<Ir.Stmt> body = new ArrayList<>();
                for (Statement st : entry.getStatements()) {
                    body.add(isExpression && entry.getType() == SwitchEntry.Type.EXPRESSION ? yielded(((ExpressionStmt) st).getExpression(), st).at(line(st))
                                                                                            : statement(st));
                }
                if (arrow) {
                    body.add(new Ir.Break(target, true));
                }
                cases.add(new Ir.SwitchCase(keys, body));
            }
            return new Ir.Switch(selector, cases, target);
        } finally {
            popScope();
            if (!isExpression) {
                ctx.breakTargets.pop();
            }
        }
    }

    private static boolean hasPatternLabels(SwitchNode node) {
        return node.getEntries().stream().flatMap(e -> e.getLabels().stream()).anyMatch(l -> l instanceof PatternExpr);
    }

    private Ir.Stmt patternSwitch(Ir.Expr selector, SwitchNode node) {
        if (!isJava(21)) {
            throw unsupported((Node) node, "pattern matching in switch");
        }
        Node s = (Node) node;
        boolean isExpression = s instanceof SwitchExpr;
        Ir.JumpTarget target = new Ir.JumpTarget(null);
        if (isExpression) {
            ctx.switchResult.end = target;
        } else {
            ctx.breakTargets.push(target);
        }
        try {
            Ir.Local selectorLocal = temp(selector.type);
            SwitchEntry defaultEntry = null;
            List<SwitchEntry> patternEntries = new ArrayList<>();
            for (SwitchEntry entry : node.getEntries()) {
                if (entry.getLabels().isEmpty()) {
                    defaultEntry = entry;
                } else {
                    patternEntries.add(entry);
                }
            }
            Ir.Stmt chain = defaultEntry != null ? patternEntryBody(defaultEntry, isExpression, target) : null;
            for (int i = patternEntries.size() - 1; i >= 0; i--) {
                SwitchEntry entry = patternEntries.get(i);
                if (entry.getGuard().isPresent()) {
                    throw unsupported(entry, "guard");
                }
                Expression label = entry.getLabels().get(0);
                if (!(label instanceof TypePatternExpr pattern)) {
                    throw unsupported(entry, "case label " + label);
                }
                pushScope();
                Type patternType = resolve(pattern.getType());
                notAVariable(pattern.getType());
                Ir.Local binding = declare(pattern.getNameAsString(), patternType);
                Ir.Expr condition = new Ir.InstanceOf(new Ir.LocalLoad(selectorLocal), patternType, binding);
                Ir.Stmt thenBody = patternEntryBody(entry, isExpression, target);
                chain = new Ir.If(condition, thenBody, chain).at(line(entry));
                popScope();
            }
            List<Ir.Stmt> stmts = new ArrayList<>();
            stmts.add(new Ir.LocalDecl(selectorLocal, selector).at(line(s)));
            if (chain != null) {
                stmts.add(chain);
            }
            return new Ir.Labeled(target, new Ir.Block().add(new Ir.Group(stmts)));
        } finally {
            if (!isExpression) {
                ctx.breakTargets.pop();
            }
        }
    }

    private Ir.Stmt patternEntryBody(SwitchEntry entry, boolean isExpression, Ir.JumpTarget target) {
        boolean arrow = entry.getType() != SwitchEntry.Type.STATEMENT_GROUP;
        List<Ir.Stmt> body = new ArrayList<>();
        for (Statement st : entry.getStatements()) {
            body.add(isExpression && entry.getType() == SwitchEntry.Type.EXPRESSION
                     ? yielded(((ExpressionStmt) st).getExpression(), st).at(line(st))
                     : statement(st));
        }
        if (arrow) {
            body.add(new Ir.Break(target, true));
        }
        return new Ir.Block().add(new Ir.Group(body));
    }

    /**
     * A switch that has a value: the switch statement, in which each {@code yield} stores its value and jumps to the
     * end. {@link Flow} finds a way through it that yields nothing.
     *
     * @param target what the value is assigned to, or null if it is used in another way
     */
    private Ir.Expr switchExpression(SwitchExpr s, Type target) {
        if (!isFirstInStatement(s) && !s.findAll(Statement.class, st -> st instanceof TryStmt || st instanceof SynchronizedStmt).isEmpty()) {
            // An exception that is caught clears the stack, on which the values to the left of the switch may be.
            throw unsupported(s, "try in the middle of an expression");
        }
        if (s.findAncestor(VariableDeclarator.class).filter(v -> v.getType().isVarType()).isPresent()
            && !s.findAll(Expression.class, e -> e instanceof LambdaExpr || e instanceof MethodReferenceExpr).isEmpty()) {
            // javac wants a type for each lambda inside a var, also for one in a statement of the switch that has one
            throw unsupported(s, "lambda in the value of a var");
        }
        SwitchResult result = new SwitchResult(s, target);
        SwitchResult around = ctx.switchResult;
        // Nothing in it can jump out of it.
        List<Ir.JumpTarget> breaks = new ArrayList<>(ctx.breakTargets);
        List<Ir.JumpTarget> continues = new ArrayList<>(ctx.continueTargets);
        Map<String, Ir.JumpTarget> labels = new HashMap<>(ctx.labels);
        ctx.breakTargets.clear();
        ctx.continueTargets.clear();
        ctx.labels.clear();
        ctx.switchResult = result;
        Ir.Stmt body;
        try {
            body = switchStatement(s).at(line(s));
        } finally {
            ctx.switchResult = around;
            ctx.breakTargets.addAll(breaks);
            ctx.continueTargets.addAll(continues);
            ctx.labels.putAll(labels);
        }
        if (result.values.isEmpty()) {
            throw unsupported(s, "without a value");
        }
        switchResults.put(s, result.written);
        Type type = target != null ? target : commonType(result);
        Ir.Local value = temp(type);
        value.isResult = true;
        for (int i = 0; i < result.values.size(); i++) {
            result.stores.get(i).add(new Ir.ExprStmt(new Ir.LocalStore(value, coerce(result.values.get(i), type))));
            result.stores.get(i).add(new Ir.Break(result.end));
        }
        return new Ir.Seq(List.of(new Ir.LocalDecl(value, null), body), new Ir.LocalLoad(value));
    }

    private Ir.Stmt yielded(Expression value, Node at) {
        SwitchResult result = ctx.switchResult;
        if (result == null) {
            throw unsupported(at, "yield without a switch expression");
        }
        List<Ir.Stmt> store = new ArrayList<>();
        result.values.add(result.target != null ? initializer(value, result.target) : expression(value));
        result.written.add(value);
        result.stores.add(store);
        return new Ir.Group(store);
    }

    /** The type of a switch expression that is not assigned to anything (JLS 15.28.1). */
    private Type commonType(SwitchResult result) {
        Type first = result.values.get(0).type;
        boolean isKnown = first.getSort() != Type.VOID && result.values.stream().noneMatch(v -> isVague(v) || isNull(v));
        if (isKnown && result.values.stream().allMatch(v -> v.type.equals(first))) {
            return first;
        }
        List<Type> wider = List.of(Type.INT_TYPE, Type.LONG_TYPE, Type.FLOAT_TYPE, Type.DOUBLE_TYPE);
        Node user = result.of.getParentNode().orElse(null);
        while (user instanceof EnclosedExpr) {
            user = user.getParentNode().orElse(null);
        }
        // As an argument the type of the parameter counts, which hangs on the method that is chosen.
        boolean isOperand = user instanceof BinaryExpr || user instanceof UnaryExpr || user instanceof VariableDeclarator;
        if (isKnown && isOperand) {
            boolean hasChar = result.values.stream().anyMatch(v -> v.type.equals(Type.CHAR_TYPE));
            boolean allCharOrInt = hasChar && result.values.stream().allMatch(v -> v.type.equals(Type.CHAR_TYPE) || wider.contains(v.type));
            if (allCharOrInt) {
                boolean allFitInChar = result.values.stream().allMatch(v -> v.type.equals(Type.CHAR_TYPE) || (v instanceof Ir.Const c && c.value instanceof Integer i && i >= 0 && i <= Character.MAX_VALUE));
                if (allFitInChar) {
                    return Type.CHAR_TYPE;
                }
            }
        }
        if (!isKnown || !isOperand || !result.values.stream().allMatch(v -> wider.contains(v.type))) {
            if (isKnown && user instanceof VariableDeclarator) {
                return Type.getType(Object.class);
            }
            throw unsupported(result.of, "values of different types");
        }
        return wider.get(result.values.stream().mapToInt(v -> wider.indexOf(v.type)).max().getAsInt());
    }

    /** Whether nothing of the statement has been evaluated yet when the switch is. */
    private static boolean isFirstInStatement(SwitchExpr s) {
        Node user = s.getParentNode().orElse(null);
        while (user instanceof EnclosedExpr) {
            user = user.getParentNode().orElse(null);
        }
        for (Node around = user; around != null && !(around instanceof LambdaExpr); around = around.getParentNode().orElse(null)) {
            if (around instanceof SwitchExpr) {
                return false;
            }
        }
        return user instanceof ReturnStmt || (user instanceof VariableDeclarator && !(user.getParentNode().orElse(null) instanceof FieldDeclaration));
    }

    // ------------------------------------------------------------------------------------ expressions

    private Ir.Expr condition(Expression e) {
        Ir.Expr value = coerce(expression(e), Type.BOOLEAN_TYPE);
        Ir.Expr constant = Constants.of(value);
        return constant != null ? constant : value;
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
            return new Ir.Const((int) JavaLiterals.unescape(((CharLiteralExpr) e).getValue()).charAt(0), Type.CHAR_TYPE);
        } else if (e instanceof StringLiteralExpr) {
            return new Ir.Const(JavaLiterals.unescape(((StringLiteralExpr) e).getValue()), STRING);
        } else if (e instanceof TextBlockLiteralExpr) {
            return new Ir.Const(JavaLiterals.textBlock(((TextBlockLiteralExpr) e).getValue()), STRING);
        } else if (e instanceof NullLiteralExpr) {
            Ir.Expr literal = new Ir.Const(null, OBJECT);
            nullLiterals.add(literal);
            return literal;
        } else if (e instanceof NameExpr) {
            return name((NameExpr) e);
        } else if (e instanceof ThisExpr) {
            if (((ThisExpr) e).getTypeName().isPresent()) {
                String name = ((ThisExpr) e).getTypeName().get().asString();
                for (ClassContext c = current; c != null; c = c.outer) {
                    if (name.equals(c.name)) {
                        return outerInstance(c, e);
                    }
                }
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
        } else if (e instanceof SwitchExpr) {
            return switchExpression((SwitchExpr) e, null);
        } else if (e instanceof CastExpr) {
            CastExpr c = (CastExpr) e;
            if (c.getType().isIntersectionType()) {
                throw unsupported(e, "cast to an intersection type");
            }
            Ir.Expr operand = expression(c.getExpression());
            Type target = resolve(c.getType());
            if (hasOwnVariables && isPrimitive(operand.type) && !c.getType().isPrimitiveType() && mentionsOwnVariable(c.getType().resolve())) {
                throw unsupported(e, "cast of a primitive to a type variable");
            }
            if (c.containsData(Promotions.STATES_THE_TYPE) && !operand.type.equals(target)) {
                throw unsupported(c.getExpression(), operand.type.getClassName() + ", not " + target.getClassName());
            }
            return cast(operand, target);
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
        if (ctx.isBeforeSuper) {
            throw unsupported(at, "this before the call of the other constructor");
        }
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
        Ir.Local around = variableInSight(n.getNameAsString());
        if (around != null) {
            return captured(original(around), n);
        }
        ResolvedValueDeclaration d;
        try {
            d = variableOf(n);
        } catch (RuntimeException e) {
            Place place = isNest ? inheritedField(n.getNameAsString(), n, false) : null;
            if (place != null) {
                return place.load();
            }
            throw unresolved(n, e);
        }
        return known(narrow(field(d, null, n), n), n, d.isField() && isVariable(d.getType()));
    }

    /**
     * Notes whether the type of a value is fully known.
     *
     * @param generic whether the member the value comes from has a type variable for its type
     */
    private Ir.Expr known(Ir.Expr value, Expression source, boolean generic) {
        // A cast means the solver knew more than the member says.
        if (generic && isReference(value.type) && !(value instanceof Ir.Cast) && !(isExact(source) && staticType(source, null) != null)) {
            vagueValues.add(value);
        }
        return value;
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
        String owner = ownerOf(f);
        accessibleField(f, scope);
        accessible(Type.getObjectType(owner));
        Ir.Expr receiver = null;
        if (at instanceof NameExpr) {
            receiver = receiverOf(f, at);
        }
        resolveExternalConstants(owner);
        // Only x and Type.x are constants to Java, not object.x (JLS 15.29).
        Ir.Const constant = at instanceof NameExpr || (f.isStatic() && isType(scope)) ? fieldConstants.get(owner + "." + f.getName()) : null;
        if (constant != null) {
            return new Ir.Const(constant.value, constant.type);
        }
        if (f.isStatic()) {
            Ir.FieldLoad load = new Ir.FieldLoad(owner, f.getName(), type, null);
            load.mayBeConstant = mayBeConstant(owner, f.getName(), type);
            return load;
        }
        if (receiver == null) {
            receiver = scope == null ? thisRef(at) : coerce(expression(scope), Type.getObjectType(owner));
        }
        if (ctx.isLambda && owner.equals(cls.name) && ctx.outermost().name.equals("<init>") && isFinalField(owner, f.getName())) {
            throw unsupported(at, "a final field in a lambda in a constructor, which may not have set it yet");
        }
        Type written = writtenType(owner, f.getName(), type);
        Ir.FieldLoad load = new Ir.FieldLoad(owner, f.getName(), written, receiver);
        load.mayBeConstant = at instanceof NameExpr && mayBeConstant(owner, f.getName(), type);
        return written.equals(type) ? load : new Ir.Cast(load, type);
    }

    /**
     * The type that a field has where it is declared. For one that a class inherits with type arguments, as from
     * {@code Box<String>}, the solver has the type argument in the place of the type variable.
     */
    private Type writtenType(String owner, String name, Type solved) {
        if (!isReference(solved)) {
            return solved;
        }
        Class<?> type = hierarchy.load(owner);
        if (type != null) {
            for (java.lang.reflect.Field f : type.getDeclaredFields()) {
                if (f.getName().equals(name)) {
                    return Type.getType(f.getType());
                }
            }
        }
        return solved;
    }

    /** Whether the expression before the dot names a type. */
    private boolean isType(Expression scope) {
        if (scope instanceof NameExpr) {
            String name = ((NameExpr) scope).getNameAsString();
            if (lookup(name) != null || variableInSight(name) != null) {
                return false;
            }
        } else if (!(scope instanceof FieldAccessExpr)) {
            return scope instanceof TypeExpr;
        }
        try {
            return !(((Resolvable<?>) scope).resolve() instanceof ResolvedValueDeclaration);
        } catch (RuntimeException | StackOverflowError e) {
            return true; // a type written with its package or outer type is not resolved
        }
    }

    /** Whether a final field is one whose value javac may know, but the backend does not. */
    private boolean mayBeConstant(String owner, String name, Type type) {
        if (!isPrimitive(type) && !isString(type)) {
            return false;
        }
        return withKnownConstants.contains(owner) ? undecidedConstants.contains(owner + "." + name) : isFinalField(owner, name);
    }

    /** Works out which final fields of the class are constants, and their values (JLS 4.12.4). In code they are not read, their value is used. */
    private void findConstants(NodeList<BodyDeclaration<?>> members) {
        Map<VariableDeclarator, Boolean> open = new LinkedHashMap<>();
        for (BodyDeclaration<?> member : members) {
            if (member instanceof FieldDeclaration && ((FieldDeclaration) member).isFinal()) {
                for (VariableDeclarator v : ((FieldDeclaration) member).getVariables()) {
                    Type type = resolve(v.getType());
                    if ((isPrimitive(type) || isString(type)) && v.getInitializer().filter(IrBuilder::hasConstantForm).isPresent()) {
                        open.put(v, ((FieldDeclaration) member).isStatic());
                        undecidedConstants.add(cls.name + "." + v.getNameAsString());
                    }
                }
            }
        }
        withKnownConstants.add(cls.name);
        for (int before = -1; before != open.size(); ) { // one can be made of another that stands further down
            before = open.size();
            open.entrySet().removeIf(e -> isDecided(e.getKey(), e.getValue()));
        }
    }

    /** Whether it is clear what the field is. If it is a constant, its value is kept. */
    private boolean isDecided(VariableDeclarator v, boolean isStatic) {
        Ir.MethodDef code = new Ir.MethodDef();
        code.name = isStatic ? "<clinit>" : "<init>";
        code.descriptor = "()V";
        MethodContext saved = enter(code, isStatic, false);
        String key = cls.name + "." + v.getNameAsString();
        try {
            Ir.Expr value = initializer(v.getInitializer().get(), resolve(v.getType()));
            Ir.Const constant = Constants.of(value);
            if (constant == null && Constants.isPossible(value)) {
                return false;
            }
            if (constant != null) {
                fieldConstants.put(key, constant);
            }
        } catch (UnsupportedConstructException e) {
            return false; // it is thrown again when the code of the class is built
        } finally {
            ctx = saved;
        }
        undecidedConstants.remove(key);
        return true;
    }


    /**
     * Reads the ConstantValue attributes of an external class so that its compile-time constants
     * are known to {@link #fieldConstants} and {@link #mayBeConstant} no longer has to guess.
     */
    private void resolveExternalConstants(String owner) {
        if (withKnownConstants.contains(owner)) {
            return;
        }
        Class<?> c = hierarchy.load(owner);
        if (c == null || ClassHierarchy.isStub(c)) {
            return;
        }
        try (InputStream is = c.getResourceAsStream("/" + owner + ".class")) {
            if (is == null) {return;}
            byte[] bytes = is.readAllBytes();
            patchClassFileVersion(bytes);
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                    if (value != null) {
                        fieldConstants.put(owner + "." + name, new Ir.Const(value, Type.getType(descriptor)));
                    }
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            withKnownConstants.add(owner);
        } catch (IOException | IllegalArgumentException e) {
            // cannot read; fall back to existing behavior
        }
    }

    private static void patchClassFileVersion(byte[] bytes) {
        int version = (bytes[6] & 0xFF) << 8 | bytes[7] & 0xFF;
        if (version > Opcodes.V21) {
            bytes[6] = 0;
            bytes[7] = (byte) Opcodes.V21;
        }
    }


    /** Whether an expression has nothing in it that a constant cannot have (JLS 15.29). */
    private static boolean hasConstantForm(Expression e) {
        return e.stream().allMatch(n -> !(n instanceof Expression)
                                        || (n instanceof LiteralExpr && !(n instanceof NullLiteralExpr))
                                        || n instanceof NameExpr || n instanceof FieldAccessExpr || n instanceof TypeExpr || n instanceof EnclosedExpr
                                        || n instanceof BinaryExpr || n instanceof ConditionalExpr || n instanceof CastExpr
                                        || (n instanceof UnaryExpr && !isStep(((UnaryExpr) n).getOperator())));
    }

    private static boolean isStep(UnaryExpr.Operator op) {
        return op == UnaryExpr.Operator.PREFIX_INCREMENT || op == UnaryExpr.Operator.PREFIX_DECREMENT
               || op == UnaryExpr.Operator.POSTFIX_INCREMENT || op == UnaryExpr.Operator.POSTFIX_DECREMENT;
    }

    /** @param scope what the field is read from, or null for the object that the code runs for */
    private void accessibleField(ResolvedFieldDeclaration f, Expression scope) {
        String owner = ownerOf(f);
        if (scope == null && f.accessSpecifier() == AccessSpecifier.PROTECTED && hierarchy.isSubtype(cls.name, owner) && isNest) {
            return;
        }
        accessible(f.accessSpecifier(), f.declaringType(), f.getName());
        if (isNest && f.accessSpecifier() == AccessSpecifier.PRIVATE) {
            Type from = scope == null ? thisType : staticType(scope, null);
            if (scope != null && (from == null || !from.getInternalName().equals(owner))) {
                throw unsupported(scope, f.getName() + " is private in " + owner);
            }
        }
    }

    private Ir.Expr fieldAccess(FieldAccessExpr f) {
        declaredByNow(f.getScope());
        if (mayHide(f)) {
            Ir.Expr object = expression(f.getScope());
            java.lang.reflect.Field own = fieldOfAnonymous(object, f.getNameAsString());
            if (own != null) {
                return new Ir.FieldLoad(object.type.getInternalName(), own.getName(), Type.getType(own.getType()), object);
            }
            hidesNone(object, f);
        }
        ResolvedValueDeclaration d = null;
        try {
            d = f.resolve();
        } catch (RuntimeException | StackOverflowError e) {
            // an array length, or a field the solver does not find
        }
        if (d != null && (d.isField() || d.isEnumConstant())) {
            Expression scope = f.getScope();
            if ((scope instanceof ThisExpr && ((ThisExpr) scope).getTypeName().isEmpty()) || scope instanceof SuperExpr) {
                if (isNest && d.isField()) {
                    ofThisOrSuper(d.asField(), scope instanceof SuperExpr, f);
                }
                scope = null;
            }
            try {
                return known(narrow(field(d, scope, f), f), f, d.isField() && isVariable(d.getType()));
            } catch (UnsupportedConstructException e) {
                if (!(f.getScope() instanceof NameExpr) || classNamedInMethod(((NameExpr) f.getScope()).getNameAsString()) == null) {
                    throw e;
                }
            }
        }
        if (f.getScope() instanceof NameExpr) {
            ClassContext local = classNamedInMethod(((NameExpr) f.getScope()).getNameAsString());
            if (local != null && local.stub != null) {
                java.lang.reflect.Field field = fieldOf(local.stub, f.getNameAsString());
                if (field != null) {
                    if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        throw unsupported(f, "non-static field " + field.getName() + " cannot be referenced from a static context");
                    }
                    String owner = Type.getInternalName(field.getDeclaringClass());
                    Type type = Type.getType(field.getType());
                    accessible(Type.getObjectType(owner));
                    Ir.Const constant = fieldConstants.get(owner + "." + field.getName());
                    if (constant != null) {
                        return new Ir.Const(constant.value, constant.type);
                    }
                    Ir.FieldLoad load = new Ir.FieldLoad(owner, field.getName(), type, null);
                    load.mayBeConstant = mayBeConstant(owner, field.getName(), type);
                    return load;
                }
            }
        }
        Ir.Expr scope = expression(f.getScope());
        if (scope.type.getSort() == Type.ARRAY && f.getNameAsString().equals("length")) {
            return new Ir.ArrayLength(scope);
        }
        java.lang.reflect.Field own = fieldOfAnonymous(scope, f.getNameAsString());
        if (own != null) {
            return new Ir.FieldLoad(scope.type.getInternalName(), own.getName(), Type.getType(own.getType()), scope);
        }
        throw unsupported(f, "cannot resolve " + f);
    }

    /** Refuses a field that this class does not have under the name, but one further out or up. */
    private void ofThisOrSuper(ResolvedFieldDeclaration f, boolean isSuper, Node at) {
        java.lang.reflect.Field field = fieldOf(isSuper ? hierarchy.load(cls.superName) : current.stub, f.getName());
        if (field == null || !Type.getInternalName(field.getDeclaringClass()).equals(ownerOf(f))) {
            throw unsupported(at, "field of another class");
        }
    }

    /**
     * Whether an anonymous class of the method has a field of the name, and the object may be one of it. The solver only
     * knows what the class extends, and finds the field that this one hides.
     */
    private boolean mayHide(FieldAccessExpr f) {
        Expression scope = unwrap(f.getScope());
        if (scope instanceof ObjectCreationExpr) {
            Optional<FieldDeclaration> own = ((ObjectCreationExpr) scope).getAnonymousClassBody().stream().flatMap(NodeList::stream)
                    .filter(BodyDeclaration::isFieldDeclaration).map(BodyDeclaration::asFieldDeclaration)
                    .filter(d -> d.getVariables().stream().anyMatch(v -> v.getNameAsString().equals(f.getNameAsString()))).findFirst();
            if (own.isPresent() && own.get().isStatic()) {
                throw unsupported(f, "static field of an anonymous class");
            }
            return own.isPresent();
        }
        if (classesInMethods.values().stream().noneMatch(c -> declaresInAnonymous(c, f.getNameAsString()))) {
            return false;
        }
        if (scope instanceof NameExpr && lookup(((NameExpr) scope).getNameAsString()) != null) {
            return true;
        }
        if (canBeAnonymous(scope)) {
            throw unsupported(f, "field that an anonymous class may hide");
        }
        return false;
    }

    /** Whether the type of an expression that is no local variable can be an anonymous class, which only type arguments bring about. */
    private static boolean canBeAnonymous(Expression e) {
        if (e instanceof ThisExpr || e instanceof SuperExpr || e instanceof CastExpr) {
            return false;
        }
        try {
            if (e instanceof MethodCallExpr) {
                return mentionsTypeVariable(((MethodCallExpr) e).resolve().getReturnType());
            }
            if (e instanceof NameExpr || e instanceof FieldAccessExpr) {
                ResolvedValueDeclaration d = e instanceof NameExpr ? variableOf((NameExpr) e) : ((FieldAccessExpr) e).resolve();
                return !d.isField() || mentionsTypeVariable(d.getType());
            }
        } catch (RuntimeException | StackOverflowError unresolved) {
            // it may be the name of a class, or what an anonymous class has
            return !(e instanceof NameExpr);
        }
        return true;
    }

    private static boolean declaresInAnonymous(ClassContext c, String field) {
        return c != null && c.name == null && c.stub != null && Arrays.stream(c.stub.getDeclaredFields()).anyMatch(f -> f.getName().equals(field));
    }

    private void hidesNone(Ir.Expr object, FieldAccessExpr f) {
        if (object.type.getSort() == Type.OBJECT && declaresInAnonymous(classesInMethods.get(object.type.getInternalName()), f.getNameAsString())) {
            throw unsupported(f, "field of an anonymous class");
        }
    }

    /** A field that an anonymous class declares itself, as in {@code var c = new Object() { int count; }}, which the solver does not know of. */
    private java.lang.reflect.Field fieldOfAnonymous(Ir.Expr object, String name) {
        ClassContext c = object.type.getSort() == Type.OBJECT ? classesInMethods.get(object.type.getInternalName()) : null;
        if (c == null || c.name != null || c.stub == null) {
            return null;
        }
        for (java.lang.reflect.Field f : c.stub.getDeclaredFields()) {
            if (f.getName().equals(name) && !java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getGenericType() == f.getType()) {
                return f;
            }
        }
        return null;
    }

    private Ir.Expr classLiteral(ClassExpr c) {
        notAVariable(c.getType());
        Type t = c.getType().isVoidType() ? Type.VOID_TYPE : resolve(c.getType());
        if (isReference(t)) {
            return new Ir.Const(t, Type.getObjectType("java/lang/Class"));
        }
        String holder = t.getSort() == Type.VOID ? "java/lang/Void" : wrapper(t).getInternalName();
        return new Ir.FieldLoad(holder, "TYPE", Type.getObjectType("java/lang/Class"), null);
    }

    /** Refuses a type variable where Java wants a class. */
    private static void notAVariable(com.github.javaparser.ast.type.Type t) {
        ResolvedType resolved = t.isClassOrInterfaceType() ? resolvedOrNull(t) : null;
        if (resolved != null && resolved.isTypeVariable()) {
            throw unsupported(t, "a type variable in the place of a class");
        }
    }

    private Ir.Expr arrayCreation(ArrayCreationExpr a) {
        notAVariable(a.getElementType());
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
            // Not a conversion Java makes by itself, unless javac knows the type better than it is known here.
            throw new UnsupportedConstructException("conversion", source.getClassName() + " to " + target.getClassName());
        }
        if (isNull(e)) {
            return new Ir.Const(null, target).at(e.line);
        }
        if (isAssignable(source, target)) {
            return e;
        }
        return new Ir.Cast(e, target).at(e.line);
    }

    /**
     * Converts a value to the type of the variable, parameter or result it is assigned to, if Java does that
     * by itself (JLS 5.2). {@link #coerce} does more, for conversions that the builder puts in.
     */
    private Ir.Expr assigned(Ir.Expr e, Type target) {
        Type source = e.type;
        if (isReference(target) && source.getSort() != Type.VOID && !isNull(e)) {
            boolean allowed;
            if (isPrimitive(source)) {
                Type inside = unboxed(target);
                allowed = inside != null ? inside.equals(source) || fitsAsConstant(e, inside) : isAssignable(wrapper(source), target);
            } else {
                allowed = isAssignable(source, target);
            }
            if (!allowed) {
                throw new UnsupportedConstructException("conversion", source.getClassName() + " to " + target.getClassName());
            }
        }
        return coerce(e, target);
    }

    /**
     * Refuses a value whose type arguments are not those of the variable it is assigned to, as a
     * {@code List<String>} for a {@code List<Integer>}. The JVM would not notice: erased, both are a List.
     *
     * @param variable the type of the variable, parameter or result; null if it is not known
     */
    private void sameTypeArguments(ResolvedType variable, Expression value) {
        if (hasOwnVariables) {
            keepsOwnVariables(variable, value);
        }
        if (variable == null || !variable.isReferenceType()) {
            return;
        }
        boolean fits;
        try {
            fits = fits(variable.asReferenceType(), value);
        } catch (UnsupportedConstructException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError unknown) {
            return; // nothing to compare
        }
        if (!fits) {
            throw unsupported(value, "type arguments that are not those of " + variable.describe());
        }
    }

    private void sameTypeArguments(com.github.javaparser.ast.type.Type variable, Expression value) {
        if (hasOwnVariables ? !variable.isPrimitiveType() && !variable.isVarType()
                            : variable instanceof ClassOrInterfaceType && ((ClassOrInterfaceType) variable).getTypeArguments().isPresent()) {
            sameTypeArguments(resolvedOrNull(variable), value);
        }
    }

    /**
     * Refuses a value for a variable whose type mentions a type variable of the program, unless it plainly is of that
     * type: within {@code class Box<T>} nothing but a T is a T, although the JVM takes any object for one. And the other
     * way round, a {@code List<T>} is no {@code List<String>}.
     */
    private void keepsOwnVariables(ResolvedType variable, Expression value) {
        value = unwrap(value);
        if (value instanceof ConditionalExpr) {
            keepsOwnVariables(variable, ((ConditionalExpr) value).getThenExpr());
            keepsOwnVariables(variable, ((ConditionalExpr) value).getElseExpr());
            return;
        }
        if (value instanceof SwitchExpr) {
            for (Expression result : switchResults.getOrDefault(value, List.of())) {
                keepsOwnVariables(variable, result);
            }
            return;
        }
        if (value instanceof NullLiteralExpr || value instanceof LambdaExpr) {
            return; // what a lambda returns is looked at by itself
        }
        boolean isWanted = variable != null && mentionsOwnVariable(variable);
        ResolvedType given = resolvedOrNull(value);
        boolean isGiven = given != null && mentionsOwnVariable(given);
        if (!isWanted && (!isGiven || (variable != null && variable.isReferenceType() && variable.asReferenceType().typeParametersValues().isEmpty()))) {
            return;
        }
        if (value instanceof ObjectCreationExpr && ((ObjectCreationExpr) value).getType().isUsingDiamondOperator()
            && ((ObjectCreationExpr) value).getArguments().isEmpty() && variable != null && variable.isReferenceType()) {
            return;
        }
        if (value instanceof ObjectCreationExpr && ((ObjectCreationExpr) value).getType().isUsingDiamondOperator() && variable != null && variable.isReferenceType()
            && resolvesTo(((ObjectCreationExpr) value), variable.asReferenceType())) {
            // the arguments are for the parameters of the class with the type arguments that the variable gives it
            keepOwnVariables(((ObjectCreationExpr) value).resolve(), variable.asReferenceType(), ((ObjectCreationExpr) value).getArguments());
            return;
        }
        if (variable == null || given == null || !isSameWithVariables(variable, given)) {
            throw unsupported(value, "for " + (variable == null ? "an unknown type" : variable.describe()));
        }
    }

    private static boolean resolvesTo(ObjectCreationExpr o, ResolvedReferenceType type) {
        try {
            return o.resolve().declaringType().getQualifiedName().equals(type.getQualifiedName())
                   && type.typeParametersValues().stream().noneMatch(ResolvedType::isWildcard);
        } catch (RuntimeException | StackOverflowError unknown) {
            return false;
        }
    }

    static boolean isSameWithVariables(ResolvedType wanted, ResolvedType given) {
        if (wanted.isTypeVariable()) {
            return given.isTypeVariable() && wanted.asTypeParameter().getName().equals(given.asTypeParameter().getName())
                   && wanted.asTypeParameter().getContainerQualifiedName().equals(given.asTypeParameter().getContainerQualifiedName());
        }
        if (wanted.isArray()) {
            return given.isArray() && isSameWithVariables(wanted.asArrayType().getComponentType(), given.asArrayType().getComponentType());
        }
        if (!wanted.isReferenceType() || !given.isReferenceType()) {
            return wanted.describe().equals(given.describe());
        }
        if (wanted.describe().equals(given.describe())) {
            return true;
        }
        ResolvedReferenceType seen = viewedAs(given.asReferenceType(), wanted.asReferenceType().getQualifiedName());
        List<ResolvedType> arguments = wanted.asReferenceType().typeParametersValues();
        if (!seen.getQualifiedName().equals(wanted.asReferenceType().getQualifiedName()) || seen.typeParametersValues().size() != arguments.size()) {
            return false;
        }
        for (int i = 0; i < arguments.size(); i++) {
            ResolvedType argument = arguments.get(i);
            boolean isAny = argument.isWildcard() && !argument.asWildcard().isBounded();
            if (!isAny && !isSameWithVariables(argument.isWildcard() ? argument.asWildcard().getBoundedType() : argument, seen.typeParametersValues().get(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean mentions(ResolvedType t, ResolvedTypeParameterDeclaration variable) {
        if (t.isTypeVariable()) {
            return t.asTypeParameter().getName().equals(variable.getName()) && t.asTypeParameter().declaredOnMethod() == variable.declaredOnMethod()
                   && t.asTypeParameter().getContainerQualifiedName().equals(variable.getContainerQualifiedName());
        }
        if (t.isArray()) {
            return mentions(t.asArrayType().getComponentType(), variable);
        }
        if (t.isWildcard()) {
            return t.asWildcard().isBounded() && mentions(t.asWildcard().getBoundedType(), variable);
        }
        return t.isReferenceType() && t.asReferenceType().typeParametersValues().stream().anyMatch(argument -> mentions(argument, variable));
    }

    /** Whether a type mentions a type variable that the program declares itself. */
    static boolean mentionsOwnVariable(ResolvedType t) {
        if (t.isTypeVariable()) {
            return t.asTypeParameter() instanceof JavaParserTypeParameter;
        }
        if (t.isArray()) {
            return mentionsOwnVariable(t.asArrayType().getComponentType());
        }
        if (t.isWildcard()) {
            return t.asWildcard().isBounded() && mentionsOwnVariable(t.asWildcard().getBoundedType());
        }
        return t.isReferenceType() && t.asReferenceType().typeParametersValues().stream().anyMatch(IrBuilder::mentionsOwnVariable);
    }

    /**
     * Refuses arguments that are not of the type a parameter has here, where that type mentions a type variable of the
     * program.
     *
     * @param receiver the type that the method or constructor is looked for in, or null if its arguments decide it
     */
    private void keepOwnVariables(ResolvedMethodLikeDeclaration target, ResolvedReferenceType receiver, NodeList<Expression> args) {
        for (int i = 0; i < args.size(); i++) {
            ResolvedType declared = target.getParam(Math.min(i, target.getNumberOfParams() - 1)).getType();
            ResolvedType seen = receiver == null ? null : receiver.useThisTypeParametersOnTheGivenType(declared);
            if (seen == null || target.getTypeParameters().stream().anyMatch(own -> mentions(seen, own))) {
                continue; // the argument says what it is
            }
            if (!mentionsOwnVariable(declared) && !mentionsOwnVariable(seen)) {
                if (!mentionsTypeVariable(seen)) {
                    keepsOwnVariables(seen, args.get(i));
                }
                continue;
            }
            if (target.hasVariadicParameter()) {
                throw unsupported(args.get(i), "for " + declared.describe());
            }
            if (mentionsOwnVariable(seen)) {
                keepsOwnVariables(seen, args.get(i));
                continue;
            }
            Expression value = unwrap(args.get(i));
            ResolvedType given = resolvedOrNull(value);
            boolean fits = value instanceof NullLiteralExpr || value instanceof LambdaExpr
                           || (given != null && !given.isNull() && !given.isVoid() && isAssignable(isPrimitive(erase(given)) ? wrapper(erase(given)) : erase(given), erase(seen))
                               && (!seen.isReferenceType() || !given.isReferenceType() || typeArguments().haveSame(seen, given)));
            if (!fits) {
                throw unsupported(value, "for " + seen.describe());
            }
        }
    }

    /** The class as the one being built sees it, with type arguments, for a method called without a receiver. */
    private ResolvedReferenceType ofThis(ResolvedReferenceTypeDeclaration declaring) {
        for (ClassContext c = current; c != null; c = c.outer) {
            for (ResolvedReferenceType ancestor : c.ancestors) {
                if (ancestor.getQualifiedName().equals(declaring.getQualifiedName())) {
                    return ancestor;
                }
            }
        }
        return (ResolvedReferenceType) ReferenceTypeImpl.undeterminedParameters(declaring);
    }

    private static ResolvedType resolvedOrNull(Node typeOrExpression) {
        try {
            return typeOrExpression instanceof Expression ? ((Expression) typeOrExpression).calculateResolvedType()
                                                          : ((com.github.javaparser.ast.type.Type) typeOrExpression).resolve();
        } catch (RuntimeException | StackOverflowError unknown) {
            return null;
        }
    }

    /** Whether a value has the type arguments that are wanted. True where it cannot be told. */
    private boolean fits(ResolvedReferenceType target, Expression value) {
        value = unwrap(value);
        if (target.typeParametersValues().isEmpty() || value instanceof NullLiteralExpr) {
            return true;
        }
        if (value instanceof ConditionalExpr) {
            return fits(target, ((ConditionalExpr) value).getThenExpr()) && fits(target, ((ConditionalExpr) value).getElseExpr());
        }
        if (value instanceof SwitchExpr) {
            for (Expression result : switchResults.getOrDefault(value, List.of())) {
                if (!fits(target, result)) {
                    return false;
                }
            }
            return true;
        }
        if (value instanceof ObjectCreationExpr && ((ObjectCreationExpr) value).getType().isUsingDiamondOperator()) {
            return takesArguments(target, (ObjectCreationExpr) value);
        }
        if (isExact(value)) {
            return typeArguments().haveSame(target, value.calculateResolvedType());
        }
        Executable called = value instanceof MethodCallExpr ? calledMethods.get(value) : null;
        if (called == null) {
            return true;
        }
        MethodCallExpr c = (MethodCallExpr) value;
        if (!resultFits(c, called, target) || !functionsFit(c, called, target)) {
            return false;
        }
        // What the others do not tell, as in stream.collect(toList()), the solver may know. It looks at the target too, as
        // for a List<Object> made that way out of strings, and leaves it out where it does not fit the arguments.
        ResolvedType solved = passed(c).contains(null) ? resolvedOrNull(c) : null;
        return solved == null || mentionsTypeVariable(solved) || typeArguments().haveSame(target, solved);
    }

    /**
     * Whether the functions passed to a call take what they get if the call is to have the type:
     * {@code comparing(String::length)} is no {@code Comparator<Integer>}. Looks at references to a method of the first
     * value, and at the declared type of the first parameter of a lambda.
     */
    private boolean functionsFit(MethodCallExpr c, Executable m, ResolvedReferenceType target) {
        for (int i = 0; m instanceof Method && !m.isVarArgs() && i < c.getArguments().size() && i < m.getParameterCount(); i++) {
            Expression function = unwrap(c.getArgument(i));
            com.github.javaparser.ast.type.Type takes = null;
            if (function instanceof MethodReferenceExpr && ((MethodReferenceExpr) function).getScope() instanceof TypeExpr) {
                takes = ((TypeExpr) ((MethodReferenceExpr) function).getScope()).getType();
            } else if (function instanceof LambdaExpr && !((LambdaExpr) function).getParameters().isEmpty()) {
                takes = ((LambdaExpr) function).getParameter(0).getType();
            }
            if (!(takes instanceof ClassOrInterfaceType) || isVar(takes)) {
                continue;
            }
            ResolvedType gets = typeArguments().firstParameterOf(m.getGenericParameterTypes()[i], (Method) m, target);
            Type type = resolve(takes);
            if (gets == null || (function instanceof MethodReferenceExpr
                                 && !isOnlyAMethodOfTheValue(type, ((MethodReferenceExpr) function).getIdentifier()))) {
                continue;
            }
            if (function instanceof LambdaExpr ? !type.equals(JvmTypes.erase(gets)) : !isAssignable(JvmTypes.erase(gets), type)) {
                return false;
            }
        }
        return true;
    }

    private boolean isOnlyAMethodOfTheValue(Type type, String name) {
        Class<?> owner = type.getSort() == Type.OBJECT ? hierarchy.load(type.getInternalName()) : null;
        return owner != null && !"new".equals(name)
               && Arrays.stream(owner.getMethods()).filter(m -> m.getName().equals(name)).noneMatch(m -> java.lang.reflect.Modifier.isStatic(m.getModifiers()));
    }

    /** Whether a call can return the type, for the receiver and the arguments it has; or, for null, whether it can be made. */
    private boolean resultFits(MethodCallExpr c, Executable m, ResolvedType target) {
        return typeArgumentsOfReceiver(c, m).fit(m, passed(c), target);
    }

    private TypeArguments typeArgumentsOfReceiver(MethodCallExpr c, Executable m) {
        TypeArguments arguments = typeArguments();
        if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) && c.getScope().isPresent()) {
            arguments.ofClass(m.getDeclaringClass(), c.getScope().get().calculateResolvedType());
        }
        return arguments;
    }

    /** The types of the arguments of a call; null for one that is not known for sure. */
    private List<ResolvedType> passed(MethodCallExpr c) {
        List<ResolvedType> passed = new ArrayList<>();
        for (Expression a : c.getArguments()) {
            passed.add(isExact(a) && !(unwrap(a) instanceof NullLiteralExpr) ? a.calculateResolvedType() : null);
        }
        return passed;
    }

    /** Whether the elements of the result of a call can be of the type. True where it cannot be told. */
    private boolean elementsFit(Expression iterable, com.github.javaparser.ast.type.Type element) {
        Expression value = unwrap(iterable);
        Executable called = value instanceof MethodCallExpr ? calledMethods.get(value) : null;
        try {
            if (!(called instanceof Method)) {
                return true;
            }
            List<ResolvedType> passed = passed((MethodCallExpr) value);
            if (!typeArgumentsOfReceiver((MethodCallExpr) value, called).fitElements((Method) called, passed, element.resolve())) {
                return false;
            }
            boolean isSettled = !passed.contains(null) && ((Method) called).getGenericReturnType() instanceof java.lang.reflect.ParameterizedType;
            Type solved = isSettled || mentionsTypeVariable(value.calculateResolvedType()) ? null : elementType(iterable);
            return solved == null || isAssignable(solved, resolve(element));
        } catch (RuntimeException | StackOverflowError unknown) {
            return true;
        }
    }

    private TypeArguments typeArguments() {
        return new TypeArguments(JvmTypes::erase, this::isAssignable);
    }

    /**
     * Refuses a call whose arguments have other type arguments than the parameters: {@code orders.addAll(names)}.
     *
     * @param solved the method as the solver has it, or null
     */
    private void sameTypeArguments(MethodCallExpr c, Executable m, ResolvedMethodDeclaration solved) {
        if (m == null) {
            return;
        }
        calledMethods.put(c, m);
        takesOnlyNull(c, m);
        if (Arrays.stream(m.getGenericParameterTypes()).noneMatch(java.lang.reflect.ParameterizedType.class::isInstance)) {
            return;
        }
        try {
            if (!resultFits(c, m, null)) {
                throw unsupported(c, "type arguments of the arguments for " + m.getName());
            }
            if (takesWider(m)) {
                // max(List.of(3, 5), byName): the types that the solver infers are the ones to compare
                List<ResolvedType> inferred = c.getArguments().stream().map(a -> unwrap(a) instanceof NullLiteralExpr ? null : resolvedOrNull(a)).toList();
                if (!typeArgumentsOfReceiver(c, m).fit(m, inferred, null)) {
                    throw unsupported(c, "type arguments of the arguments for " + m.getName());
                }
            }
            for (int i = 0; solved != null && !solved.hasVariadicParameter() && i < c.getArguments().size(); i++) {
                if (unwrap(c.getArgument(i)) instanceof MethodCallExpr) {
                    sameTypeArguments(parameterType(solved, i, solved.isStatic() ? null : c.getScope().orElse(null)), c.getArgument(i));
                }
            }
        } catch (UnsupportedConstructException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError unknown) {
            // nothing to compare
        }
    }

    /** Whether a parameter is like the {@code Comparator<? super T>} of a method {@code <T>}, so that arguments have to agree with each other. */
    private static boolean takesWider(Executable m) {
        List<TypeVariable<?>> own = Arrays.asList(m.getTypeParameters());
        for (java.lang.reflect.Type parameter : m.getGenericParameterTypes()) {
            for (java.lang.reflect.Type argument : parameter instanceof ParameterizedType ? ((ParameterizedType) parameter).getActualTypeArguments()
                                                                                          : new java.lang.reflect.Type[0]) {
                if (argument instanceof WildcardType && Arrays.stream(((WildcardType) argument).getLowerBounds()).anyMatch(own::contains)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Refuses to give a value to a list of something: nothing but null can be added to a {@code List<?>}, nor to a
     * {@code List<? extends Number>}.
     */
    private void takesOnlyNull(MethodCallExpr c, Executable m) {
        ResolvedType receiver = java.lang.reflect.Modifier.isStatic(m.getModifiers()) || c.getScope().isEmpty() ? null : resolvedOrNull(c.getScope().get());
        if (receiver == null || !receiver.isReferenceType() || receiver.asReferenceType().typeParametersValues().stream().noneMatch(ResolvedType::isWildcard)) {
            return;
        }
        List<ResolvedType> arguments = viewedAs(receiver.asReferenceType(), String.valueOf(m.getDeclaringClass().getCanonicalName())).typeParametersValues();
        List<TypeVariable<?>> variables = Arrays.asList(m.getDeclaringClass().getTypeParameters());
        java.lang.reflect.Type[] parameters = m.getGenericParameterTypes();
        for (int i = 0; i < c.getArguments().size() && i < parameters.length; i++) {
            int index = variables.indexOf(parameters[i]);
            ResolvedType argument = index < 0 || index >= arguments.size() ? null : arguments.get(index);
            if (argument != null && argument.isWildcard() && !(unwrap(c.getArgument(i)) instanceof NullLiteralExpr)
                && !(argument.asWildcard().isBounded() && argument.asWildcard().isSuper())) {
                throw unsupported(c, "a value for " + argument.describe());
            }
        }
    }

    /** Whether the arguments of {@code new Box<>(..)} fit the type arguments that the variable gives it. True where it cannot be told. */
    private boolean takesArguments(ResolvedReferenceType target, ObjectCreationExpr o) {
        ResolvedConstructorDeclaration constructor = o.resolve();
        if (constructor.hasVariadicParameter()) {
            return true;
        }
        // What each type variable of the class is, for the class to be the type of the variable: for a
        // List<String> the E of ArrayList is a String, because ArrayList<E> is a List<E>.
        Map<String, ResolvedType> given = new HashMap<>();
        List<ResolvedType> wanted = target.typeParametersValues();
        List<ResolvedType> own = viewedAs((ResolvedReferenceType) ReferenceTypeImpl.undeterminedParameters(constructor.declaringType()),
                                          target.getQualifiedName()).typeParametersValues();
        for (int i = 0; i < own.size() && i < wanted.size(); i++) {
            ResolvedType argument = withoutWildcard(wanted.get(i));
            if (own.get(i).isTypeVariable() && !argument.isWildcard() && !mentionsTypeVariable(argument)) {
                given.put(own.get(i).asTypeParameter().getName(), argument);
            }
        }
        for (int i = 0; i < o.getArguments().size(); i++) {
            Expression a = unwrap(o.getArgument(i));
            ResolvedType parameter = constructor.getParam(i).getType();
            if (a instanceof LambdaExpr || a instanceof MethodReferenceExpr || a instanceof NullLiteralExpr) {
                continue;
            }
            if (parameter.isTypeVariable()) {
                ResolvedType type = given.get(parameter.asTypeParameter().getName());
                Type value = type == null ? null : erase(a.calculateResolvedType());
                if (type != null && !isAssignable(isPrimitive(value) ? wrapper(value) : value, erase(type))) {
                    return false;
                }
            } else if (parameter.isReferenceType() && isExact(a)) {
                ResolvedReferenceType value = viewedAs(a.calculateResolvedType().asReferenceType(), parameter.asReferenceType().getQualifiedName());
                List<ResolvedType> inParameter = parameter.asReferenceType().typeParametersValues();
                List<ResolvedType> inValue = value.typeParametersValues();
                for (int k = 0; k < inParameter.size() && k < inValue.size(); k++) {
                    ResolvedType variable = withoutWildcard(inParameter.get(k));
                    ResolvedType type = variable.isTypeVariable() ? given.get(variable.asTypeParameter().getName()) : null;
                    if (type == null || mentionsTypeVariable(inValue.get(k)) || inValue.get(k).isWildcard()) {
                        continue;
                    }
                    Type from = erase(inValue.get(k));
                    Type to = erase(type);
                    ResolvedType written = inParameter.get(k);
                    if (!(written.isWildcard() ? written.asWildcard().isExtends() ? isAssignable(from, to) : isAssignable(to, from) : from.equals(to))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Whether a value of one reference type can turn out to be of another (JLS 5.1.6.1). True where it cannot be told. */
    private boolean castable(Type from, Type to) {
        if (isAssignable(from, to) || isAssignable(to, from)) {
            return true;
        }
        if (from.getSort() == Type.ARRAY && to.getSort() == Type.ARRAY) {
            Type fe = Type.getType(from.getDescriptor().substring(1));
            Type te = Type.getType(to.getDescriptor().substring(1));
            return isReference(fe) && isReference(te) && castable(fe, te);
        }
        if (from.getSort() == Type.ARRAY || to.getSort() == Type.ARRAY) {
            return false;
        }
        Class<?> a = hierarchy.load(from.getInternalName());
        Class<?> b = hierarchy.load(to.getInternalName());
        if (a == null || b == null) {
            return true;
        }
        if (a.isInterface() || b.isInterface()) {
            return !java.lang.reflect.Modifier.isFinal(a.getModifiers()) && !java.lang.reflect.Modifier.isFinal(b.getModifiers());
        }
        return false;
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
    static boolean widens(Type from, Type to) {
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
        Ir.Const constant = Constants.of(e);
        if (constant == null || !(constant.value instanceof Integer) || constant.type.getSort() == Type.BOOLEAN) {
            return false;
        }
        int v = (Integer) constant.value;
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
            if (!castable(source, target) || unionValues.contains(e)) {
                throw new UnsupportedConstructException("cast", source.getClassName() + " to " + target.getClassName());
            }
            return isAssignable(source, target) ? retype(e, target) : new Ir.Cast(e, target).at(e.line);
        }
        if (isReference(source) && isPrimitive(target) && unboxed(source) == null && !isNull(e)) {
            // (int) value: an Object must be an Integer, but a Character would first be unboxed, then widened
            if (isVague(e)) {
                throw new UnsupportedConstructException("conversion", "a value of unknown type to " + target.getClassName());
            }
            if (!castable(source, wrapper(target))) {
                throw new UnsupportedConstructException("cast", source.getClassName() + " to " + target.getClassName());
            }
            return unbox(new Ir.Cast(e, wrapper(target)).at(e.line));
        }
        if (isPrimitive(source) && isReference(target)) {
            // (Object) 5 is an Integer, but from here on nobody may know (JLS 5.5): it is no longer a number.
            if (!isAssignable(wrapper(source), target)) {
                throw new UnsupportedConstructException("cast", source.getClassName() + " to " + target.getClassName());
            }
            return retype(box(e), target);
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

    /** The place of a field that an anonymous class declares itself. */
    private Place ownField(Ir.Expr object, FieldAccessExpr target, boolean reused, RuntimeException unresolved) {
        java.lang.reflect.Field own = fieldOfAnonymous(object, target.getNameAsString());
        if (own == null || java.lang.reflect.Modifier.isFinal(own.getModifiers())) {
            throw unresolved == null ? unsupported(target, "assignment to a final field") : unresolved(target, unresolved);
        }
        Type type = Type.getType(own.getType());
        List<Ir.Stmt> setup = new ArrayList<>();
        Ir.Expr kept = keep(object, reused, setup);
        Place p = new Place(type) {
            @Override Ir.Expr load() { return new Ir.FieldLoad(object.type.getInternalName(), own.getName(), type, kept); }
            @Override Ir.Expr store(Ir.Expr value) { return new Ir.FieldStore(object.type.getInternalName(), own.getName(), type, kept, value); }
        };
        p.setup.addAll(setup);
        return p;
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
            if (local == null && variableInSight(((NameExpr) target).getNameAsString()) != null) {
                throw unsupported(target, "assignment to a variable of the method around the class");
            }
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
                if (target instanceof FieldAccessExpr && mayHide((FieldAccessExpr) target)) {
                    Ir.Expr object = expression(((FieldAccessExpr) target).getScope());
                    if (fieldOfAnonymous(object, ((FieldAccessExpr) target).getNameAsString()) != null) {
                        return ownField(object, (FieldAccessExpr) target, reused, null);
                    }
                    hidesNone(object, (FieldAccessExpr) target);
                }
                d = target instanceof NameExpr ? variableOf((NameExpr) target) : ((FieldAccessExpr) target).resolve();
            } catch (UnsupportedConstructException e) {
                throw e;
            } catch (RuntimeException e) {
                Place inherited = isNest && target instanceof NameExpr ? inheritedField(((NameExpr) target).getNameAsString(), target, true) : null;
                if (inherited != null) {
                    return inherited;
                }
                if (!isNest || !(target instanceof FieldAccessExpr)) {
                    throw unresolved(target, e);
                }
                return ownField(expression(((FieldAccessExpr) target).getScope()), (FieldAccessExpr) target, reused, e);
            }
            if (!d.isField()) {
                throw unsupported(target, "cannot assign to " + target);
            }
            ResolvedFieldDeclaration f = d.asField();
            Type type = erase(f.getType());
            String owner = ownerOf(f);
            String name = f.getName();
            Expression scope = target instanceof FieldAccessExpr ? ((FieldAccessExpr) target).getScope() : null;
            if ((scope instanceof ThisExpr && ((ThisExpr) scope).getTypeName().isEmpty()) || scope instanceof SuperExpr) {
                if (isNest) {
                    ofThisOrSuper(f, scope instanceof SuperExpr, target);
                }
                scope = null;
            }
            declaredByNow(scope);
            accessibleField(f, scope);
            accessible(Type.getObjectType(owner));
            Ir.Expr named = target instanceof NameExpr ? receiverOf(f, target) : null;
            boolean isOwn = !f.isStatic() && scope == null && ctx.name.equals("<init>") && owner.equals(cls.name);
            if (!isOwn && isFinalField(owner, name)) {
                throw unsupported(target, "assignment to a final field");
            }
            if (f.isStatic()) {
                return new Place(type) {
                    @Override Ir.Expr load() { return new Ir.FieldLoad(owner, name, type, null); }
                    @Override Ir.Expr store(Ir.Expr value) { return new Ir.FieldStore(owner, name, type, null, value); }
                };
            }
            Ir.Expr receiver = named != null ? named : scope == null ? thisRef(target) : coerce(expression(scope), Type.getObjectType(owner));
            List<Ir.Stmt> setup = new ArrayList<>();
            Ir.Expr kept = keep(receiver, reused, setup);
            Type written = writtenType(owner, name, type);
            Place p = new Place(type) {
                @Override Ir.Expr load() { return cast(new Ir.FieldLoad(owner, name, written, kept)); }
                @Override Ir.Expr store(Ir.Expr value) { return cast(new Ir.FieldStore(owner, name, written, kept, value)); }
                private Ir.Expr cast(Ir.Expr e) { return written.equals(type) ? e : new Ir.Cast(e, type); }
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
            Ir.Expr value = initializer(a.getValue(), p.type);
            if (unwrap(a.getTarget()) instanceof FieldAccessExpr && !isNull(value)) {
                fieldTakesOnlyNull((FieldAccessExpr) unwrap(a.getTarget()));
            }
            if (hasOwnVariables || isExact(a.getTarget())) {
                sameTypeArguments(resolvedOrNull(a.getTarget()), a.getValue());
            }
            return withSetup(p, p.store(value));
        }
        Place p = place(a.getTarget(), true);
        Ir.Expr value = expression(a.getValue());
        Ir.Expr result;
        if (a.getOperator() == AssignExpr.Operator.PLUS && isString(p.type)) {
            result = concat(p.load(), value);
        } else {
            result = arithmetic(operatorOf(a.getOperator()), p.load(), value, a);
            if (unboxed(p.type) != null && !unboxed(p.type).equals(result.type)) { // Java has no cast from an int to a Short
                throw unsupported(a, result.type.getClassName() + " assigned to " + p.type.getClassName());
            }
            result = backTo(result, p.type);
        }
        return withSetup(p, p.store(result));
    }

    /**
     * Refuses to give a value to a field such as {@code T content} of a {@code Crate<? extends Number>}. One of a
     * {@code Crate<? super Integer>} takes an Integer, but nothing that is merely an Object: that is left to javac.
     */
    private void fieldTakesOnlyNull(FieldAccessExpr target) {
        ResolvedType object = resolvedOrNull(target.getScope());
        if (object == null || !object.isReferenceType()
            || object.asReferenceType().typeParametersValues().stream().noneMatch(ResolvedType::isWildcard)) {
            return;
        }
        ResolvedType declared;
        try {
            declared = target.resolve().getType();
        } catch (RuntimeException | StackOverflowError e) {
            throw unsupported(target, "a value for a field of " + object.describe());
        }
        if (mentionsTypeVariable(declared)) {
            throw unsupported(target, "a value for a field of " + object.describe());
        }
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
        if (!isNull(left) && !isNull(right) && !castable(left.type, right.type)) {
            throw unsupported(at, "== between " + left.type.getClassName() + " and " + right.type.getClassName());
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
            // The count keeps a type of its own (JLS 15.19). The JVM takes an int and uses its low five or
            // six bits, which are those of a long count too.
            Ir.Expr count = r.type.getSort() == Type.LONG ? new Ir.Cast(r, Type.INT_TYPE).at(r.line) : coerce(r, Type.INT_TYPE);
            return new Ir.Binary(binaryOp(op), coerce(l, t), count, t);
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
        if ((isVague(a) && (isPrimitive(b.type) || unboxed(b.type) != null)) || (isVague(b) && (isPrimitive(a.type) || unboxed(a.type) != null))) {
            throw unsupported(c, "a number or a value of unknown type"); // two numbers would be made the same type
        }
        if ((unwrap(c.getThenExpr()) instanceof SwitchExpr || unwrap(c.getElseExpr()) instanceof SwitchExpr) && !a.type.equals(b.type)) {
            throw unsupported(c, "a switch expression or a value of another type");
        }
        Type type = conditionalType(a, b, c);
        if (isPrimitive(type) && (isGenericResult(c.getThenExpr()) || isGenericResult(c.getElseExpr()))) {
            type = typeWithGenericResult(a, b, c);
        }
        Ir.Expr result = new Ir.Conditional(condition, coerce(a, type), coerce(b, type), type);
        if (isReference(type) && !isNull(a) && !isNull(b) && !boxedType(a).equals(type) && !boxedType(b).equals(type)) {
            // A String or a Float: for javac this is all that the two have in common, here it is one type.
            unionValues.add(result);
            if (type.equals(OBJECT) || hierarchy.isInterface(type.getInternalName())) {
                vagueValues.add(result);
            }
        }
        return result;
    }

    private static Type boxedType(Ir.Expr e) {
        return isPrimitive(e.type) ? wrapper(e.type) : e.type;
    }

    /**
     * Whether an operand of a conditional is a call of a method like {@code <T> T max(..)}. Even if that
     * returns a number here, the conditional does not count as one of numbers (JLS 15.25).
     */
    private boolean isGenericResult(Expression e) {
        return isGenericResult(e, true);
    }

    /** As {@link #isGenericResult(Expression)}, but false if the solver does not know the method. */
    private boolean isSurelyGenericResult(Expression e) {
        return isGenericResult(e, false);
    }

    private boolean isGenericResult(Expression e, boolean ifUnknown) {
        e = unwrap(e);
        if (e instanceof ConditionalExpr) {
            return isGenericResult(((ConditionalExpr) e).getThenExpr(), ifUnknown) || isGenericResult(((ConditionalExpr) e).getElseExpr(), ifUnknown);
        }
        if (!(e instanceof MethodCallExpr)) {
            return false;
        }
        try {
            ResolvedType declared = ((MethodCallExpr) e).resolve().getReturnType();
            return declared.isTypeVariable() && declared.asTypeParameter().declaredOnMethod()
                   && (ifUnknown || unboxed(erase(declared)) == null); // <T extends Integer> T is a number
        } catch (RuntimeException | StackOverflowError unknown) {
            return ifUnknown;
        }
    }

    /**
     * The type of {@code c ? 0 : Collections.max(stock)}. Where the value is assigned, each operand is converted
     * to the variable by itself, so that nothing is unboxed on the way. Anywhere else the type of the whole counts.
     */
    private Type typeWithGenericResult(Ir.Expr a, Ir.Expr b, ConditionalExpr c) {
        Type whole = conditionalType(a, b, c);
        Node child = c;
        Node parent = c.getParentNode().orElse(null);
        while (parent instanceof EnclosedExpr) {
            child = parent;
            parent = parent.getParentNode().orElse(null);
        }
        if (parent instanceof BinaryExpr || parent instanceof UnaryExpr || parent instanceof CastExpr || parent instanceof ArrayAccessExpr
            || (parent instanceof ConditionalExpr && ((ConditionalExpr) parent).getCondition() == child)
            || (parent instanceof VariableDeclarator && isVar(((VariableDeclarator) parent).getType()))
            || (parent instanceof AssignExpr && ((AssignExpr) parent).getOperator() != AssignExpr.Operator.ASSIGN)
            || (parent instanceof MethodCallExpr && ((MethodCallExpr) parent).getScope().orElse(null) == child)) {
            return whole;
        }
        Type pa = isPrimitive(a.type) ? a.type : unboxed(a.type);
        Type pb = isPrimitive(b.type) ? b.type : unboxed(b.type);
        if (pa.equals(pb) && (parent instanceof ReturnStmt || parent instanceof VariableDeclarator || parent instanceof AssignExpr
                              || (parent instanceof MethodCallExpr && isOnlyMethodOfItsName((MethodCallExpr) parent)))) {
            return wrapper(pa);
        }
        throw unsupported(c, "a number or the result of a generic method");
    }

    /** Whether there is no other method a call could mean, so that the types of its arguments decide nothing. */
    private boolean isOnlyMethodOfItsName(MethodCallExpr c) {
        try {
            ResolvedMethodDeclaration m = c.resolve();
            Class<?> owner = hierarchy.load(internalName(m.declaringType()));
            // The class of the receiver may have more methods of that name than the one that declares this one.
            boolean sameClass = owner != null && (m.isStatic() || (c.getScope().isPresent() && Type.getType(owner).equals(staticType(c.getScope().get(), null))));
            return sameClass && !isGeneric(m) && !m.hasVariadicParameter()
                   && Stream.of(true, false).flatMap(statics -> Overloads.methods(owner, m.getName(), statics).stream())
                            .map(Type::getMethodDescriptor).distinct().count() == 1;
        } catch (RuntimeException | StackOverflowError unknown) {
            return false;
        }
    }

    /**
     * The type of a conditional with two different numeric types (JLS 15.25.2). It is not always the promoted
     * one: with a char and an int constant that is a char, the result is a char.
     */
    private Type numericConditionalType(Ir.Expr a, Type pa, Ir.Expr b, Type pb, ConditionalExpr at) {
        boolean smallA = rank(pa) < 3;
        boolean smallB = rank(pb) < 3;
        if (smallA && smallB && pa.getSort() != Type.CHAR && pb.getSort() != Type.CHAR) {
            return Type.SHORT_TYPE;
        }
        if (smallA && pb.equals(Type.INT_TYPE) && b.type.equals(Type.INT_TYPE)) {
            return numericWithConstant(pa, b, at);
        }
        if (smallB && pa.equals(Type.INT_TYPE) && a.type.equals(Type.INT_TYPE)) {
            return numericWithConstant(pb, a, at);
        }
        return JvmTypes.binaryPromotion(pa, pb);
    }

    private Type numericWithConstant(Type small, Ir.Expr number, ConditionalExpr at) {
        if (Constants.isPossible(number)) {
            throw unsupported(at, "a number that may be a constant");
        }
        return fitsAsConstant(number, small) ? small : Type.INT_TYPE;
    }

    /** The type of {@code c ? a : b} (JLS 15.25). */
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
                return pa.equals(pb) ? pa : numericConditionalType(a, pa, b, pb, at);
            }
        }
        Type ra = boxedType(a);
        Type rb = boxedType(b);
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
        if (unionValues.contains(operand)) {
            throw unsupported(i, "a value that is one of several types");
        }
        if (isPrimitive(operand.type)) {
            throw unsupported(i, "instanceof on " + operand.type.getClassName());
        }
        Ir.Local binding = null;
        Type type;
        if (i.getPattern().isPresent()) {
            PatternExpr pattern = i.getPattern().get();
            if (!(pattern instanceof TypePatternExpr) || !isJava(16)) {
                throw unsupported(pattern, "");
            }
            type = resolve(((TypePatternExpr) pattern).getType());
            binding = declare(((TypePatternExpr) pattern).getNameAsString(), type);
        } else {
            type = resolve(i.getType());
        }
        notAVariable(i.getType());
        if (i.getType().isClassOrInterfaceType() && i.getType().asClassOrInterfaceType().getTypeArguments().isPresent()) {
            throw unsupported(i, "type arguments");
        }
        if (!isReference(type) || !castable(operand.type, type)) {
            throw unsupported(i, operand.type.getClassName() + " instanceof " + type.getClassName());
        }
        return new Ir.InstanceOf(operand, type, binding);
    }

    /** Whether javac is asked for this version of Java or a later one. What came in later it rejects. */
    private static boolean isJava(int version) {
        String asked = JavaConfiguration.findJavaVersion();
        return Integer.parseInt(asked.startsWith("1.") ? asked.substring(2) : asked) >= version;
    }

    // ----------------------------------------------------------------------------------------- calls

    private List<Ir.Expr> arguments(ResolvedMethodLikeDeclaration target, String descriptor, NodeList<Expression> args, Expression scope) {
        if (hasOwnVariables && !(target instanceof ResolvedConstructorDeclaration)) {
            ResolvedType receiver = scope == null || scope instanceof ThisExpr || scope instanceof SuperExpr ? null : resolvedOrNull(scope);
            keepOwnVariables(target, receiver != null && receiver.isReferenceType()
                                     ? viewedAs(receiver.asReferenceType(), target.declaringType().getQualifiedName()) : ofThis(target.declaringType()), args);
        }
        Type[] params = Type.getArgumentTypes(descriptor);
        int fixed = target.hasVariadicParameter() ? target.getNumberOfParams() - 1 : target.getNumberOfParams();
        for (int i = 0; i < args.size() && i < fixed; i++) {
            Expression a = unwrap(args.get(i));
            if (a instanceof LambdaExpr || a instanceof MethodReferenceExpr) {
                int index = i;
                expectedTargets.put(a, () -> functionalTarget(parameterType(target, index, scope), a));
            }
        }
        List<Ir.Expr> values = new ArrayList<>();
        for (Expression a : args) {
            Ir.Expr value = expression(a);
            if (isGeneric(target)) {
                sameNumber(a, value);
            }
            values.add(value);
        }
        Class<?> declaring = hierarchy.load(internalName(target.declaringType()));
        String name = target instanceof ResolvedConstructorDeclaration ? "<init>" : target.getName();
        Node at = args.isEmpty() ? unit : args.get(0);
        decidable(declaring, name, values, at);
        Class<?> site = declaring;
        if (scope != null && declaring != null) {
            // the class of the receiver may have more methods of that name than the one that declares this one
            Type receiver = staticType(scope, null);
            if (receiver != null && receiver.getSort() == Type.OBJECT) {
                Class<?> c = hierarchy.load(receiver.getInternalName());
                decidable(c, name, values, at);
                if (c != null && declaring.isAssignableFrom(c)) {
                    site = c;
                }
            }
        }
        if (site != null) {
            agreed(site, name, params, args, values, at);
        }
        return arguments(params, target.hasVariadicParameter(), values);
    }

    private static boolean isGeneric(ResolvedMethodLikeDeclaration target) {
        for (int i = 0; i < target.getNumberOfParams(); i++) {
            if (mentionsTypeVariable(target.getParam(i).getType())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Refuses a number the solver has another type for than it is. The solver infers from its own type what a
     * generic method or a lambda returns, and that would be wrong as well.
     */
    private void sameNumber(Expression source, Ir.Expr value) {
        Type actual = isPrimitive(value.type) ? value.type : unboxed(value.type);
        Type solved = actual == null ? null : staticType(source, null);
        Type number = solved == null ? null : isPrimitive(solved) ? solved : unboxed(solved);
        if (number != null && !number.equals(actual)) {
            throw unsupported(source, "a " + actual.getClassName() + " that the solver has as a " + number.getClassName());
        }
    }

    private List<Ir.Expr> arguments(Type[] params, boolean variadic, List<Ir.Expr> values) {
        List<Ir.Expr> result = new ArrayList<>();
        int fixed = variadic ? params.length - 1 : params.length;
        if (values.size() < fixed || (!variadic && values.size() != params.length)) {
            throw new UnsupportedConstructException("call", values.size() + " arguments for " + params.length + " parameters");
        }
        for (int i = 0; i < fixed; i++) {
            result.add(assigned(values.get(i), params[i]));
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
                    rest.add(assigned(values.get(i), element));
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
        c.getScope().ifPresent(this::declaredByNow);
        ResolvedMethodDeclaration m;
        try {
            m = c.resolve();
        } catch (RuntimeException | StackOverflowError e) {
            return callBySignature(c, e);
        }
        ResolvedReferenceTypeDeclaration declaring = m.declaringType();
        Type declaringType = Type.getObjectType(internalName(declaring));
        String descriptor = JvmTypes.descriptor(m, erase(m.getReturnType()));
        Optional<Expression> scope = c.getScope();
        boolean onThis = scope.isEmpty() || (scope.get() instanceof ThisExpr && ((ThisExpr) scope.get()).getTypeName().isEmpty());
        ClassContext looksIn = scope.isEmpty() && isNest ? classWithMethod(m.getName()) : current;
        if (isNest) {
            checkMember(m, declaringType, onThis ? (looksIn == null ? null : looksIn.type) : scope.get() instanceof SuperExpr ? Type.getObjectType(cls.superName)
                                                 : m.isStatic() ? declaringType : staticType(scope.get(), null), scope.isEmpty(), c);
        }
        boolean isInherited = isNest && m.accessSpecifier() == AccessSpecifier.PROTECTED && looksIn == current && (onThis || scope.get() instanceof SuperExpr)
                              && hierarchy.isSubtype(cls.name, declaringType.getInternalName());
        if (!isInherited) {
            accessible(m.accessSpecifier(), declaring, m.getName());
        }
        int line = c.getName().getRange().map(r -> r.begin.line).orElse(line(c));

        Ir.Call call;
        Type site; // where the exceptions are looked up: an overriding method may declare fewer
        boolean onVague = false;
        if (m.isStatic()) {
            List<Ir.Expr> args = arguments(m, descriptor, c.getArguments(), scope.orElse(null));
            accessible(declaringType);
            call = new Ir.Call(Ir.CallKind.STATIC, declaringType.getInternalName(), m.getName(), descriptor, declaring.isInterface(), null, args);
            site = declaringType;
        } else if (scope.isPresent() && scope.get() instanceof SuperExpr) {
            if (((SuperExpr) scope.get()).getTypeName().isPresent()) {
                throw unsupported(c, "qualified super");
            }
            if (isNest && (declaring.isInterface() || m.isAbstract())) {
                throw unsupported(c, "a method that the superclass does not have");
            }
            Ir.Expr receiver = thisRef(c);
            List<Ir.Expr> args = arguments(m, descriptor, c.getArguments(), scope.orElse(null));
            call = new Ir.Call(Ir.CallKind.SPECIAL, cls.superName, m.getName(), descriptor, false, receiver, args);
            site = Type.getObjectType(cls.superName);
        } else if (onThis) {
            Ir.Expr receiver = outerInstance(looksIn, c);
            List<Ir.Expr> args = arguments(m, descriptor, c.getArguments(), scope.orElse(null));
            boolean itf = (looksIn.def.access & Opcodes.ACC_INTERFACE) != 0;
            call = new Ir.Call(itf ? Ir.CallKind.INTERFACE : Ir.CallKind.VIRTUAL, looksIn.def.name, m.getName(), descriptor, itf, receiver, args);
            site = looksIn.stub != null ? looksIn.type : declaringType;
        } else {
            Ir.Expr receiver = expression(scope.get());
            if (isPrimitive(receiver.type) || nullLiterals.contains(receiver)) {
                throw unsupported(c, "call on " + (isPrimitive(receiver.type) ? receiver.type.getClassName() : "null"));
            }
            onVague = vagueReceiver(receiver, c);
            hasNoOther(receiver, m.getName(), descriptor, c);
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
            List<Ir.Expr> args = arguments(m, descriptor, c.getArguments(), scope.orElse(null));
            call = new Ir.Call(itf ? Ir.CallKind.INTERFACE : Ir.CallKind.VIRTUAL, owner.getInternalName(), m.getName(), descriptor, itf, receiver, args);
            site = owner;
        }
        if (site.getSort() != Type.ARRAY) { // the clone() of an array throws nothing
            call.exceptions = exceptions(hierarchy.load(site.getInternalName()), m.getName(), descriptor, c.getArguments(), m);
        }
        call.at(line);
        Class<?> declaringClass = hierarchy.load(declaringType.getInternalName());
        Executable found = declaringClass == null ? null : Overloads.find(declaringClass, m.getName(), descriptor);
        sameTypeArguments(c, found, m);
        if (call.type.getSort() == Type.VOID || isPrimitive(call.type)) {
            return call;
        }
        Ir.Expr narrowed = narrow(call, c);
        if (narrowed == call && isVariable(m.getReturnType())) {
            // The solver finds the method, but not always its result, as when an argument is a lambda.
            boolean isOfThis = !m.isStatic() && (scope.isEmpty() || scope.get() instanceof ThisExpr || scope.get() instanceof SuperExpr);
            Type returned = isOfThis && m.getReturnType().asTypeParameter().declaredOnType() ? erase(ofThis(declaring).useThisTypeParametersOnTheGivenType(m.getReturnType()))
                            : found instanceof Method ? returnType((Method) found, m.isStatic() ? null : scope.orElse(null), call.args, c.getArguments()) : null;
            if (returned != null) {
                return isAssignable(call.type, returned) ? call : new Ir.Cast(call, returned).at(line);
            }
        }
        return known(narrowed, c, onVague || isVariable(m.getReturnType()));
    }

    /** Refuses a method that is not one of the class it is looked for in: a private one of a class it extends, for one. */
    private void checkMember(ResolvedMethodDeclaration m, Type declaring, Type in, boolean isUnqualified, Node at) {
        if (in == null) {
            if (isUnqualified && m.isStatic()) {
                return; // it is imported
            }
            throw unsupported(at, m.getName() + " of an unknown class");
        }
        boolean isPrivate = m.accessSpecifier() == AccessSpecifier.PRIVATE;
        if (isPrivate ? !in.equals(declaring) : isUnqualified && !isAssignable(in, declaring)) {
            throw unsupported(at, m.getName() + " is no method of " + in.getClassName());
        }
    }

    /**
     * Refuses a call on an object of an anonymous class that has a method of the name with other parameters, since the
     * solver only knows what the class extends. One that overrides the method found is no other.
     */
    private void hasNoOther(Ir.Expr receiver, String name, String descriptor, Node at) {
        ClassContext c = receiver.type.getSort() == Type.OBJECT ? classesInMethods.get(receiver.type.getInternalName()) : null;
        if (c == null || c.name != null) {
            return;
        }
        int count = Type.getArgumentTypes(descriptor).length;
        List<Method> own = Arrays.stream(c.stub.getDeclaredMethods()).filter(m -> m.getName().equals(name) && (m.getParameterCount() == count || m.isVarArgs())).toList();
        long others = own.stream().filter(m -> !m.isBridge() && !Arrays.equals(Type.getArgumentTypes(m), Type.getArgumentTypes(descriptor))).count();
        boolean isOverridden = own.stream().anyMatch(m -> m.isBridge() && Type.getMethodDescriptor(m).equals(descriptor));
        if (others > (isOverridden ? 1 : 0)) {
            throw unsupported(at, "choice of " + name + " of an anonymous class");
        }
    }

    /**
     * Whether a call is made on a value whose type is not fully known. The method that is found then exists,
     * but the real class may have another overload for the arguments, so only a call without any goes ahead.
     */
    private boolean vagueReceiver(Ir.Expr receiver, MethodCallExpr c) {
        if (!isVague(receiver)) {
            return false;
        }
        if (!c.getArguments().isEmpty()) {
            throw unsupported(c, "call of " + c.getNameAsString() + " on a value of unknown type");
        }
        return true;
    }

    private static Expression unwrap(Expression e) {
        while (e instanceof EnclosedExpr) {
            e = ((EnclosedExpr) e).getInner();
        }
        return e;
    }

    /**
     * The type a method has for one of its parameters, with what the receiver says about the type variables
     * of its class filled in: for {@code names.stream().map(..)} on a {@code List<String>}, a
     * {@code Function<? super String, ? extends R>}.
     */
    private ResolvedType parameterType(ResolvedMethodLikeDeclaration target, int index, Expression scope) {
        ResolvedType type = target.getParam(index).getType();
        if (scope == null) {
            return type;
        }
        try {
            ResolvedType receiver = scope.calculateResolvedType();
            if (receiver.isReferenceType()) {
                return viewedAs(receiver.asReferenceType(), target.declaringType().getQualifiedName()).useThisTypeParametersOnTheGivenType(type);
            }
        } catch (RuntimeException | StackOverflowError e) {
            // without the receiver's type the parameter is taken as declared
        }
        return type;
    }

    /** A type seen as one of the types it extends or implements; the type itself if that one is not among them. */
    static ResolvedReferenceType viewedAs(ResolvedReferenceType type, String qualifiedName) {
        if (!type.getQualifiedName().equals(qualifiedName)) {
            for (ResolvedReferenceType ancestor : type.getAllAncestors()) {
                if (ancestor.getQualifiedName().equals(qualifiedName)) {
                    return ancestor;
                }
            }
        }
        return type;
    }

    // ----------------------------------------------------------------- calls the solver cannot resolve

    /**
     * The class an expression before a dot names, or null if the expression is a value. {@code List} in
     * {@code List.of(1)} and {@code java.util.List} in {@code java.util.List.of(1)} name a class.
     */
    private Class<?> namedClass(Expression scope) {
        Expression root = scope;
        while (root instanceof FieldAccessExpr) {
            root = ((FieldAccessExpr) root).getScope();
        }
        if (!(root instanceof NameExpr)) {
            return null;
        }
        // The rewriter writes a class with its package as one name.
        String first = ((NameExpr) root).getNameAsString();
        boolean simple = first.indexOf('.') < 0;
        if (lookup(simple ? first : first.substring(0, first.indexOf('.'))) != null) {
            return null;
        }
        if (simple) {
            try {
                variableOf((NameExpr) root);
                return null; // a field
            } catch (RuntimeException | StackOverflowError notAValue) {
                // then a class or a package
            }
        }
        String text = scope.toString();
        try {
            ResolvedType type = scope.calculateResolvedType();
            if (type.isReferenceType()) {
                // the type of a static field is not the class the text names
                String qualified = type.asReferenceType().getQualifiedName();
                if (qualified.equals(text) || qualified.endsWith("." + text)) {
                    return hierarchy.load(erase(type).getInternalName());
                }
            }
        } catch (RuntimeException | StackOverflowError e) {
            // try the text as a class name
        }
        Class<?> c = classNamed(text);
        if (c == null) {
            ClassContext local = classNamedInMethod(text);
            if (local != null && local.stub != null) {
                c = local.stub;
            }
        }
        return c;
    }

    /**
     * The class whose static method a call without a receiver means, by the static imports of the unit. A
     * method of the class being compiled, its own or inherited, would hide an imported one, so with any
     * method of that name in sight the call is left to javac.
     */
    private Class<?> staticallyImported(MethodCallExpr c, Throwable solverFailure) {
        String name = c.getNameAsString();
        if (isNest ? classWithMethod(name) != null
                   : !((ClassOrInterfaceDeclaration) unit.getType(0)).getMethodsByName(name).isEmpty() || inherits(name)) {
            throw unresolved(c, solverFailure);
        }
        Class<?> found = null;
        for (ImportDeclaration i : unit.getImports()) {
            // An import may also be given as the text "static org.example.Rules.check".
            String imported = i.getNameAsString();
            if (imported.startsWith("static ")) {
                imported = imported.substring("static ".length()).trim();
            } else if (!i.isStatic()) {
                continue;
            }
            String className = imported;
            if (!i.isAsterisk()) {
                int dot = imported.lastIndexOf('.');
                if (dot < 0 || !imported.substring(dot + 1).equals(name)) {
                    continue;
                }
                className = imported.substring(0, dot);
            }
            Class<?> candidate = classNamed(className);
            if (candidate == null || Overloads.methods(candidate, name, true).isEmpty()) {
                continue;
            }
            if (found != null && found != candidate) {
                throw unresolved(c, solverFailure); // imported from two classes
            }
            found = candidate;
        }
        if (found == null) {
            throw unresolved(c, solverFailure);
        }
        return found;
    }

    /** Whether the class being compiled gets a method of this name from what it extends or implements. */
    private boolean inherits(String name) {
        List<String> supertypes = new ArrayList<>(cls.interfaces);
        supertypes.add(cls.superName);
        for (String supertype : supertypes) {
            Class<?> c = hierarchy.load(supertype);
            if (c == null) {
                return true; // unknown: assume the worst
            }
            for (Class<?> k = c; k != null; k = k.getSuperclass()) {
                for (Method m : k.getDeclaredMethods()) {
                    if (m.getName().equals(name) && !java.lang.reflect.Modifier.isPrivate(m.getModifiers())) {
                        return true;
                    }
                }
            }
            for (Method m : c.getMethods()) {
                if (m.getName().equals(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The class with this name as the source writes it, where a nested class is joined with a dot. */
    private Class<?> classNamed(String text) {
        String name = text.replace('.', '/');
        while (true) {
            Class<?> c = hierarchy.load(name);
            int slash = name.lastIndexOf('/');
            if (c != null || slash < 0) {
                return c;
            }
            name = name.substring(0, slash) + '$' + name.substring(slash + 1);
        }
    }

    /**
     * Builds the arguments whose type does not depend on the method that is called, and says what is known
     * of each. A lambda or method reference is left for {@link #withTargets}.
     */
    private List<Overloads.Argument> known(NodeList<Expression> args, List<Ir.Expr> values) {
        List<Overloads.Argument> arguments = new ArrayList<>();
        for (Expression arg : args) {
            Expression a = unwrap(arg);
            if (a instanceof LambdaExpr) {
                values.add(null);
                arguments.add(Overloads.Argument.lambda(((LambdaExpr) a).getParameters().size()));
            } else if (a instanceof MethodReferenceExpr) {
                values.add(null);
                arguments.add(Overloads.Argument.methodReference());
            } else {
                Ir.Expr value = expression(arg);
                values.add(value);
                arguments.add(nullLiterals.contains(value) ? Overloads.Argument.ofNull() : Overloads.Argument.of(value.type));
            }
        }
        return arguments;
    }

    /** Builds the lambdas and method references among the arguments, now that the parameters are known. */
    private List<Ir.Expr> withTargets(NodeList<Expression> args, List<Ir.Expr> values, Class<?>[] parameters, boolean variadic) {
        int fixed = variadic ? parameters.length - 1 : parameters.length;
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) != null) {
                continue;
            }
            Expression a = unwrap(args.get(i));
            if (i >= fixed) {
                throw unsupported(a, "as a variable argument");
            }
            FunctionalTarget target = functionalTarget(parameters[i], a);
            expectedTargets.put(a, () -> target);
            values.set(i, expression(args.get(i)));
        }
        return values;
    }

    /** A call the solver could not resolve, resolved from the class of the receiver and the types of the arguments. */
    private Ir.Expr callBySignature(MethodCallExpr c, Throwable solverFailure) {
        Expression scope = c.getScope().orElse(null);
        if (scope instanceof ThisExpr || scope instanceof SuperExpr) {
            throw unresolved(c, solverFailure);
        }
        int line = c.getName().getRange().map(r -> r.begin.line).orElse(line(c));
        Class<?> named = scope == null ? staticallyImported(c, solverFailure) : namedClass(scope);
        Class<?> owner = named;
        Ir.Expr receiver = null;
        boolean onVague = false;
        if (named == null) {
            receiver = expression(scope);
            if (nullLiterals.contains(receiver) || !isReference(receiver.type) || receiver.type.getSort() == Type.ARRAY) {
                throw unresolved(c, solverFailure);
            }
            owner = hierarchy.load(receiver.type.getInternalName());
            if (owner == null) {
                throw unresolved(c, solverFailure);
            }
            onVague = vagueReceiver(receiver, c);
        }
        List<Ir.Expr> values = new ArrayList<>();
        Method m = overloads.choose(Overloads.methods(owner, c.getNameAsString(), named != null), known(c.getArguments(), values));
        if (m == null) {
            throw unresolved(c, solverFailure);
        }
        decidable(owner, m.getName(), values, c);
        // An interface has the methods of Object, but they are called on Object.
        Class<?> site = named == null && m.getDeclaringClass() == Object.class ? Object.class : owner;
        Type siteType = accessible(Type.getType(site));
        String descriptor = Type.getMethodDescriptor(m);
        List<Ir.Expr> args = arguments(Type.getArgumentTypes(descriptor), m.isVarArgs(),
                                       withTargets(c.getArguments(), values, m.getParameterTypes(), m.isVarArgs()));
        Ir.Call call;
        if (named != null) {
            call = new Ir.Call(Ir.CallKind.STATIC, siteType.getInternalName(), m.getName(), descriptor, site.isInterface(), null, args);
        } else {
            call = new Ir.Call(site.isInterface() ? Ir.CallKind.INTERFACE : Ir.CallKind.VIRTUAL, siteType.getInternalName(),
                               m.getName(), descriptor, site.isInterface(), coerce(receiver, siteType), args);
        }
        call.exceptions = exceptions(owner, m.getName(), descriptor, c.getArguments(), null);
        call.at(line);
        sameTypeArguments(c, m, null);
        if (call.type.getSort() == Type.VOID || isPrimitive(call.type)) {
            return call;
        }
        Type returned = returnType(m, named == null ? scope : null, args, c.getArguments());
        if (returned != null) {
            return isAssignable(call.type, returned) ? call : new Ir.Cast(call, returned).at(line);
        }
        return known(narrow(call, c), c, onVague || isVariable(m.getGenericReturnType()));
    }

    /**
     * What a method returns whose result is a type variable of its class, where the type of the receiver says
     * what that stands for: for {@code get} on a {@code Map<String, Integer>}, an Integer. One that is a type
     * variable of the method is what the argument for it is. Otherwise null.
     *
     * @param receiver what the method is called on, or null for a static method
     * @param args     the arguments, converted to the types of the parameters
     * @param written  the arguments in the source
     */
    private Type returnType(Method m, Expression receiver, List<Ir.Expr> args, NodeList<Expression> written) {
        java.lang.reflect.Type declared = m.getGenericReturnType();
        if (!(declared instanceof java.lang.reflect.TypeVariable)) {
            return null;
        }
        if (((java.lang.reflect.TypeVariable<?>) declared).getGenericDeclaration().equals(m)) {
            return typeOfArgumentFor((java.lang.reflect.TypeVariable<?>) declared, m, args, written);
        }
        if (receiver == null || ((java.lang.reflect.TypeVariable<?>) declared).getGenericDeclaration() != m.getDeclaringClass() || !isExact(receiver)) {
            return null;
        }
        try {
            String declaring = m.getDeclaringClass().getCanonicalName();
            ResolvedReferenceType type = viewedAs(receiver.calculateResolvedType().asReferenceType(), declaring);
            List<ResolvedType> arguments = type.typeParametersValues();
            int index = Arrays.asList(m.getDeclaringClass().getTypeParameters()).indexOf(declared);
            if (!type.getQualifiedName().equals(declaring) || index >= arguments.size()) {
                return null;
            }
            ResolvedType argument = withoutWildcard(arguments.get(index));
            return argument.isReferenceType() || argument.isArray() ? accessible(erase(argument)) : null;
        } catch (UnsupportedConstructException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    /**
     * What {@code T} is in a call of {@code <T> T put(String name, T value)}: the type of the argument, if the
     * one parameter that mentions it is of that very type (JLS 18.5.1). Null if more has a say in it.
     */
    private Type typeOfArgumentFor(java.lang.reflect.TypeVariable<?> variable, Method m, List<Ir.Expr> args, NodeList<Expression> written) {
        java.lang.reflect.Type[] parameters = m.getGenericParameterTypes();
        if (m.isVarArgs() || parameters.length != args.size() || parameters.length != written.size()) {
            return null;
        }
        Ir.Expr found = null;
        for (int i = 0; i < parameters.length; i++) {
            if (parameters[i].equals(variable)) {
                Expression source = unwrap(written.get(i));
                if (found != null || source instanceof LambdaExpr || source instanceof MethodReferenceExpr || source instanceof ConditionalExpr
                    || isNull(args.get(i)) || isVague(args.get(i))) {
                    return null;
                }
                found = args.get(i);
            } else if (mentions(parameters[i], variable)) {
                return null;
            }
        }
        return found == null || !isReference(found.type) ? null : found.type;
    }

    private static boolean mentions(java.lang.reflect.Type type, java.lang.reflect.TypeVariable<?> variable) {
        return type.getTypeName().matches(".*\\b" + java.util.regex.Pattern.quote(variable.getName()) + "\\b.*");
    }

    // ------------------------------------------------------------------------------------- exceptions

    /**
     * The exceptions a call declares, as internal names.
     *
     * @param site   the class the method is called on, or null if it cannot be loaded
     * @param solved the method as the solver has it, for when there is no class to look at; may be null
     */
    private List<String> exceptions(Class<?> site, String name, String descriptor, NodeList<Expression> args, ResolvedMethodLikeDeclaration solved) {
        Executable target = site == null ? null : Overloads.find(site, name, descriptor);
        List<String> result = new ArrayList<>();
        if (target == null) {
            for (int i = 0; solved != null && i < solved.getNumberOfSpecifiedExceptions(); i++) {
                result.add(erase(solved.getSpecifiedException(i)).getInternalName());
            }
            return result;
        }
        java.lang.reflect.Type[] declared = target.getGenericExceptionTypes();
        for (int i = 0; i < declared.length; i++) {
            String type = Type.getInternalName(target.getExceptionTypes()[i]);
            if (declared[i] instanceof java.lang.reflect.TypeVariable && hierarchy.isChecked(type)) {
                type = inferredException((java.lang.reflect.TypeVariable<?>) declared[i], target, args);
            }
            if (type != null) {
                result.add(type);
            }
        }
        return result;
    }

    /**
     * What {@code X} is in {@code <X extends Throwable> T orElseThrow(Supplier<? extends X> s) throws X}. One
     * that no parameter mentions is a RuntimeException (JLS 18.4), for which the answer is null. For the
     * others the usual arguments, {@code () -> new E(..)}, {@code E::new} and {@code E.class}, say which it is.
     */
    private String inferredException(java.lang.reflect.TypeVariable<?> variable, Executable target, NodeList<Expression> args) {
        java.lang.reflect.Type[] parameters = target.getGenericParameterTypes();
        String found = null;
        boolean mentioned = variable.getGenericDeclaration() != target;
        for (int i = 0; i < parameters.length; i++) {
            if (!mentions(parameters[i], variable)) {
                continue;
            }
            mentioned = true;
            Expression a = i < args.size() ? unwrap(args.get(i)) : null;
            com.github.javaparser.ast.type.Type type = null;
            if (a instanceof LambdaExpr && ((LambdaExpr) a).getBody() instanceof ExpressionStmt
                && unwrap(((ExpressionStmt) ((LambdaExpr) a).getBody()).getExpression()) instanceof ObjectCreationExpr) {
                type = ((ObjectCreationExpr) unwrap(((ExpressionStmt) ((LambdaExpr) a).getBody()).getExpression())).getType();
            } else if (a instanceof MethodReferenceExpr && ((MethodReferenceExpr) a).getIdentifier().equals("new")
                       && ((MethodReferenceExpr) a).getScope() instanceof TypeExpr) {
                type = ((TypeExpr) ((MethodReferenceExpr) a).getScope()).getType();
            } else if (a instanceof ClassExpr) {
                type = ((ClassExpr) a).getType();
            }
            if (type != null && found == null) {
                found = resolve(type).getInternalName();
            } else {
                mentioned = true;
                found = null;
                break;
            }
        }
        if (mentioned && found == null) {
            throw new UnsupportedConstructException("exception", variable + " of " + target.getName());
        }
        return found;
    }

    private Ir.Expr creationBySignature(ObjectCreationExpr o, Throwable solverFailure) {
        Type type = accessible(resolve(o.getType()));
        Class<?> owner = type.getSort() == Type.OBJECT ? hierarchy.load(type.getInternalName()) : null;
        if (owner == null) {
            throw unresolved(o, solverFailure);
        }
        instantiable(owner, o);
        List<Ir.Expr> values = new ArrayList<>();
        Constructor<?> constructor = overloads.choose(Overloads.constructors(owner), known(o.getArguments(), values));
        if (constructor == null) {
            throw unresolved(o, solverFailure);
        }
        decidable(owner, "<init>", values, o);
        String descriptor = Type.getConstructorDescriptor(constructor);
        List<Ir.Expr> args = arguments(Type.getArgumentTypes(descriptor), constructor.isVarArgs(),
                                       withTargets(o.getArguments(), values, constructor.getParameterTypes(), constructor.isVarArgs()));
        return create(type.getInternalName(), descriptor, args, exceptions(owner, "<init>", descriptor, o.getArguments(), null), o);
    }

    private void instantiable(Class<?> c, Node o) {
        if (c.isInterface() || java.lang.reflect.Modifier.isAbstract(c.getModifiers())) {
            throw unsupported(o, "creation of an abstract class");
        }
        if (c.isMemberClass() && !java.lang.reflect.Modifier.isStatic(c.getModifiers()) && inNest(Type.getInternalName(c)) == null) {
            throw unsupported(o, "inner class creation");
        }
    }

    private Ir.Expr creation(ObjectCreationExpr o) {
        if (o.getAnonymousClassBody().isPresent()) {
            return anonymousClass(o);
        }
        if (o.getScope().isPresent()) {
            return scopedCreation(o);
        }
        if (isNest) {
            notAVariable(o.getType());
            resolve(o.getType());
        }
        ResolvedConstructorDeclaration target;
        try {
            target = o.resolve();
        } catch (RuntimeException | StackOverflowError e) {
            return creationBySignature(o, e);
        }
        String owner = internalName(target.declaringType());
        accessible(target.accessSpecifier(), target.declaringType(), "<init>");
        accessible(Type.getObjectType(owner));
        Class<?> loaded = hierarchy.load(owner);
        if (loaded != null) {
            instantiable(loaded, o);
        }
        String descriptor = JvmTypes.descriptor(target, Type.VOID_TYPE);
        if (hasOwnVariables) {
            keepOwnVariables(target, o.getType().isUsingDiamondOperator() ? null : o.getType().resolve().asReferenceType(), o.getArguments());
        }
        return create(owner, descriptor, arguments(target, descriptor, o.getArguments(), null),
                      exceptions(loaded, "<init>", descriptor, o.getArguments(), target), o);
    }

    /** {@code new Outer().new Inner(args)} — qualified inner class creation. */
    private Ir.Expr scopedCreation(ObjectCreationExpr o) {
        Ir.Expr scope = expression(o.getScope().get());
        ResolvedConstructorDeclaration target;
        try {
            target = o.resolve();
        } catch (RuntimeException | StackOverflowError e) {
            throw unsupported(o, "inner class creation");
        }
        String owner = internalName(target.declaringType());
        String descriptor = JvmTypes.descriptor(target, Type.VOID_TYPE);
        ClassContext context = inNest(owner);
        if (context != null && context.hasOuterInstance) {
            List<Ir.Expr> all = new ArrayList<>();
            all.add(scope);
            all.addAll(arguments(target, descriptor, o.getArguments(), null));
            Class<?> loaded = hierarchy.load(owner);
            Ir.New created = new Ir.New(owner, context.withPassed(descriptor), all);
            created.exceptions = exceptions(loaded, "<init>", descriptor, o.getArguments(), target);
            return created;
        }
        throw unsupported(o, "inner class creation");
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
        /** Which of the parameters have a type that is known only as far as erasure leaves it. */
        boolean[] vague;
        Type returnType;
        /** The exceptions the method declares, as internal names. One that is a type variable is left out. */
        List<String> exceptions = List.of();
        /** The types before erasure, if the solver knows them. */
        List<ResolvedType> writtenParameters;
        /** Null for void. */
        ResolvedType writtenReturn;
    }

    /**
     * The type a lambda sees where the interface is used with a wildcard: for {@code Predicate<? super Order>}
     * the parameter is an Order (JLS 9.9).
     */
    private static ResolvedType withoutWildcard(ResolvedType t) {
        return t.isWildcard() && t.asWildcard().isBounded() ? t.asWildcard().getBoundedType() : t;
    }

    private FunctionalTarget functionalTarget(Expression e) {
        if (hasOwnVariables) {
            FunctionalTarget written = writtenTarget(e);
            if (written != null && Stream.concat(written.writtenParameters.stream(), Stream.ofNullable(written.writtenReturn))
                                         .anyMatch(IrBuilder::mentionsOwnVariable)) {
                return written;
            }
        }
        try {
            return functionalTarget(e.calculateResolvedType(), e);
        } catch (RuntimeException | StackOverflowError solverFailure) {
            // The solver cannot type every lambda and method reference. The method it is passed to says
            // what is expected.
            Supplier<FunctionalTarget> expected = expectedTargets.get(e);
            if (expected != null) {
                try {
                    return expected.get();
                } catch (RuntimeException | StackOverflowError alsoFailed) {
                    // report the first failure
                }
            }
            throw unresolved(e, solverFailure);
        }
    }

    /**
     * What a function has to be by the declaration of the variable, result or parameter it is for; null if that is not
     * known. The solver looks at the function itself and says that {@code Supplier<T> s = () -> "a"} gives a String.
     */
    private FunctionalTarget writtenTarget(Expression e) {
        Node at = e;
        Node parent = e.getParentNode().orElse(null);
        while (parent instanceof EnclosedExpr || (parent instanceof ConditionalExpr && ((ConditionalExpr) parent).getCondition() != at)) {
            at = parent;
            parent = parent.getParentNode().orElse(null);
        }
        try {
            ResolvedType type = null;
            if (parent instanceof VariableDeclarator && !((VariableDeclarator) parent).getType().isVarType()) {
                type = ((VariableDeclarator) parent).getType().resolve();
            } else if (parent instanceof AssignExpr && ((AssignExpr) parent).getValue() == at) {
                type = ((AssignExpr) parent).getTarget().calculateResolvedType();
            } else if (parent instanceof CastExpr) {
                type = ((CastExpr) parent).getType().resolve();
            } else if (parent instanceof ReturnStmt) {
                type = ctx.writtenReturn;
            } else if (at == e && expectedTargets.containsKey(e)) {
                FunctionalTarget expected = expectedTargets.get(e).get();
                return expected.writtenParameters == null ? null : expected;
            }
            return type == null ? null : functionalTarget(type, e);
        } catch (RuntimeException | StackOverflowError unknown) {
            return null;
        }
    }

    /** From a class as the JVM has it: every type is erased. */
    private FunctionalTarget functionalTarget(Class<?> type, Node at) {
        Method method = Overloads.functionalMethod(type);
        if (method == null) {
            throw unsupported(at, "not a functional interface: " + type.getName());
        }
        FunctionalTarget t = new FunctionalTarget();
        t.interfaceType = Type.getType(type);
        t.methodName = method.getName();
        t.declaredDescriptor = Type.getMethodDescriptor(method);
        t.parameterTypes = Type.getArgumentTypes(t.declaredDescriptor);
        t.vague = new boolean[t.parameterTypes.length];
        for (int i = 0; i < t.vague.length; i++) {
            t.vague[i] = isVariable(method.getGenericParameterTypes()[i]);
        }
        t.returnType = Type.getReturnType(t.declaredDescriptor);
        t.exceptions = declaredExceptions(method);
        return t;
    }

    private static List<String> declaredExceptions(Method method) {
        List<String> result = new ArrayList<>();
        for (java.lang.reflect.Type e : method == null ? new java.lang.reflect.Type[0] : method.getGenericExceptionTypes()) {
            if (e instanceof Class) {
                result.add(Type.getInternalName((Class<?>) e));
            }
        }
        return result;
    }

    private FunctionalTarget functionalTarget(ResolvedType type, Node e) {
        MethodUsage method = FunctionalInterfaceLogic.getFunctionalMethod(type)
                .orElseThrow(() -> unsupported(e, "not a functional interface: " + type.describe()));
        // The method may be inherited, as apply is by UnaryOperator; its types are in terms of the interface that
        // inherits it.
        ResolvedReferenceType owner = type.asReferenceType();
        FunctionalTarget t = new FunctionalTarget();
        t.interfaceType = erase(type);
        t.methodName = method.getName();
        t.declaredDescriptor = JvmTypes.descriptor(method.getDeclaration(), erase(method.getDeclaration().getReturnType()));
        Type[] declared = Type.getArgumentTypes(t.declaredDescriptor);
        t.parameterTypes = new Type[method.getNoParams()];
        t.vague = new boolean[method.getNoParams()];
        t.writtenParameters = new ArrayList<>();
        for (int i = 0; i < t.parameterTypes.length; i++) {
            ResolvedType written = withoutWildcard(owner.useThisTypeParametersOnTheGivenType(method.getParamType(i)));
            t.writtenParameters.add(written);
            Type p = erase(written);
            if (isPrimitive(p) && !isPrimitive(declared[i])) {
                p = wrapper(p); // the solver has asList(1, 2) as a list of int
            }
            // A primitive stays as declared; a reference may be more specific than the declaration.
            t.parameterTypes[i] = isPrimitive(declared[i]) || !isReference(p) ? declared[i] : p;
            t.vague[i] = t.parameterTypes[i].equals(declared[i]) && isVariable(method.getDeclaration().getParam(i).getType());
        }
        Type declaredReturn = Type.getReturnType(t.declaredDescriptor);
        ResolvedType writtenReturn = withoutWildcard(owner.useThisTypeParametersOnTheGivenType(method.returnType()));
        t.writtenReturn = writtenReturn.isVoid() ? null : writtenReturn;
        Type r = erase(writtenReturn);
        t.returnType = isReference(declaredReturn) && isReference(r) ? r : declaredReturn;
        Class<?> loaded = hierarchy.load(t.interfaceType.getInternalName());
        t.exceptions = loaded == null ? List.of() : declaredExceptions(Overloads.functionalMethod(loaded));
        return t;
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
            } else if (target.vague[i]) {
                Type used = typeWhereUsed(p.getNameAsString(), l);
                if (used != null && !used.equals(parameterTypes[i])) {
                    parameterTypes[i] = used;
                    target.vague[i] = false;
                }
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

        for (ClassOrInterfaceType t : namesOfLocalClasses.isEmpty() ? List.<ClassOrInterfaceType>of() : l.getBody().findAll(ClassOrInterfaceType.class)) {
            for (Ir.Local variable : capturedBy(t)) {
                Ir.Local copy = copyInMethod(variable);
                if (copy != null && copy != ctx.passed.get(variable)) {
                    captured.putIfAbsent(copy.name, copy);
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

        boolean itf = (cls.access & Opcodes.ACC_INTERFACE) != 0;
        Handle implementation = new Handle(usesThis ? Opcodes.H_INVOKESPECIAL : Opcodes.H_INVOKESTATIC, cls.name, body.name, body.descriptor, itf);
        Type instantiated = Type.getMethodType(target.returnType, parameterTypes);
        return new Ir.Dynamic(target.methodName, site.toString(), LAMBDA_METAFACTORY,
                              new Object[] {Type.getMethodType(target.declaredDescriptor), implementation, instantiated}, args);
    }

    /**
     * The type that a parameter has in the body of the lambda, or null if that is not known. The solver may know it
     * there only: for toMap(x -> x, ..) it says that the lambda takes any object, but that x is a String.
     */
    private static Type typeWhereUsed(String parameter, LambdaExpr l) {
        for (NameExpr n : l.getBody().findAll(NameExpr.class, n -> n.getNameAsString().equals(parameter))) {
            try {
                Type type = erase(withoutWildcard(n.calculateResolvedType()));
                return isPrimitive(type) ? wrapper(type) : type; // the solver has asList(1, 2) as a list of int
            } catch (RuntimeException | StackOverflowError unknown) {
                // another place may tell
            }
        }
        return null;
    }

    private Ir.MethodDef lambdaBody(LambdaExpr l, FunctionalTarget target, Type[] parameterTypes, Map<String, Ir.Local> captured, boolean isStatic) {
        Ir.MethodDef def = new Ir.MethodDef();
        String host = ctx.name.startsWith("lambda$") ? ctx.name.substring("lambda$".length(), ctx.name.lastIndexOf('$'))
                                                     : ctx.name.equals("<init>") ? "new" : ctx.name.equals("<clinit>") ? "static" : ctx.name;
        def.name = "lambda$" + host + "$" + lambdaCount++;
        def.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0);
        def.line = line(l);
        def.lambdaExceptions = target.exceptions;
        StringBuilder descriptor = new StringBuilder("(");
        for (Ir.Local c : captured.values()) {
            descriptor.append(c.type.getDescriptor());
        }
        for (Type p : parameterTypes) {
            descriptor.append(p.getDescriptor());
        }
        def.descriptor = descriptor.append(')').append(target.returnType.getDescriptor()).toString();

        MethodContext saved = enter(def, isStatic, true);
        ctx.writtenReturn = target.writtenReturn;
        Node user = l.getParentNode().orElse(null);
        ctx.isResultWritten = user instanceof VariableDeclarator || user instanceof AssignExpr || user instanceof ReturnStmt;
        try {
            for (Ir.Local c : captured.values()) {
                Ir.Local copy = newLocal(c.name, c.type);
                copiedFrom.put(copy, original(c));
                copy.isFinal = true;
                copy.constant = c.constant;
                if (vagueLocals.contains(c)) {
                    vagueLocals.add(copy);
                }
                if (exactLocals.contains(c)) {
                    exactLocals.add(copy);
                }
                def.params.add(copy);
            }
            for (int i = 0; i < parameterTypes.length; i++) {
                Parameter p = l.getParameter(i);
                Ir.Local parameter = declare(p.getNameAsString(), parameterTypes[i]);
                parameter.isFinal = p.isFinal();
                if (!p.getType().isUnknownType() && !isVar(p.getType())) {
                    exactLocals.add(parameter);
                } else if (target.vague[i]) {
                    vagueLocals.add(parameter);
                }
                def.params.add(parameter);
            }
            Statement body = l.getBody();
            if (body instanceof ExpressionStmt) {
                Expression value = ((ExpressionStmt) body).getExpression();
                def.body = new Ir.Block();
                if (target.returnType.getSort() == Type.VOID) {
                    def.body.add(new Ir.ExprStmt(statementExpression(value)).at(line(value)));
                } else {
                    // Whether the type is right is told by the value before it is converted, but a conditional takes
                    // its type from where it is used.
                    Ir.Expr result = unwrap(value) instanceof ConditionalExpr || unwrap(value) instanceof SwitchExpr
                                     ? initializer(value, target.returnType) : expression(value);
                    sameTypeArguments(target.writtenReturn, value);
                    sameNumber(value, result);
                    def.body.add(new Ir.Return(assigned(result, target.returnType)).at(line(value)));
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
    private Type instantiated(FunctionalTarget target, Type[] implementation, Type returned, List<String> exceptions, Node at) {
        if (implementation.length != target.parameterTypes.length) {
            throw unsupported(at, "parameter count");
        }
        for (String e : exceptions) {
            if (hierarchy.isChecked(e) && target.exceptions.stream().noneMatch(allowed -> hierarchy.isSubtype(e, allowed))) {
                throw unsupported(at, "exception " + e);
            }
        }
        if (target.returnType.getSort() != Type.VOID
            && (returned.getSort() == Type.VOID || (isReference(returned) && isReference(target.returnType) && !castable(returned, target.returnType)))) {
            throw unsupported(at, "result of " + returned.getClassName());
        }
        if (target.returnType.getSort() != Type.VOID && isPrimitive(returned) != isPrimitive(target.returnType)
            || isPrimitive(returned) && isPrimitive(target.returnType) && target.returnType.getSort() != Type.VOID && returned.getSort() != Type.VOID) {
            // An int can be returned as an Integer, an Object or a long, but not as a Long.
            if (!overloads.converts(returned, target.returnType, true)) {
                throw unsupported(at, returned.getClassName() + " returned as " + target.returnType.getClassName());
            }
        }
        Type[] declared = Type.getArgumentTypes(target.declaredDescriptor);
        Type[] params = new Type[implementation.length];
        for (int i = 0; i < params.length; i++) {
            Type wanted = isPrimitive(implementation[i]) ? wrapper(implementation[i]) : implementation[i];
            if (isPrimitive(declared[i])) {
                params[i] = declared[i];
            } else if (isAssignable(target.parameterTypes[i], wanted)) {
                params[i] = target.parameterTypes[i];
            } else if (!target.parameterTypes[i].equals(declared[i]) && unboxed(target.parameterTypes[i]) == null) {
                throw unsupported(at, target.parameterTypes[i].getClassName() + " for " + wanted.getClassName());
            } else if (unboxed(target.parameterTypes[i]) != null) {
                // An Integer goes to an int, a long or an Integer, but not to a String.
                if (!overloads.converts(target.parameterTypes[i], implementation[i], true)) {
                    throw unsupported(at, target.parameterTypes[i].getClassName() + " for " + wanted.getClassName());
                }
                params[i] = target.parameterTypes[i];
            } else {
                params[i] = wanted;
            }
        }
        return Type.getMethodType(target.returnType, params);
    }

    private Ir.Expr methodReference(MethodReferenceExpr r) {
        Expression scope = r.getScope();
        declaredByNow(scope);
        FunctionalTarget target = functionalTarget(r);
        String name = r.getIdentifier();
        Type instantiated = Type.getMethodType(target.returnType, target.parameterTypes);
        Type declared = Type.getMethodType(target.declaredDescriptor);

        if (name.equals("new")) {
            return constructorReference(r, target);
        }
        // The parser gives the String of String::trim as a type or as a name, depending on the source.
        Class<?> named = scope instanceof TypeExpr ? null : namedClass(scope);
        boolean onType = scope instanceof TypeExpr || named != null;
        String descriptor;
        String owner;
        boolean itf;
        boolean isStatic;
        ResolvedMethodDeclaration solved = null;
        try {
            ResolvedMethodDeclaration m = r.resolve();
            solved = m;
            if (m.hasVariadicParameter()) {
                return variadicReference(r, target, named, onType);
            }
            ResolvedReferenceTypeDeclaration declaring = m.declaringType();
            descriptor = JvmTypes.descriptor(m, erase(m.getReturnType()));
            owner = internalName(declaring);
            itf = declaring.isInterface();
            isStatic = m.isStatic();
            accessible(m.accessSpecifier(), declaring, m.getName());
        } catch (UnsupportedConstructException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            // The solver does not find String::trim, where the receiver is the first argument, among overloads.
            Class<?> in = referenceOwner(r, named, e);
            Method m = referencedBySignature(r, in, onType, target, e);
            if (m.isVarArgs()) {
                return variadicReference(r, target, named, onType);
            }
            Class<?> site = m.getDeclaringClass();
            if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) && site != Object.class) {
                site = in;
            }
            descriptor = Type.getMethodDescriptor(m);
            owner = Type.getInternalName(site);
            itf = site.isInterface();
            isStatic = java.lang.reflect.Modifier.isStatic(m.getModifiers());
        }
        accessible(Type.getObjectType(owner));
        Type[] implementation = Type.getArgumentTypes(descriptor);
        Type returned = Type.getReturnType(descriptor);
        List<String> exceptions = exceptions(hierarchy.load(owner), name, descriptor, new NodeList<>(), solved);
        for (boolean vague : target.vague) {
            Class<?> in = vague ? hierarchy.load(owner) : null;
            if (vague && (in == null || Overloads.named(in, name).size() > 1)) {
                throw unsupported(r, "choice of " + name + " by an argument of unknown type");
            }
        }

        sameTypeArguments(r, target, Overloads.find(hierarchy.load(owner), name, descriptor), onType && !isStatic);
        if (isStatic) {
            Handle h = new Handle(Opcodes.H_INVOKESTATIC, owner, name, descriptor, itf);
            return new Ir.Dynamic(target.methodName, "()" + target.interfaceType.getDescriptor(), LAMBDA_METAFACTORY,
                                  new Object[] {declared, h, instantiated(target, implementation, returned, exceptions, r)}, List.of());
        }
        Handle h = new Handle(itf ? Opcodes.H_INVOKEINTERFACE : Opcodes.H_INVOKEVIRTUAL, owner, name, descriptor, itf);
        if (onType) {
            // Type::method, the receiver is the first argument
            Type[] withReceiver = new Type[implementation.length + 1];
            withReceiver[0] = Type.getObjectType(owner);
            System.arraycopy(implementation, 0, withReceiver, 1, implementation.length);
            return new Ir.Dynamic(target.methodName, "()" + target.interfaceType.getDescriptor(), LAMBDA_METAFACTORY,
                                  new Object[] {declared, h, instantiated(target, withReceiver, returned, exceptions, r)}, List.of());
        }
        instantiated = instantiated(target, implementation, returned, exceptions, r);
        if (scope instanceof SuperExpr) {
            throw unsupported(r, "super::method");
        }
        Ir.Expr checked = notNull(coerce(expression(scope), Type.getObjectType(owner)));
        return new Ir.Dynamic(target.methodName, "(L" + owner + ";)" + target.interfaceType.getDescriptor(), LAMBDA_METAFACTORY,
                              new Object[] {declared, h, instantiated}, List.of(checked));
    }

    private Ir.Expr constructorReference(MethodReferenceExpr r, FunctionalTarget target) {
        if (!(r.getScope() instanceof TypeExpr)) {
            throw unsupported(r, "constructor of " + r.getScope());
        }
        com.github.javaparser.ast.type.Type named = ((TypeExpr) r.getScope()).getType();
        Type type = resolve(named);
        Type declared = Type.getMethodType(target.declaredDescriptor);
        String site = "()" + target.interfaceType.getDescriptor();
        if (type.getSort() == Type.ARRAY) {
            // There is no constructor to refer to, so a method that creates the array takes its place.
            Ir.MethodDef def = new Ir.MethodDef();
            def.name = "lambda$new$" + lambdaCount++;
            def.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC;
            def.line = line(r);
            def.descriptor = "(I)" + type.getDescriptor();
            Ir.Local size = new Ir.Local("size", Type.INT_TYPE, 0, true);
            def.params.add(size);
            def.body = new Ir.Block().add(new Ir.Return(new Ir.NewArray(type, List.of(new Ir.LocalLoad(size)))).at(line(r)));
            def.firstFreeSlot = 1;
            Type instantiated = instantiated(target, new Type[] {Type.INT_TYPE}, type, List.of(), r);
            cls.methods.add(def);
            Handle h = new Handle(Opcodes.H_INVOKESTATIC, cls.name, def.name, def.descriptor, (cls.access & Opcodes.ACC_INTERFACE) != 0);
            return new Ir.Dynamic(target.methodName, site, LAMBDA_METAFACTORY, new Object[] {declared, h, instantiated}, List.of());
        }
        Class<?> owner = type.getSort() == Type.OBJECT ? hierarchy.load(type.getInternalName()) : null;
        if (owner == null) {
            throw unsupported(r, "constructor of " + type.getClassName());
        }
        instantiable(owner, r);
        List<Constructor<?>> constructors = Overloads.constructors(owner);
        List<Overloads.Argument> arguments = new ArrayList<>();
        for (int i = 0; i < target.parameterTypes.length; i++) {
            arguments.add(Overloads.Argument.of(target.parameterTypes[i]));
            if (target.vague[i] && Overloads.dependsOn(constructors, target.parameterTypes.length, i)) {
                throw unsupported(r, "choice of a constructor by an argument of unknown type");
            }
        }
        Constructor<?> chosen = overloads.choose(constructors, arguments);
        if (chosen == null || chosen.isVarArgs()) {
            throw unsupported(r, "no one constructor of " + type.getClassName());
        }
        sameTypeArguments(r, target, chosen, false);
        String descriptor = Type.getConstructorDescriptor(chosen);
        Type instantiated = instantiated(target, Type.getArgumentTypes(descriptor), type,
                                         exceptions(owner, "<init>", descriptor, new NodeList<>(), null), r);
        List<Ir.Expr> passed = passedTo(inNest(type.getInternalName()), r);
        Handle h = new Handle(Opcodes.H_NEWINVOKESPECIAL, type.getInternalName(), "<init>", withPassed(type.getInternalName(), descriptor), false);
        site = Type.getMethodDescriptor(target.interfaceType, passed.stream().map(e -> e.type).toArray(Type[]::new));
        return new Ir.Dynamic(target.methodName, site, LAMBDA_METAFACTORY, new Object[] {declared, h, instantiated}, passed);
    }

    /** Refuses a reference that does not fit the type arguments of the interface it implements. */
    private void sameTypeArguments(MethodReferenceExpr r, FunctionalTarget target, Executable m, boolean onFirst) {
        if (target.writtenReturn != null && mentionsOwnVariable(target.writtenReturn)) {
            throw unsupported(r, "for a function that returns " + target.writtenReturn.describe());
        }
        if (m == null || target.writtenParameters == null) {
            return;
        }
        boolean fit;
        try {
            TypeArguments arguments = typeArguments();
            List<ResolvedType> passed = target.writtenParameters;
            if (onFirst) {
                arguments.ofClass(m.getDeclaringClass(), passed.get(0));
                passed = passed.subList(1, passed.size());
            } else if (r.getScope() instanceof TypeExpr) {
                com.github.javaparser.ast.type.Type scope = ((TypeExpr) r.getScope()).getType();
                if (scope instanceof ClassOrInterfaceType && ((ClassOrInterfaceType) scope).getTypeArguments().isPresent()) {
                    arguments.ofClass(m.getDeclaringClass(), scope.resolve());
                }
            } else if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) && isExact(r.getScope())) {
                arguments.ofClass(m.getDeclaringClass(), r.getScope().calculateResolvedType());
            }
            fit = arguments.fit(m, passed, target.writtenReturn);
        } catch (RuntimeException | StackOverflowError unknown) {
            return;
        }
        if (!fit) {
            throw unsupported(r, "type arguments of " + target.interfaceType.getClassName());
        }
    }

    /** The class a method reference looks its method up in: the type before the {@code ::}, or that of the value there. */
    private Class<?> referenceOwner(MethodReferenceExpr r, Class<?> named, Throwable solverFailure) {
        if (named != null) {
            return named;
        }
        Expression scope = r.getScope();
        Type type;
        if (scope instanceof TypeExpr) {
            type = resolve(((TypeExpr) scope).getType());
        } else if (scope instanceof ThisExpr || scope instanceof SuperExpr) {
            throw unresolved(r, solverFailure);
        } else {
            type = staticType(scope, null);
        }
        Class<?> owner = type != null && type.getSort() == Type.OBJECT ? hierarchy.load(type.getInternalName()) : null;
        if (owner == null) {
            throw unresolved(r, solverFailure);
        }
        return owner;
    }

    /**
     * The method a reference means, chosen by the parameter types of the interface it implements. For
     * {@code Type::name} that is a static method taking all of them, or an instance method called on the
     * first and taking the rest; if both fit, the reference is ambiguous and is left to javac.
     */
    private Method referencedBySignature(MethodReferenceExpr r, Class<?> owner, boolean onType, FunctionalTarget target, Throwable solverFailure) {
        String name = r.getIdentifier();
        List<Overloads.Argument> all = new ArrayList<>();
        for (Type p : target.parameterTypes) {
            all.add(Overloads.Argument.of(p));
        }
        Method chosen;
        if (onType) {
            Method asStatic = overloads.choose(Overloads.methods(owner, name, true), all);
            Method onFirst = null;
            if (!all.isEmpty() && isReference(all.get(0).type)
                && (all.get(0).type.equals(OBJECT) || isAssignable(all.get(0).type, Type.getType(owner)))) {
                onFirst = overloads.choose(Overloads.methods(owner, name, false), all.subList(1, all.size()));
            }
            if (asStatic != null && onFirst != null) {
                throw unresolved(r, solverFailure);
            }
            chosen = asStatic != null ? asStatic : onFirst;
        } else {
            chosen = overloads.choose(Overloads.methods(owner, name, false), all);
        }
        if (chosen == null) {
            throw unresolved(r, solverFailure);
        }
        return chosen;
    }

    /**
     * A reference to a method with variable arguments. Something has to put them into an array, so there is a
     * method that makes the call, as for a lambda.
     */
    private Ir.Expr variadicReference(MethodReferenceExpr r, FunctionalTarget target, Class<?> named, boolean onType) {
        UnsupportedConstructException unknown = unsupported(r, "reference to a method with variable arguments");
        Class<?> owner = referenceOwner(r, named, unknown);
        Method m = referencedBySignature(r, owner, onType, target, unknown);
        boolean isStatic = java.lang.reflect.Modifier.isStatic(m.getModifiers());
        if (isStatic != onType) {
            throw unknown; // Type::method of an object, or a static method called on one
        }
        for (int i = 0; i < target.parameterTypes.length; i++) {
            if (target.vague[i] && Overloads.dependsOn(Overloads.methods(owner, m.getName(), isStatic), target.parameterTypes.length, i)) {
                throw unsupported(r, "choice of " + m.getName() + " by an argument of unknown type");
            }
        }
        Type ownerType = Type.getType(isStatic ? m.getDeclaringClass() : owner);
        accessible(ownerType);
        sameTypeArguments(r, target, m, false);
        List<Ir.Expr> captured = new ArrayList<>();
        if (!isStatic) {
            captured.add(notNull(coerce(expression(r.getScope()), ownerType)));
        }

        Ir.MethodDef def = new Ir.MethodDef();
        def.name = "lambda$" + m.getName() + "$" + lambdaCount++;
        def.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC;
        def.line = line(r);
        def.lambdaExceptions = target.exceptions;
        List<Type> all = new ArrayList<>();
        captured.forEach(c -> all.add(c.type));
        all.addAll(Arrays.asList(target.parameterTypes));
        def.descriptor = Type.getMethodDescriptor(target.returnType, all.toArray(new Type[0]));
        MethodContext saved = enter(def, true, true);
        try {
            List<Ir.Expr> values = new ArrayList<>();
            for (Type t : all) {
                Ir.Local parameter = temp(t);
                def.params.add(parameter);
                values.add(new Ir.LocalLoad(parameter));
            }
            Ir.Expr receiver = isStatic ? null : values.remove(0);
            boolean itf = ownerType.getSort() == Type.OBJECT && (isStatic ? m.getDeclaringClass() : owner).isInterface();
            Ir.Call call = new Ir.Call(isStatic ? Ir.CallKind.STATIC : itf ? Ir.CallKind.INTERFACE : Ir.CallKind.VIRTUAL, ownerType.getInternalName(),
                                       m.getName(), Type.getMethodDescriptor(m), itf, receiver, arguments(Type.getArgumentTypes(m), true, values));
            call.exceptions = exceptions(m.getDeclaringClass(), m.getName(), Type.getMethodDescriptor(m), new NodeList<>(), null);
            call.at(def.line);
            def.body = new Ir.Block().add(target.returnType.getSort() == Type.VOID ? new Ir.ExprStmt(call).at(def.line)
                                                                                  : new Ir.Return(assigned(call, target.returnType)).at(def.line));
            def.firstFreeSlot = ctx.nextSlot;
        } finally {
            ctx = saved;
        }
        cls.methods.add(def);
        Handle h = new Handle(Opcodes.H_INVOKESTATIC, cls.name, def.name, def.descriptor, (cls.access & Opcodes.ACC_INTERFACE) != 0);
        String site = Type.getMethodDescriptor(target.interfaceType, captured.stream().map(c -> c.type).toArray(Type[]::new));
        return new Ir.Dynamic(target.methodName, site, LAMBDA_METAFACTORY,
                              new Object[] {Type.getMethodType(target.declaredDescriptor), h, Type.getMethodType(target.returnType, target.parameterTypes)}, captured);
    }

    /** The value, or a NullPointerException there and then. */
    private static Ir.Expr notNull(Ir.Expr value) {
        return new Ir.Cast(new Ir.Call(Ir.CallKind.STATIC, "java/util/Objects", "requireNonNull",
                                       "(Ljava/lang/Object;)Ljava/lang/Object;", false, null, List.of(value)), value.type);
    }
}
