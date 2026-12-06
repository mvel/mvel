package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.Test;
import org.mvel3.MVEL;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class FunctionTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    public static class Funcs {
        public static String heyFoo() {
            return "Foobar";
        }

        public static Object identity(final Object x) {
            return x;
        }

        public static int add(final int x, final int y) {
            return x + y;
        }

        public static int increment(final int i) {
            return i + 1;
        }

        public static double addDouble(final double a, final double b) {
            return a + b;
        }

        public static int max(final int a, final int b) {
            if (a > b) {
                return a;
            } else {
                return b;
            }
        }
    }

    @Override
    public Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add(Funcs.class.getCanonicalName());
        return imports;
    }

    // --- from FunctionsAdaptedTest ---

    @Disabled("function-declaration: not representable")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void thatFunctionsCloseOverArguments(ExecutionMode mode) {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        assertEval(mode, "return Funcs.heyFoo() + Funcs.heyFoo();", "FoobarFoobar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall1(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        assertEval(mode, "return Funcs.heyFoo() + Funcs.heyFoo();", "FoobarFoobar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall3(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        assertEval(mode, "var a = \"foo\"; var b = \"bar\"; return (a + b).toUpperCase();", "FOOBAR");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall4(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        assertEval(mode, "return Funcs.identity(\"barfoo\");", "barfoo");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall5(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        assertEval(mode, "return Funcs.add(7, 3);", 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall6(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        assertEval(mode, "return Funcs.identity(\"foo\");", "foo");
    }

    @Disabled("function-declaration: not representable")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anonymousFunction(ExecutionMode mode) {
    }

    @Disabled("function-declaration: not representable")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira207(ExecutionMode mode) {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void branchesWithReturn(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        assertEval(mode, "var val = Funcs.max(20, 30); return val;", 30);
    }

    @Disabled("function-declaration: not representable")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void callGlobalStaticFunctionFromMVELFunction(ExecutionMode mode) {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deepNestedLoopsInFunction(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with while/return not supported");
        assertEval(mode, "int i = 0; int x = 0; while (i < 1) { x++; while (i < 10) { i = Funcs.increment(i); } } "
                         + "if (x == 1) { return i; } else { return -1; }", 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functions5(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        assertEval(mode, "return Funcs.addDouble(1.5, 5.25);", 6.75);
    }

    @Disabled("function-declaration: not representable")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira174(ExecutionMode mode) {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mvel225(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        assertEval(mode, "int a = 1; a++; return a;", 2);
    }

    @Disabled("function-declaration: not representable")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anonymousFunctionDecl(ExecutionMode mode) {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionSemantics(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        assertEval(mode, "String x__0 = \"\"; return \"boob\".equals(Funcs.identity(x__0 = \"boob\")) "
                         + "&& x__0.equals(\"boob\");", true);
    }

// --- from FailureAdaptedTest ---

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

@Test
void shouldFailBadFunctionDef() {
    assertThatThrownBy(() -> new MVEL().compileMapExpression("def x(_", Object.class, java.util.Set.of(), java.util.Map.of()))
            .isInstanceOf(Exception.class);
}
}
