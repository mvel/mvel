package org.mvel3.bytecode;

import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks the rules of Java that depend on how control flows through a method, and that the JVM does not check
 * or checks only by refusing the class:
 * <ul>
 * <li>every statement can be reached, and a method that returns a value does not run off its end (JLS 14.22);</li>
 * <li>a variable has a value before it is read (JLS 16);</li>
 * <li>a final variable, and one that a lambda uses, is assigned only once (JLS 4.12.4);</li>
 * <li>a checked exception is caught or declared, and one that is caught can be thrown (JLS 11.2).</li>
 * </ul>
 *
 * <p>A program that breaks a rule is not reported here. Like everything the backend does not take, it ends in
 * an {@link UnsupportedConstructException}, and javac, which gets the unit next, says what is wrong.
 *
 * <p>Where an exact answer would need more than is known, the check errs towards refusing: that costs a run
 * of javac, while the other error would let an invalid program through.
 */
final class Flow {

    private static final String THROWABLE = "java/lang/Throwable";
    private static final String EXCEPTION = "java/lang/Exception";

    private final ClassHierarchy hierarchy;

    /** What is known of the variables at one point of the method. */
    private static final class State {
        /** The variables that certainly have a value; null where control never arrives, of which everything is true. */
        Set<Ir.Local> assigned;
        /** The variables that may have a value. */
        final Set<Ir.Local> touched;

        State(Set<Ir.Local> assigned, Set<Ir.Local> touched) {
            this.assigned = assigned;
            this.touched = touched;
        }

        static State unreachable() {
            return new State(null, new HashSet<>());
        }

        State copy() {
            return new State(assigned == null ? null : new HashSet<>(assigned), new HashSet<>(touched));
        }

        State join(State other) {
            Set<Ir.Local> both;
            if (assigned == null || other.assigned == null) {
                Set<Ir.Local> one = assigned == null ? other.assigned : assigned;
                both = one == null ? null : new HashSet<>(one);
            } else {
                both = new HashSet<>(assigned);
                both.retainAll(other.assigned);
            }
            Set<Ir.Local> any = new HashSet<>(touched);
            any.addAll(other.touched);
            return new State(both, any);
        }

        void assign(Ir.Local l) {
            if (assigned != null) {
                assigned.add(l);
            }
            touched.add(l);
        }
    }

    /** A jump out of or back into a statement, with the state in which it is made. */
    private static final class Jump {
        final Ir.JumpTarget target;
        final boolean isBreak;
        final State state;

        Jump(Ir.JumpTarget target, boolean isBreak, State state) {
            this.target = target;
            this.isBreak = isBreak;
            this.state = state;
        }
    }

    private State now;
    private List<Jump> jumps;
    /** Every assignment so far, in order. */
    private List<Ir.Local> assignments;
    /** The variables that are assigned where they may already have a value: neither final nor effectively final. */
    private Set<Ir.Local> changed;
    /** The variables that must not be {@link #changed}. */
    private Set<Ir.Local> mustNotChange;
    private Map<Ir.Local, Integer> declaredInLoop;
    private int loopDepth;
    private Ir.ClassDef cls;
    /** While a constructor is looked at: the final fields of the class, each as a variable that it has to set once. */
    private Map<String, Ir.Local> finalFields = Map.of();
    /** Whether the class runs a script. */
    private boolean isEvaluator;
    /** The checked exceptions that the statements so far can throw, inside the try being looked at. */
    private Set<String> thrown;
    /** For the variable of a catch clause: the checked exceptions it can hold, which throwing it again throws. */
    private Map<Ir.Local, Set<String>> caught;

    Flow(ClassHierarchy hierarchy) {
        this.hierarchy = hierarchy;
    }

    void check(Ir.ClassDef cls) {
        this.cls = cls;
        isEvaluator = cls.interfaces.contains("org/mvel3/Evaluator");
        for (Ir.MethodDef m : cls.methods) {
            if (m.body != null) {
                check(m);
            }
        }
    }

    private void check(Ir.MethodDef m) {
        now = new State(new HashSet<>(), new HashSet<>());
        jumps = new ArrayList<>();
        assignments = new ArrayList<>();
        changed = Collections.newSetFromMap(new IdentityHashMap<>());
        mustNotChange = Collections.newSetFromMap(new IdentityHashMap<>());
        declaredInLoop = new IdentityHashMap<>();
        loopDepth = 0;
        thrown = new LinkedHashSet<>();
        caught = new IdentityHashMap<>();
        for (Ir.Local p : m.params) {
            declare(p);
            now.assign(p);
        }
        finalFields = new LinkedHashMap<>();
        for (Ir.FieldDef f : m.name.equals("<init>") ? cls.fields : List.<Ir.FieldDef>of()) {
            if ((f.access & (Opcodes.ACC_FINAL | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC)) == Opcodes.ACC_FINAL) {
                Ir.Local field = new Ir.Local(f.name, Type.getType(f.descriptor), -1, false);
                field.isFinal = true;
                declare(field);
                finalFields.put(f.name, field);
            }
        }
        if (stmt(m.body)) {
            if (Type.getReturnType(m.descriptor).getSort() != Type.VOID) {
                throw broken("missing return", m.name);
            }
            finalFields.values().forEach(this::read);
        }
        for (Ir.Local l : declaredInLoop.keySet()) {
            if (l.isEffectivelyFinal) {
                mustNotChange.add(l);
            }
        }
        for (Ir.Local l : mustNotChange) {
            if (changed.contains(l)) {
                throw broken("assignment to a final or captured variable", l.name);
            }
        }
        if (isEvaluator && m.lambdaExceptions == null && m.name.startsWith("eval")) {
            // A script may throw any exception, although it cannot declare them. See KieMemoryCompiler. The JVM
            // does not know about checked exceptions, so nothing has to be done for it here.
            return;
        }
        List<String> declared = m.lambdaExceptions != null ? m.lambdaExceptions : m.exceptions;
        for (String t : thrown) {
            if (!isCaught(t, declared)) {
                throw broken("checked exception that is not caught", t);
            }
        }
    }

    private static UnsupportedConstructException broken(String rule, String detail) {
        return new UnsupportedConstructException(rule, detail);
    }

    // ----------------------------------------------------------------------------------------- variables

    private void declare(Ir.Local l) {
        if (!l.synthetic) {
            declaredInLoop.put(l, loopDepth);
            if (l.isFinal) {
                mustNotChange.add(l);
            }
        }
    }

    private void assign(Ir.Local l) {
        if (l.synthetic) {
            if (l.isResult) {
                now.assign(l);
            }
            return;
        }
        // Inside a loop that the variable was declared outside of, the assignment may run again.
        if (now.touched.contains(l) || declaredInLoop.getOrDefault(l, 0) < loopDepth) {
            changed.add(l);
        }
        now.assign(l);
        assignments.add(l);
    }

    /** A class uses the variables: they have a value, and it does not change. */
    private void capture(List<Ir.Local> variables) {
        for (Ir.Local l : variables) {
            read(l);
            if (!l.synthetic) {
                mustNotChange.add(l);
            }
        }
    }

    /** The final field that a constructor reads or sets, as a variable; null if it is not one of the object it creates. */
    private Ir.Local finalField(String owner, String name, Ir.Expr receiver) {
        boolean isOwn = owner.equals(cls.name) && receiver instanceof Ir.LocalLoad
                        && ((Ir.LocalLoad) receiver).local.synthetic && ((Ir.LocalLoad) receiver).local.name.equals("this");
        return isOwn ? finalFields.get(name) : null;
    }

    private void read(Ir.Local l) {
        if ((!l.synthetic || l.isResult) && now.assigned != null && !now.assigned.contains(l)) {
            throw broken("variable without a value", l.name);
        }
    }

    // ---------------------------------------------------------------------------------------- statements

    /** @return whether the statement can complete normally */
    private boolean stmt(Ir.Stmt s) {
        if (s instanceof Ir.Block) {
            return all(((Ir.Block) s).statements);
        } else if (s instanceof Ir.Group) {
            return all(((Ir.Group) s).statements);
        } else if (s instanceof Ir.ExprStmt) {
            expr(((Ir.ExprStmt) s).expr);
            return true;
        } else if (s instanceof Ir.LocalClass) {
            capture(((Ir.LocalClass) s).captured);
            return true;
        } else if (s instanceof Ir.LocalDecl) {
            Ir.LocalDecl d = (Ir.LocalDecl) s;
            declare(d.local);
            if (d.init != null) {
                expr(d.init);
                assign(d.local);
            }
            return true;
        } else if (s instanceof Ir.If) {
            return ifStmt((Ir.If) s);
        } else if (s instanceof Ir.Loop) {
            return loop((Ir.Loop) s);
        } else if (s instanceof Ir.Labeled) {
            Ir.Labeled l = (Ir.Labeled) s;
            boolean completes = stmt(l.body);
            State broken = arrivals(l.target, true);
            if (broken != null) {
                now = now.join(broken);
            }
            return completes || broken != null;
        } else if (s instanceof Ir.Break) {
            return leave(new Jump(((Ir.Break) s).target, true, now));
        } else if (s instanceof Ir.Continue) {
            return leave(new Jump(((Ir.Continue) s).target, false, now));
        } else if (s instanceof Ir.Return) {
            Ir.Return r = (Ir.Return) s;
            if (r.value != null) {
                expr(r.value);
            }
            finalFields.values().forEach(this::read); // the constructor ends here
            now = State.unreachable();
            return false;
        } else if (s instanceof Ir.Throw) {
            throwStmt((Ir.Throw) s);
            now = State.unreachable();
            return false;
        } else if (s instanceof Ir.Try) {
            return tryStmt((Ir.Try) s);
        } else if (s instanceof Ir.Switch) {
            return switchStmt((Ir.Switch) s);
        } else if (s instanceof Ir.Synchronized) {
            expr(((Ir.Synchronized) s).lock);
            return stmt(((Ir.Synchronized) s).body);
        }
        throw new IllegalStateException("Unknown statement " + s.getClass().getName());
    }

    private boolean all(List<Ir.Stmt> statements) {
        boolean completes = true;
        for (Ir.Stmt s : statements) {
            if (!completes) {
                if (s instanceof Ir.Break && ((Ir.Break) s).implicit) {
                    continue; // the end of a case with an arrow, which nobody wrote
                }
                throw broken("statement that is never reached", "line " + s.line);
            }
            completes = stmt(s);
        }
        return completes;
    }

    private boolean leave(Jump jump) {
        jumps.add(jump);
        now = State.unreachable();
        return false;
    }

    /** The state in which the breaks out of, or the continues of, a statement arrive; null if there are none. */
    private State arrivals(Ir.JumpTarget target, boolean isBreak) {
        State result = null;
        for (int i = jumps.size() - 1; i >= 0; i--) {
            Jump j = jumps.get(i);
            if (j.target == target && j.isBreak == isBreak) {
                result = result == null ? j.state : result.join(j.state);
                jumps.remove(i);
            }
        }
        return result;
    }

    private boolean ifStmt(Ir.If i) {
        Outcome condition = condition(i.condition);
        now = condition.whenTrue;
        boolean thenCompletes = stmt(i.thenStmt);
        State afterThen = now;
        now = condition.whenFalse;
        // An if without an else counts as one that can complete, whatever the condition (JLS 14.22).
        boolean elseCompletes = i.elseStmt == null || stmt(i.elseStmt);
        now = afterThen.join(now);
        return thenCompletes || elseCompletes;
    }

    private boolean loop(Ir.Loop l) {
        for (Ir.Stmt s : l.init) {
            stmt(s);
        }
        if (l.condition != null && Constants.isPossible(l.condition)) {
            throw broken("loop on what may be a constant", "line " + l.line);
        }
        Ir.Const constant = l.condition == null ? null : Constants.of(l.condition);
        boolean endless = l.condition == null || Constants.isTrue(constant);
        loopDepth++;
        boolean completes;
        State after;
        if (l.testFirst) {
            if (Constants.isFalse(constant)) {
                throw broken("statement that is never reached", "line " + l.line);
            }
            if (l.condition == null) {
                after = State.unreachable();
            } else {
                Outcome condition = condition(l.condition);
                now = condition.whenTrue;
                after = condition.whenFalse;
            }
            stmt(l.body);
            State continued = arrivals(l.target, false);
            if (continued != null) {
                now = now.join(continued);
            }
            for (Ir.Stmt s : l.update) {
                stmt(s);
            }
            completes = !endless;
        } else {
            boolean bodyCompletes = stmt(l.body);
            State continued = arrivals(l.target, false);
            if (continued != null) {
                now = now.join(continued);
                bodyCompletes = true;
            }
            after = condition(l.condition).whenFalse;
            completes = bodyCompletes && !endless;
        }
        loopDepth--;
        State broken = arrivals(l.target, true);
        now = broken == null ? after : after.join(broken);
        return completes || broken != null;
    }

    private boolean switchStmt(Ir.Switch sw) {
        expr(sw.selector);
        State start = now;
        now = State.unreachable();
        boolean completes = true;
        boolean hasDefault = false;
        for (Ir.SwitchCase c : sw.cases) {
            hasDefault |= c.keys.isEmpty();
            now = now.join(start);
            completes = all(c.body);
        }
        if (!hasDefault) {
            now = now.join(start);
        }
        State broken = arrivals(sw.target, true);
        if (broken != null) {
            now = now.join(broken);
        }
        return completes || !hasDefault || broken != null;
    }

    private boolean tryStmt(Ir.Try t) {
        State start = now.copy();
        int firstAssignment = assignments.size();
        int firstJump = jumps.size();
        Set<String> outer = thrown;

        thrown = new LinkedHashSet<>();
        boolean completes = stmt(t.body);
        State end = now;
        Set<String> inBody = thrown;

        Set<String> leaving = new LinkedHashSet<>();
        List<String> handled = new ArrayList<>();
        for (Ir.Catch c : t.catches) {
            now = interrupted(start, firstAssignment);
            declare(c.variable);
            now.assign(c.variable);
            caught.put(c.variable, caughtBy(c, inBody, handled));
            thrown = new LinkedHashSet<>();
            completes |= stmt(c.body);
            end = end.join(now);
            leaving.addAll(thrown);
            handled.addAll(c.exceptionTypes);
        }
        for (String type : inBody) {
            if (!isCaught(type, handled)) {
                leaving.add(type);
            }
        }

        if (t.finallyBlock == null) {
            now = end;
        } else {
            now = interrupted(start, firstAssignment);
            int inFinally = assignments.size();
            int jumpsInFinally = jumps.size();
            thrown = new LinkedHashSet<>();
            t.finallyCompletes = stmt(t.finallyBlock);
            if (t.finallyCompletes) {
                // What the finally block does has been done after the try, whichever way control left it.
                List<Ir.Local> done = assignments.subList(inFinally, assignments.size());
                for (int i = firstJump; i < jumpsInFinally; i++) {
                    follow(jumps.get(i).state, now, done);
                }
                follow(end, now, done);
                now = end;
                leaving.addAll(thrown);
            } else {
                // Nothing gets past it: no jump, no exception, no value.
                jumps.subList(firstJump, jumpsInFinally).clear();
                leaving = thrown;
                now = State.unreachable();
                completes = false;
            }
        }
        thrown = outer;
        thrown.addAll(leaving);
        return completes;
    }

    /** The state in which a catch clause or a finally block starts: any part of the try may have run. */
    private State interrupted(State start, int firstAssignment) {
        State s = start.copy();
        s.touched.addAll(assignments.subList(firstAssignment, assignments.size()));
        return s;
    }

    private static void follow(State state, State afterFinally, Collection<Ir.Local> assignedThere) {
        if (state.assigned != null && afterFinally.assigned != null) {
            state.assigned.addAll(afterFinally.assigned);
        }
        state.touched.addAll(assignedThere);
    }

    // ---------------------------------------------------------------------------------------- exceptions

    private void throwStmt(Ir.Throw t) {
        expr(t.exception);
        if (t.exception instanceof Ir.Const) {
            return; // throw null
        }
        if (t.exception instanceof Ir.LocalLoad) {
            Ir.Local l = ((Ir.LocalLoad) t.exception).local;
            Set<String> held = caught.get(l);
            if (held != null) {
                mustNotChange.add(l);
                thrown.addAll(held);
                return;
            }
        }
        raise(t.exception.type.getInternalName());
    }

    private void raise(String type) {
        if (hierarchy.isChecked(type)) {
            thrown.add(type);
        }
    }

    private boolean isCaught(String type, Collection<String> by) {
        return by.stream().anyMatch(b -> hierarchy.isSubtype(type, b));
    }

    /** The checked exceptions of a try that arrive in one of its catch clauses. */
    private Set<String> caughtBy(Ir.Catch c, Set<String> inBody, List<String> handled) {
        Set<String> result = new LinkedHashSet<>();
        for (String type : c.exceptionTypes) {
            if (isCaught(type, handled)) {
                throw broken("exception that is caught twice", type);
            }
            for (String other : c.exceptionTypes) {
                if (other != type && hierarchy.isSubtype(other, type)) {
                    throw broken("exceptions of one catch that include each other", type);
                }
            }
            boolean possible = !hierarchy.isChecked(type) || type.equals(EXCEPTION) || type.equals(THROWABLE);
            for (String t : inBody) {
                if (isCaught(t, handled)) {
                    continue;
                }
                if (hierarchy.isSubtype(t, type)) {
                    result.add(t);
                    possible = true;
                } else if (hierarchy.isSubtype(type, t)) {
                    if (hierarchy.isChecked(type)) {
                        result.add(type);
                    }
                    possible = true;
                }
            }
            if (!possible) {
                throw broken("exception that is caught but never thrown", type);
            }
        }
        return result;
    }

    // --------------------------------------------------------------------------------------- expressions

    /** The states after a condition that turned out true, and one that turned out false. */
    private static final class Outcome {
        final State whenTrue;
        final State whenFalse;

        Outcome(State whenTrue, State whenFalse) {
            this.whenTrue = whenTrue;
            this.whenFalse = whenFalse;
        }
    }

    private Outcome condition(Ir.Expr e) {
        Ir.Const constant = Constants.of(e);
        if (constant != null) {
            expr(e);
            return Constants.isTrue(constant) ? new Outcome(now, State.unreachable()) : new Outcome(State.unreachable(), now);
        }
        if (e instanceof Ir.Not) {
            Outcome o = condition(((Ir.Not) e).operand);
            return new Outcome(o.whenFalse, o.whenTrue);
        }
        if (e instanceof Ir.And) {
            Outcome left = condition(((Ir.And) e).left);
            now = left.whenTrue;
            Outcome right = condition(((Ir.And) e).right);
            return new Outcome(right.whenTrue, left.whenFalse.join(right.whenFalse));
        }
        if (e instanceof Ir.Or) {
            Outcome left = condition(((Ir.Or) e).left);
            now = left.whenFalse;
            Outcome right = condition(((Ir.Or) e).right);
            return new Outcome(left.whenTrue.join(right.whenTrue), right.whenFalse);
        }
        if (e instanceof Ir.Conditional && e.type.getSort() == Type.BOOLEAN) {
            Ir.Conditional c = (Ir.Conditional) e;
            Outcome test = condition(c.condition);
            now = test.whenTrue;
            Outcome a = condition(c.whenTrue);
            now = test.whenFalse;
            Outcome b = condition(c.whenFalse);
            return new Outcome(a.whenTrue.join(b.whenTrue), a.whenFalse.join(b.whenFalse));
        }
        if (e instanceof Ir.InstanceOf && ((Ir.InstanceOf) e).binding != null) {
            Ir.InstanceOf i = (Ir.InstanceOf) e;
            expr(i.operand);
            State whenFalse = now.copy();
            declare(i.binding);
            now.assign(i.binding);
            return new Outcome(now, whenFalse);
        }
        expr(e);
        return new Outcome(now, now.copy());
    }

    private void expr(Ir.Expr e) {
        if (e instanceof Ir.Const) {
            return;
        }
        if (e instanceof Ir.LocalLoad) {
            read(((Ir.LocalLoad) e).local);
        } else if (e instanceof Ir.LocalStore) {
            expr(((Ir.LocalStore) e).value);
            assign(((Ir.LocalStore) e).local);
        } else if (e instanceof Ir.LocalInc) {
            read(((Ir.LocalInc) e).local);
            changed.add(((Ir.LocalInc) e).local);
        } else if (e instanceof Ir.FieldLoad) {
            Ir.FieldLoad f = (Ir.FieldLoad) e;
            optional(f.receiver);
            Ir.Local field = finalField(f.owner, f.name, f.receiver);
            if (field != null) {
                read(field);
            }
        } else if (e instanceof Ir.FieldStore) {
            Ir.FieldStore f = (Ir.FieldStore) e;
            optional(f.receiver);
            expr(f.value);
            Ir.Local field = finalField(f.owner, f.name, f.receiver);
            if (field != null) {
                assign(field);
            }
        } else if (e instanceof Ir.ArrayLoad) {
            expr(((Ir.ArrayLoad) e).array);
            expr(((Ir.ArrayLoad) e).index);
        } else if (e instanceof Ir.ArrayStore) {
            expr(((Ir.ArrayStore) e).array);
            expr(((Ir.ArrayStore) e).index);
            expr(((Ir.ArrayStore) e).value);
        } else if (e instanceof Ir.ArrayLength) {
            expr(((Ir.ArrayLength) e).array);
        } else if (e instanceof Ir.NewArray) {
            ((Ir.NewArray) e).dimensions.forEach(this::expr);
        } else if (e instanceof Ir.ArrayInit) {
            ((Ir.ArrayInit) e).elements.forEach(this::expr);
        } else if (e instanceof Ir.Call) {
            optional(((Ir.Call) e).receiver);
            ((Ir.Call) e).args.forEach(this::expr);
            ((Ir.Call) e).exceptions.forEach(this::raise);
            if (((Ir.Call) e).name.equals("<init>") && ((Ir.Call) e).owner.equals(cls.name)) {
                finalFields.values().forEach(now::assign); // the other constructor has set them
            }
        } else if (e instanceof Ir.New) {
            ((Ir.New) e).args.forEach(this::expr);
            capture(((Ir.New) e).captured);
            ((Ir.New) e).exceptions.forEach(this::raise);
        } else if (e instanceof Ir.Dynamic) {
            for (Ir.Expr a : ((Ir.Dynamic) e).args) {
                expr(a);
                if (a instanceof Ir.LocalLoad && !((Ir.LocalLoad) a).local.synthetic) {
                    mustNotChange.add(((Ir.LocalLoad) a).local);
                }
            }
        } else if (e instanceof Ir.Unary) {
            expr(((Ir.Unary) e).operand);
        } else if (e instanceof Ir.Binary) {
            expr(((Ir.Binary) e).left);
            expr(((Ir.Binary) e).right);
        } else if (e instanceof Ir.Compare) {
            expr(((Ir.Compare) e).left);
            expr(((Ir.Compare) e).right);
        } else if (e instanceof Ir.Not || e instanceof Ir.And || e instanceof Ir.Or || e instanceof Ir.InstanceOf && ((Ir.InstanceOf) e).binding != null
                   || e instanceof Ir.Conditional && e.type.getSort() == Type.BOOLEAN) {
            if (Constants.of(e) == null) {
                Outcome o = condition(e);
                now = o.whenTrue.join(o.whenFalse);
            }
        } else if (e instanceof Ir.Conditional) {
            Ir.Conditional c = (Ir.Conditional) e;
            Outcome test = condition(c.condition);
            now = test.whenTrue;
            expr(c.whenTrue);
            State a = now;
            now = test.whenFalse;
            expr(c.whenFalse);
            now = a.join(now);
        } else if (e instanceof Ir.Cast) {
            expr(((Ir.Cast) e).operand);
        } else if (e instanceof Ir.InstanceOf) {
            expr(((Ir.InstanceOf) e).operand);
        } else if (e instanceof Ir.Concat) {
            ((Ir.Concat) e).parts.forEach(this::expr);
        } else if (e instanceof Ir.Seq) {
            all(((Ir.Seq) e).statements);
            optional(((Ir.Seq) e).result);
        } else {
            throw new IllegalStateException("Unknown expression " + e.getClass().getName());
        }
    }

    private void optional(Ir.Expr e) {
        if (e != null) {
            expr(e);
        }
    }
}
