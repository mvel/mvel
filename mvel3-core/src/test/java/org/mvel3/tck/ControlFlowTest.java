package org.mvel3.tck;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Base;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.compat.mvel2.res.PDFFieldUtil;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class ControlFlowTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }
public static class TargetClass {
    private final short targetValue = 5;
    public short getTargetValue() { return targetValue; }
}

private static final Set<String> CF_IMPORTS = Set.of(
    Foo.class.getCanonicalName(),
    Base.class.getCanonicalName(),
    TargetClass.class.getCanonicalName(),
    PDFFieldUtil.class.getCanonicalName(),
    "java.util.List",
    "java.util.ArrayList");

private static Map<String, Object> createControlFlowVars() {
    Map<String, Object> map = new HashMap<>();
    Base base = new Base();
    map.put("base", base);
    map.put("foo", new Foo());
    map.put("c", "cat");
    map.put("pi", "3.14");
    map.put("hour", 60);
    map.put("zero", 0);
    map.put("fun", base.fun);
    return map;
}

private Object evalCF(ExecutionMode mode, String expr, Map<String, Object> vars) {
    return mode.eval(expr, CF_IMPORTS, vars);
}

private Object evalCF(ExecutionMode mode, String expr) {
    return evalCF(mode, expr, createControlFlowVars());
}

private void assertEvalCF(ExecutionMode mode, String expr, Map<String, Object> vars, Object expected) {
    Object result = evalCF(mode, expr, vars);
    assertThat(result).as("[%s] %s", mode, expr).isEqualTo(expected);
}

private void assertEvalCF(ExecutionMode mode, String expr, Object expected) {
    assertEvalCF(mode, expr, createControlFlowVars(), expected);
}

private static Object ternary(ExecutionMode mode, String expression, boolean testValue) {
    Map<String, Object> vars = new HashMap<>();
    vars.put("testValue", testValue);
    return mode.eval(expression, CF_IMPORTS, vars);
}


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ternaryTrue(ExecutionMode mode) {
        assertEval(mode, "true ? 1 : 2", 1);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ternaryFalse(ExecutionMode mode) {
        assertEval(mode, "false ? 1 : 2", 2);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ternaryWithExpression(ExecutionMode mode) {
        assertEval(mode, "x > 5 ? \"big\" : \"small\"", Map.of("x", 10), "big");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedTernary(ExecutionMode mode) {
        assertEval(mode, "false ? true ? 9 : 5 : 1", 1);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaNestedIfReturn(ExecutionMode mode) {
        Map<String, Object> vars1 = new HashMap<>(Map.of("a", true, "b", true));
        assertThat(eval(mode, 
                "{ if (a) { if (b) { return 1; } return 2; } return 3; }", vars1))
                .isEqualTo(1);

        Map<String, Object> vars2 = new HashMap<>(Map.of("a", true, "b", false));
        assertThat(eval(mode, 
                "{ if (a) { if (b) { return 1; } return 2; } return 3; }", vars2))
                .isEqualTo(2);

        Map<String, Object> vars3 = new HashMap<>(Map.of("a", false, "b", true));
        assertThat(eval(mode, 
                "{ if (a) { if (b) { return 1; } return 2; } return 3; }", vars3))
                .isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockCompletionValue(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(eval(mode, "{ x = 1; x + 2; }", new HashMap<>()))
                .isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockWithLocalVar(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(eval(mode, "{ int x = 5; x + 1; }", new HashMap<>()))
                .isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockWithReturn(ExecutionMode mode) {
        assertThat(eval(mode, "{ return 42; }", new HashMap<>()))
                .isEqualTo(42);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockReturnShortCircuits(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("result", new java.util.ArrayList<>());
        assertThat(eval(mode, 
                "{ result.add(1); return 99; result.add(2); }", vars))
                .isEqualTo(99);
        assertThat(vars.get("result")).isEqualTo(List.of(1));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void varDeclarationInBlock(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(eval(mode, 
                "{ var x = 10; var y = 20; x + y; }", new HashMap<>()))
                .isEqualTo(30);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multipleVarDeclarationsInOneStatement(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(eval(mode, 
                "{ int x = 3, y = 4; x + y; }", new HashMap<>()))
                .isEqualTo(7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyBlockReturnsNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(eval(mode, "{ }", new HashMap<>()))
                .isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockWithOnlyLocalVarDeclaration(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(eval(mode, "{ int x = 42; }", new HashMap<>()))
                .isEqualTo(42);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ifWithoutElseReturnsFalsePathNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        assertThat(eval(mode, 
                "{ if (false) { return 42; } }", new HashMap<>()))
                .isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classicForLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        eval(mode, "{ for (int i = 0; i < 5; i++) { sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopWithBreak(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        eval(mode, 
                "{ for (int i = 0; i < 100; i++) { if (i >= 5) { break; } sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopWithContinue(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        eval(mode, 
                "{ for (int i = 0; i < 10; i++) { if (i % 2 == 0) { continue; } sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(25);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(1, 2, 3, 4, 5));
        vars.put("sum", 0);
        eval(mode, "{ for (int x : list) { sum += x; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(15);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForWithBreak(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(1, 2, 3, 4, 5));
        vars.put("sum", 0);
        eval(mode, 
                "{ for (int x : list) { if (x > 3) { break; } sum += x; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForWithVar(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        eval(mode, 
                "{ for (var x : list) { result.add(x.toUpperCase()); } }", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("A", "B", "C"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForOverPrimitiveArray(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        vars.put("sum", 0);
        eval(mode, 
                "{ for (int x : arr) { sum += x; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(60);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedForLoops(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        eval(mode, 
                "{ for (int i = 0; i < 3; i++) { for (int j = 0; j < 3; j++) { sum += 1; } } }", vars);
        assertThat(vars.get("sum")).isEqualTo(9);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedForBreakOnlyInner(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("count", 0);
        eval(mode, 
                "{ for (int i = 0; i < 3; i++) { for (int j = 0; j < 10; j++) { if (j >= 2) { break; } count += 1; } } }", vars);
        assertThat(vars.get("count")).isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void whileLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0, "sum", 0));
        eval(mode, "{ while (x < 5) { sum += x; x++; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void whileWithBreak(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0, "sum", 0));
        eval(mode, 
                "{ while (true) { if (x >= 5) { break; } sum += x; x++; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doWhileLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0, "sum", 0));
        eval(mode, "{ do { sum += x; x++; } while (x < 5); }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doWhileExecutesAtLeastOnce(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0));
        eval(mode, "{ do { x = 42; } while (false); }", vars);
        assertThat(vars.get("x")).isEqualTo(42);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchMatchesCorrectCase(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 2, "result", ""));
        eval(mode, 
                "{ switch (x) { case 1: result = \"one\"; break; case 2: result = \"two\"; break; case 3: result = \"three\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("two");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchDefaultWhenNoMatch(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 99, "result", ""));
        eval(mode, 
                "{ switch (x) { case 1: result = \"one\"; break; default: result = \"other\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("other");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchEmptyLabelFallThrough(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 1, "result", ""));
        eval(mode, 
                "{ switch (x) { case 1: case 2: result = \"one or two\"; break; case 3: result = \"three\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("one or two");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchFallThroughExecutesBothBlocks(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 1, "count", 0));
        eval(mode, 
                "{ switch (x) { case 1: count = count + 10; case 2: count = count + 1; break; case 3: count = count + 100; break; } }", vars);
        assertThat(vars.get("count")).isEqualTo(11);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchWithStringSelector(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("s", "hello", "result", 0));
        eval(mode, 
                "{ switch (s) { case \"hello\": result = 1; break; case \"world\": result = 2; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo(1);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchNoMatchLeavesUnchanged(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5, "result", "none"));
        eval(mode, 
                "{ switch (x) { case 1: result = \"one\"; break; case 2: result = \"two\"; break; } }", vars);
        assertThat(vars.get("result")).isEqualTo("none");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchNoException(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("result", ""));
        eval(mode, 
                "{ try { result = \"tried\"; } catch (Exception e) { result = \"caught\"; } }", vars);
        assertThat(vars.get("result")).isEqualTo("tried");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchCatchesException(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("result", ""));
        vars.put("obj", null);
        eval(mode, 
                "{ try { obj.toString(); result = \"not reached\"; } catch (Exception e) { result = \"caught\"; } }", vars);
        assertThat(vars.get("result")).isEqualTo("caught");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryFinallyAlwaysRuns(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("result", "", "cleanup", false));
        eval(mode, 
                "{ try { result = \"tried\"; } finally { cleanup = true; } }", vars);
        assertThat(vars.get("result")).isEqualTo("tried");
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchFinallyAllExecute(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("result", "", "cleanup", false));
        vars.put("obj", null);
        eval(mode, 
                "{ try { obj.toString(); } catch (Exception e) { result = \"caught\"; } finally { cleanup = true; } }", vars);
        assertThat(vars.get("result")).isEqualTo("caught");
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchExceptionVariableAccessible(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("msg", ""));
        eval(mode, 
                "{ try { throw \"boom\"; } catch (Exception e) { msg = e.getMessage(); } }", vars);
        assertThat(vars.get("msg")).isEqualTo("boom");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsWhenExceptionPropagates(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false, "caught", false));
        vars.put("obj", null);
        eval(mode, 
                "{ try { try { obj.toString(); } finally { cleanup = true; } } catch (Exception e) { caught = true; } }", vars);
        assertThat(vars.get("cleanup")).isEqualTo(true);
        assertThat(vars.get("caught")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsWhenCatchBodyReturns(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false));
        vars.put("obj", null);
        Object result = eval(mode, 
                "{ try { obj.toString(); } catch (Exception e) { cleanup = true; return 42; } finally { cleanup = cleanup; } }", vars);
        assertThat(result).isEqualTo(42);
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsWhenCatchBodyThrows(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false, "outerCaught", false));
        vars.put("obj", null);
        eval(mode, 
                "{ try { try { obj.toString(); } catch (Exception e) { throw \"rethrown\"; } finally { cleanup = true; } } catch (Exception e) { outerCaught = true; } }", vars);
        assertThat(vars.get("cleanup")).isEqualTo(true);
        assertThat(vars.get("outerCaught")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnInsideTryPropagatesValue(ExecutionMode mode) {
        Object result = eval(mode, 
                "{ try { return 42; } finally { } }", new HashMap<>());
        assertThat(result).isEqualTo(42);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsOnReturn(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("cleanup", false));
        eval(mode, 
                "{ try { return 42; } finally { cleanup = true; } }", vars);
        assertThat(vars.get("cleanup")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopBuildingListWithLambda(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("names", List.of("alice", "bob", "charlie"));
        vars.put("result", new java.util.ArrayList<>());
        eval(mode, 
                "{ for (var name : names) { " +
                "    result.add(name.toUpperCase()); " +
                "} }", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("ALICE", "BOB", "CHARLIE"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnFromInsideForLoop(ExecutionMode mode) {
        assertThat(eval(mode, 
                "{ for (int i = 0; i < 100; i++) { if (i == 42) { return i; } } return -1; }",
                new HashMap<>()))
                .isEqualTo(42);
    }
@ParameterizedTest
@EnumSource(ExecutionMode.class)
void andOperator(ExecutionMode mode) {
    assertEvalCF(mode, "c != null && foo.bar.name == \"dog\" && foo.bar.woof", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void andOperatorNoSpaces(ExecutionMode mode) {
    assertEvalCF(mode, "c!=null&&foo.bar.name==\"dog\"&&foo.bar.woof", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void complexAnd(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: #type# cast annotation not supported");
    assertEvalCF(mode, "(pi#double# * hour) > 0 && foo.happy() == \"happyBar\"", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void shortPathOrTrue(ExecutionMode mode) {
    assertEvalCF(mode, "4 > 3 || foo.toUC(\"test\").isEmpty()", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void shortPathOrTrueNoSpaces(ExecutionMode mode) {
    assertEvalCF(mode, "4>3||foo.toUC(\"test\").isEmpty()", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void orOperator(ExecutionMode mode) {
    assertEvalCF(mode, "fun || true", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void orOperatorBothTrue(ExecutionMode mode) {
    assertEvalCF(mode, "true||true", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void orOperatorComparison(ExecutionMode mode) {
    assertEvalCF(mode, "2 > 3 || 3 > 2", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void orOperatorMultiple(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: #type# cast annotation not supported");
    assertEvalCF(mode, "pi#double# > 5 || pi#double# > 6 || pi#double# > 3", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ternaryMatchZero(ExecutionMode mode) {
    assertEvalCF(mode, "zero==0?\"foobie\":zero", "foobie");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ternaryNoMatchZero(ExecutionMode mode) {
    assertEvalCF(mode, "zero==1?\"foobie\":\"blimpie\"", "blimpie");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ternaryStringConcat(ExecutionMode mode) {
    assertEvalCF(mode, "zero==1?\"foobie\":\"foobie\"+\"barbie\"", "foobiebarbie");
}

@Test
@Disabled("isdef-operator: not representable in MVEL3")
void ternaryIsdef() {
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ternaryHtmlEntities(ExecutionMode mode) {
    assertEvalCF(mode, "true ? \"<test>\" : \"<poo>\"", "<test>");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void precedenceOrder(ExecutionMode mode) {
    assertEvalCF(mode, "50 > 60 && 20 < 10 || 100 > 90", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void subEvaluation(ExecutionMode mode) {
    Map<String, Object> vars = new HashMap<>();
    vars.put("EV_BER_BER_NR", "12345");
    vars.put("EV_BER_BER_PRIV", Boolean.FALSE);
    String expression = "EV_BER_BER_NR + ((EV_BER_BER_PRIV == true) ? \"/PRIVAT\" : \"\")";
    assertEvalCF(mode, expression, vars, "12345");
    vars.put("EV_BER_BER_PRIV", Boolean.TRUE);
    assertEvalCF(mode, expression, vars, "12345/PRIVAT");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ternaryStringConcatPrecedence(ExecutionMode mode) {
    assertThat(ternary(mode, "testValue == true ? \"A\" :  \"B\" + \"C\"", true)).isEqualTo("A");
    assertThat(ternary(mode, "testValue ? \"A\" +  \"B\" : \"C\"", true)).isEqualTo("AB");
    assertThat(ternary(mode, "(testValue ? \"A\" :  \"B\" + \"C\")", true)).isEqualTo("A");
    assertThat(ternary(mode, "(testValue ? \"A\" +  \"B\" : \"C\")", true)).isEqualTo("AB");
    assertThat(ternary(mode, "(testValue ? \"A\" :  (\"B\" + \"C\"))", true)).isEqualTo("A");
    assertThat(ternary(mode, "(testValue ? (\"A\" + \"B\") : \"C\")", true)).isEqualTo("AB");
    assertThat(ternary(mode, "testValue ? \"A\" :  \"B\" + \"C\"", false)).isEqualTo("BC");
    assertThat(ternary(mode, "testValue ? \"A\" +  \"B\" : \"C\"", false)).isEqualTo("C");
    assertThat(ternary(mode, "(testValue ? \"A\" :  \"B\" + \"C\")", false)).isEqualTo("BC");
    assertThat(ternary(mode, "(testValue ? \"A\" +  \"B\" : \"C\")", false)).isEqualTo("C");
    assertThat(ternary(mode, "(testValue ? \"A\" :  (\"B\" + \"C\"))", false)).isEqualTo("BC");
    assertThat(ternary(mode, "(testValue ? (\"A\" + \"B\") : \"C\")", false)).isEqualTo("C");
}
@ParameterizedTest
@EnumSource(ExecutionMode.class)
void simpleIfStatement(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/return not supported");
    assertThat(evalCF(mode, "if (true) { System.out.println(\"test!\"); } return null;")).isNull();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void shortPathAndFalse(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertThat(evalCF(mode, "var r = 3 > 4 && foo.toUC(\"test\").isEmpty(); return foo.register;")).isNull();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void shortPathNullCheck(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEvalCF(mode, "String defnull = null; return defnull != null && defnull.length() > 0;", false);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void multiStatement(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    assertEvalCF(mode, "base.populate(); return base.barfoo == \"sarah\";", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyIfBlock(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEvalCF(mode, "var a = 5; if (a == 5) { } return a;", 5);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyIfBlockNoSpaces(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEvalCF(mode, "var a=5;if(a==5){}return a;", 5);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifTrueBranch(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/return not supported");
    assertEvalCF(mode, "if (5 > 4) { return 10; } else { return 5; }", 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifFalseBranch(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/return not supported");
    assertEvalCF(mode, "if (5 < 4) { return 5; } else { return 10; }", 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifFalseBranchNoSpaces(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/return not supported");
    assertEvalCF(mode, "if(5<4){return 5;}else{return 10;}", 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifAndElse(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/return not supported");
    assertEvalCF(mode, "if (false) { return false; } else { return true; }", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifAndElseif(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/return not supported");
    assertEvalCF(mode, "if (false) { return false; } else if(100 < 50) { return false; } else if (10 > 5) { return true; } return false;", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifElseifCondensedGrammar(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/return not supported");
    assertEvalCF(mode, "if (false) return \"Bar\"; else return \"Foo244\";", "Foo244");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void compactIfElse(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/return not supported");
    assertEvalCF(mode, "if (false) { return \"bar\"; } else { return \"foo\"; }", "foo");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void doLoop(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with do/while/return not supported");
    assertEvalCF(mode, "int i = 0; do { i++; } while (i != 10); return i;", 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void doLoopUntil(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with do/while/return not supported");
    assertEvalCF(mode, "int i=100;do{i--;}while(!(i==50)); return i;", 50);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forLoopString(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with for/return not supported");
    assertEvalCF(mode, "String str = \"\"; for(int i=0;i<6;i++) { str += i; } return str;", "012345");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forLoopStringNoSpaces(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with for/return not supported");
    assertEvalCF(mode, "String str=\"\";for(int i=0;i<6;i++){str+=i;}return str;", "012345");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void untilLoop(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with while/return not supported");
    assertEvalCF(mode, "String str = \"\"; int i = 0; while (!(i == 6)) { str += i++; } return str;", "012345");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forLoopWithVar(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with for/return not supported");
    assertEvalCF(mode, "int height = 100; int j = 0; for (int i = 0; i < height; i++) { j++; } return j;", 100);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyLoopSemantics(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with for/return not supported");
    assertThat(evalCF(mode, "for (int i = 0; i < 100000; i++) { } return null;")).isNull();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void loopWithEscape(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with for/return not supported");
    assertEvalCF(mode, "int x = 0; for (; x < 10000; x++) {} return x;", 10000);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void staticallyTypedItemInForEach(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with for/return not supported");
    assertEvalCF(mode, "java.lang.StringBuffer sbuf = new java.lang.StringBuffer(); for (int i : new int[] { 1,2,3,4 }) { sbuf.append(i); } return sbuf.toString();", "1234");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void jira115ForEachContains(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with for/return not supported");
    Map<String, Object> vars = new HashMap<>();
    vars.put("elements", new int[]{1, 32769, 32767});
    Object result = evalCF(mode, "List<Integer> results = new ArrayList<>(); for (int element : elements) { if (element == 1 || element == 32769 || element == 32767) { results.add(element); } } return results;", vars);
    assertThat((List<?>) result).hasSize(3);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void stringWithTernaryIf(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    assertThat(evalCF(mode, "System.out.print(\"Hello : \" + (foo != null ? \"FOO!\" : \"NO FOO\") + \". Bye.\"); return null;")).isNull();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void calculateAge(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: #type# cast annotation not supported");
    Calendar c1 = Calendar.getInstance();
    c1.set(1999, 0, 10);
    Map<String, Object> objectMap = new HashMap<>();
    Map<String, Object> propertyMap = new HashMap<>();
    propertyMap.put("GEBDAT", c1.getTime());
    objectMap.put("EV_VI_ANT1", propertyMap);
    assertEvalCF(mode, "new PDFFieldUtil().calculateAge(EV_VI_ANT1.GEBDAT#java.util.Date#) >= 25 ? \"Y\" : \"N\"", objectMap, "N");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forInitializerScope(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with for/return not supported");
    assertThat(evalCF(mode, "for (int i = 0; i < 10; i++) { String s = \"fop\"; }\nfor (int i = 0; i < 10; i++) { String s = \"foo\"; }\nreturn null;")).isNull();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forEachTerminateFlow(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with for/return not supported");
    assertEvalCF(mode, "for(int i=0;i<5;i++) {\nSystem.out.println(\"LOOP\" + i);\nreturn true;\n}\nSystem.out.println(\"END\");\nreturn false;", true);
}

@Test
@Disabled("function-declaration: not representable in MVEL3")
void functionCall() {
}

@Test
@Disabled("function-declaration: not representable in MVEL3")
void multipleArgumentsInFunction() {
}

@Test
@Disabled("function-declaration: not representable in MVEL3")
void recursiveFunction() {
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void listConcatViaAddAll(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEvalCF(mode, "var x = 1; var y = 2; List<Integer> l = new ArrayList<>(); l.add(x); l.add(y); l.addAll([3, 4]); return l;", Arrays.asList(1, 2, 3, 4));
}
@Test
void qualifiedForLoop() {
    List<Foo> l = new ArrayList<>();
    l.add(new Foo());
    l.add(new Foo());
    l.add(new Foo());
    Map<String, Object> vars = new HashMap<>();
    vars.put("l", l);
    Evaluator<Map<String, Object>, Void, Object> evaluator = MVEL
            .map(new Declaration<>("l", Type.type(List.class, "<org.mvel3.Foo>")))
            .out(Type.OBJECT)
            .block("String s = \"\"; for (Foo f : l) { s += f.name; } return s;")
            .imports(CF_IMPORTS)
            .compile();
    assertThat(evaluator.eval(vars)).isEqualTo("dogdogdog");
}

@Test
void nestedMethodCall() {
    List<TargetClass> elements = new ArrayList<>();
    elements.add(new TargetClass());
    Map<String, Object> vars = new HashMap<>();
    vars.put("elements", elements);
    Evaluator<Map<String, Object>, Void, Object> evaluator = MVEL
            .map(new Declaration<>("elements", Type.type(List.class, "<" + TargetClass.class.getCanonicalName() + ">")))
            .out(Type.OBJECT)
            .block("List<TargetClass> results = new ArrayList<>(); for (TargetClass element : elements) { if (element.targetValue == 5) { results.add(element); } } return results;")
            .imports(CF_IMPORTS)
            .compile();
    assertThat((List<?>) evaluator.eval(vars)).hasSize(1);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void noScopeLeakage(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/var/return not supported");
    String ex = "if (true) { var i = 0; } return i;";
    assertThatThrownBy(() -> evalCF(mode, ex, new HashMap<>()))
            .isInstanceOf(Exception.class);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void variableVisibleInsideScope(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/var/return not supported");
    String ex = "if (true) { var i = 7; return i; } return 0;";
    assertEvalCF(mode, ex, new HashMap<>(), 7);
}



@ParameterizedTest
@EnumSource(ExecutionMode.class)
void trailingNewLine(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    assertEval(mode, "if (true) { return \"ok\"; } else if (false) { return \"ko\"; } else { return \"ko\"; }\n", "ok");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void trailingBlank(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    assertEval(mode, "if (true) { return \"ok\"; } else if (false) { return \"ko\"; } else { return \"ko\"; } ", "ok");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void noTrailingBlank(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    assertEval(mode, "if (true) { return \"ok\"; } else if (false) { return \"ko\"; } else { return \"ko\"; }", "ok");
}


// --- from CoreMiscAdaptedTest ---

    @Test
    void assertKeyword() {
        assertThatThrownBy(() -> {
            Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                    "assert 1 == 2; return null;", Object.class, Set.of(), Map.of());
            eval.eval(Map.of());
        }).isInstanceOf(AssertionError.class);
    }

// --- from CoreRegressionAdaptedTest ---

    @Disabled("pre-existing: FQCN resolution of java.util.regex.Pattern")
    @Test
    void jIRA166() {
        Evaluator<Map<String, Object>, Void, String> eval = new MVEL().compileMapBlock(
                "if (java.util.regex.Pattern.compile(\"hoge\").matcher(\"hogehogehoge\").find()) { return \"foo\"; } else { return \"bar\"; }",
                String.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo("foo");
    }

    @Test
    void mVEL222() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "for (int i = 0; i < 10; i++) { values[i] = 1.0; } return null;",
                Object.class, Set.of(), Map.of("values", Type.type(double[].class)));
        double[]            values     = new double[10];
        Map<String, Object> scriptVars = new HashMap<>();
        scriptVars.put("values", values);
        for (int i = 0; i < 6; i++) {
            eval.eval(scriptVars);
        }
        assertThat(values[0]).isEqualTo(1.0);
    }

    @Test
    void parsingRegression() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "if (false) { System.out.println(\" foo\"); } else { System.out.println(\" bar\"); } return null;",
                Object.class, Set.of(), Map.of());
        eval.eval(Map.of());
    }

    @Disabled("inline-import: original uses inline import and references Grid/Model classes that do not exist")
    @Test
    void jIRA140() {
    }

// --- from FailureAdaptedTest ---

    @Test
    void shouldFail8() {
        assertThatThrownBy(() -> new MVEL().compileMapExpression("for (String s : new java.util.HashMap()) { }", Object.class, Set.of(), java.util.Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void shouldFail11() {
        assertThatThrownBy(() -> new MVEL().compileMapBlock("for (int i = 0; i--; i++) {}", Object.class, Set.of(), java.util.Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

}
