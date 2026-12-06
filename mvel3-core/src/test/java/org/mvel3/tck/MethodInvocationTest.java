package org.mvel3.tck;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Address;
import org.mvel3.Bar;
import org.mvel3.Base;
import org.mvel3.Cheese;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.Person;
import org.mvel3.SampleBean;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class MethodInvocationTest implements DualModeTest {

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


    private static Set<String> getTypesTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add("java.math.BigInteger");
        imports.add("java.text.SimpleDateFormat");
        imports.add(Address.class.getCanonicalName());
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        imports.add(Cheese.class.getCanonicalName());
        imports.add(Person.class.getCanonicalName());
        imports.add(SampleBean.class.getCanonicalName());
        return imports;
    }

    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, getTypesTestImports(), vars);
    }

    public static class A {
        public void foo(String s)        {}

        public void bar(String s)        {}

        public List<String> getStrings() {return List.of("hi", "there");}
    }

    public static class B extends A {
        @Override
        public void foo(String s) {super.foo(s);}

        public void bar(int s) {}
    }

    public static class C extends A {}

    public static class AGenericTestClass {
        private Map<String, String> map;

        public Map<String, String> getMap()         {return map;}

        public void setMap(Map<String, String> map) {this.map = map;}
    }

    public static class EchoContext {
        public String echo(String str) {return str;}
    }

    public static class ScriptHelper228 {
        public void methodA()           {}

        public void methodB(int param1) {}
    }

    public static class Person228 {
        public String getName() {return "foo";}
    }

    @Test
    void overriddenMethodCallViaBaseType() {
        A                   b    = new B();
        A                   c    = new C();
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", b);
        vars.put("value", "123");
        executeExpression("a.foo(value); return true;", vars);
        vars.put("a", c);
        executeExpression("a.foo(value); return true;", vars);
    }

    @Test
    void overloadedMethodCallViaBaseType() {
        A                   b    = new B();
        A                   a    = new A();
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", b);
        vars.put("value", "123");
        executeExpression("a.bar(value); return true;", vars);
        vars.put("a", a);
        executeExpression("a.bar(value); return true;", vars);
    }

    @Test
    void strictStaticMethodCall() {
        assertThat(executeExpression("Bar.staticMethod()", Collections.emptyMap())).isEqualTo(1);
    }

    @Test
    void contextMethodCallsInStrongMode() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("ctx", new EchoContext());
        assertThat(executeExpression("ctx.echo(\"Mac\")", vars)).isEqualTo("Mac");
    }

    @Test
    void methodReturnTypeInference() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertThat(executeExpression("foo.happy()", vars)).isEqualTo("happyBar");
        assertThat(executeExpression("foo.happy()", vars)).isInstanceOf(String.class);
    }

    @Test
    void toStringOnStronglyTyped() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", "hello");
        assertThat(executeExpression("a.toString()", vars)).isEqualTo("hello");
    }

    @Test
    void equalsMethodCall() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", "hello");
        vars.put("var2", "hello");
        assertThat(executeExpression("var1.equals(var2)", vars)).isEqualTo(true);
    }

    @Test
    void stringBuilderForLoopAppend() {
        String script = "var sb = new StringBuilder(); for (int i = 0; i < 2; i++) { sb.append(i); } return sb.toString();";
        assertThat(executeExpression(script, Collections.emptyMap())).isEqualTo("01");
    }

    @Disabled("mvel3 does not yet support string literal member reference: \"test\".matches")
    @Test
    void stringLiteralMemberReference() {
        String script = "if (\"test\".matches(\"[0-9]\")) { return false; } else { var sqf = new SimpleDateFormat(\"yyyyMMdd\"); return true; }";
        assertThat(executeExpression(script, Collections.emptyMap())).isEqualTo(true);
    }

    @Disabled("mvel3 may not detect undefined method at compile time for simple expressions")
    @Test
    void undefinedMethodDetection() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("helper", new ScriptHelper228());
        vars.put("person", new Person228());
        String script = "helper.methodB(2); person.getName2();";
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> executeExpression(script, vars));
    }

    @Test
    void chainedMethodCallsWithTypeInference() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        Object result = executeExpression("base.list.get(0).length()", vars);
        assertThat(result).isEqualTo(5);
    }

    @Test
    void genericMethods() {
        AGenericTestClass a = new AGenericTestClass();
        a.setMap(new HashMap<>());
        a.getMap().put("x", "10");
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", a);
        Number result = (Number) executeExpression("Integer.parseInt(a.getMap().get(\"x\"))", vars);
        assertThat(result.intValue()).isEqualTo(10);
    }

}
