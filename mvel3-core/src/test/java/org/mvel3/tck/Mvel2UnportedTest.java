package org.mvel3.tck;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for MVEL2 features not ported to MVEL3.
 * Kept as inventory of what MVEL2 had — may be deleted once
 * the decision is final.
 *
 * <ul>
 *   <li>.class literals — causes ambiguity; use Class.forName() instead</li>
 *   <li>def function definitions — superseded by Java lambdas</li>
 * </ul>
 */
public class Mvel2UnportedTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    private static Set<String> imports(final String... names) {
        return new LinkedHashSet<>(List.of(names));
    }

    // ---- .class literals ----

    @Disabled("MVEL2 feature — .class literals not ported; use Class.forName() instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classLiteralWithExactImport(ExecutionMode mode) {
        assertThat(mode.eval("return HashMap.class;", imports("java.util.HashMap"), new HashMap<>()))
                .isEqualTo(HashMap.class);
    }

    @Disabled("MVEL2 feature — .class literals not ported; use Class.forName() instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classLiteralWithWildcardImport(ExecutionMode mode) {
        assertThat(mode.eval("return HashMap.class;", imports("java.util.*"), new HashMap<>()))
                .isEqualTo(HashMap.class);
    }

    @Disabled("MVEL2 feature — .class literals not ported; use Class.forName() instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classLiteralBufferedReader(ExecutionMode mode) {
        assertThat(mode.eval("return BufferedReader.class;", imports("java.io.*"), new HashMap<>()))
                .isEqualTo(java.io.BufferedReader.class);
    }

    @Disabled("MVEL2 feature — .class literals not ported; use Class.forName() instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classLiteralInnerClass(ExecutionMode mode) {
        assertThat(mode.eval("return ImportTest.Fruit.Apple.class;",
                imports(ImportTest.class.getCanonicalName()), new HashMap<>()))
                .isEqualTo(ImportTest.Fruit.Apple.class);
    }

    @Disabled("MVEL2 feature — .class literals not ported; use Class.forName() instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classLiteralFullyQualified(ExecutionMode mode) {
        assertEval(mode, "java.util.ArrayList.class", java.util.ArrayList.class);
    }

    // ---- def function definitions ----

    @Disabled("MVEL2 feature — def function definitions not ported; use lambdas instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void thatFunctionsCloseOverArguments(ExecutionMode mode) {
    }

    @Disabled("MVEL2 feature — def function definitions not ported; use lambdas instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anonymousFunction(ExecutionMode mode) {
    }

    @Disabled("MVEL2 feature — def function definitions not ported; use lambdas instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira207(ExecutionMode mode) {
    }

    @Disabled("MVEL2 feature — def function definitions not ported; use lambdas instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void callGlobalStaticFunctionFromMVELFunction(ExecutionMode mode) {
    }

    @Disabled("MVEL2 feature — def function definitions not ported; use lambdas instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira174(ExecutionMode mode) {
    }

    @Disabled("MVEL2 feature — def function definitions not ported; use lambdas instead")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anonymousFunctionDecl(ExecutionMode mode) {
    }

    @Disabled("MVEL2 feature — def function definitions not ported; error handling test")
    @Test
    void shouldFailBadFunctionCall() {
        assertThatThrownBy(() -> {
            if ("def foo() { \"bar\" }; foo(123);".indexOf(';') > 0) {
                new MVEL().compileMapBlock("def foo() { \"bar\" }; foo(123);", Object.class, java.util.Set.of(), java.util.Map.of());
            } else {
                new MVEL().compileMapExpression("def foo() { \"bar\" }; foo(123);", Object.class, java.util.Set.of(), java.util.Map.of());
            }
        }).isInstanceOf(Exception.class);
    }

    @Disabled("MVEL2 feature — def function definitions not ported; error handling test")
    @Test
    void shouldFailBadFunctionDef() {
        assertThatThrownBy(() -> new MVEL().compileMapExpression("def x(_", Object.class, java.util.Set.of(), java.util.Map.of()))
                .isInstanceOf(Exception.class);
    }
}
