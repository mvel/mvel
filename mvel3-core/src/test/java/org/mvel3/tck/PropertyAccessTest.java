package org.mvel3.tck;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Address;
import org.mvel3.Bar;
import org.mvel3.Base;
import org.mvel3.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.MiscTestClass;
import org.mvel3.Order;
import org.mvel3.Person;
import org.mvel3.SampleBean;
import org.mvel3.TestInterface;
import org.mvel3.Type;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static java.lang.System.currentTimeMillis;
import static org.assertj.core.api.Assertions.assertThat;

public class PropertyAccessTest implements DualModeTest {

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

    private static Object executeExpressionWithDefaultVariables(String expression) {
        MVEL mvel = new MVEL();
        if (expression.indexOf(';') > 0) {
            Map<String, Object>  vars  = createTestMap();
            Map<String, Type<?>> types = MVEL.getTypeMap(vars);
            Declaration[] declarations = types.entrySet().stream()
                                              .map(entry -> new Declaration(entry.getKey(), entry.getValue()))
                                              .collect(Collectors.toList()).toArray(new Declaration[0]);
            Evaluator<Map<String, Object>, Void, Object> runtime =
                    MVEL.map(declarations).out(Type.OBJECT).block(expression).imports(getTypesTestImports()).compile();
            return runtime.eval(vars);
        } else {
            return mvel.executeExpression(expression, getTypesTestImports(), createTestMap());
        }
    }

    private static Map<String, Object> createTestMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("foo", new Foo());
        map.put("a", null);
        map.put("b", null);
        map.put("c", "cat");
        map.put("BWAH", "");
        map.put("misc", new MiscTestClass());
        map.put("pi", "3.14");
        map.put("hour", 60);
        map.put("zero", 0);
        map.put("array", new String[]{"", "blip"});
        map.put("order", new Order());
        map.put("$id", 20);
        map.put("five", 5);
        map.put("testImpl", new TestInterface() {
            public String getName() {return "FOOBAR!";}

            public boolean isFoo()  {return true;}
        });
        map.put("ipaddr", "10.1.1.2");
        map.put("dt1", new Date(currentTimeMillis() - 100000));
        map.put("dt2", new Date(currentTimeMillis()));
        return map;
    }

    public static class MapWrapper {
        private Map<String, Object> map = new HashMap<>();

        public Map<String, Object> getMap()         {return map;}

        public void setMap(Map<String, Object> map) {this.map = map;}
    }

    public static class PersonAddresses {
        private List<Address> addresses = new ArrayList<>();

        public List<Address> getAddresses()               {return addresses;}

        public void setAddresses(List<Address> addresses) {this.addresses = addresses;}
    }

    @Test
    void genericInference() {
        Map<String, Object> vars = new HashMap<>();
        Person              p    = new Person("test");
        p.setFootributes(new ArrayList<>());
        p.getFootributes().add(new Foo());
        vars.put("person", p);
        Object result = executeExpression("person.footributes[0].name", vars);
        assertThat(result).isEqualTo("dog");
        assertThat(result).isInstanceOf(String.class);
    }

    @Test
    void genericInference2() {
        Map<String, Object> vars = new HashMap<>();
        Person              p    = new Person("test");
        p.setMaptributes(new HashMap<>());
        p.getMaptributes().put("fooey", new Foo());
        vars.put("person", p);
        Object result = executeExpression("person.maptributes[\"fooey\"].name", vars);
        assertThat(result).isEqualTo("dog");
        assertThat(result).isInstanceOf(String.class);
    }

    @Test
    void egressTypeCorrect2() {
        Map<String, Object> vars = new HashMap<>();
        SampleBean          s    = new SampleBean();
        s.getMap2().put("yyy", 1);
        vars.put("sampleBean", s);
        assertThat(executeExpression("sampleBean.map2[\"yyy\"]", vars)).isEqualTo(1);
    }

    @Test
    void mapPropertyAccess() {
        MapWrapper wrapper = new MapWrapper();
        wrapper.getMap().put("key", "value");
        Map<String, Object> vars = new HashMap<>();
        vars.put("wrapper", wrapper);
        assertThat(executeExpression("wrapper.map[\"key\"]", vars)).isEqualTo("value");
    }

    @Test
    void providedExternalTypes() {
        assertThat(executeExpressionWithDefaultVariables("foo.bar")).isInstanceOf(Bar.class);
    }

    @Test
    void providedExternalTypesDeep() {
        assertThat(executeExpressionWithDefaultVariables("foo.bar.name")).isEqualTo("dog");
    }

    @Test
    void parameterizedTypeInStrictMode4() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        Object result = executeExpression("base.list.get(1).toUpperCase()", vars);
        assertThat(result).isEqualTo("HAPPY!");
    }

    @Test
    void typeCalculation() {
        Map<String, Object> vars = new HashMap<>();
        Foo                 foo  = new Foo();
        foo.getBar().getTestList().add(42);
        vars.put("foo", foo);
        Object result = executeExpression("foo.bar.testList.get(0)", vars);
        assertThat(result).isInstanceOf(Integer.class);
        assertThat(result).isEqualTo(42);
    }

    @Test
    void nestedGenericAccess() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        Object result = executeExpression("base.fooMap.get(\"foo\").name", vars);
        assertThat(result).isEqualTo("dog");
    }

    @Test
    void stringMethodOnProperty() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertThat(executeExpression("foo.name.toUpperCase()", vars)).isEqualTo("DOG");
    }

    @Test
    void compileTimeCoercion() {
        assertThat(executeExpressionWithDefaultVariables("foo.bar.woof == true")).isEqualTo(true);
    }

    @Test
    void strictTypingCompilationWithVarInsideConstructor() {
        String expr   = "var likes = \"stilton\"; Cheese c = new Cheese(likes, 15); return c;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isEqualTo(new Cheese("stilton", 15));
    }

    @Test
    void cheeseConstructorAndAccess() {
        String expr = "Cheese c = new Cheese(\"stilton\", 15); return c.type;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo("stilton");
    }

    @Test
    void cheesePrice() {
        String expr = "Cheese c = new Cheese(\"stilton\", 15); return c.price;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo(15);
    }

    @Test
    void generics1() {
        PersonAddresses ctx  = new PersonAddresses();
        Address         addr = new Address();
        addr.setCity("s1");
        ctx.getAddresses().add(addr);
        Map<String, Object> vars = new HashMap<>();
        vars.put("pa", ctx);
        assertThat(executeExpression("pa.addresses[0].city == \"s1\"", vars)).isEqualTo(true);
    }


}
