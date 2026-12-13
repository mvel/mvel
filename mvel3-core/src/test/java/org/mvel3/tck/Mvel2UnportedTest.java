package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

// ---- Unportable MVEL2 features (session 21) ----

    @Disabled("MVEL2 feature — def function declarations superseded by lambdas")
    @Test
    void functionCall() {
    }

    @Disabled("MVEL2 feature — def function declarations superseded by lambdas")
    @Test
    void multipleArgumentsInFunction() {
    }

    @Disabled("MVEL2 feature — def function declarations superseded by lambdas")
    @Test
    void recursiveFunction() {
    }

    @Disabled("MVEL2 feature — single-quote string literals not supported in MVEL3")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringAppendSingleQuote(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("c", "cat");
        assertEval(mode, "c + 'bar'", vars, "catbar");
    }

    @Disabled("MVEL2 feature — class aliasing (Foo244 = String) has no MVEL3 equivalent")
    @Test
    void classAliasing() {
    }

    @Disabled("MVEL2 feature — Java does not support > operator on null")
    @Test
    void jira92() {
    }

    @Disabled("MVEL2 feature — inline import with nonexistent classes")
    @Test
    void jIRA140() {
    }

    // <<< has no meaningful semantics distinct from <<. Left shift is identical for signed and
    // unsigned values (unlike right shift, where sign extension vs zero fill matters). Neither
    // Kotlin (shl/shr/ushr) nor Ceylon (leftLogicalShift/rightLogicalShift/rightArithmeticShift)
    // defines an unsigned left shift. The only alternative reading — rotate left — is too niche
    // for an operator; use Integer.rotateLeft() directly if needed.
    @Disabled("MVEL2 feature — <<< unsigned left shift not in Java grammar")
    @Test
    void unsignedShiftLeft() {
    }

    @Disabled("MVEL2 feature — 'this' referred to root context in MVEL2; in MVEL3 'this' is the Evaluator instance")
    @Test
    void thisReference3() {
    }

    // MVEL2's chained 'or' (a or b or c) returned the first non-null/non-empty value.
    // MVEL3's elvis operator (a ?: b ?: c) provides identical semantics. The 'or' keyword
    // in MVEL3 is Java's || (boolean OR), not null-coalescing. No syntax gap — just
    // different spelling. See PropertyAccessTest for elvis TCK tests.
    @Disabled("MVEL2 feature — chained 'or' (chor) operator has no Java equivalent")
    @Test
    void literalReduction() {
    }

    @Disabled("MVEL2 feature — dynamic deop: compiled expression reused with different input type requires runtime interpretation")
    @Test
    void dynamicDeop() {
    }

    @Disabled("MVEL2 feature — stale reflective accessor: compiled expression reused with different collection type")
    @Test
    void staleReflectiveCollectionAccessor() {
    }

    @Disabled("MVEL2 feature — with() as inline expression returning the modified target")
    @Test
    void newUsingWith() {
    }

    @Disabled("MVEL2 feature — void method used as expression value (MVEL2 returned null)")
    @Test
    void jIRA151d() {
    }

    @Disabled("MVEL2 feature — void method used as expression value (MVEL2 returned null)")
    @Test
    void jIRA165b() {
    }

}
