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

package org.mvel3.bytecode.ir;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.List;

/**
 * The intermediate representation of the bytecode backend.
 *
 * <p>The IR is what is left of a program once every name is resolved and every implicit step is explicit.
 * Each expression has a JVM type; each call names its owner, name and descriptor; boxing, unboxing, numeric
 * widening and casts are nodes of their own. Nothing in the IR needs type inference, so the emitter that
 * turns it into bytecode makes no decisions.
 *
 * <p>Every node carries the line of the source it came from. Zero means unknown.
 *
 * <p>Types are ASM {@link Type}s, always erased. {@code boolean}, {@code byte}, {@code char} and
 * {@code short} keep their own sort so that array and field descriptors are right; on the operand stack they
 * are ints, as in the JVM.
 */
public final class Ir {

    private Ir() {
    }

    // ---------------------------------------------------------------------------------------------- classes

    public static final class ClassDef {
        public int access;
        public String name;
        public String superName = "java/lang/Object";
        public String signature;
        public final List<String> interfaces = new ArrayList<>();
        public final List<FieldDef> fields = new ArrayList<>();
        public final List<MethodDef> methods = new ArrayList<>();
        /** The file to name in stack traces and to open in a debugger. */
        public String sourceFile;
        /** For a class in a method, the class around it; otherwise null. */
        public String outerName;
        /**
         * Whether this is a member type (declared at class level, not in a method).
         */
        public boolean isMember;

        /** For a class in a method, that method; null where it stands in an initializer. */
        public String outerMethod;
        public String outerDescriptor;
        /** The name in the source of a class in a method, or null for an anonymous one. */
        public String simpleName;
        /** The modifiers a nested class has for reflection; those of the class file leave some out. */
        public int innerAccess;
        /** For a record, its components; otherwise null. */
        public List<FieldDef> components;
        /**
         * For a sealed type, internal names of permitted subclasses; otherwise null.
         */
        public List<String>   permittedSubclasses;

    }

    public static final class FieldDef {
        public int access;
        public String name;
        public String descriptor;
        public String signature;
    }

    public static final class MethodDef {
        public int access;
        public String name;
        public String descriptor;
        public String signature;
        public final List<String> exceptions = new ArrayList<>();
        /** The parameters, not including {@code this}. */
        public final List<Local> params = new ArrayList<>();
        /** For the body of a lambda: the checked exceptions that the interface method allows. Null for a method. */
        public List<String> lambdaExceptions;
        /** Null for an abstract method. */
        public Block body;
        public int line;
        /** The first slot that no parameter or local uses; the emitter takes its own temporaries from here. */
        public int firstFreeSlot;
    }

    /** A slot of the frame: a parameter, a variable of the source, or a temporary. */
    public static final class Local {
        public final String name;
        public final Type type;
        public final int slot;
        /** A temporary has no entry in the table of local variables that a debugger reads. */
        public final boolean synthetic;
        /** Declared final, or a copy that a lambda has of a variable around it. */
        public boolean isFinal;
        /** Used where Java wants a variable that never changes, although it is not declared final: as a resource of a try. */
        public boolean isEffectivelyFinal;
        /** The value of a constant variable: one that is final and starts with a constant (JLS 4.12.4). Otherwise null. */
        public Const constant;
        /** Holds what a switch expression yields: a temporary that every way through the switch has to set. */
        public boolean isResult;

        public Local(String name, Type type, int slot, boolean synthetic) {
            this.name = name;
            this.type = type;
            this.slot = slot;
            this.synthetic = synthetic;
        }

        @Override
        public String toString() {
            return name + "#" + slot + ":" + type.getDescriptor();
        }
    }

    // ------------------------------------------------------------------------------------------ expressions

    public abstract static class Expr {
        public final Type type;
        public int line;

        protected Expr(Type type) {
            this.type = type;
        }

        public Expr at(int line) {
            this.line = line;
            return this;
        }
    }

    /**
     * A constant: null, an Integer (also for boolean, byte, char and short), a Long, a Float, a Double,
     * a String, or a {@link Type} for a class literal.
     */
    public static final class Const extends Expr {
        public final Object value;

        public Const(Object value, Type type) {
            super(type);
            this.value = value;
        }
    }

    public static final class LocalLoad extends Expr {
        public final Local local;

        public LocalLoad(Local local) {
            super(local.type);
            this.local = local;
        }
    }

    /** Stores into a local. As an expression its value is the value stored. */
    public static final class LocalStore extends Expr {
        public final Local local;
        public final Expr value;

        public LocalStore(Local local, Expr value) {
            super(local.type);
            this.local = local;
            this.value = value;
        }
    }

    /** Adds a constant to an int local. Its value is the local before ({@code post}) or after the change. */
    public static final class LocalInc extends Expr {
        public final Local local;
        public final int delta;
        public final boolean post;

        public LocalInc(Local local, int delta, boolean post) {
            super(local.type);
            this.local = local;
            this.delta = delta;
            this.post = post;
        }
    }

    public static final class FieldLoad extends Expr {
        public final String owner;
        public final String name;
        /** Null for a static field. */
        public final Expr receiver;
        public final Type fieldType;
        /** For a static final field, whose value may be a constant that the compiler of its class knows. */
        public boolean mayBeConstant;

        public FieldLoad(String owner, String name, Type fieldType, Expr receiver) {
            super(fieldType);
            this.owner = owner;
            this.name = name;
            this.fieldType = fieldType;
            this.receiver = receiver;
        }
    }

    /** Stores into a field. As an expression its value is the value stored. */
    public static final class FieldStore extends Expr {
        public final String owner;
        public final String name;
        public final Expr receiver;
        public final Expr value;

        public FieldStore(String owner, String name, Type fieldType, Expr receiver, Expr value) {
            super(fieldType);
            this.owner = owner;
            this.name = name;
            this.receiver = receiver;
            this.value = value;
        }
    }

    public static final class ArrayLoad extends Expr {
        public final Expr array;
        public final Expr index;

        public ArrayLoad(Expr array, Expr index, Type elementType) {
            super(elementType);
            this.array = array;
            this.index = index;
        }
    }

    /** Stores into an array element. As an expression its value is the value stored. */
    public static final class ArrayStore extends Expr {
        public final Expr array;
        public final Expr index;
        public final Expr value;

        public ArrayStore(Expr array, Expr index, Expr value, Type elementType) {
            super(elementType);
            this.array = array;
            this.index = index;
            this.value = value;
        }
    }

    public static final class ArrayLength extends Expr {
        public final Expr array;

        public ArrayLength(Expr array) {
            super(Type.INT_TYPE);
            this.array = array;
        }
    }

    /** {@code new T[d1][d2]...}: the type is the whole array type, of which only the given dimensions are allocated. */
    public static final class NewArray extends Expr {
        public final List<Expr> dimensions;

        public NewArray(Type arrayType, List<Expr> dimensions) {
            super(arrayType);
            this.dimensions = dimensions;
        }
    }

    /** {@code new T[] { a, b, c }}. */
    public static final class ArrayInit extends Expr {
        public final List<Expr> elements;

        public ArrayInit(Type arrayType, List<Expr> elements) {
            super(arrayType);
            this.elements = elements;
        }
    }

    public enum CallKind { STATIC, VIRTUAL, INTERFACE, SPECIAL }

    public static final class Call extends Expr {
        public final CallKind kind;
        public final String owner;
        public final String name;
        public final String descriptor;
        /** Whether the owner is an interface; a static or special call needs to say so too. */
        public final boolean ownerIsInterface;
        /** Null for a static call. */
        public final Expr receiver;
        public final List<Expr> args;
        /** The exceptions the call declares, as internal names. */
        public List<String> exceptions = List.of();

        public Call(CallKind kind, String owner, String name, String descriptor, boolean ownerIsInterface,
                    Expr receiver, List<Expr> args) {
            super(Type.getReturnType(descriptor));
            this.kind = kind;
            this.owner = owner;
            this.name = name;
            this.descriptor = descriptor;
            this.ownerIsInterface = ownerIsInterface;
            this.receiver = receiver;
            this.args = args;
        }
    }

    public static final class New extends Expr {
        public final String owner;
        public final String descriptor;
        public final List<Expr> args;
        /** The exceptions the constructor declares, as internal names. */
        public List<String> exceptions = List.of();
        /** The variables of the method that the class uses: they have a value by now, and never get another. */
        public List<Local> captured = List.of();

        public New(String owner, String descriptor, List<Expr> args) {
            super(Type.getObjectType(owner));
            this.owner = owner;
            this.descriptor = descriptor;
            this.args = args;
        }
    }

    /** An invokedynamic call site: a lambda, a method reference, or anything else with a bootstrap method. */
    public static final class Dynamic extends Expr {
        public final String name;
        public final String descriptor;
        public final Handle bootstrap;
        public final Object[] bootstrapArgs;
        public final List<Expr> args;

        public Dynamic(String name, String descriptor, Handle bootstrap, Object[] bootstrapArgs, List<Expr> args) {
            super(Type.getReturnType(descriptor));
            this.name = name;
            this.descriptor = descriptor;
            this.bootstrap = bootstrap;
            this.bootstrapArgs = bootstrapArgs;
            this.args = args;
        }
    }

    public enum UnaryOp { NEG, BIT_NOT }

    public static final class Unary extends Expr {
        public final UnaryOp op;
        public final Expr operand;

        public Unary(UnaryOp op, Expr operand) {
            super(operand.type);
            this.op = op;
            this.operand = operand;
        }
    }

    public enum BinaryOp { ADD, SUB, MUL, DIV, REM, AND, OR, XOR, SHL, SHR, USHR }

    /** Arithmetic on two operands that already have the type of the result (the right one of a shift is an int). */
    public static final class Binary extends Expr {
        public final BinaryOp op;
        public final Expr left;
        public final Expr right;

        public Binary(BinaryOp op, Expr left, Expr right, Type type) {
            super(type);
            this.op = op;
            this.left = left;
            this.right = right;
        }
    }

    public enum CompareOp {
        EQ, NE, LT, LE, GT, GE;

        public CompareOp negate() {
            switch (this) {
                case EQ: return NE;
                case NE: return EQ;
                case LT: return GE;
                case GE: return LT;
                case GT: return LE;
                default: return GT;
            }
        }
    }

    /** Compares two operands of the same kind: two ints, longs, floats, doubles, or two references (EQ and NE only). */
    public static final class Compare extends Expr {
        public final CompareOp op;
        public final Expr left;
        public final Expr right;

        public Compare(CompareOp op, Expr left, Expr right) {
            super(Type.BOOLEAN_TYPE);
            this.op = op;
            this.left = left;
            this.right = right;
        }
    }

    public static final class Not extends Expr {
        public final Expr operand;

        public Not(Expr operand) {
            super(Type.BOOLEAN_TYPE);
            this.operand = operand;
        }
    }

    /** {@code &&}: the right operand is not evaluated when the left one is false. */
    public static final class And extends Expr {
        public final Expr left;
        public final Expr right;

        public And(Expr left, Expr right) {
            super(Type.BOOLEAN_TYPE);
            this.left = left;
            this.right = right;
        }
    }

    /** {@code ||}: the right operand is not evaluated when the left one is true. */
    public static final class Or extends Expr {
        public final Expr left;
        public final Expr right;

        public Or(Expr left, Expr right) {
            super(Type.BOOLEAN_TYPE);
            this.left = left;
            this.right = right;
        }
    }

    public static final class Conditional extends Expr {
        public final Expr condition;
        public final Expr whenTrue;
        public final Expr whenFalse;

        public Conditional(Expr condition, Expr whenTrue, Expr whenFalse, Type type) {
            super(type);
            this.condition = condition;
            this.whenTrue = whenTrue;
            this.whenFalse = whenFalse;
        }
    }

    /** A conversion between two primitive types, or a checked cast between two reference types. */
    public static final class Cast extends Expr {
        public final Expr operand;

        public Cast(Expr operand, Type target) {
            super(target);
            this.operand = operand;
        }
    }

    /** {@code x instanceof T}, and with a binding {@code x instanceof T t}: the binding is assigned when the test is true. */
    public static final class InstanceOf extends Expr {
        public final Expr operand;
        public final Type testType;
        /** May be null. */
        public final Local binding;

        public InstanceOf(Expr operand, Type testType, Local binding) {
            super(Type.BOOLEAN_TYPE);
            this.operand = operand;
            this.testType = testType;
            this.binding = binding;
        }
    }

    /** String concatenation of two or more parts of any type. */
    public static final class Concat extends Expr {
        public final List<Expr> parts;

        public Concat(List<Expr> parts) {
            super(Type.getObjectType("java/lang/String"));
            this.parts = parts;
        }
    }

    /** Runs statements, then yields a value. {@code result} is null when the type is void. */
    public static final class Seq extends Expr {
        public final List<Stmt> statements;
        public final Expr result;

        public Seq(List<Stmt> statements, Expr result) {
            super(result == null ? Type.VOID_TYPE : result.type);
            this.statements = statements;
            this.result = result;
        }
    }

    // ------------------------------------------------------------------------------------------- statements

    public abstract static class Stmt {
        public int line;

        public Stmt at(int line) {
            this.line = line;
            return this;
        }
    }

    public static final class Block extends Stmt {
        public final List<Stmt> statements = new ArrayList<>();

        public Block add(Stmt s) {
            statements.add(s);
            return this;
        }
    }

    /** Statements in the scope of the block they stand in, as the variables of {@code int a = 1, b = 2;} are. */
    public static final class Group extends Stmt {
        public final List<Stmt> statements;

        public Group(List<Stmt> statements) {
            this.statements = statements;
        }
    }

    /** Evaluates an expression and drops its value. */
    public static final class ExprStmt extends Stmt {
        public final Expr expr;

        public ExprStmt(Expr expr) {
            this.expr = expr;
        }
    }

    /** The declaration of a class in a method. It does nothing, but what the class uses must be there by now. */
    public static final class LocalClass extends Stmt {
        /** The variables of the method that the class uses. */
        public final List<Local> captured;

        public LocalClass(List<Local> captured) {
            this.captured = captured;
        }
    }

    /**
     * Declares a local of the source, with or without an initial value. The local is visible to a debugger
     * from here to the end of the enclosing block.
     */
    public static final class LocalDecl extends Stmt {
        public final Local local;
        /** May be null. */
        public final Expr init;

        public LocalDecl(Local local, Expr init) {
            this.local = local;
            this.init = init;
        }
    }

    public static final class If extends Stmt {
        public final Expr condition;
        public final Stmt thenStmt;
        /** May be null. */
        public final Stmt elseStmt;

        public If(Expr condition, Stmt thenStmt, Stmt elseStmt) {
            this.condition = condition;
            this.thenStmt = thenStmt;
            this.elseStmt = elseStmt;
        }
    }

    /** What a {@code break} or {@code continue} jumps out of or back into: a loop, a switch, or a labelled statement. */
    public static final class JumpTarget {
        public final String label;
        /** Set by the emitter. */
        public Object breakLabel;
        /** Set by the emitter. Null if {@code continue} cannot name this target. */
        public Object continueLabel;
        /** Set by the emitter once a {@code break} to this target has been emitted. */
        public boolean breakUsed;

        public JumpTarget(String label) {
            this.label = label;
        }
    }

    /**
     * Every loop of the source: {@code init; while (condition) { body; update; }}, or with {@code testFirst}
     * false, a do-while. A null condition is true.
     */
    public static final class Loop extends Stmt {
        public final List<Stmt> init;
        public final Expr condition;
        public final List<Stmt> update;
        public final Stmt body;
        public final boolean testFirst;
        public final JumpTarget target;

        public Loop(List<Stmt> init, Expr condition, List<Stmt> update, Stmt body, boolean testFirst, JumpTarget target) {
            this.init = init;
            this.condition = condition;
            this.update = update;
            this.body = body;
            this.testFirst = testFirst;
            this.target = target;
        }
    }

    /** A statement that {@code break label} can leave. */
    public static final class Labeled extends Stmt {
        public final JumpTarget target;
        public final Stmt body;

        public Labeled(JumpTarget target, Stmt body) {
            this.target = target;
            this.body = body;
        }
    }

    public static final class Break extends Stmt {
        public final JumpTarget target;
        /** Not in the source: the end of a case with an arrow. */
        public final boolean implicit;

        public Break(JumpTarget target) {
            this(target, false);
        }

        public Break(JumpTarget target, boolean implicit) {
            this.target = target;
            this.implicit = implicit;
        }
    }

    public static final class Continue extends Stmt {
        public final JumpTarget target;

        public Continue(JumpTarget target) {
            this.target = target;
        }
    }

    public static final class Return extends Stmt {
        /** Null in a void method. */
        public final Expr value;

        public Return(Expr value) {
            this.value = value;
        }
    }

    public static final class Throw extends Stmt {
        public final Expr exception;

        public Throw(Expr exception) {
            this.exception = exception;
        }
    }

    public static final class Catch {
        /** Internal names. */
        public final List<String> exceptionTypes;
        public final Local variable;
        public final Block body;

        public Catch(List<String> exceptionTypes, Local variable, Block body) {
            this.exceptionTypes = exceptionTypes;
            this.variable = variable;
            this.body = body;
        }
    }

    public static final class Try extends Stmt {
        public final Block body;
        public final List<Catch> catches;
        /** May be null. */
        public final Block finallyBlock;
        /** Whether the finally block can complete normally. Worked out by the flow check. */
        public boolean finallyCompletes = true;

        public Try(Block body, List<Catch> catches, Block finallyBlock) {
            this.body = body;
            this.catches = catches;
            this.finallyBlock = finallyBlock;
        }
    }

    public static final class SwitchCase {
        /** Empty for the default case. */
        public final List<Integer> keys;
        public final List<Stmt> body;

        public SwitchCase(List<Integer> keys, List<Stmt> body) {
            this.keys = keys;
            this.body = body;
        }
    }

    /** A switch on an int. The cases fall through, as in the source; other kinds of switch are lowered to this or to ifs. */
    public static final class Switch extends Stmt {
        public final Expr selector;
        public final List<SwitchCase> cases;
        public final JumpTarget target;

        public Switch(Expr selector, List<SwitchCase> cases, JumpTarget target) {
            this.selector = selector;
            this.cases = cases;
            this.target = target;
        }
    }

    public static final class Synchronized extends Stmt {
        public final Expr lock;
        public final Local lockTemp;
        public final Block body;

        public Synchronized(Expr lock, Local lockTemp, Block body) {
            this.lock = lock;
            this.lockTemp = lockTemp;
            this.body = body;
        }
    }
}
