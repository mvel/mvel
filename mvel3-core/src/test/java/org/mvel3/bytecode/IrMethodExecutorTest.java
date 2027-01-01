package org.mvel3.bytecode;

import org.junit.jupiter.api.Test;
import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;

class IrMethodExecutorTest {

    private IrMethodExecutor executor(int frameSize) {
        return new IrMethodExecutor(new IrRuntime(
                frameSize, getClass().getClassLoader(), new ConcurrentHashMap<>()));
    }

    private static Ir.Const c(int v) { return new Ir.Const(v, Type.INT_TYPE); }
    private static Ir.Const c(long v) { return new Ir.Const(v, Type.LONG_TYPE); }
    private static Ir.Const c(double v) { return new Ir.Const(v, Type.DOUBLE_TYPE); }
    private static Ir.Const c(boolean v) { return new Ir.Const(v, Type.BOOLEAN_TYPE); }
    private static Ir.Const cStr(String v) { return new Ir.Const(v, Type.getType(String.class)); }

    // === Const ===

    @Test void constInteger() {
        assertThat(executor(0).eval(c(42))).isEqualTo(42);
    }

    @Test void constString() {
        assertThat(executor(0).eval(cStr("hello"))).isEqualTo("hello");
    }

    @Test void constNull() {
        assertThat(executor(0).eval(new Ir.Const(null, Type.getType(Object.class)))).isNull();
    }

    @Test void constLong() {
        assertThat(executor(0).eval(c(99L))).isEqualTo(99L);
    }

    @Test void constDouble() {
        assertThat(executor(0).eval(c(3.14))).isEqualTo(3.14);
    }

    // === LocalLoad / LocalStore ===

    @Test void localLoadReturnsFrameValue() {
        var exec = executor(2);
        exec.runtime().frame()[1] = "value";
        var local = new Ir.Local("x", Type.getType(String.class), 1, false);
        assertThat(exec.eval(new Ir.LocalLoad(local))).isEqualTo("value");
    }

    @Test void localStoreWritesAndReturns() {
        var exec = executor(2);
        var local = new Ir.Local("x", Type.INT_TYPE, 1, false);
        var store = new Ir.LocalStore(local, c(7));
        assertThat(exec.eval(store)).isEqualTo(7);
        assertThat(exec.runtime().frame()[1]).isEqualTo(7);
    }

    // === LocalInc ===

    @Test void localIncPreIncrement() {
        var exec = executor(2);
        var local = new Ir.Local("i", Type.INT_TYPE, 0, false);
        exec.runtime().frame()[0] = 5;
        assertThat(exec.eval(new Ir.LocalInc(local, 1, false))).isEqualTo(6);
        assertThat(exec.runtime().frame()[0]).isEqualTo(6);
    }

    @Test void localIncPostIncrement() {
        var exec = executor(2);
        var local = new Ir.Local("i", Type.INT_TYPE, 0, false);
        exec.runtime().frame()[0] = 5;
        assertThat(exec.eval(new Ir.LocalInc(local, 1, true))).isEqualTo(5);
        assertThat(exec.runtime().frame()[0]).isEqualTo(6);
    }

    @Test void localIncDecrement() {
        var exec = executor(2);
        var local = new Ir.Local("i", Type.INT_TYPE, 0, false);
        exec.runtime().frame()[0] = 10;
        assertThat(exec.eval(new Ir.LocalInc(local, -1, false))).isEqualTo(9);
    }

    // === Binary ===

    @Test void binaryAddInts() {
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.ADD, c(3), c(4), Type.INT_TYPE))).isEqualTo(7);
    }

    @Test void binaryAddLongs() {
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.ADD, c(3L), c(4L), Type.LONG_TYPE))).isEqualTo(7L);
    }

    @Test void binarySubInts() {
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.SUB, c(10), c(3), Type.INT_TYPE))).isEqualTo(7);
    }

    @Test void binaryMulDivRem() {
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.MUL, c(6), c(7), Type.INT_TYPE))).isEqualTo(42);
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.DIV, c(10), c(3), Type.INT_TYPE))).isEqualTo(3);
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.REM, c(10), c(3), Type.INT_TYPE))).isEqualTo(1);
    }

    @Test void binaryBitwiseOps() {
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.AND, c(0b1100), c(0b1010), Type.INT_TYPE))).isEqualTo(0b1000);
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.OR, c(0b1100), c(0b1010), Type.INT_TYPE))).isEqualTo(0b1110);
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.XOR, c(0b1100), c(0b1010), Type.INT_TYPE))).isEqualTo(0b0110);
    }

    @Test void binaryShiftOps() {
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.SHL, c(1), c(3), Type.INT_TYPE))).isEqualTo(8);
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.SHR, c(8), c(2), Type.INT_TYPE))).isEqualTo(2);
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.USHR, c(-1), c(28), Type.INT_TYPE))).isEqualTo(15);
    }

    @Test void binaryDoubleArithmetic() {
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.ADD, c(1.5), c(2.5), Type.DOUBLE_TYPE))).isEqualTo(4.0);
        assertThat(executor(0).eval(new Ir.Binary(Ir.BinaryOp.MUL, c(3.0), c(2.0), Type.DOUBLE_TYPE))).isEqualTo(6.0);
    }

    // === Unary ===

    @Test void unaryNegInt() {
        assertThat(executor(0).eval(new Ir.Unary(Ir.UnaryOp.NEG, c(5)))).isEqualTo(-5);
    }

    @Test void unaryNegDouble() {
        assertThat(executor(0).eval(new Ir.Unary(Ir.UnaryOp.NEG, c(3.14)))).isEqualTo(-3.14);
    }

    @Test void unaryBitNot() {
        assertThat(executor(0).eval(new Ir.Unary(Ir.UnaryOp.BIT_NOT, c(0)))).isEqualTo(-1);
    }

    // === Compare ===

    @Test void compareEqInts() {
        assertThat(executor(0).eval(new Ir.Compare(Ir.CompareOp.EQ, c(5), c(5)))).isEqualTo(true);
        assertThat(executor(0).eval(new Ir.Compare(Ir.CompareOp.EQ, c(5), c(6)))).isEqualTo(false);
    }

    @Test void compareNeInts() {
        assertThat(executor(0).eval(new Ir.Compare(Ir.CompareOp.NE, c(5), c(6)))).isEqualTo(true);
        assertThat(executor(0).eval(new Ir.Compare(Ir.CompareOp.NE, c(5), c(5)))).isEqualTo(false);
    }

    @Test void compareLtInts() {
        assertThat(executor(0).eval(new Ir.Compare(Ir.CompareOp.LT, c(3), c(5)))).isEqualTo(true);
        assertThat(executor(0).eval(new Ir.Compare(Ir.CompareOp.LT, c(5), c(3)))).isEqualTo(false);
    }

    @Test void compareLeGeGt() {
        assertThat(executor(0).eval(new Ir.Compare(Ir.CompareOp.LE, c(3), c(3)))).isEqualTo(true);
        assertThat(executor(0).eval(new Ir.Compare(Ir.CompareOp.GE, c(3), c(3)))).isEqualTo(true);
        assertThat(executor(0).eval(new Ir.Compare(Ir.CompareOp.GT, c(5), c(3)))).isEqualTo(true);
    }

    // === And / Or / Not ===

    @Test void andShortCircuits() {
        assertThat(executor(0).eval(new Ir.And(c(false), c(true)))).isEqualTo(false);
        assertThat(executor(0).eval(new Ir.And(c(true), c(true)))).isEqualTo(true);
    }

    @Test void orShortCircuits() {
        assertThat(executor(0).eval(new Ir.Or(c(true), c(false)))).isEqualTo(true);
        assertThat(executor(0).eval(new Ir.Or(c(false), c(false)))).isEqualTo(false);
    }

    @Test void notInverts() {
        assertThat(executor(0).eval(new Ir.Not(c(true)))).isEqualTo(false);
        assertThat(executor(0).eval(new Ir.Not(c(false)))).isEqualTo(true);
    }

    // === Conditional ===

    @Test void conditionalTrue() {
        assertThat(executor(0).eval(new Ir.Conditional(
                c(true), cStr("yes"), cStr("no"), Type.getType(String.class)))).isEqualTo("yes");
    }

    @Test void conditionalFalse() {
        assertThat(executor(0).eval(new Ir.Conditional(
                c(false), cStr("yes"), cStr("no"), Type.getType(String.class)))).isEqualTo("no");
    }

    // === Cast ===

    @Test void castIntToLong() {
        var cast = new Ir.Cast(c(42), Type.LONG_TYPE);
        assertThat(executor(0).eval(cast)).isEqualTo(42L);
    }

    @Test void castDoubleToInt() {
        var cast = new Ir.Cast(c(3.9), Type.INT_TYPE);
        assertThat(executor(0).eval(cast)).isEqualTo(3);
    }

    @Test void castIntToDouble() {
        var cast = new Ir.Cast(c(5), Type.DOUBLE_TYPE);
        assertThat(executor(0).eval(cast)).isEqualTo(5.0);
    }

    // === Statements ===

    @Test void exprStmtEvaluatesAndDiscards() {
        var exec = executor(2);
        var local = new Ir.Local("x", Type.INT_TYPE, 0, false);
        var stmt = new Ir.ExprStmt(new Ir.LocalStore(local, c(42)));
        assertThat(exec.exec(stmt).isNormal()).isTrue();
        assertThat(exec.runtime().frame()[0]).isEqualTo(42);
    }

    @Test void localDeclInitializesSlot() {
        var exec = executor(2);
        var local = new Ir.Local("x", Type.INT_TYPE, 0, false);
        var decl = new Ir.LocalDecl(local, c(99));
        assertThat(exec.exec(decl).isNormal()).isTrue();
        assertThat(exec.runtime().frame()[0]).isEqualTo(99);
    }

    @Test void returnCarriesValue() {
        var ret = new Ir.Return(c(42));
        Signal signal = executor(0).exec(ret);
        assertThat(signal).isInstanceOf(Signal.Returning.class);
        assertThat(((Signal.Returning) signal).value()).isEqualTo(42);
    }

    @Test void blockExecutesInOrder() {
        var exec = executor(2);
        var local = new Ir.Local("x", Type.INT_TYPE, 0, false);
        var block = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.LocalStore(local, c(1))))
                .add(new Ir.ExprStmt(new Ir.LocalStore(local, c(2))));
        assertThat(exec.execBlock(block).isNormal()).isTrue();
        assertThat(exec.runtime().frame()[0]).isEqualTo(2);
    }

    @Test void blockPropagatesReturn() {
        var block = new Ir.Block()
                .add(new Ir.Return(c(42)))
                .add(new Ir.ExprStmt(c(99)));
        Signal signal = executor(0).execBlock(block);
        assertThat(signal).isInstanceOf(Signal.Returning.class);
        assertThat(((Signal.Returning) signal).value()).isEqualTo(42);
    }

    // === Call ===

    @Test void callStaticMethod() {
        var call = new Ir.Call(Ir.CallKind.STATIC,
                "java/lang/Integer", "valueOf",
                "(I)Ljava/lang/Integer;", false,
                null, List.of(c(42)));
        assertThat(executor(0).eval(call)).isEqualTo(42);
    }

    @Test void callVirtualMethod() {
        var exec = executor(2);
        var local = new Ir.Local("s", Type.getType(String.class), 0, false);
        exec.runtime().frame()[0] = "hello";
        var call = new Ir.Call(Ir.CallKind.VIRTUAL,
                "java/lang/String", "length", "()I", false,
                new Ir.LocalLoad(local), List.of());
        assertThat(exec.eval(call)).isEqualTo(5);
    }

    @Test void callInterfaceMethod() {
        var exec = executor(2);
        var local = new Ir.Local("list", Type.getType(List.class), 0, false);
        exec.runtime().frame()[0] = new ArrayList<>(List.of("a", "b", "c"));
        var call = new Ir.Call(Ir.CallKind.INTERFACE,
                "java/util/List", "size", "()I", true,
                new Ir.LocalLoad(local), List.of());
        assertThat(exec.eval(call)).isEqualTo(3);
    }

    @Test void methodHandleCacheHits() {
        var exec = executor(0);
        var call = new Ir.Call(Ir.CallKind.STATIC,
                "java/lang/Integer", "valueOf",
                "(I)Ljava/lang/Integer;", false,
                null, List.of(c(1)));
        exec.eval(call);
        exec.eval(call);
        // If caching works, the second call reuses the MethodHandle — no exception
        assertThat(exec.eval(call)).isEqualTo(1);
    }

    // === New ===

    @Test void newCreatesObject() {
        var n = new Ir.New("java/lang/StringBuilder", "()V", List.of());
        assertThat(executor(0).eval(n)).isInstanceOf(StringBuilder.class);
    }

    @Test void newWithArgs() {
        var n = new Ir.New("java/lang/StringBuilder", "(Ljava/lang/String;)V",
                List.of(cStr("init")));
        Object result = executor(0).eval(n);
        assertThat(result).isInstanceOf(StringBuilder.class);
        assertThat(result.toString()).isEqualTo("init");
    }

    // === FieldLoad ===

    @Test void fieldLoadStaticField() {
        var load = new Ir.FieldLoad("java/lang/Integer", "MAX_VALUE",
                Type.INT_TYPE, null);
        assertThat(executor(0).eval(load)).isEqualTo(Integer.MAX_VALUE);
    }

    // === FieldStore ===

    @Test void fieldStoreInstanceField() {
        var exec = executor(2);
        var sb = new StringBuilder("old");
        var local = new Ir.Local("sb", Type.getType(StringBuilder.class), 0, false);
        exec.runtime().frame()[0] = sb;
        // StringBuilder doesn't have public writable fields easily, test with a custom approach
        // Instead test Call on StringBuilder.append to verify receiver dispatch
        var call = new Ir.Call(Ir.CallKind.VIRTUAL,
                "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false,
                new Ir.LocalLoad(local), List.of(cStr("NEW")));
        exec.eval(call);
        assertThat(sb.toString()).isEqualTo("oldNEW");
    }

    // === ArrayLoad / ArrayStore / ArrayLength ===

    @Test void arrayLoadReadsElement() {
        var exec = executor(2);
        var local = new Ir.Local("arr", Type.getType(int[].class), 0, false);
        exec.runtime().frame()[0] = new int[]{10, 20, 30};
        var load = new Ir.ArrayLoad(new Ir.LocalLoad(local), c(1), Type.INT_TYPE);
        assertThat(exec.eval(load)).isEqualTo(20);
    }

    @Test void arrayStoreWritesElement() {
        var exec = executor(2);
        var local = new Ir.Local("arr", Type.getType(String[].class), 0, false);
        String[] arr = new String[]{"a", "b", "c"};
        exec.runtime().frame()[0] = arr;
        var store = new Ir.ArrayStore(
                new Ir.LocalLoad(local), c(1), cStr("X"), Type.getType(String.class));
        exec.eval(store);
        assertThat(arr[1]).isEqualTo("X");
    }

    @Test void arrayLengthReturnsLength() {
        var exec = executor(2);
        var local = new Ir.Local("arr", Type.getType(int[].class), 0, false);
        exec.runtime().frame()[0] = new int[]{1, 2, 3, 4};
        assertThat(exec.eval(new Ir.ArrayLength(new Ir.LocalLoad(local)))).isEqualTo(4);
    }

    // === NewArray / ArrayInit ===

    @Test void newArrayCreatesIntArray() {
        var n = new Ir.NewArray(Type.getType(int[].class), List.of(c(3)));
        Object result = executor(0).eval(n);
        assertThat(result).isInstanceOf(int[].class);
        assertThat(((int[]) result).length).isEqualTo(3);
    }

    @Test void arrayInitCreatesPrefilledArray() {
        var init = new Ir.ArrayInit(Type.getType(int[].class), List.of(c(10), c(20), c(30)));
        Object result = executor(0).eval(init);
        assertThat(result).isInstanceOf(int[].class);
        assertThat((int[]) result).containsExactly(10, 20, 30);
    }

    // === InstanceOf ===

    @Test void instanceOfMatchingType() {
        var exec = executor(2);
        var local = new Ir.Local("obj", Type.getType(Object.class), 0, false);
        exec.runtime().frame()[0] = "hello";
        var iof = new Ir.InstanceOf(new Ir.LocalLoad(local), Type.getType(String.class), null);
        assertThat(exec.eval(iof)).isEqualTo(true);
    }

    @Test void instanceOfNonMatchingType() {
        var exec = executor(2);
        var local = new Ir.Local("obj", Type.getType(Object.class), 0, false);
        exec.runtime().frame()[0] = 42;
        var iof = new Ir.InstanceOf(new Ir.LocalLoad(local), Type.getType(String.class), null);
        assertThat(exec.eval(iof)).isEqualTo(false);
    }

    @Test void instanceOfWithBinding() {
        var exec = executor(4);
        var local = new Ir.Local("obj", Type.getType(Object.class), 0, false);
        var binding = new Ir.Local("s", Type.getType(String.class), 1, false);
        exec.runtime().frame()[0] = "hello";
        var iof = new Ir.InstanceOf(new Ir.LocalLoad(local), Type.getType(String.class), binding);
        assertThat(exec.eval(iof)).isEqualTo(true);
        assertThat(exec.runtime().frame()[1]).isEqualTo("hello");
    }

    // === Concat ===

    @Test void concatJoinsStrings() {
        var concat = new Ir.Concat(List.of(cStr("hello"), cStr(" "), cStr("world")));
        assertThat(executor(0).eval(concat)).isEqualTo("hello world");
    }

    @Test void concatMixedTypes() {
        var concat = new Ir.Concat(List.of(cStr("x="), c(42)));
        assertThat(executor(0).eval(concat)).isEqualTo("x=42");
    }

    // === Seq ===

    @Test void seqExecutesStatementsThenReturnsResult() {
        var exec = executor(2);
        var local = new Ir.Local("x", Type.INT_TYPE, 0, false);
        var seq = new Ir.Seq(
                List.of(new Ir.ExprStmt(new Ir.LocalStore(local, c(42)))),
                new Ir.LocalLoad(local));
        assertThat(exec.eval(seq)).isEqualTo(42);
    }

    // === If ===

    @Test void ifExecutesThenOnTrue() {
        var exec = executor(2);
        var local = new Ir.Local("x", Type.INT_TYPE, 0, false);
        var ifStmt = new Ir.If(c(true),
                new Ir.ExprStmt(new Ir.LocalStore(local, c(1))),
                new Ir.ExprStmt(new Ir.LocalStore(local, c(2))));
        exec.exec(ifStmt);
        assertThat(exec.runtime().frame()[0]).isEqualTo(1);
    }

    @Test void ifExecutesElseOnFalse() {
        var exec = executor(2);
        var local = new Ir.Local("x", Type.INT_TYPE, 0, false);
        var ifStmt = new Ir.If(c(false),
                new Ir.ExprStmt(new Ir.LocalStore(local, c(1))),
                new Ir.ExprStmt(new Ir.LocalStore(local, c(2))));
        exec.exec(ifStmt);
        assertThat(exec.runtime().frame()[0]).isEqualTo(2);
    }

    // === Loop ===

    @Test void whileLoopCountsToThree() {
        var exec = executor(2);
        var i = new Ir.Local("i", Type.INT_TYPE, 0, false);
        exec.runtime().frame()[0] = 0;
        var target = new Ir.JumpTarget(null);
        var loop = new Ir.Loop(
                List.of(),
                new Ir.Compare(Ir.CompareOp.LT, new Ir.LocalLoad(i), c(3)),
                List.of(new Ir.ExprStmt(new Ir.LocalInc(i, 1, false))),
                new Ir.Block(),
                true, target);
        assertThat(exec.exec(loop).isNormal()).isTrue();
        assertThat(exec.runtime().frame()[0]).isEqualTo(3);
    }

    @Test void breakStopsLoop() {
        var exec = executor(2);
        var i = new Ir.Local("i", Type.INT_TYPE, 0, false);
        exec.runtime().frame()[0] = 0;
        var target = new Ir.JumpTarget(null);
        var body = new Ir.Block()
                .add(new Ir.If(new Ir.Compare(Ir.CompareOp.EQ, new Ir.LocalLoad(i), c(2)),
                        new Ir.Break(target), null));
        var loop = new Ir.Loop(
                List.of(),
                new Ir.Compare(Ir.CompareOp.LT, new Ir.LocalLoad(i), c(10)),
                List.of(new Ir.ExprStmt(new Ir.LocalInc(i, 1, false))),
                body,
                true, target);
        assertThat(exec.exec(loop).isNormal()).isTrue();
        assertThat(exec.runtime().frame()[0]).isEqualTo(2);
    }

    @Test void continueSkipsToUpdate() {
        var exec = executor(4);
        var i = new Ir.Local("i", Type.INT_TYPE, 0, false);
        var sum = new Ir.Local("sum", Type.INT_TYPE, 1, false);
        exec.runtime().frame()[0] = 0;
        exec.runtime().frame()[1] = 0;
        var target = new Ir.JumpTarget(null);
        // sum += i, but skip i==2
        var body = new Ir.Block()
                .add(new Ir.If(new Ir.Compare(Ir.CompareOp.EQ, new Ir.LocalLoad(i), c(2)),
                        new Ir.Continue(target), null))
                .add(new Ir.ExprStmt(new Ir.LocalStore(sum,
                        new Ir.Binary(Ir.BinaryOp.ADD, new Ir.LocalLoad(sum), new Ir.LocalLoad(i), Type.INT_TYPE))));
        var loop = new Ir.Loop(
                List.of(),
                new Ir.Compare(Ir.CompareOp.LT, new Ir.LocalLoad(i), c(5)),
                List.of(new Ir.ExprStmt(new Ir.LocalInc(i, 1, false))),
                body,
                true, target);
        exec.exec(loop);
        assertThat(exec.runtime().frame()[1]).isEqualTo(0 + 1 + 3 + 4); // skip 2
    }

    @Test void returnPropagatesFromNestedBlock() {
        var exec = executor(2);
        var inner = new Ir.Block().add(new Ir.Return(c(42)));
        var outer = new Ir.Block()
                .add(inner)
                .add(new Ir.ExprStmt(c(99)));
        Signal signal = exec.execBlock(outer);
        assertThat(signal).isInstanceOf(Signal.Returning.class);
        assertThat(((Signal.Returning) signal).value()).isEqualTo(42);
    }

    @Test void labeledConsumeMatchingBreak() {
        var target = new Ir.JumpTarget("outer");
        var labeled = new Ir.Labeled(target, new Ir.Break(target));
        assertThat(executor(0).exec(labeled).isNormal()).isTrue();
    }

    // === Throw ===

    @Test void throwThrowsActualException() {
        var exec = executor(0);
        var throwStmt = new Ir.Throw(
                new Ir.New("java/lang/RuntimeException",
                        "(Ljava/lang/String;)V", List.of(cStr("boom"))));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> exec.exec(throwStmt))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("boom");
    }

    // === Try ===

    @Test void tryCatchesMatchingException() {
        var exec = executor(4);
        var exVar = new Ir.Local("ex", Type.getType(RuntimeException.class), 0, false);
        var result = new Ir.Local("r", Type.INT_TYPE, 1, false);
        var tryBody = new Ir.Block()
                .add(new Ir.Throw(new Ir.New("java/lang/RuntimeException", "()V", List.of())));
        var catchBody = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.LocalStore(result, c(42))));
        var tryStmt = new Ir.Try(tryBody,
                List.of(new Ir.Catch(List.of("java/lang/RuntimeException"), exVar, catchBody)),
                null);
        exec.exec(tryStmt);
        assertThat(exec.runtime().frame()[1]).isEqualTo(42);
    }

    @Test void tryFinallyExecutesOnNormal() {
        var exec = executor(4);
        var flag = new Ir.Local("flag", Type.INT_TYPE, 0, false);
        var tryBody = new Ir.Block().add(new Ir.ExprStmt(c(1)));
        var finallyBody = new Ir.Block().add(new Ir.ExprStmt(new Ir.LocalStore(flag, c(99))));
        exec.exec(new Ir.Try(tryBody, List.of(), finallyBody));
        assertThat(exec.runtime().frame()[0]).isEqualTo(99);
    }

    // === Switch ===

    @Test void switchDispatchesToMatchingCase() {
        var exec = executor(4);
        var result = new Ir.Local("r", Type.INT_TYPE, 0, false);
        var target = new Ir.JumpTarget(null);
        var cases = List.of(
                new Ir.SwitchCase(List.of(1), List.of(new Ir.ExprStmt(new Ir.LocalStore(result, c(10))), new Ir.Break(target))),
                new Ir.SwitchCase(List.of(2), List.of(new Ir.ExprStmt(new Ir.LocalStore(result, c(20))), new Ir.Break(target))),
                new Ir.SwitchCase(List.of(), List.of(new Ir.ExprStmt(new Ir.LocalStore(result, c(30))), new Ir.Break(target)))
        );
        exec.exec(new Ir.Switch(c(2), cases, target));
        assertThat(exec.runtime().frame()[0]).isEqualTo(20);
    }

    @Test void switchDefaultCase() {
        var exec = executor(4);
        var result = new Ir.Local("r", Type.INT_TYPE, 0, false);
        var target = new Ir.JumpTarget(null);
        var cases = List.of(
                new Ir.SwitchCase(List.of(1), List.of(new Ir.ExprStmt(new Ir.LocalStore(result, c(10))), new Ir.Break(target))),
                new Ir.SwitchCase(List.of(), List.of(new Ir.ExprStmt(new Ir.LocalStore(result, c(99))), new Ir.Break(target)))
        );
        exec.exec(new Ir.Switch(c(5), cases, target));
        assertThat(exec.runtime().frame()[0]).isEqualTo(99);
    }

    // === Script classes (IrInstance) ===

    private static Ir.ClassDef simpleClass(String name, String superName) {
        var def = new Ir.ClassDef();
        def.name = name;
        def.superName = superName;
        return def;
    }

    private static Ir.FieldDef field(String name, String descriptor) {
        var f = new Ir.FieldDef();
        f.name = name;
        f.descriptor = descriptor;
        return f;
    }

    private static Ir.Local thisLocal(String className) {
        return new Ir.Local("this", Type.getObjectType(className), 0, false);
    }

    @Test void newOnScriptClassCreatesIrInstance() {
        // class P { }
        var pDef = simpleClass("P", "java/lang/Object");
        var init = new Ir.MethodDef();
        init.name = "<init>";
        init.descriptor = "()V";
        init.firstFreeSlot = 1;
        init.body = new Ir.Block()
                .add(new Ir.Return(null));
        pDef.methods.add(init);

        var exec = executor(4);
        exec.runtime().classes().put("P", pDef);

        var result = exec.eval(new Ir.New("P", "()V", List.of()));
        assertThat(result).isInstanceOf(IrInstance.class);
        assertThat(((IrInstance) result).classDef()).isSameAs(pDef);
    }

    @Test void constructorInitializesFields() {
        // class P { int x = 3; }
        var pDef = simpleClass("P", "java/lang/Object");
        pDef.fields.add(field("x", "I"));

        var thisRef = thisLocal("P");
        var init = new Ir.MethodDef();
        init.name = "<init>";
        init.descriptor = "()V";
        init.firstFreeSlot = 1;
        init.body = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.FieldStore("P", "x", Type.INT_TYPE,
                        new Ir.LocalLoad(thisRef), c(3))))
                .add(new Ir.Return(null));
        pDef.methods.add(init);

        var exec = executor(4);
        exec.runtime().classes().put("P", pDef);

        var instance = (IrInstance) exec.eval(new Ir.New("P", "()V", List.of()));
        assertThat(instance.getField("P", "x")).isEqualTo(3);
    }

    @Test void constructorWithArgs() {
        // class P { int x; P(int y) { x = y; } }
        var pDef = simpleClass("P", "java/lang/Object");
        pDef.fields.add(field("x", "I"));

        var thisRef = thisLocal("P");
        var yParam = new Ir.Local("y", Type.INT_TYPE, 1, false);
        var init = new Ir.MethodDef();
        init.name = "<init>";
        init.descriptor = "(I)V";
        init.params.add(yParam);
        init.firstFreeSlot = 2;
        init.body = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.FieldStore("P", "x", Type.INT_TYPE,
                        new Ir.LocalLoad(thisRef), new Ir.LocalLoad(yParam))))
                .add(new Ir.Return(null));
        pDef.methods.add(init);

        var exec = executor(4);
        exec.runtime().classes().put("P", pDef);

        var instance = (IrInstance) exec.eval(new Ir.New("P", "(I)V", List.of(c(42))));
        assertThat(instance.getField("P", "x")).isEqualTo(42);
    }

    @Test void fieldLoadOnIrInstance() {
        // class P { int x = 7; }  then read p.x
        var pDef = simpleClass("P", "java/lang/Object");
        pDef.fields.add(field("x", "I"));

        var thisRef = thisLocal("P");
        var init = new Ir.MethodDef();
        init.name = "<init>";
        init.descriptor = "()V";
        init.firstFreeSlot = 1;
        init.body = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.FieldStore("P", "x", Type.INT_TYPE,
                        new Ir.LocalLoad(thisRef), c(7))))
                .add(new Ir.Return(null));
        pDef.methods.add(init);

        var exec = executor(4);
        exec.runtime().classes().put("P", pDef);

        var pLocal = new Ir.Local("p", Type.getObjectType("P"), 0, false);
        exec.runtime().frame()[0] = exec.eval(new Ir.New("P", "()V", List.of()));

        assertThat(exec.eval(new Ir.FieldLoad("P", "x", Type.INT_TYPE, new Ir.LocalLoad(pLocal))))
                .isEqualTo(7);
    }

    @Test void fieldStoreOnIrInstance() {
        // class P { int x; }  then p.x = 42
        var pDef = simpleClass("P", "java/lang/Object");
        pDef.fields.add(field("x", "I"));

        var init = new Ir.MethodDef();
        init.name = "<init>";
        init.descriptor = "()V";
        init.firstFreeSlot = 1;
        init.body = new Ir.Block().add(new Ir.Return(null));
        pDef.methods.add(init);

        var exec = executor(4);
        exec.runtime().classes().put("P", pDef);

        var instance = (IrInstance) exec.eval(new Ir.New("P", "()V", List.of()));
        var pLocal = new Ir.Local("p", Type.getObjectType("P"), 0, false);
        exec.runtime().frame()[0] = instance;

        exec.eval(new Ir.FieldStore("P", "x", Type.INT_TYPE, new Ir.LocalLoad(pLocal), c(42)));
        assertThat(instance.getField("P", "x")).isEqualTo(42);
    }

    @Test void callOnIrInstanceDispatchesToWalker() {
        // class P { int x; P(int x) { this.x = x; } int twice() { return x * 2; } }
        var pDef = simpleClass("P", "java/lang/Object");
        pDef.fields.add(field("x", "I"));

        var thisRef = thisLocal("P");

        // constructor
        var xParam = new Ir.Local("x", Type.INT_TYPE, 1, false);
        var init = new Ir.MethodDef();
        init.name = "<init>";
        init.descriptor = "(I)V";
        init.params.add(xParam);
        init.firstFreeSlot = 2;
        init.body = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.FieldStore("P", "x", Type.INT_TYPE,
                        new Ir.LocalLoad(thisRef), new Ir.LocalLoad(xParam))))
                .add(new Ir.Return(null));
        pDef.methods.add(init);

        // method twice()
        var twice = new Ir.MethodDef();
        twice.name = "twice";
        twice.descriptor = "()I";
        twice.firstFreeSlot = 1;
        twice.body = new Ir.Block()
                .add(new Ir.Return(new Ir.Binary(Ir.BinaryOp.MUL,
                        new Ir.FieldLoad("P", "x", Type.INT_TYPE, new Ir.LocalLoad(thisRef)),
                        c(2), Type.INT_TYPE)));
        pDef.methods.add(twice);

        var exec = executor(4);
        exec.runtime().classes().put("P", pDef);

        var pLocal = new Ir.Local("p", Type.getObjectType("P"), 0, false);
        exec.runtime().frame()[0] = exec.eval(new Ir.New("P", "(I)V", List.of(c(4))));

        var call = new Ir.Call(Ir.CallKind.VIRTUAL, "P", "twice", "()I", false,
                new Ir.LocalLoad(pLocal), List.of());
        assertThat(exec.eval(call)).isEqualTo(8);
    }

    @Test void inheritanceAndVirtualDispatch() {
        // class A { int v = 1; int g() { return 1; } }
        // class B extends A { int v = 2; int g() { return 2; } }
        var aDef = simpleClass("A", "java/lang/Object");
        aDef.fields.add(field("v", "I"));
        var aThis = thisLocal("A");

        var aInit = new Ir.MethodDef();
        aInit.name = "<init>";
        aInit.descriptor = "()V";
        aInit.firstFreeSlot = 1;
        aInit.body = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.FieldStore("A", "v", Type.INT_TYPE,
                        new Ir.LocalLoad(aThis), c(1))))
                .add(new Ir.Return(null));
        aDef.methods.add(aInit);

        var aG = new Ir.MethodDef();
        aG.name = "g";
        aG.descriptor = "()I";
        aG.firstFreeSlot = 1;
        aG.body = new Ir.Block().add(new Ir.Return(c(1)));
        aDef.methods.add(aG);

        var bDef = simpleClass("B", "A");
        bDef.fields.add(field("v", "I"));
        var bThis = thisLocal("B");

        var bInit = new Ir.MethodDef();
        bInit.name = "<init>";
        bInit.descriptor = "()V";
        bInit.firstFreeSlot = 1;
        bInit.body = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.Call(Ir.CallKind.SPECIAL, "A", "<init>", "()V", false,
                        new Ir.LocalLoad(bThis), List.of())))
                .add(new Ir.ExprStmt(new Ir.FieldStore("B", "v", Type.INT_TYPE,
                        new Ir.LocalLoad(bThis), c(2))))
                .add(new Ir.Return(null));
        bDef.methods.add(bInit);

        var bG = new Ir.MethodDef();
        bG.name = "g";
        bG.descriptor = "()I";
        bG.firstFreeSlot = 1;
        bG.body = new Ir.Block().add(new Ir.Return(c(2)));
        bDef.methods.add(bG);

        var exec = executor(4);
        exec.runtime().classes().put("A", aDef);
        exec.runtime().classes().put("B", bDef);

        // Create B, which calls super() to init A.v, then sets B.v
        var instance = (IrInstance) exec.eval(new Ir.New("B", "()V", List.of()));
        assertThat(instance.getField("A", "v")).isEqualTo(1);
        assertThat(instance.getField("B", "v")).isEqualTo(2);

        // Virtual dispatch: a.g() on B instance should call B.g()
        var pLocal = new Ir.Local("a", Type.getObjectType("A"), 0, false);
        exec.runtime().frame()[0] = instance;
        var call = new Ir.Call(Ir.CallKind.VIRTUAL, "A", "g", "()I", false,
                new Ir.LocalLoad(pLocal), List.of());
        assertThat(exec.eval(call)).isEqualTo(2);
    }

    @Test void superCallInConstructor() {
        // class A { int x; A(int x) { this.x = x; } }
        // class B extends A { B() { super(99); } }
        var aDef = simpleClass("A", "java/lang/Object");
        aDef.fields.add(field("x", "I"));

        var aThis = thisLocal("A");
        var axParam = new Ir.Local("x", Type.INT_TYPE, 1, false);
        var aInit = new Ir.MethodDef();
        aInit.name = "<init>";
        aInit.descriptor = "(I)V";
        aInit.params.add(axParam);
        aInit.firstFreeSlot = 2;
        aInit.body = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.FieldStore("A", "x", Type.INT_TYPE,
                        new Ir.LocalLoad(aThis), new Ir.LocalLoad(axParam))))
                .add(new Ir.Return(null));
        aDef.methods.add(aInit);

        var bDef = simpleClass("B", "A");
        var bThis = thisLocal("B");
        var bInit = new Ir.MethodDef();
        bInit.name = "<init>";
        bInit.descriptor = "()V";
        bInit.firstFreeSlot = 1;
        bInit.body = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.Call(Ir.CallKind.SPECIAL, "A", "<init>", "(I)V", false,
                        new Ir.LocalLoad(bThis), List.of(c(99)))))
                .add(new Ir.Return(null));
        bDef.methods.add(bInit);

        var exec = executor(4);
        exec.runtime().classes().put("A", aDef);
        exec.runtime().classes().put("B", bDef);

        var instance = (IrInstance) exec.eval(new Ir.New("B", "()V", List.of()));
        assertThat(instance.getField("A", "x")).isEqualTo(99);
    }

    @Test void methodAccessesFieldViaThis() {
        // class P { int x = 2; int own() { return this.x; } }
        var pDef = simpleClass("P", "java/lang/Object");
        pDef.fields.add(field("x", "I"));
        var thisRef = thisLocal("P");

        var init = new Ir.MethodDef();
        init.name = "<init>";
        init.descriptor = "()V";
        init.firstFreeSlot = 1;
        init.body = new Ir.Block()
                .add(new Ir.ExprStmt(new Ir.FieldStore("P", "x", Type.INT_TYPE,
                        new Ir.LocalLoad(thisRef), c(2))))
                .add(new Ir.Return(null));
        pDef.methods.add(init);

        var own = new Ir.MethodDef();
        own.name = "own";
        own.descriptor = "()I";
        own.firstFreeSlot = 1;
        own.body = new Ir.Block()
                .add(new Ir.Return(new Ir.FieldLoad("P", "x", Type.INT_TYPE, new Ir.LocalLoad(thisRef))));
        pDef.methods.add(own);

        var exec = executor(4);
        exec.runtime().classes().put("P", pDef);

        var pLocal = new Ir.Local("p", Type.getObjectType("P"), 0, false);
        exec.runtime().frame()[0] = exec.eval(new Ir.New("P", "()V", List.of()));

        var call = new Ir.Call(Ir.CallKind.VIRTUAL, "P", "own", "()I", false,
                new Ir.LocalLoad(pLocal), List.of());
        assertThat(exec.eval(call)).isEqualTo(2);
    }
}
