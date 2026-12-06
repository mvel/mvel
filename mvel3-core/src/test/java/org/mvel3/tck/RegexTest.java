package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class RegexTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    // --- from RegularExpressionAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void regExpOK(ExecutionMode mode) {
        assertEval(mode, "\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\")", true);
        assertEval(mode, "1 == 0 || (\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\"))", true);
        assertEval(mode, "\"Hello\".matches(\"[a-zA-Z]{0,5}\")", true);
    }

    @Test
    void regExpPreCompiledBug() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "\"Hello\".toUpperCase().matches(\"[a-zA-Z]{0,5}\")", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void regExpOrBug() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "1 == 0 || (\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\"))", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void regExpAndBug() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "1 == 1 && (\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\"))", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void regExSurroundedByBrackets() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "x.matches(\"f.*\")", Boolean.class, Set.of(), Map.of("x", Type.type(String.class)));
        assertThat(eval.eval(Map.of("x", "foobie"))).isTrue();
    }

    @Test
    void mvel231() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var Q8152405 = \"1\"; return Q8152405 != null && Q8152405.matches(\"^[0-9]$\");",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void parsingStability4() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var vv = \"Edson\"; return !(vv.matches(\"Mark\"));",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void regExOR() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "os.matches(\"windows|unix\")", Boolean.class, Set.of(), Map.of("os", Type.type(String.class)));
        assertThat(eval.eval(Map.of("os", "windows"))).isTrue();
    }

    @Test
    void regExOR2() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "\"windows\".matches(\"windows|unix\")", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void regExMatch() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var test = \"foo\"; var ex = \"f.*\"; return test.matches(ex);",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }
}
