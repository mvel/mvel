package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.res.Base;
import org.mvel3.Evaluator;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.PDFFieldUtil;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.mvel3.test.res.Person;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Control flow with a hospital triage theme: patients, vitals, wards, severity levels.
 */
public class ControlFlowTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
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
            org.mvel3.operators.Operators.class.getCanonicalName(),
            "java.util.List",
            "java.util.ArrayList");

    private static Map<String, Object> createControlFlowVars() {
        Map<String, Object> map  = new HashMap<>();
        Base                base = new Base();
        map.put("base", base);
        map.put("foo", new Foo());
        map.put("c", "cat");
        map.put("pi", "3.14");
        map.put("hour", 60);
        map.put("zero", 0);
        map.put("fun", base.fun);
        map.put("name", "Mark");
        map.put("ctx", map);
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
        assertEval(mode, "painLevel > 5 ? \"severe\" : \"mild\"", Map.of("painLevel", 10), "severe");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedTernary(ExecutionMode mode) {
        assertEval(mode, "false ? true ? 9 : 5 : 1", 1);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaNestedIfReturn(ExecutionMode mode) {
        Map<String, Object> vars1 = new HashMap<>(Map.of("isEmergency", true, "needsImaging", true));
        assertThat(eval(mode, 
                "{ if (isEmergency) { if (needsImaging) { return 1; } return 2; } return 3; }", vars1))
                .isEqualTo(1);

        Map<String, Object> vars2 = new HashMap<>(Map.of("isEmergency", true, "needsImaging", false));
        assertThat(eval(mode, 
                "{ if (isEmergency) { if (needsImaging) { return 1; } return 2; } return 3; }", vars2))
                .isEqualTo(2);

        Map<String, Object> vars3 = new HashMap<>(Map.of("isEmergency", false, "needsImaging", true));
        assertThat(eval(mode, 
                "{ if (isEmergency) { if (needsImaging) { return 1; } return 2; } return 3; }", vars3))
                .isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockCompletionValue(ExecutionMode mode) {
        assertThat(eval(mode, "{ doseCount = 1; doseCount + 2; }", new HashMap<>()))
                .isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void topLevelBlockWithLocalVar(ExecutionMode mode) {
        assertThat(eval(mode, "{ int doseCount = 5; doseCount + 1; }", new HashMap<>()))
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
        Map<String, Object> vars = new HashMap<>();
        vars.put("log", new java.util.ArrayList<>());
        assertThat(eval(mode, 
                "{ log.add(1); return 99; log.add(2); }", vars))
                .isEqualTo(99);
        assertThat(vars.get("log")).isEqualTo(List.of(1));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void varDeclarationInBlock(ExecutionMode mode) {
        assertThat(eval(mode, 
                "{ var heartRate = 10; var respRate = 20; heartRate + respRate; }", new HashMap<>()))
                .isEqualTo(30);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multipleVarDeclarationsInOneStatement(ExecutionMode mode) {
        assertThat(eval(mode, 
                "{ int heartRate = 3, respRate = 4; heartRate + respRate; }", new HashMap<>()))
                .isEqualTo(7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyBlockReturnsNull(ExecutionMode mode) {
        assertThat(eval(mode, "{ }", new HashMap<>()))
                .isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockWithOnlyLocalVarDeclaration(ExecutionMode mode) {
        assertThat(eval(mode, "{ int heartRate = 42; }", new HashMap<>()))
                .isEqualTo(42);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ifWithoutElseReturnsFalsePathNull(ExecutionMode mode) {
        assertThat(eval(mode, 
                "{ if (false) { return 42; } }", new HashMap<>()))
                .isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classicForLoop(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        eval(mode, "{ for (int i = 0; i < 5; i++) { sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopWithBreak(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        eval(mode, 
                "{ for (int i = 0; i < 100; i++) { if (i >= 5) { break; } sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopWithContinue(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        eval(mode, 
                "{ for (int i = 0; i < 10; i++) { if (i % 2 == 0) { continue; } sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(25);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForLoop(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("vitals", List.of(1, 2, 3, 4, 5));
        vars.put("total", 0);
        eval(mode, "{ for (int reading : vitals) { total += reading; } }", vars);
        assertThat(vars.get("total")).isEqualTo(15);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForWithBreak(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("vitals", List.of(1, 2, 3, 4, 5));
        vars.put("total", 0);
        eval(mode, 
                "{ for (int reading : vitals) { if (reading > 3) { break; } total += reading; } }", vars);
        assertThat(vars.get("total")).isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForWithVar(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("wards", List.of("emergency", "pediatric", "cardiac"));
        vars.put("labels", new java.util.ArrayList<>());
        eval(mode, 
                "{ for (var ward : wards) { labels.add(ward.toUpperCase()); } }", vars);
        assertThat(vars.get("labels")).isEqualTo(List.of("EMERGENCY", "PEDIATRIC", "CARDIAC"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enhancedForOverPrimitiveArray(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>();
        vars.put("readings", new int[]{10, 20, 30});
        vars.put("total", 0);
        eval(mode, 
                "{ for (int reading : readings) { total += reading; } }", vars);
        assertThat(vars.get("total")).isEqualTo(60);
    }
// --- forEach from CollectionTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forEachSumArray(ExecutionMode mode) {
        assertEval(mode, "var total = 0; var readings = new int[] {1,2,3}; for (var reading : readings) { total += reading; } return total;", 6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forEachEarlyReturn(ExecutionMode mode) {
        assertEval(mode, "var readings = new int[] {1,2,3}; for (var reading : readings) { if (reading == 1) { return true; } } return false;", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forEachWithIfElseChain(ExecutionMode mode) {
        assertEval(mode, "var levels = new int[] {1,2,3,4}; var report = \"\"; for (var level : levels) {"
                         + " if (level == 1) { report += \"Critical\"; } else if (level == 2) { report += \"Serious\"; } "
                         + "else if (level == 3) { report += \"Moderate\"; } else { report += \"Minor\"; }"
                         + "} return report;", "CriticalSeriousModerateMinor");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedForLoops(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("sum", 0);
        eval(mode, 
                "{ for (int i = 0; i < 3; i++) { for (int j = 0; j < 3; j++) { sum += 1; } } }", vars);
        assertThat(vars.get("sum")).isEqualTo(9);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedForBreakOnlyInner(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("count", 0);
        eval(mode, 
                "{ for (int i = 0; i < 3; i++) { for (int j = 0; j < 10; j++) { if (j >= 2) { break; } count += 1; } } }", vars);
        assertThat(vars.get("count")).isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void whileLoop(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("doseCount", 0, "totalDose", 0));
        eval(mode, "{ while (doseCount < 5) { totalDose += doseCount; doseCount++; } }", vars);
        assertThat(vars.get("totalDose")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void whileWithBreak(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("doseCount", 0, "totalDose", 0));
        eval(mode, 
                "{ while (true) { if (doseCount >= 5) { break; } totalDose += doseCount; doseCount++; } }", vars);
        assertThat(vars.get("totalDose")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doWhileLoop(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("doseCount", 0, "totalDose", 0));
        eval(mode, "{ do { totalDose += doseCount; doseCount++; } while (doseCount < 5); }", vars);
        assertThat(vars.get("totalDose")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doWhileExecutesAtLeastOnce(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("heartRate", 0));
        eval(mode, "{ do { heartRate = 42; } while (false); }", vars);
        assertThat(vars.get("heartRate")).isEqualTo(42);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchMatchesCorrectCase(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("triageLevel", 2, "outcome", ""));
        eval(mode, 
                "{ switch (triageLevel) { case 1: outcome = \"immediate\"; break; case 2: outcome = \"urgent\"; break; case 3: outcome = \"delayed\"; break; } }", vars);
        assertThat(vars.get("outcome")).isEqualTo("urgent");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchDefaultWhenNoMatch(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("triageLevel", 99, "outcome", ""));
        eval(mode, 
                "{ switch (triageLevel) { case 1: outcome = \"immediate\"; break; default: outcome = \"routine\"; break; } }", vars);
        assertThat(vars.get("outcome")).isEqualTo("routine");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchEmptyLabelFallThrough(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("triageLevel", 1, "outcome", ""));
        eval(mode, 
                "{ switch (triageLevel) { case 1: case 2: outcome = \"immediate or urgent\"; break; case 3: outcome = \"delayed\"; break; } }", vars);
        assertThat(vars.get("outcome")).isEqualTo("immediate or urgent");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchFallThroughExecutesBothBlocks(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("triageLevel", 1, "alertCount", 0));
        eval(mode, 
                "{ switch (triageLevel) { case 1: alertCount = alertCount + 10; case 2: alertCount = alertCount + 1; break; case 3: alertCount = alertCount + 100; break; } }", vars);
        assertThat(vars.get("alertCount")).isEqualTo(11);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchWithStringSelector(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("symptom", "fever", "priority", 0));
        eval(mode, 
                "{ switch (symptom) { case \"fever\": priority = 1; break; case \"cough\": priority = 2; break; } }", vars);
        assertThat(vars.get("priority")).isEqualTo(1);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchNoMatchLeavesUnchanged(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("triageLevel", 5, "outcome", "unassessed"));
        eval(mode, 
                "{ switch (triageLevel) { case 1: outcome = \"immediate\"; break; case 2: outcome = \"urgent\"; break; } }", vars);
        assertThat(vars.get("outcome")).isEqualTo("unassessed");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchNoException(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("status", ""));
        eval(mode, 
                "{ try { status = \"treated\"; } catch (Exception e) { status = \"escalated\"; } }", vars);
        assertThat(vars.get("status")).isEqualTo("treated");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchCatchesException(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("status", ""));
        vars.put("sensor", null);
        eval(mode, 
                "{ try { sensor.toString(); status = \"not reached\"; } catch (Exception e) { status = \"escalated\"; } }", vars);
        assertThat(vars.get("status")).isEqualTo("escalated");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryFinallyAlwaysRuns(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("status", "", "discharged", false));
        eval(mode, 
                "{ try { status = \"treated\"; } finally { discharged = true; } }", vars);
        assertThat(vars.get("status")).isEqualTo("treated");
        assertThat(vars.get("discharged")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchFinallyAllExecute(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("status", "", "discharged", false));
        vars.put("sensor", null);
        eval(mode, 
                "{ try { sensor.toString(); } catch (Exception e) { status = \"escalated\"; } finally { discharged = true; } }", vars);
        assertThat(vars.get("status")).isEqualTo("escalated");
        assertThat(vars.get("discharged")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryCatchExceptionVariableAccessible(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("errorDetail", ""));
        eval(mode, 
                "{ try { throw \"sensor failure\"; } catch (Exception e) { errorDetail = e.getMessage(); } }", vars);
        assertThat(vars.get("errorDetail")).isEqualTo("sensor failure");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsWhenExceptionPropagates(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("discharged", false, "handled", false));
        vars.put("sensor", null);
        eval(mode, 
                "{ try { try { sensor.toString(); } finally { discharged = true; } } catch (Exception e) { handled = true; } }", vars);
        assertThat(vars.get("discharged")).isEqualTo(true);
        assertThat(vars.get("handled")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsWhenCatchBodyReturns(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("discharged", false));
        vars.put("sensor", null);
        Object result = eval(mode, 
                "{ try { sensor.toString(); } catch (Exception e) { discharged = true; return 42; } finally { discharged = discharged; } }", vars);
        assertThat(result).isEqualTo(42);
        assertThat(vars.get("discharged")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void finallyRunsWhenCatchBodyThrows(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("discharged", false, "outerHandled", false));
        vars.put("sensor", null);
        eval(mode, 
                "{ try { try { sensor.toString(); } catch (Exception e) { throw \"rethrown\"; } finally { discharged = true; } } catch (Exception e) { outerHandled = true; } }", vars);
        assertThat(vars.get("discharged")).isEqualTo(true);
        assertThat(vars.get("outerHandled")).isEqualTo(true);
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
        Map<String, Object> vars = new HashMap<>(Map.of("discharged", false));
        eval(mode, 
                "{ try { return 42; } finally { discharged = true; } }", vars);
        assertThat(vars.get("discharged")).isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopBuildingListWithLambda(ExecutionMode mode) {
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

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ternaryIsdef(ExecutionMode mode) {
        assertEvalCF(mode, "Operators.isdef(\"name\", ctx) ? name : \"unknown\"", "Mark");
    }

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ternaryHtmlEntities(ExecutionMode mode) {
    assertEvalCF(mode, "true ? \"<test>\" : \"<poo>\"", "<test>");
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
    assertThat(evalCF(mode, "if (true) { System.out.println(\"test!\"); } return null;")).isNull();
}

    @ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyIfBlock(ExecutionMode mode) {
    assertEvalCF(mode, "var heartRate = 5; if (heartRate == 5) { } return heartRate;", 5);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyIfBlockNoSpaces(ExecutionMode mode) {
    assertEvalCF(mode, "var heartRate=5;if(heartRate==5){}return heartRate;", 5);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifTrueBranch(ExecutionMode mode) {
    assertEvalCF(mode, "if (5 > 4) { return 10; } else { return 5; }", 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifFalseBranch(ExecutionMode mode) {
    assertEvalCF(mode, "if (5 < 4) { return 5; } else { return 10; }", 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifFalseBranchNoSpaces(ExecutionMode mode) {
    assertEvalCF(mode, "if(5<4){return 5;}else{return 10;}", 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifAndElse(ExecutionMode mode) {
    assertEvalCF(mode, "if (false) { return false; } else { return true; }", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifAndElseif(ExecutionMode mode) {
    assertEvalCF(mode, "if (false) { return false; } else if(100 < 50) { return false; } else if (10 > 5) { return true; } return false;", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ifElseifCondensedGrammar(ExecutionMode mode) {
    assertEvalCF(mode, "if (false) return \"Bar\"; else return \"Foo244\";", "Foo244");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void compactIfElse(ExecutionMode mode) {
    assertEvalCF(mode, "if (false) { return \"bar\"; } else { return \"foo\"; }", "foo");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void doLoop(ExecutionMode mode) {
    assertEvalCF(mode, "int doseCount = 0; do { doseCount++; } while (doseCount != 10); return doseCount;", 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void doLoopUntil(ExecutionMode mode) {
    assertEvalCF(mode, "int heartRate=100;do{heartRate--;}while(!(heartRate==50)); return heartRate;", 50);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forLoopString(ExecutionMode mode) {
    assertEvalCF(mode, "String log = \"\"; for(int step=0;step<6;step++) { log += step; } return log;", "012345");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forLoopStringNoSpaces(ExecutionMode mode) {
    assertEvalCF(mode, "String log=\"\";for(int step=0;step<6;step++){log+=step;}return log;", "012345");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void untilLoop(ExecutionMode mode) {
    assertEvalCF(mode, "String log = \"\"; int step = 0; while (!(step == 6)) { log += step++; } return log;", "012345");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forLoopWithVar(ExecutionMode mode) {
    assertEvalCF(mode, "int capacity = 100; int filled = 0; for (int bed = 0; bed < capacity; bed++) { filled++; } return filled;", 100);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyLoopSemantics(ExecutionMode mode) {
    assertThat(evalCF(mode, "for (int i = 0; i < 100000; i++) { } return null;")).isNull();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void loopWithEscape(ExecutionMode mode) {
    assertEvalCF(mode, "int count = 0; for (; count < 10000; count++) {} return count;", 10000);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void staticallyTypedItemInForEach(ExecutionMode mode) {
    assertEvalCF(mode, "java.lang.StringBuffer log = new java.lang.StringBuffer(); for (int reading : new int[] { 1,2,3,4 }) { log.append(reading); } return log.toString();", "1234");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forEachFilterByValueMatch(ExecutionMode mode) {
    // Regression: #115
    Map<String, Object> vars = new HashMap<>();
    vars.put("elements", new int[]{1, 32769, 32767});
    Object result = evalCF(mode, "List<Integer> results = new ArrayList<>(); for (int element : elements) { if (element == 1 || element == 32769 || element == 32767) { results.add(element); } } return results;", vars);
    assertThat((List<?>) result).hasSize(3);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void stringWithTernaryIf(ExecutionMode mode) {
    assertThat(evalCF(mode, "System.out.print(\"Hello : \" + (foo != null ? \"FOO!\" : \"NO FOO\") + \". Bye.\"); return null;")).isNull();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void calculateAge(ExecutionMode mode) {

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
    assertThat(evalCF(mode, "for (int i = 0; i < 10; i++) { String ward = \"east\"; }\nfor (int i = 0; i < 10; i++) { String ward = \"west\"; }\nreturn null;")).isNull();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forEachTerminateFlow(ExecutionMode mode) {
    assertEvalCF(mode, "for(int i=0;i<5;i++) {\nSystem.out.println(\"LOOP\" + i);\nreturn true;\n}\nSystem.out.println(\"END\");\nreturn false;", true);
}

    @ParameterizedTest
@EnumSource(ExecutionMode.class)
void listConcatViaAddAll(ExecutionMode mode) {
    assertEvalCF(mode, "var systolic = 1; var diastolic = 2; List<Integer> vitals = new ArrayList<>(); vitals.add(systolic); vitals.add(diastolic); vitals.addAll([3, 4]); return vitals;", Arrays.asList(1, 2, 3, 4));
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
            .map(new Declaration<>("l", Type.type(List.class, "<" + Foo.class.getName() + ">")))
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
    String ex = "if (true) { var bedCount = 0; } return bedCount;";
    assertThatThrownBy(() -> evalCF(mode, ex, new HashMap<>()))
            .isInstanceOf(Exception.class);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void variableVisibleInsideScope(ExecutionMode mode) {
    String ex = "if (true) { var bedCount = 7; return bedCount; } return 0;";
    assertEvalCF(mode, ex, new HashMap<>(), 7);
}



@ParameterizedTest
@EnumSource(ExecutionMode.class)
void trailingNewLine(ExecutionMode mode) {
    assertEval(mode, "if (true) { return \"ok\"; } else if (false) { return \"ko\"; } else { return \"ko\"; }\n", "ok");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void trailingBlank(ExecutionMode mode) {
    assertEval(mode, "if (true) { return \"ok\"; } else if (false) { return \"ko\"; } else { return \"ko\"; } ", "ok");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void noTrailingBlank(ExecutionMode mode) {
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


    @Test
    void ifWithRegexPatternMatch() {
        // Regression: #166
        Evaluator<Map<String, Object>, Void, String> eval = new MVEL().compileMapBlock(
                "if (java.util.regex.Pattern.compile(\"hoge\").matcher(\"hogehogehoge\").find()) { return \"foo\"; } else { return \"bar\"; }",
                String.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo("foo");
    }

    @Test
    void forLoopRepeatedArrayAssign() {
        // Regression: MVEL-222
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
    void ifElseWithPrintStatements() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "if (false) { System.out.println(\" foo\"); } else { System.out.println(\" bar\"); } return null;",
                Object.class, Set.of(), Map.of());
        eval.eval(Map.of());
    }

    // --- from FailureAdaptedTest ---

    @Test
    void forEachOverMapThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapExpression("for (String s : new java.util.HashMap()) { }", Object.class, Set.of(), java.util.Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void forLoopDecrementConditionThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapBlock("for (int i = 0; i--; i++) {}", Object.class, Set.of(), java.util.Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

    // Assigning to a variable that a loop, a catch or a resource declared.

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void loopVariable_isAssignedInTheLoop(ExecutionMode mode) {
        assertThat(eval(mode, "{ int rounds = 0; for (int i = 0; i < 9; i++) { if (i == 3) { i = 7; } rounds++; } rounds; }")).isEqualTo(5);
        assertThat(eval(mode, "{ int sum = 0; for (int i = 0, j = 9; i < j; i++) { j = j - 1; sum += j; } sum; }")).isEqualTo(30);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forEachVariable_isAssignedInTheLoop(ExecutionMode mode) {
        assertThat(eval(mode, "{ String text = \"\"; for (String name : names) { if (name == null) { name = \"nobody\"; } text = text + name + \";\"; } text; }",
                        Map.of("names", Type.type(List.class, "<String>")), new HashMap<>(Map.of("names", java.util.Arrays.asList("Ann", null)))))
                .isEqualTo("Ann;nobody;");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void caughtException_isAssigned(ExecutionMode mode) {
        assertThat(eval(mode, "{ int r = 1; try { throw new RuntimeException(\"x\"); } catch (RuntimeException e) { e = null; r = e == null ? 2 : 3; } r; }")).isEqualTo(2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aNameUsedByALoop_isFreeAfterIt(ExecutionMode mode) {
        assertThat(eval(mode, "{ int sum = 0; for (int i = 0; i < 3; i++) { sum += i; } i = 10; sum + i; }")).isEqualTo(13);
    }

    // switch with arrows, as a statement and as a value.

    private static final Map<String, Type<?>> TRIAGE = Map.of("level", Type.type(int.class), "ward", Type.type(String.class));

    private static Map<String, Object> triage(int level) {
        return new HashMap<>(Map.of("level", level, "ward", "east"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchWithArrows_asAValue(ExecutionMode mode) {
        String wait = "return switch (level) { case 1, 2 -> \"now\"; case 3 -> { var minutes = 10 * 3; yield minutes + \" minutes\"; } default -> \"later\"; };";
        assertThat(eval(mode, wait, TRIAGE, triage(1))).isEqualTo("now");
        assertThat(eval(mode, wait, TRIAGE, triage(2))).isEqualTo("now");
        assertThat(eval(mode, wait, TRIAGE, triage(3))).isEqualTo("30 minutes");
        assertThat(eval(mode, wait, TRIAGE, triage(5))).isEqualTo("later");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchWithArrows_asAnInitializer(ExecutionMode mode) {
        assertThat(eval(mode, "{ int beds = switch (ward) { case \"east\" -> 12; default -> 0; }; beds + 1; }", TRIAGE, triage(1))).isEqualTo(13);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchWithArrows_asAStatement_doesNotFallThrough(ExecutionMode mode) {
        String count = "{ int calls = 0; switch (level) { case 1 -> calls = calls + 1; case 2 -> { calls = calls + 10; } default -> calls = calls + 100; } calls; }";
        assertThat(eval(mode, count, TRIAGE, triage(1))).isEqualTo(1);
        assertThat(eval(mode, count, TRIAGE, triage(2))).isEqualTo(10);
        assertThat(eval(mode, count, TRIAGE, triage(3))).isEqualTo(100);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchDefault_isTakenLastWhereverItStands(ExecutionMode mode) {
        assertThat(eval(mode, "{ int r = 0; switch (level) { default -> r = 9; case 1 -> r = 1; } r; }", TRIAGE, triage(1))).isEqualTo(1);
        assertThat(eval(mode, "{ int r = 0; switch (level) { default: r = 9; break; case 1: r = 1; break; } r; }", TRIAGE, triage(1))).isEqualTo(1);
        assertThat(eval(mode, "{ int r = 0; switch (level) { default: r = 9; case 1: r = r + 1; break; } r; }", TRIAGE, triage(7))).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchOnNull_failsAlsoIfThereIsADefault(ExecutionMode mode) {
        Map<String, Object> notAdmitted = new HashMap<>();
        notAdmitted.put("ward", null);
        for (String block : List.of(
                "{ int beds = 0; try { switch (ward) { case \"east\": beds = 12; break; default: beds = 4; } } catch (NullPointerException e) { beds = -1; } beds; }",
                "{ int beds = 0; try { switch (ward) { case \"east\" -> beds = 12; default -> beds = 4; } } catch (NullPointerException e) { beds = -1; } beds; }",
                "{ int beds = 0; try { beds = switch (ward) { case \"east\" -> 12; default -> 4; }; } catch (NullPointerException e) { beds = -1; } beds; }")) {
            assertThat(eval(mode, block, TRIAGE, new HashMap<>(notAdmitted))).as(block).isEqualTo(-1);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchInASwitch_yieldsToTheInnerOne(ExecutionMode mode) {
        String nurses = "return switch (level) { case 1 -> { yield (switch (ward) { case \"east\", \"west\" -> 3; default -> 2; }); } default -> 1; };";
        assertThat(eval(mode, nurses, TRIAGE, triage(1))).isEqualTo(3);
        assertThat(eval(mode, nurses, TRIAGE, triage(4))).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchThatGivesALambda(ExecutionMode mode) {
        String dose = "{ java.util.function.IntUnaryOperator dose = switch (level) { case 1 -> kilos -> kilos * 10; default -> kilos -> kilos * 5; }; dose.applyAsInt(70); }";
        assertThat(eval(mode, dose, TRIAGE, triage(1))).isEqualTo(700);
        assertThat(eval(mode, dose, TRIAGE, triage(3))).isEqualTo(350);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchByType_withAGuard(ExecutionMode mode) {
        // Before Java 21 javac does not know this kind of switch.
        assumeTrue(mode == ExecutionMode.INTERPRETED || Runtime.version().feature() >= 21);
        String greet = "return switch (visitor) { case String s when s.isEmpty() -> \"nobody\"; case String s -> s; case Person p -> p.name; default -> \"stranger\"; };";
        assertThat(eval(mode, greet, VISITOR, visitor(""))).isEqualTo("nobody");
        assertThat(eval(mode, greet, VISITOR, visitor("Bob"))).isEqualTo("Bob");
        assertThat(eval(mode, greet, VISITOR, visitor(new Person("Ann")))).isEqualTo("Ann");
        assertThat(eval(mode, greet, VISITOR, visitor(42))).isEqualTo("stranger");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchOnNull_isTakenByCaseNullOnly(ExecutionMode mode) {
        assumeTrue(mode == ExecutionMode.INTERPRETED || Runtime.version().feature() >= 21);
        Map<String, Object> nobody = new HashMap<>();
        nobody.put("ward", null);
        assertThat(eval(mode, "return switch (ward) { case \"east\" -> 1; case null -> 0; default -> 2; };", TRIAGE, new HashMap<>(nobody))).isEqualTo(0);
        assertThat(eval(mode, "return switch (ward) { case \"east\" -> 1; case null, default -> 2; };", TRIAGE, new HashMap<>(nobody))).isEqualTo(2);
        assertThatThrownBy(() -> eval(mode, "return switch (ward) { case \"east\" -> 1; default -> 2; };", TRIAGE, new HashMap<>(nobody)))
                .isInstanceOf(RuntimeException.class);
    }

    // A record pattern takes a record apart: its parts get names, with a type or with var.

    private static final String DELIVERY = "record Crate(String item, int count) { } record Van(Object cargo, String driver) { } Object seen = ";

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void recordPattern_namesTheComponents(ExecutionMode mode) {
        assumeTrue(mode == ExecutionMode.INTERPRETED || Runtime.version().feature() >= 21);
        String crate = DELIVERY + "new Crate(\"lamp\", 3); ";
        assertThat(eval(mode, crate + "return seen instanceof Crate(String item, int count) ? item + count : \"\";", VISITOR, visitor(1))).isEqualTo("lamp3");
        assertThat(eval(mode, crate + "return seen instanceof Crate(var item, var count) && count > 2 ? item.length() + count : 0;", VISITOR, visitor(1))).isEqualTo(7);
        assertThat(eval(mode, crate + "return switch (seen) { case Crate(final var item, int count) -> item + count; default -> \"\"; };", VISITOR, visitor(1))).isEqualTo("lamp3");

        String van = DELIVERY + "new Van(new Crate(\"lamp\", 3), null); ";
        assertThat(eval(mode, van + "return seen instanceof Van(Crate(var item, var count), var driver) ? item + count + driver : \"\";", VISITOR, visitor(1))).isEqualTo("lamp3null");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void recordPattern_takesANullWhereTheTypeIsThatOfTheComponent(ExecutionMode mode) {
        assumeTrue(mode == ExecutionMode.INTERPRETED || Runtime.version().feature() >= 21);
        String van = DELIVERY + "new Van(null, null); ";
        assertThat(eval(mode, van + "return seen instanceof Van(Object cargo, String driver) ? \"empty \" + cargo + driver : \"\";", VISITOR, visitor(1))).isEqualTo("empty nullnull");
        assertThat(eval(mode, van + "return seen instanceof Van(String cargo, var driver);", VISITOR, visitor(1))).isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void recordPattern_needsATypeOrVar(ExecutionMode mode) {
        String crate = DELIVERY + "new Crate(\"lamp\", 3); ";
        assertThatThrownBy(() -> eval(mode, crate + "return seen instanceof Crate(item, count);", VISITOR, visitor(1))).hasMessageContaining("Parse errors");
    }

    @Test
    void switchOnAnEnum_namesItsConstants() {
        // Interpreted only: a compiled class with an enum switch comes with a second class, which cannot be loaded yet.
        Map<String, Object> today = Map.of("day", java.time.DayOfWeek.SUNDAY);
        assertThat(eval(ExecutionMode.INTERPRETED, "return switch (day) { case SATURDAY, SUNDAY -> \"closed\"; default -> \"open\"; };", new HashMap<>(today))).isEqualTo("closed");
        assertThat(eval(ExecutionMode.INTERPRETED, "{ int r = 0; switch (day) { case SUNDAY: r = 1; break; default: r = 2; } r; }", new HashMap<>(today))).isEqualTo(1);
    }

    // instanceof with a name for the value.

    private static final Map<String, Type<?>> VISITOR = Map.of("visitor", Type.type(Object.class));

    private static Map<String, Object> visitor(Object value) {
        return new HashMap<>(Map.of("visitor", value));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofWithAName_givesTheValueItsType(ExecutionMode mode) {
        String greet = "if (visitor instanceof Person p) { return p.name; } return \"stranger\";";
        assertThat(eval(mode, greet, VISITOR, visitor(new Person("Ann")))).isEqualTo("Ann");
        assertThat(eval(mode, greet, VISITOR, visitor("Bob"))).isEqualTo("stranger");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofWithAName_inAConditionalExpression(ExecutionMode mode) {
        String greet = "visitor instanceof Person p ? p.name : \"stranger\"";
        assertThat(eval(mode, greet, VISITOR, visitor(new Person("Ann")))).isEqualTo("Ann");
        assertThat(eval(mode, greet, VISITOR, visitor("Bob"))).isEqualTo("stranger");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofWithAName_isUsedInTheSameCondition(ExecutionMode mode) {
        String greet = "if (visitor instanceof String s && s.length() > 3) { return s.toUpperCase(); } return \"short\";";
        assertThat(eval(mode, greet, VISITOR, visitor("Anna"))).isEqualTo("ANNA");
        assertThat(eval(mode, greet, VISITOR, visitor("Bob"))).isEqualTo("short");
        assertThat(eval(mode, greet, VISITOR, visitor(12345))).isEqualTo("short");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofWithAName_negated(ExecutionMode mode) {
        String greet = "if (!(visitor instanceof String s)) { return 0; } return s.length();";
        assertThat(eval(mode, greet, VISITOR, visitor("Anna"))).isEqualTo(4);
        assertThat(eval(mode, greet, VISITOR, visitor(12345))).isEqualTo(0);
    }

    @Override
    public Set<String> getImports() {
        Set<String> imports = DualModeTest.super.getImports();
        imports.add(Person.class.getCanonicalName());
        return imports;
    }

    // Code whose end cannot be reached needs no result of its own.

    private static final Map<String, Type<?>> DAY = Map.of("day", Type.type(java.time.DayOfWeek.class));

    private static Map<String, Object> on(java.time.DayOfWeek day) {
        return new HashMap<>(Map.of("day", day));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchOnAnEnum(ExecutionMode mode) {
        String staff = "{ int staff = 0; switch (day) { case SATURDAY: case SUNDAY: staff = 2; break; default: staff = 8; } staff; }";
        assertThat(eval(mode, staff, DAY, on(java.time.DayOfWeek.SUNDAY))).isEqualTo(2);
        assertThat(eval(mode, staff, DAY, on(java.time.DayOfWeek.MONDAY))).isEqualTo(8);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchThatReturnsInEveryCase(ExecutionMode mode) {
        for (String open : List.of(
                "{ switch (day) { case SATURDAY: case SUNDAY: return \"closed\"; default: return \"open\"; } }",
                "{ switch (day) { case SATURDAY, SUNDAY -> { return \"closed\"; } default -> { return \"open\"; } } }",
                "{ switch (day) { default: return \"open\"; case SATURDAY: case SUNDAY: return \"closed\"; } }")) {
            assertThat(eval(mode, open, DAY, on(java.time.DayOfWeek.SUNDAY))).isEqualTo("closed");
            assertThat(eval(mode, open, DAY, on(java.time.DayOfWeek.MONDAY))).isEqualTo("open");
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchThatReturnsInSomeCases(ExecutionMode mode) {
        for (String open : List.of(
                "{ switch (day) { case SUNDAY: return \"closed\"; } }",
                "{ switch (day) { case SUNDAY: return \"closed\"; default: break; } }",
                "{ switch (day) { case SUNDAY: return \"closed\"; default: if (day == null) { break; } day = null; } }",
                "{ switch (day) { case SUNDAY -> { return \"closed\"; } default -> { } } }")) {
            assertThat(eval(mode, open, DAY, on(java.time.DayOfWeek.SUNDAY))).isEqualTo("closed");
            assertThat(eval(mode, open, DAY, on(java.time.DayOfWeek.MONDAY))).isNull();
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void loopThatOnlyEndsWithAReturn(ExecutionMode mode) {
        assertThat(eval(mode, "{ int i = 0; while (true) { i++; if (i == 3) { return i; } } }")).isEqualTo(3);
        assertThat(eval(mode, "{ int i = 0; for (;;) { i++; if (i == 3) { return i; } } }")).isEqualTo(3);
        assertThat(eval(mode, "{ int i = 0; do { i++; if (i == 3) { return i; } } while (true); }")).isEqualTo(3);
        assertThat(eval(mode, "{ int i = 0; while (true) { while (true) { break; } if (i++ == 3) { return i; } } }")).isEqualTo(4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void loopThatCanBeLeft(ExecutionMode mode) {
        assertThat(eval(mode, "{ int i = 0; while (true) { i++; if (i == 3) { break; } } i; }")).isEqualTo(3);
        assertThat(eval(mode, "{ int i = 0; while (true) { i++; if (i == 3) { break; } } }")).isNull();
        assertThat(eval(mode, "{ int i = 0; rounds: while (true) { while (true) { if (i++ == 3) { break rounds; } } } }")).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryThatReturnsInItsFinally(ExecutionMode mode) {
        assertThat(eval(mode, "{ int i = 0; try { i = 1; } finally { return 5; } }")).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void labels(ExecutionMode mode) {
        assertThat(eval(mode, "{ int seats = 0; rows: for (int row = 0; row < 3; row++) { for (int seat = 0; seat < 5; seat++) { if (seat == 2) { continue rows; } seats++; } } seats; }"))
                .isEqualTo(6);
        assertThat(eval(mode, "{ int seats = 0; rows: while (true) { for (int seat : new int[] {1, 2, 3}) { if (seat == 3) { break rows; } seats++; } } seats; }"))
                .isEqualTo(2);
        assertThat(eval(mode, "{ int seats = 1; full: { if (seats == 1) { break full; } seats = 9; } seats; }")).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void switchWithRules_asAStatement(ExecutionMode mode) {
        String shifts = "{ int staff = 8; switch (day) { case SATURDAY, SUNDAY -> staff = 2; case MONDAY -> { staff = 9; } } staff; }";
        assertThat(eval(mode, shifts, DAY, on(java.time.DayOfWeek.SUNDAY))).isEqualTo(2);
        assertThat(eval(mode, shifts, DAY, on(java.time.DayOfWeek.MONDAY))).isEqualTo(9);
        assertThat(eval(mode, shifts, DAY, on(java.time.DayOfWeek.FRIDAY))).isEqualTo(8);
        assertThat(eval(mode, "{ switch (day) { case SUNDAY -> \"closed\"; default -> \"open\"; } }", DAY, on(java.time.DayOfWeek.SUNDAY)))
                .isEqualTo("closed");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void synchronizedAndEmptyStatements(ExecutionMode mode) {
        assertThat(eval(mode, "{ int count = 1; synchronized (day) { count++; }; ; count; }", DAY, on(java.time.DayOfWeek.MONDAY))).isEqualTo(2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void tryClosesItsResources(ExecutionMode mode) {
        assertThat(eval(mode, """
                {
                    var closed = new ArrayList<String>();
                    try (org.mvel3.test.res.Door front = new org.mvel3.test.res.Door("front", closed);
                         var back = new org.mvel3.test.res.Door("back", closed)) {
                        closed.add("in");
                    }
                    closed;
                }""")).isEqualTo(List.of("in", "back", "front"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aGuardWithANegatedPattern_namesTheValueInWhatFollows(ExecutionMode mode) {
        String badge = "{ if (!(visitor instanceof String name) || name.isEmpty()) { return \"?\"; } return name.charAt(0) + \"-\" + name.length(); }";
        assertThat(eval(mode, badge, VISITOR, visitor("Anna"))).isEqualTo("A-4");
        assertThat(eval(mode, badge, VISITOR, visitor(""))).isEqualTo("?");
        assertThat(eval(mode, badge, VISITOR, visitor(12345))).isEqualTo("?");
    }
}
