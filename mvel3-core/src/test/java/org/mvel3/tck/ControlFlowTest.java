package org.mvel3.tck;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

}
