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

import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Turns {@link Ir} into a class file.
 *
 * <p>The emitter makes no decisions about the program: every type, member and conversion is already in the
 * IR. What it adds is the shape of the code: jumps for conditions, the exception table, the copies of a
 * finally block at every way out of its try, and the tables a debugger and a stack trace read (line numbers
 * and local variable names).
 */
public final class IrEmitter {

    private static final String OBJECT = "java/lang/Object";
    private static final String STRING_BUILDER = "java/lang/StringBuilder";

    private final ClassHierarchy hierarchy;

    public IrEmitter(ClassHierarchy hierarchy) {
        this.hierarchy = hierarchy;
    }

    /**
     * @param nest the class around all others, and then those; just the one class if it has none in it
     */
    public byte[] emit(Ir.ClassDef c, List<Ir.ClassDef> nest) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                return hierarchy.commonSuperClass(type1, type2);
            }
        };
        cw.visit(Opcodes.V17, c.access, c.name, c.signature, c.superName, c.interfaces.toArray(new String[0]));
        if (c.sourceFile != null) {
            cw.visitSource(c.sourceFile, null);
        }
        if (c.outerName != null) {
            cw.visitNestHost(nest.get(0).name);
            if (!c.isMember) {
                cw.visitOuterClass(c.outerName, c.outerMethod, c.outerDescriptor);
            }
        }
        for (Ir.ClassDef nested : nest.subList(1, nest.size())) {
            if (c.outerName == null) {
                cw.visitNestMember(nested.name);
            }
            String innerOuter = nested.isMember ? nested.outerName : null;
            cw.visitInnerClass(nested.name, innerOuter, nested.simpleName, nested.innerAccess);
        }
        if (c.permittedSubclasses != null) {
            for (String permitted : c.permittedSubclasses) {
                cw.visitPermittedSubclass(permitted);
            }
        }
        if (c.components != null) {
            for (Ir.FieldDef f : c.components) {
                cw.visitRecordComponent(f.name, f.descriptor, f.signature).visitEnd();
            }
        }
        for (Ir.FieldDef f : c.fields) {
            cw.visitField(f.access, f.name, f.descriptor, f.signature, null).visitEnd();
        }
        for (Ir.MethodDef m : c.methods) {
            MethodVisitor mv = cw.visitMethod(m.access, m.name, m.descriptor, m.signature,
                                              m.exceptions.isEmpty() ? null : m.exceptions.toArray(new String[0]));
            if (m.body != null) {
                new MethodEmitter(mv, m).emit();
            }
            mv.visitEnd();
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** Counts instructions, so that an exception table range that would cover none of them is left out. */
    private static final class Counting extends MethodVisitor {
        int count;

        Counting(MethodVisitor mv) {
            super(Opcodes.ASM9, mv);
        }

        @Override public void visitInsn(int opcode) { count++; super.visitInsn(opcode); }
        @Override public void visitIntInsn(int opcode, int operand) { count++; super.visitIntInsn(opcode, operand); }
        @Override public void visitVarInsn(int opcode, int varIndex) { count++; super.visitVarInsn(opcode, varIndex); }
        @Override public void visitTypeInsn(int opcode, String type) { count++; super.visitTypeInsn(opcode, type); }
        @Override public void visitFieldInsn(int opcode, String owner, String name, String descriptor) { count++; super.visitFieldInsn(opcode, owner, name, descriptor); }
        @Override public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) { count++; super.visitMethodInsn(opcode, owner, name, descriptor, isInterface); }
        @Override public void visitInvokeDynamicInsn(String name, String descriptor, org.objectweb.asm.Handle bsm, Object... args) { count++; super.visitInvokeDynamicInsn(name, descriptor, bsm, args); }
        @Override public void visitJumpInsn(int opcode, Label label) { count++; super.visitJumpInsn(opcode, label); }
        @Override public void visitLdcInsn(Object value) { count++; super.visitLdcInsn(value); }
        @Override public void visitIincInsn(int varIndex, int increment) { count++; super.visitIincInsn(varIndex, increment); }
        @Override public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) { count++; super.visitTableSwitchInsn(min, max, dflt, labels); }
        @Override public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) { count++; super.visitLookupSwitchInsn(dflt, keys, labels); }
        @Override public void visitMultiANewArrayInsn(String descriptor, int numDimensions) { count++; super.visitMultiANewArrayInsn(descriptor, numDimensions); }
    }

    /** The code that a set of exception handlers covers: one range, or several where copies of a finally block interrupt it. */
    private static final class Region {
        final List<Label[]> segments = new ArrayList<>();
        Label start;
        int startCount;
    }

    /** A try (or a synchronized block) that the code being emitted is inside of. */
    private static final class TryContext {
        final Region region;
        /** Emits the finally block; null when the try has none. */
        final Runnable onExit;

        TryContext(Region region, Runnable onExit) {
            this.region = region;
            this.onExit = onExit;
        }
    }

    private static final class VariableRange {
        final Ir.Local local;
        final Label start;
        Label end;

        VariableRange(Ir.Local local, Label start) {
            this.local = local;
            this.start = start;
        }
    }

    private static final class MethodEmitter {
        private final Counting mv;
        private final Ir.MethodDef method;
        private final Type returnType;
        /** Jump targets and try contexts that enclose the code being emitted, outermost first. */
        private final List<Object> contexts = new ArrayList<>();
        private final List<VariableRange> variables = new ArrayList<>();
        /** The variables declared in each open block, innermost last. */
        private final List<List<VariableRange>> openBlocks = new ArrayList<>();
        private int nextTemp;
        private int lastLine = -1;

        MethodEmitter(MethodVisitor mv, Ir.MethodDef method) {
            this.mv = new Counting(mv);
            this.method = method;
            this.returnType = Type.getReturnType(method.descriptor);
            this.nextTemp = method.firstFreeSlot;
        }

        void emit() {
            mv.visitCode();
            Label start = new Label();
            mv.visitLabel(start);
            line(method.line);

            boolean completes = stmt(method.body);
            if (completes) {
                if (returnType.getSort() == Type.VOID) {
                    mv.visitInsn(Opcodes.RETURN);
                } else {
                    // Not reachable in a valid program, but the code may not end without a jump.
                    mv.visitInsn(Opcodes.ACONST_NULL);
                    mv.visitInsn(Opcodes.ATHROW);
                }
            }

            Label end = new Label();
            mv.visitLabel(end);
            for (Ir.Local p : method.params) {
                if (!p.synthetic) {
                    mv.visitLocalVariable(p.name, p.type.getDescriptor(), null, start, end, p.slot);
                }
            }
            for (VariableRange v : variables) {
                mv.visitLocalVariable(v.local.name, v.local.type.getDescriptor(), null, v.start, v.end == null ? end : v.end, v.local.slot);
            }
            mv.visitMaxs(0, 0);
        }

        // ------------------------------------------------------------------------------------------ lines

        private void line(int line) {
            if (line > 0 && line != lastLine) {
                Label l = new Label();
                mv.visitLabel(l);
                mv.visitLineNumber(line, l);
                lastLine = line;
            }
        }

        // ------------------------------------------------------------------------------------- statements

        /** Emits a statement. Returns whether execution can continue after it. */
        private boolean stmt(Ir.Stmt s) {
            line(s.line);
            if (s instanceof Ir.Block b) {
                return block(b);
            } else if (s instanceof Ir.Group g) {
                boolean completes = true;
                for (Ir.Stmt member : g.statements) {
                    if (!completes) {
                        break;
                    }
                    completes = stmt(member);
                }
                return completes;
            } else if (s instanceof Ir.ExprStmt e) {
                expr(e.expr, false);
                return true;
            } else if (s instanceof Ir.LocalClass) {
                return true;
            } else if (s instanceof Ir.LocalDecl d) {
                if (d.init != null) {
                    expr(d.init, true);
                    mv.visitVarInsn(d.local.type.getOpcode(Opcodes.ISTORE), d.local.slot);
                }
                if (!d.local.synthetic && !openBlocks.isEmpty()) {
                    Label from = new Label();
                    mv.visitLabel(from);
                    VariableRange range = new VariableRange(d.local, from);
                    variables.add(range);
                    openBlocks.get(openBlocks.size() - 1).add(range);
                }
                return true;
            } else if (s instanceof Ir.If i) {
                return ifStmt(i);
            } else if (s instanceof Ir.Loop l) {
                return loop(l);
            } else if (s instanceof Ir.Labeled l) {
                Label end = new Label();
                l.target.breakLabel = end;
                l.target.breakUsed = false;
                contexts.add(l.target);
                boolean completes = stmt(l.body);
                contexts.remove(contexts.size() - 1);
                mv.visitLabel(end);
                return completes || l.target.breakUsed;
            } else if (s instanceof Ir.Break b) {
                b.target.breakUsed = true;
                leaveTo(b.target, (Label) b.target.breakLabel);
                return false;
            } else if (s instanceof Ir.Continue c) {
                leaveTo(c.target, (Label) c.target.continueLabel);
                return false;
            } else if (s instanceof Ir.Return r) {
                returnStmt(r);
                return false;
            } else if (s instanceof Ir.Throw t) {
                expr(t.exception, true);
                line(s.line);
                mv.visitInsn(Opcodes.ATHROW);
                return false;
            } else if (s instanceof Ir.Try t) {
                return tryStmt(t);
            } else if (s instanceof Ir.Switch sw) {
                return switchStmt(sw);
            } else if (s instanceof Ir.Synchronized sy) {
                return synchronizedStmt(sy);
            }
            throw new IllegalStateException("Unknown statement " + s.getClass().getName());
        }

        private boolean block(Ir.Block b) {
            List<VariableRange> declared = new ArrayList<>();
            openBlocks.add(declared);
            boolean completes = true;
            for (Ir.Stmt s : b.statements) {
                if (!completes) {
                    // What follows a statement that cannot complete is never run; a valid program has none.
                    break;
                }
                completes = stmt(s);
            }
            openBlocks.remove(openBlocks.size() - 1);
            if (!declared.isEmpty()) {
                Label end = new Label();
                mv.visitLabel(end);
                for (VariableRange v : declared) {
                    v.end = end;
                }
            }
            return completes;
        }

        private boolean ifStmt(Ir.If i) {
            Label elseLabel = new Label();
            jump(i.condition, false, elseLabel);
            boolean thenCompletes = stmt(i.thenStmt);
            if (i.elseStmt == null) {
                mv.visitLabel(elseLabel);
                return true;
            }
            Label end = new Label();
            if (thenCompletes) {
                mv.visitJumpInsn(Opcodes.GOTO, end);
            }
            mv.visitLabel(elseLabel);
            boolean elseCompletes = stmt(i.elseStmt);
            mv.visitLabel(end);
            return thenCompletes || elseCompletes;
        }

        private boolean loop(Ir.Loop l) {
            List<VariableRange> declared = new ArrayList<>();
            openBlocks.add(declared);
            for (Ir.Stmt s : l.init) {
                stmt(s);
            }
            Label top = new Label();
            Label next = new Label();
            Label end = new Label();
            l.target.breakLabel = end;
            l.target.continueLabel = next;
            l.target.breakUsed = false;
            boolean endless = l.condition == null || isTrue(l.condition);

            contexts.add(l.target);
            mv.visitLabel(top);
            if (l.testFirst) {
                if (!endless) {
                    line(l.line);
                    jump(l.condition, false, end);
                }
                stmt(l.body);
                mv.visitLabel(next);
                for (Ir.Stmt s : l.update) {
                    stmt(s);
                }
                mv.visitJumpInsn(Opcodes.GOTO, top);
            } else {
                stmt(l.body);
                mv.visitLabel(next);
                if (endless) {
                    mv.visitJumpInsn(Opcodes.GOTO, top);
                } else {
                    line(l.condition.line);
                    jump(l.condition, true, top);
                }
            }
            contexts.remove(contexts.size() - 1);
            mv.visitLabel(end);
            lastLine = -1;

            openBlocks.remove(openBlocks.size() - 1);
            for (VariableRange v : declared) {
                v.end = end;
            }
            return !endless || l.target.breakUsed;
        }

        private static boolean isTrue(Ir.Expr e) {
            return e instanceof Ir.Const c && c.type.getSort() == Type.BOOLEAN && Integer.valueOf(1).equals(c.value);
        }

        private void returnStmt(Ir.Return r) {
            if (r.value == null) {
                List<TryContext> left = leave(0);
                line(r.line);
                mv.visitInsn(Opcodes.RETURN);
                resume(left);
                return;
            }
            expr(r.value, true);
            Type t = r.value.type;
            List<TryContext> left = List.of();
            if (hasTryContext()) {
                int temp = temp(t);
                mv.visitVarInsn(t.getOpcode(Opcodes.ISTORE), temp);
                left = leave(0);
                mv.visitVarInsn(t.getOpcode(Opcodes.ILOAD), temp);
            }
            line(r.line);
            mv.visitInsn(t.getOpcode(Opcodes.IRETURN));
            resume(left);
        }

        private boolean hasTryContext() {
            for (Object c : contexts) {
                if (c instanceof TryContext) {
                    return true;
                }
            }
            return false;
        }

        private int temp(Type t) {
            int slot = nextTemp;
            nextTemp += t.getSize();
            return slot;
        }

        // ---------------------------------------------------------------------- leaving trys on the way out

        /** Jumps to a label of an enclosing target, running the finally blocks that lie in between. */
        private void leaveTo(Ir.JumpTarget target, Label label) {
            int index = contexts.lastIndexOf(target);
            if (index < 0) {
                throw new IllegalStateException("Jump to a target that does not enclose it");
            }
            List<TryContext> left = leave(index + 1);
            mv.visitJumpInsn(Opcodes.GOTO, label);
            resume(left);
        }

        /**
         * Emits what must happen when control leaves the contexts from {@code downTo} upwards: the range of
         * each try ends here, so that its handlers do not cover the code that follows, and its finally block
         * runs. The ranges start again in {@link #resume(List)}, after the jump.
         */
        private List<TryContext> leave(int downTo) {
            List<TryContext> suspended = new ArrayList<>();
            List<Object> saved = new ArrayList<>(contexts);
            for (int i = saved.size() - 1; i >= downTo; i--) {
                Object c = saved.get(i);
                if (c instanceof TryContext t) {
                    close(t.region);
                    suspended.add(t);
                    if (t.onExit != null) {
                        // The finally block runs as if it stood outside its own try.
                        while (contexts.size() > i) {
                            contexts.remove(contexts.size() - 1);
                        }
                        t.onExit.run();
                    }
                }
            }
            contexts.clear();
            contexts.addAll(saved);
            return suspended;
        }

        private void resume(List<TryContext> suspended) {
            for (TryContext t : suspended) {
                open(t.region);
            }
        }

        private void open(Region r) {
            r.start = new Label();
            r.startCount = mv.count;
            mv.visitLabel(r.start);
        }

        private void close(Region r) {
            if (r.start != null && mv.count > r.startCount) {
                Label end = new Label();
                mv.visitLabel(end);
                r.segments.add(new Label[] {r.start, end});
            }
            r.start = null;
        }

        private boolean tryStmt(Ir.Try t) {
            Runnable onExit = t.finallyBlock == null ? null : () -> {
                lastLine = -1;
                stmt(t.finallyBlock);
                lastLine = -1;
            };
            return protect(() -> stmt(t.body), t.catches, onExit,
                           t.finallyCompletes);
        }

        private interface Body {
            boolean emit();
        }

        /**
         * A protected body, its catch clauses, and code to run on every way out.
         *
         * <p>The exit code is emitted once for each way out: after the body, after each catch clause, in a
         * handler for any other exception, and (in {@link #leave(int)}) before each return, break or continue
         * that leaves the statement.
         */
        private boolean protect(Body body, List<Ir.Catch> catches, Runnable onExit, boolean exitCompletes) {
            Label end = new Label();
            Region bodyRegion = new Region();
            Region catchRegion = new Region();

            TryContext bodyContext = new TryContext(bodyRegion, onExit);
            contexts.add(bodyContext);
            open(bodyRegion);
            boolean bodyCompletes = body.emit();
            close(bodyRegion);
            contexts.remove(contexts.size() - 1);

            boolean completes = false;
            if (bodyCompletes) {
                if (onExit != null) {
                    onExit.run();
                }
                if (exitCompletes) {
                    mv.visitJumpInsn(Opcodes.GOTO, end);
                    completes = true;
                }
            }

            List<Label> handlers = new ArrayList<>();
            for (Ir.Catch c : catches) {
                Label handler = new Label();
                handlers.add(handler);
                mv.visitLabel(handler);
                lastLine = -1;
                mv.visitVarInsn(Opcodes.ASTORE, c.variable.slot);

                boolean catchCompletes;
                if (onExit != null) {
                    TryContext catchContext = new TryContext(catchRegion, onExit);
                    contexts.add(catchContext);
                    open(catchRegion);
                    catchCompletes = catchBody(c);
                    close(catchRegion);
                    contexts.remove(contexts.size() - 1);
                } else {
                    catchCompletes = catchBody(c);
                }
                if (catchCompletes) {
                    if (onExit != null) {
                        onExit.run();
                    }
                    if (exitCompletes) {
                        mv.visitJumpInsn(Opcodes.GOTO, end);
                        completes = true;
                    }
                }
            }

            Label anyHandler = null;
            if (onExit != null) {
                anyHandler = new Label();
                mv.visitLabel(anyHandler);
                lastLine = -1;
                int thrown = temp(Type.getObjectType("java/lang/Throwable"));
                mv.visitVarInsn(Opcodes.ASTORE, thrown);
                onExit.run();
                if (exitCompletes) {
                    mv.visitVarInsn(Opcodes.ALOAD, thrown);
                    mv.visitInsn(Opcodes.ATHROW);
                }
            }

            mv.visitLabel(end);
            lastLine = -1;

            // An inner try was emitted before this point and so comes first in the table, as it must.
            for (int i = 0; i < catches.size(); i++) {
                for (Label[] segment : bodyRegion.segments) {
                    for (String type : catches.get(i).exceptionTypes) {
                        mv.visitTryCatchBlock(segment[0], segment[1], handlers.get(i), type);
                    }
                }
            }
            if (anyHandler != null) {
                for (Label[] segment : bodyRegion.segments) {
                    mv.visitTryCatchBlock(segment[0], segment[1], anyHandler, null);
                }
                for (Label[] segment : catchRegion.segments) {
                    mv.visitTryCatchBlock(segment[0], segment[1], anyHandler, null);
                }
            }
            return completes;
        }

        private boolean catchBody(Ir.Catch c) {
            Label from = new Label();
            mv.visitLabel(from);
            VariableRange range = null;
            if (!c.variable.synthetic) {
                range = new VariableRange(c.variable, from);
                variables.add(range);
            }
            boolean completes = stmt(c.body);
            if (range != null) {
                Label to = new Label();
                mv.visitLabel(to);
                range.end = to;
            }
            return completes;
        }

        private boolean synchronizedStmt(Ir.Synchronized s) {
            expr(s.lock, true);
            mv.visitInsn(Opcodes.DUP);
            mv.visitVarInsn(Opcodes.ASTORE, s.lockTemp.slot);
            mv.visitInsn(Opcodes.MONITORENTER);
            Runnable unlock = () -> {
                mv.visitVarInsn(Opcodes.ALOAD, s.lockTemp.slot);
                mv.visitInsn(Opcodes.MONITOREXIT);
            };
            return protect(() -> stmt(s.body), List.of(), unlock, true);
        }

        private boolean switchStmt(Ir.Switch sw) {
            Label end = new Label();
            sw.target.breakLabel = end;
            sw.target.breakUsed = false;

            TreeMap<Integer, Label> byKey = new TreeMap<>();
            Label defaultLabel = end;
            boolean hasDefault = false;
            List<Label> caseLabels = new ArrayList<>();
            for (Ir.SwitchCase c : sw.cases) {
                Label l = new Label();
                caseLabels.add(l);
                if (c.keys.isEmpty()) {
                    defaultLabel = l;
                    hasDefault = true;
                }
                for (Integer k : c.keys) {
                    byKey.put(k, l);
                }
            }

            expr(sw.selector, true);
            if (byKey.isEmpty()) {
                mv.visitInsn(Opcodes.POP);
                mv.visitJumpInsn(Opcodes.GOTO, defaultLabel);
            } else {
                int min = byKey.firstKey();
                int max = byKey.lastKey();
                long span = (long) max - min + 1;
                if (span <= 2L * byKey.size() + 8) {
                    Label[] labels = new Label[(int) span];
                    for (int i = 0; i < span; i++) {
                        Label l = byKey.get(min + i);
                        labels[i] = l == null ? defaultLabel : l;
                    }
                    mv.visitTableSwitchInsn(min, max, defaultLabel, labels);
                } else {
                    int[] keys = new int[byKey.size()];
                    Label[] labels = new Label[byKey.size()];
                    int i = 0;
                    for (var e : byKey.entrySet()) {
                        keys[i] = e.getKey();
                        labels[i++] = e.getValue();
                    }
                    mv.visitLookupSwitchInsn(defaultLabel, keys, labels);
                }
            }

            contexts.add(sw.target);
            List<VariableRange> declared = new ArrayList<>();
            openBlocks.add(declared);
            boolean lastCompletes = true;
            for (int i = 0; i < sw.cases.size(); i++) {
                mv.visitLabel(caseLabels.get(i));
                lastLine = -1;
                lastCompletes = true;
                for (Ir.Stmt s : sw.cases.get(i).body) {
                    if (!lastCompletes) {
                        break;
                    }
                    lastCompletes = stmt(s);
                }
            }
            openBlocks.remove(openBlocks.size() - 1);
            contexts.remove(contexts.size() - 1);
            mv.visitLabel(end);
            lastLine = -1;
            for (VariableRange v : declared) {
                v.end = end;
            }
            return lastCompletes || sw.target.breakUsed || !hasDefault;
        }

        // ------------------------------------------------------------------------------------ conditions

        /** Jumps to {@code target} if the boolean expression evaluates to {@code when}; falls through otherwise. */
        private void jump(Ir.Expr e, boolean when, Label target) {
            if (e instanceof Ir.Const c && c.type.getSort() == Type.BOOLEAN) {
                boolean value = Integer.valueOf(1).equals(c.value);
                if (value == when) {
                    mv.visitJumpInsn(Opcodes.GOTO, target);
                }
            } else if (e instanceof Ir.Not n) {
                jump(n.operand, !when, target);
            } else if (e instanceof Ir.And a) {
                if (when) {
                    Label skip = new Label();
                    jump(a.left, false, skip);
                    jump(a.right, true, target);
                    mv.visitLabel(skip);
                } else {
                    jump(a.left, false, target);
                    jump(a.right, false, target);
                }
            } else if (e instanceof Ir.Or o) {
                if (when) {
                    jump(o.left, true, target);
                    jump(o.right, true, target);
                } else {
                    Label skip = new Label();
                    jump(o.left, true, skip);
                    jump(o.right, false, target);
                    mv.visitLabel(skip);
                }
            } else if (e instanceof Ir.Compare c) {
                compareJump(c, when, target);
            } else if (e instanceof Ir.InstanceOf i && i.binding != null) {
                // Both outcomes must not meet again before the jump: the JVM would no longer know that the
                // variable is set where the value fits.
                Label no = when ? new Label() : target;
                Label yes = new Label();
                expr(i.operand, true);
                mv.visitInsn(Opcodes.DUP);
                mv.visitTypeInsn(Opcodes.INSTANCEOF, i.testType.getInternalName());
                mv.visitJumpInsn(Opcodes.IFNE, yes);
                mv.visitInsn(Opcodes.POP);
                mv.visitJumpInsn(Opcodes.GOTO, no);
                mv.visitLabel(yes);
                mv.visitTypeInsn(Opcodes.CHECKCAST, i.testType.getInternalName());
                mv.visitVarInsn(Opcodes.ASTORE, i.binding.slot);
                if (when) {
                    mv.visitJumpInsn(Opcodes.GOTO, target);
                    mv.visitLabel(no);
                }
            } else {
                expr(e, true);
                mv.visitJumpInsn(when ? Opcodes.IFNE : Opcodes.IFEQ, target);
            }
        }

        private void compareJump(Ir.Compare c, boolean when, Label target) {
            Ir.CompareOp op = when ? c.op : c.op.negate();
            Type t = c.left.type;
            int sort = t.getSort();
            if (sort == Type.OBJECT || sort == Type.ARRAY) {
                if (isNull(c.right)) {
                    expr(c.left, true);
                    mv.visitJumpInsn(op == Ir.CompareOp.EQ ? Opcodes.IFNULL : Opcodes.IFNONNULL, target);
                } else if (isNull(c.left)) {
                    expr(c.right, true);
                    mv.visitJumpInsn(op == Ir.CompareOp.EQ ? Opcodes.IFNULL : Opcodes.IFNONNULL, target);
                } else {
                    expr(c.left, true);
                    expr(c.right, true);
                    mv.visitJumpInsn(op == Ir.CompareOp.EQ ? Opcodes.IF_ACMPEQ : Opcodes.IF_ACMPNE, target);
                }
                return;
            }
            expr(c.left, true);
            expr(c.right, true);
            switch (sort) {
                case Type.LONG:
                    mv.visitInsn(Opcodes.LCMP);
                    mv.visitJumpInsn(zeroJump(op), target);
                    break;
                case Type.FLOAT:
                case Type.DOUBLE: {
                    // A comparison with NaN is false. The instruction is chosen by the comparison as written,
                    // so that NaN leads to false whether the jump is on the comparison or on its negation.
                    boolean less = c.op == Ir.CompareOp.LT || c.op == Ir.CompareOp.LE;
                    if (sort == Type.FLOAT) {
                        mv.visitInsn(less ? Opcodes.FCMPG : Opcodes.FCMPL);
                    } else {
                        mv.visitInsn(less ? Opcodes.DCMPG : Opcodes.DCMPL);
                    }
                    mv.visitJumpInsn(zeroJump(op), target);
                    break;
                }
                default:
                    mv.visitJumpInsn(intJump(op), target);
            }
        }

        private static boolean isNull(Ir.Expr e) {
            return e instanceof Ir.Const c && c.value == null;
        }

        private static int zeroJump(Ir.CompareOp op) {
            switch (op) {
                case EQ: return Opcodes.IFEQ;
                case NE: return Opcodes.IFNE;
                case LT: return Opcodes.IFLT;
                case LE: return Opcodes.IFLE;
                case GT: return Opcodes.IFGT;
                default: return Opcodes.IFGE;
            }
        }

        private static int intJump(Ir.CompareOp op) {
            switch (op) {
                case EQ: return Opcodes.IF_ICMPEQ;
                case NE: return Opcodes.IF_ICMPNE;
                case LT: return Opcodes.IF_ICMPLT;
                case LE: return Opcodes.IF_ICMPLE;
                case GT: return Opcodes.IF_ICMPGT;
                default: return Opcodes.IF_ICMPGE;
            }
        }

        // ----------------------------------------------------------------------------------- expressions

        /** Emits an expression. With {@code needValue} false its value, if it has one, is not left on the stack. */
        private void expr(Ir.Expr e, boolean needValue) {
            if (e instanceof Ir.Const c) {
                if (needValue) {
                    constant(c);
                }
            } else if (e instanceof Ir.LocalLoad l) {
                if (needValue) {
                    mv.visitVarInsn(l.type.getOpcode(Opcodes.ILOAD), l.local.slot);
                }
            } else if (e instanceof Ir.LocalStore s) {
                expr(s.value, true);
                if (needValue) {
                    dup(s.type);
                }
                mv.visitVarInsn(s.type.getOpcode(Opcodes.ISTORE), s.local.slot);
            } else if (e instanceof Ir.LocalInc i) {
                if (needValue && i.post) {
                    mv.visitVarInsn(Opcodes.ILOAD, i.local.slot);
                }
                mv.visitIincInsn(i.local.slot, i.delta);
                if (needValue && !i.post) {
                    mv.visitVarInsn(Opcodes.ILOAD, i.local.slot);
                }
            } else if (e instanceof Ir.FieldLoad f) {
                if (f.receiver != null) {
                    expr(f.receiver, true);
                }
                line(e.line);
                mv.visitFieldInsn(f.receiver == null ? Opcodes.GETSTATIC : Opcodes.GETFIELD, f.owner, f.name, f.fieldType.getDescriptor());
                drop(e.type, needValue);
            } else if (e instanceof Ir.FieldStore f) {
                if (f.receiver != null) {
                    expr(f.receiver, true);
                    expr(f.value, true);
                    if (needValue) {
                        mv.visitInsn(f.type.getSize() == 2 ? Opcodes.DUP2_X1 : Opcodes.DUP_X1);
                    }
                    mv.visitFieldInsn(Opcodes.PUTFIELD, f.owner, f.name, f.type.getDescriptor());
                } else {
                    expr(f.value, true);
                    if (needValue) {
                        dup(f.type);
                    }
                    mv.visitFieldInsn(Opcodes.PUTSTATIC, f.owner, f.name, f.type.getDescriptor());
                }
            } else if (e instanceof Ir.ArrayLoad a) {
                expr(a.array, true);
                expr(a.index, true);
                line(e.line);
                mv.visitInsn(a.type.getOpcode(Opcodes.IALOAD));
                drop(e.type, needValue);
            } else if (e instanceof Ir.ArrayStore a) {
                expr(a.array, true);
                expr(a.index, true);
                expr(a.value, true);
                if (needValue) {
                    mv.visitInsn(a.type.getSize() == 2 ? Opcodes.DUP2_X2 : Opcodes.DUP_X2);
                }
                mv.visitInsn(a.type.getOpcode(Opcodes.IASTORE));
            } else if (e instanceof Ir.ArrayLength a) {
                expr(a.array, true);
                mv.visitInsn(Opcodes.ARRAYLENGTH);
                drop(e.type, needValue);
            } else if (e instanceof Ir.NewArray n) {
                newArray(n);
                drop(e.type, needValue);
            } else if (e instanceof Ir.ArrayInit a) {
                arrayInit(a);
                drop(e.type, needValue);
            } else if (e instanceof Ir.Call c) {
                call(c);
                drop(e.type, needValue);
            } else if (e instanceof Ir.New n) {
                mv.visitTypeInsn(Opcodes.NEW, n.owner);
                if (needValue) {
                    mv.visitInsn(Opcodes.DUP);
                }
                for (Ir.Expr a : n.args) {
                    expr(a, true);
                }
                line(e.line);
                mv.visitMethodInsn(Opcodes.INVOKESPECIAL, n.owner, "<init>", n.descriptor, false);
            } else if (e instanceof Ir.Dynamic d) {
                for (Ir.Expr a : d.args) {
                    expr(a, true);
                }
                line(e.line);
                mv.visitInvokeDynamicInsn(d.name, d.descriptor, d.bootstrap, d.bootstrapArgs);
                drop(e.type, needValue);
            } else if (e instanceof Ir.Unary u) {
                expr(u.operand, true);
                if (u.op == Ir.UnaryOp.NEG) {
                    mv.visitInsn(u.type.getOpcode(Opcodes.INEG));
                } else if (u.type.getSort() == Type.LONG) {
                    mv.visitLdcInsn(-1L);
                    mv.visitInsn(Opcodes.LXOR);
                } else {
                    mv.visitInsn(Opcodes.ICONST_M1);
                    mv.visitInsn(Opcodes.IXOR);
                }
                drop(e.type, needValue);
            } else if (e instanceof Ir.Binary b) {
                expr(b.left, true);
                expr(b.right, true);
                line(e.line);
                mv.visitInsn(b.type.getOpcode(binaryOpcode(b.op)));
                drop(e.type, needValue);
            } else if (e instanceof Ir.Compare || e instanceof Ir.And || e instanceof Ir.Or || e instanceof Ir.Not) {
                Label isFalse = new Label();
                Label end = new Label();
                jump(e, false, isFalse);
                mv.visitInsn(Opcodes.ICONST_1);
                mv.visitJumpInsn(Opcodes.GOTO, end);
                mv.visitLabel(isFalse);
                mv.visitInsn(Opcodes.ICONST_0);
                mv.visitLabel(end);
                drop(e.type, needValue);
            } else if (e instanceof Ir.Conditional c) {
                Label otherwise = new Label();
                Label end = new Label();
                jump(c.condition, false, otherwise);
                expr(c.whenTrue, needValue);
                mv.visitJumpInsn(Opcodes.GOTO, end);
                mv.visitLabel(otherwise);
                expr(c.whenFalse, needValue);
                mv.visitLabel(end);
            } else if (e instanceof Ir.Cast c) {
                expr(c.operand, true);
                cast(c.operand.type, c.type);
                drop(e.type, needValue);
            } else if (e instanceof Ir.InstanceOf i) {
                instanceOf(i);
                drop(e.type, needValue);
            } else if (e instanceof Ir.Concat c) {
                concat(c);
                drop(e.type, needValue);
            } else if (e instanceof Ir.Seq s) {
                List<VariableRange> declared = new ArrayList<>();
                openBlocks.add(declared);
                for (Ir.Stmt st : s.statements) {
                    stmt(st);
                }
                if (s.result != null) {
                    expr(s.result, needValue);
                }
                openBlocks.remove(openBlocks.size() - 1);
                if (!declared.isEmpty()) {
                    Label end = new Label();
                    mv.visitLabel(end);
                    for (VariableRange v : declared) {
                        v.end = end;
                    }
                }
            } else {
                throw new IllegalStateException("Unknown expression " + e.getClass().getName());
            }
        }

        private void dup(Type t) {
            mv.visitInsn(t.getSize() == 2 ? Opcodes.DUP2 : Opcodes.DUP);
        }

        private void drop(Type t, boolean needValue) {
            if (!needValue && t.getSort() != Type.VOID) {
                mv.visitInsn(t.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP);
            }
        }

        private void constant(Ir.Const c) {
            Object v = c.value;
            if (v == null) {
                mv.visitInsn(Opcodes.ACONST_NULL);
            } else if (v instanceof Integer i) {
                if (i >= -1 && i <= 5) {
                    mv.visitInsn(Opcodes.ICONST_0 + i);
                } else if (i >= Byte.MIN_VALUE && i <= Byte.MAX_VALUE) {
                    mv.visitIntInsn(Opcodes.BIPUSH, i);
                } else if (i >= Short.MIN_VALUE && i <= Short.MAX_VALUE) {
                    mv.visitIntInsn(Opcodes.SIPUSH, i);
                } else {
                    mv.visitLdcInsn(i);
                }
            } else if (v instanceof Long l) {
                if (l == 0L || l == 1L) {
                    mv.visitInsn(Opcodes.LCONST_0 + (int) (long) l);
                } else {
                    mv.visitLdcInsn(l);
                }
            } else if (v instanceof Float f) {
                // 0.0f and -0.0f are equal but not the same value, so the bits are compared.
                int bits = Float.floatToIntBits(f);
                if (bits == 0) {
                    mv.visitInsn(Opcodes.FCONST_0);
                } else if (bits == Float.floatToIntBits(1f)) {
                    mv.visitInsn(Opcodes.FCONST_1);
                } else if (bits == Float.floatToIntBits(2f)) {
                    mv.visitInsn(Opcodes.FCONST_2);
                } else {
                    mv.visitLdcInsn(f);
                }
            } else if (v instanceof Double d) {
                long bits = Double.doubleToLongBits(d);
                if (bits == 0L) {
                    mv.visitInsn(Opcodes.DCONST_0);
                } else if (bits == Double.doubleToLongBits(1d)) {
                    mv.visitInsn(Opcodes.DCONST_1);
                } else {
                    mv.visitLdcInsn(d);
                }
            } else if (v instanceof String || v instanceof Type) {
                mv.visitLdcInsn(v);
            } else {
                throw new IllegalStateException("Not a constant: " + v.getClass().getName());
            }
        }

        private static int binaryOpcode(Ir.BinaryOp op) {
            switch (op) {
                case ADD: return Opcodes.IADD;
                case SUB: return Opcodes.ISUB;
                case MUL: return Opcodes.IMUL;
                case DIV: return Opcodes.IDIV;
                case REM: return Opcodes.IREM;
                case AND: return Opcodes.IAND;
                case OR: return Opcodes.IOR;
                case XOR: return Opcodes.IXOR;
                case SHL: return Opcodes.ISHL;
                case SHR: return Opcodes.ISHR;
                default: return Opcodes.IUSHR;
            }
        }

        private void call(Ir.Call c) {
            if (c.receiver != null) {
                expr(c.receiver, true);
            }
            for (Ir.Expr a : c.args) {
                expr(a, true);
            }
            line(c.line);
            int opcode;
            switch (c.kind) {
                case STATIC: opcode = Opcodes.INVOKESTATIC; break;
                case INTERFACE: opcode = Opcodes.INVOKEINTERFACE; break;
                case SPECIAL: opcode = Opcodes.INVOKESPECIAL; break;
                default: opcode = Opcodes.INVOKEVIRTUAL;
            }
            mv.visitMethodInsn(opcode, c.owner, c.name, c.descriptor, c.ownerIsInterface);
        }

        private void newArray(Ir.NewArray n) {
            for (Ir.Expr d : n.dimensions) {
                expr(d, true);
            }
            if (n.dimensions.size() > 1) {
                mv.visitMultiANewArrayInsn(n.type.getDescriptor(), n.dimensions.size());
            } else {
                newArrayOf(elementType(n.type));
            }
        }

        private static Type elementType(Type arrayType) {
            return Type.getType(arrayType.getDescriptor().substring(1));
        }

        private void newArrayOf(Type element) {
            switch (element.getSort()) {
                case Type.BOOLEAN: mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_BOOLEAN); break;
                case Type.CHAR: mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_CHAR); break;
                case Type.BYTE: mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_BYTE); break;
                case Type.SHORT: mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_SHORT); break;
                case Type.INT: mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_INT); break;
                case Type.LONG: mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_LONG); break;
                case Type.FLOAT: mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_FLOAT); break;
                case Type.DOUBLE: mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_DOUBLE); break;
                default: mv.visitTypeInsn(Opcodes.ANEWARRAY, element.getInternalName());
            }
        }

        private void arrayInit(Ir.ArrayInit a) {
            Type element = elementType(a.type);
            constant(new Ir.Const(a.elements.size(), Type.INT_TYPE));
            newArrayOf(element);
            for (int i = 0; i < a.elements.size(); i++) {
                mv.visitInsn(Opcodes.DUP);
                constant(new Ir.Const(i, Type.INT_TYPE));
                expr(a.elements.get(i), true);
                mv.visitInsn(element.getOpcode(Opcodes.IASTORE));
            }
        }

        private void instanceOf(Ir.InstanceOf i) {
            expr(i.operand, true);
            if (i.binding == null) {
                mv.visitTypeInsn(Opcodes.INSTANCEOF, i.testType.getInternalName());
                return;
            }
            Label no = new Label();
            Label end = new Label();
            mv.visitInsn(Opcodes.DUP);
            mv.visitTypeInsn(Opcodes.INSTANCEOF, i.testType.getInternalName());
            mv.visitJumpInsn(Opcodes.IFEQ, no);
            mv.visitTypeInsn(Opcodes.CHECKCAST, i.testType.getInternalName());
            mv.visitVarInsn(Opcodes.ASTORE, i.binding.slot);
            mv.visitInsn(Opcodes.ICONST_1);
            mv.visitJumpInsn(Opcodes.GOTO, end);
            mv.visitLabel(no);
            mv.visitInsn(Opcodes.POP);
            // Nothing reads the variable where the test fails, but the verifier only sees that both ways meet.
            mv.visitInsn(Opcodes.ACONST_NULL);
            mv.visitVarInsn(Opcodes.ASTORE, i.binding.slot);
            mv.visitInsn(Opcodes.ICONST_0);
            mv.visitLabel(end);
        }

        private void concat(Ir.Concat c) {
            mv.visitTypeInsn(Opcodes.NEW, STRING_BUILDER);
            mv.visitInsn(Opcodes.DUP);
            mv.visitMethodInsn(Opcodes.INVOKESPECIAL, STRING_BUILDER, "<init>", "()V", false);
            for (Ir.Expr part : c.parts) {
                expr(part, true);
                String arg;
                switch (part.type.getSort()) {
                    case Type.BOOLEAN: arg = "Z"; break;
                    case Type.CHAR: arg = "C"; break;
                    case Type.BYTE:
                    case Type.SHORT:
                    case Type.INT: arg = "I"; break;
                    case Type.LONG: arg = "J"; break;
                    case Type.FLOAT: arg = "F"; break;
                    case Type.DOUBLE: arg = "D"; break;
                    default:
                        arg = "java/lang/String".equals(part.type.getInternalName()) ? "Ljava/lang/String;" : "Ljava/lang/Object;";
                }
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, STRING_BUILDER, "append", "(" + arg + ")Ljava/lang/StringBuilder;", false);
            }
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, STRING_BUILDER, "toString", "()Ljava/lang/String;", false);
        }

        /** A conversion between primitive types, or a checked cast between reference types. */
        private void cast(Type from, Type to) {
            int f = from.getSort();
            int t = to.getSort();
            boolean fromRef = f == Type.OBJECT || f == Type.ARRAY;
            boolean toRef = t == Type.OBJECT || t == Type.ARRAY;
            if (fromRef && toRef) {
                if (!OBJECT.equals(to.getInternalName())) {
                    mv.visitTypeInsn(Opcodes.CHECKCAST, to.getInternalName());
                }
                return;
            }
            if (fromRef || toRef) {
                throw new IllegalStateException("A cast between " + from + " and " + to + " needs boxing, which the IR spells out");
            }
            // boolean, byte, char, short and int are all ints on the stack
            int stack = f == Type.LONG || f == Type.FLOAT || f == Type.DOUBLE ? f : Type.INT;
            switch (t) {
                case Type.LONG:
                    if (stack == Type.INT) mv.visitInsn(Opcodes.I2L);
                    else if (stack == Type.FLOAT) mv.visitInsn(Opcodes.F2L);
                    else if (stack == Type.DOUBLE) mv.visitInsn(Opcodes.D2L);
                    return;
                case Type.FLOAT:
                    if (stack == Type.INT) mv.visitInsn(Opcodes.I2F);
                    else if (stack == Type.LONG) mv.visitInsn(Opcodes.L2F);
                    else if (stack == Type.DOUBLE) mv.visitInsn(Opcodes.D2F);
                    return;
                case Type.DOUBLE:
                    if (stack == Type.INT) mv.visitInsn(Opcodes.I2D);
                    else if (stack == Type.LONG) mv.visitInsn(Opcodes.L2D);
                    else if (stack == Type.FLOAT) mv.visitInsn(Opcodes.F2D);
                    return;
                default:
                    if (stack == Type.LONG) mv.visitInsn(Opcodes.L2I);
                    else if (stack == Type.FLOAT) mv.visitInsn(Opcodes.F2I);
                    else if (stack == Type.DOUBLE) mv.visitInsn(Opcodes.D2I);
                    if (t == Type.BYTE && f != Type.BYTE) {
                        mv.visitInsn(Opcodes.I2B);
                    } else if (t == Type.CHAR && f != Type.CHAR) {
                        mv.visitInsn(Opcodes.I2C);
                    } else if (t == Type.SHORT && f != Type.SHORT && f != Type.BYTE) {
                        mv.visitInsn(Opcodes.I2S);
                    }
            }
        }
    }
}
