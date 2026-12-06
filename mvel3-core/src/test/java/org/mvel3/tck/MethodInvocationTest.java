package org.mvel3.tck;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Bar;
import org.mvel3.Foo;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MethodInvocationTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodCallNoArgs(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("test");
        assertEval(mode, "foo.getName()", Map.of("foo", foo), "test");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodCallWithArg(ExecutionMode mode) {
        Foo foo = new Foo();
        assertEval(mode, "foo.toUC(\"hello\")", Map.of("foo", foo), "HELLO");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedMethodAndConcat(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("xxx");
        Bar bar = new Bar();
        bar.setName("yyy");
        assertEval(mode, "foo.getName() + bar.getName()", Map.of("foo", foo, "bar", bar), "xxxyyy");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodOnStringVariable(ExecutionMode mode) {
        assertEval(mode, "name.length()", Map.of("name", "hello"), 5);
        assertEval(mode, "name.toUpperCase()", Map.of("name", "hello"), "HELLO");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newArrayList(ExecutionMode mode) {
        Object result = eval(mode, "new ArrayList()", new HashMap<>());
        assertThat(result).isInstanceOf(java.util.ArrayList.class);
        assertThat(result).isEqualTo(new java.util.ArrayList<>());
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newHashMap(ExecutionMode mode) {
        assertThat(eval(mode, "new HashMap()", new HashMap<>()))
                .isInstanceOf(java.util.HashMap.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newObjectCreationAndMethodCall(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", new java.util.ArrayList<>());
        eval(mode, "{ list.add(new ArrayList()); list.add(new HashMap()); }", vars);
        @SuppressWarnings("unchecked")
        java.util.List<Object> list = (java.util.List<Object>) vars.get("list");
        assertThat(list).hasSize(2);
        assertThat(list.get(0)).isInstanceOf(java.util.ArrayList.class);
        assertThat(list.get(1)).isInstanceOf(java.util.HashMap.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newWithConstructorArgs(ExecutionMode mode) {
        Foo                 foo  = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "new String(\"hello\")", vars))
                .isEqualTo("hello");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodCallListOf(ExecutionMode mode) {
        assertThat(eval(mode, "List.of(1, 2, 3)", new HashMap<>()))
                .isEqualTo(List.of(1, 2, 3));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodCallMathMax(ExecutionMode mode) {
        assertThat(eval(mode, "Math.max(a, b)",
                                                  new HashMap<>(Map.of("a", 10, "b", 20))))
                .isEqualTo(20);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodCallMathMin(ExecutionMode mode) {
        assertThat(eval(mode, "Math.min(3, 7)", new HashMap<>()))
                .isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodCallChained(ExecutionMode mode) {
        assertThat(eval(mode, "String.valueOf(42).length()", new HashMap<>()))
                .isEqualTo(2);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticFieldAccess(ExecutionMode mode) {
        assertThat(eval(mode, "Integer.MAX_VALUE", new HashMap<>()))
                .isEqualTo(Integer.MAX_VALUE);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listContainsMethodCall(ExecutionMode mode) {
        Map<String, Object> vars1 = new HashMap<>();
        vars1.put("list", new ArrayList<>(List.of("hello", "world")));
        assertThat(eval(mode, "list.contains(\"hello\")", vars1)).isEqualTo(true);

        Map<String, Object> vars2 = new HashMap<>();
        vars2.put("list", new ArrayList<>(List.of("foo", "bar")));
        assertThat(eval(mode, "list.contains(\"hello\")", vars2)).isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringMatchesMethodCall(ExecutionMode mode) {
        assertThat(eval(mode, "s.matches(\"[a-z]+\")", new HashMap<>(Map.of("s", "hello"))))
                .isEqualTo(true);
        assertThat(eval(mode, "s.matches(\"[a-z]+\")", new HashMap<>(Map.of("s", "HELLO"))))
                .isEqualTo(false);
    }


}
