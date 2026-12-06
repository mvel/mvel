package org.mvel3.tck;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Bar;
import org.mvel3.Foo;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;

class PropertyAccessTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intVariableAccess(ExecutionMode mode) {
        assertEval(mode, "x", Map.of("x", 42), 42);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringVariableAccess(ExecutionMode mode) {
        assertEval(mode, "name", Map.of("name", "hello"), "hello");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void propertyAccessViaGetter(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("test");
        assertEval(mode, "foo.name", Map.of("foo", foo), "test");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deepPropertyAccess(ExecutionMode mode) {
        Foo foo = new Foo();
        assertEval(mode, "foo.bar.name", Map.of("foo", foo), "dog");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void booleanPropertyAccess(ExecutionMode mode) {
        Foo foo = new Foo();
        assertEval(mode, "foo.bar.woof", Map.of("foo", foo), true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPropertyAccess(ExecutionMode mode) {
        Bar bar = new Bar();
        assertEval(mode, "bar.age", Map.of("bar", bar), 14);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void complexPropertyTernary(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("test");
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("threshold", 3);
        assertEval(mode, "foo.name.length() > threshold ? \"long\" : \"short\"", vars, "long");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedPropertyAndArithmetic(ExecutionMode mode) {
        Bar bar = new Bar();
        assertEval(mode, "bar.age + 1", Map.of("bar", bar), 15);
        assertEval(mode, "bar.age * 2", Map.of("bar", bar), 28);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafePropertyOnNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "null-safe !. operator");
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        assertThat(eval(mode, "foo!.bar", vars)).isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafePropertyOnNonNull(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "foo!.name", vars)).isEqualTo("dog");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeMethodOnNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "null-safe !. operator");
        Map<String, Object> vars = new HashMap<>();
        vars.put("str", null);
        assertThat(eval(mode, "str!.length()", vars)).isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeMethodOnNonNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("str", "hello"));
        assertThat(eval(mode, "str!.length()", vars)).isEqualTo(5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedNullSafeAllNull(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "null-safe !. operator");
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        assertThat(eval(mode, "foo!.bar!.name", vars)).isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedNullSafeFirstNonNull(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setBar(null);
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        assertThat(eval(mode, "foo!.bar!.name", vars)).isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeInTernary(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "null-safe !. operator");
        Map<String, Object> vars = new HashMap<>();
        vars.put("str", null);
        assertThat(eval(mode, "str!.length() != null ? str!.length() : -1", vars))
                .isEqualTo(-1);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeOnNonNullChainedMethodResult(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "foo!.bar!.name", vars)).isEqualTo("dog");
    }
}
