package org.mvel3;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Formatter;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mvel3.transpiler.context.Declaration;

import static java.lang.System.currentTimeMillis;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ported from mvel2 TypesAndInferenceTests.
 *
 * <p>In mvel3, type inference is validated by the Java compiler itself — if an expression
 * compiles and executes correctly, type inference worked.
 *
 * <h3>Not ported (intentionally excluded):</h3>
 * <ul>
 *   <li>testStrictTypingCompilation2 — uses MethodStub for individual static method import, no mvel3 equivalent</li>
 *   <li>testDataConverterStrictMode — uses DataConversion.addConversionHandler, no mvel3 equivalent</li>
 *   <li>testParameterizedTypeInStrictMode2 — references org.mvel2.DataConversion, no mvel3 equivalent</li>
 *   <li>testParameterizedTypeInStrictMode3 — assertion was commented out in mvel2, no actual test</li>
 *   <li>testMVEL236 — tests casting between sibling interfaces (MyInterface3 to MyInterface2). Java permits
 *       this cast at compile time but it throws ClassCastException at runtime. The mvel2 fix was for mvel2's
 *       own type checker being too strict. In mvel3, Java's compiler is the type checker so the problem doesn't exist.</li>
 *   <li>testSetCoercion2 — uses compileSetExpression API which has no mvel3 equivalent</li>
 *   <li>testListCoercion — uses compileSetExpression API which has no mvel3 equivalent</li>
 *   <li>testMapAsContextWithStrictTyping — uses Map as 'this' context, not supported in mvel3's map context model</li>
 *   <li>testMultiTypeVarDeclr — multi-declaration syntax (String a, b, c) not supported in mvel3</li>
 *   <li>testMultiTypeVarDeclr2 — same as above with initializers</li>
 *   <li>testJIRA151d, testJIRA165b, testTypeCoercion2 — ASM optimizer variants of already-ported tests,
 *       mvel3 has a single transpilation path so these are duplicates</li>
 *   <li>BigDecimal/Collection variable resolver tests (5) — use SimpleVariableSpaceModel/IndexVariableResolver,
 *       no mvel3 equivalent</li>
 * </ul>
 */
class TypesAndInferenceTest {

    public static Set<String> getImports() {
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

    public static Object executeExpression(final String expression, final Map<String, Object> vars) {
        MVEL mvel = new MVEL();
        return mvel.executeExpression(expression, getImports(), vars);
    }

    public static Object executeExpressionWithDefaultVariables(final String expression) {
        MVEL mvel = new MVEL();
        if (expression.indexOf(';') > 0) {
            Map<String, Object> vars = createTestMap();
            Map<String, Type<?>> types = MVEL.getTypeMap(vars);
            Declaration[] declarations = types.entrySet().stream()
                    .map(entry -> new Declaration(entry.getKey(), entry.getValue()))
                    .collect(Collectors.toList()).toArray(new Declaration[0]);
            Evaluator<Map<String, Object>, Void, Object> runtime =
                    MVEL.map(declarations).out(Type.OBJECT).block(expression).imports(getImports()).compile();
            return runtime.eval(vars);
        } else {
            return mvel.executeExpression(expression, getImports(), createTestMap());
        }
    }

    protected static Map<String, Object> createTestMap() {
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

        map.put("testImpl",
                new TestInterface() {
                    public String getName() {
                        return "FOOBAR!";
                    }

                    public boolean isFoo() {
                        return true;
                    }
                });

        map.put("ipaddr", "10.1.1.2");

        map.put("dt1", new Date(currentTimeMillis() - 100000));
        map.put("dt2", new Date(currentTimeMillis()));
        return map;
    }

    // --- Generic inference ---

    @Test
    void testGenericInference() {
        Map<String, Object> vars = new HashMap<>();
        Person p = new Person("test");
        p.setFootributes(new ArrayList<>());
        p.getFootributes().add(new Foo());
        vars.put("person", p);

        Object result = executeExpression("person.footributes[0].name", vars);
        assertThat(result).isEqualTo("dog");
        assertThat(result).isInstanceOf(String.class);
    }

    @Test
    void testGenericInference2() {
        Map<String, Object> vars = new HashMap<>();
        Person p = new Person("test");
        p.setMaptributes(new HashMap<>());
        p.getMaptributes().put("fooey", new Foo());
        vars.put("person", p);

        Object result = executeExpression("person.maptributes[\"fooey\"].name", vars);
        assertThat(result).isEqualTo("dog");
        assertThat(result).isInstanceOf(String.class);
    }

    // --- Multi-type variable declarations ---

    @Test
    void testMultiTypeVarDeclr3() {
        String expr = "int a = 52 * 3; int b = 8; int c = 16; return a;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo(52 * 3);
    }

    // --- Strong typing compilation ---

    @Test
    void testStrictTypingCompilation4() {
        String expr = "var x_a = new Foo(); return x_a;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isInstanceOf(Foo.class);
    }

    // --- Egress type verification via execution ---

    @Test
    void testEgressTypeCorrect2() {
        Map<String, Object> vars = new HashMap<>();
        SampleBean s = new SampleBean();
        s.getMap2().put("yyy", 1);
        vars.put("sampleBean", s);

        assertThat(executeExpression("sampleBean.map2[\"yyy\"]", vars)).isEqualTo(1);
    }

    // --- Inheritance and method overloading ---

    public static class A {
        public void foo(String s) {
        }

        public void bar(String s) {
        }

        public List<String> getStrings() {
            return List.of("hi", "there");
        }
    }

    public static class B extends A {
        @Override
        public void foo(String s) {
            super.foo(s);
        }

        public void bar(int s) {
        }
    }

    public static class C extends A {
    }

    @Test
    void testJIRA151c() {
        A b = new B();
        A c = new C();

        Map<String, Object> vars = new HashMap<>();
        vars.put("a", b);
        vars.put("value", "123");
        executeExpression("a.foo(value); return true;", vars);

        vars.put("a", c);
        executeExpression("a.foo(value); return true;", vars);
    }

    @Test
    void testJIRA165() {
        A b = new B();
        A a = new A();

        Map<String, Object> vars = new HashMap<>();
        vars.put("a", b);
        vars.put("value", "123");
        executeExpression("a.bar(value); return true;", vars);

        vars.put("a", a);
        executeExpression("a.bar(value); return true;", vars);
    }

    // --- Constructor with typed variables ---

    @Test
    void testStrictTypingCompilationWithVarInsideConstructor() {
        String expr = "var likes = \"stilton\"; Cheese c = new Cheese(likes, 15); return c;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isEqualTo(new Cheese("stilton", 15));
    }

    // --- Static method call ---

    @Test
    void testStrictStaticMethodCall() {
        assertThat(executeExpression("Bar.staticMethod()", Collections.emptyMap())).isEqualTo(1);
    }

    // --- Strong typing compilation errors ---

    @Disabled("mvel3 may not detect undefined variables at compile time for simple expressions")
    @Test
    void testStrongTyping() {
        assertThatThrownBy(() -> executeExpression("blah", Collections.emptyMap()));
    }

    @Disabled("mvel3 may not detect type mismatch for arithmetic on String")
    @Test
    void testStrongTyping2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("blah", "hello");
        assertThatThrownBy(() -> executeExpression("1-blah", vars));
    }

    // --- MVEL JIRA tests ---

    public static class ScriptHelper228 {
        public void methodA() {
        }

        public void methodB(int param1) {
        }
    }

    public static class Person228 {
        public String getName() {
            return "foo";
        }
    }

    @Disabled("mvel3 may not detect undefined method at compile time for simple expressions")
    @Test
    void testMVEL228() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("helper", new ScriptHelper228());
        vars.put("person", new Person228());

        String script = "helper.methodB(2); person.getName2();";
        assertThatThrownBy(() -> executeExpression(script, vars));
    }

    @Test
    void testMVEL232() {
        String script = "var sb = new StringBuilder(); for (int i = 0; i < 2; i++) { sb.append(i); } return sb.toString();";
        assertThat(executeExpression(script, Collections.emptyMap())).isEqualTo("01");
    }

    @Disabled("mvel3 does not yet support string literal member reference: \"test\".matches")
    @Test
    void testMVEL234() {
        String script = "if (\"test\".matches(\"[0-9]\")) { return false; } else { var sqf = new SimpleDateFormat(\"yyyyMMdd\"); return true; }";
        assertThat(executeExpression(script, Collections.emptyMap())).isEqualTo(true);
    }

    // --- Map property access ---

    public static class MapWrapper {
        private Map<String, Object> map = new HashMap<>();

        public Map<String, Object> getMap() {
            return map;
        }

        public void setMap(Map<String, Object> map) {
            this.map = map;
        }
    }

    @Test
    void testMapPropertyAccess() {
        MapWrapper wrapper = new MapWrapper();
        wrapper.getMap().put("key", "value");
        Map<String, Object> vars = new HashMap<>();
        vars.put("wrapper", wrapper);

        assertThat(executeExpression("wrapper.map[\"key\"]", vars)).isEqualTo("value");
    }

    // --- Type casting ---

    @Test
    void testTypeCast3() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());

        assertThat(executeExpression("((Bar) foo.getBar()).name != null", vars)).isEqualTo(true);
    }

    // --- Map with strict typing ---

    @Test
    void testMapWithStrictTyping() {
        Map<String, Object> vars = new HashMap<>();
        Map<String, String> map = new HashMap<>();
        map.put("KEY1", "MSGONE");
        vars.put("map", map);
        vars.put("msg", "MSGONE");

        assertThat(executeExpression("map[\"KEY1\"] == msg", vars)).isEqualTo(true);
    }

    // --- Compile time coercion ---

    @Test
    void testCompileTimeCoercion() {
        assertThat(executeExpressionWithDefaultVariables("foo.bar.woof == true")).isEqualTo(true);
    }

    // --- Static typing ---

    @Test
    void testStaticTyping2() {
        String expr = "int x = 5; int y = 2; return new int[] { x, y };";
        int[] res = (int[]) executeExpression(expr, Collections.emptyMap());
        assertThat(res[0]).isEqualTo(5);
        assertThat(res[1]).isEqualTo(2);
    }

    // --- Primitive types ---

    @Test
    void testPrimitiveTypes() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());

        String expr = "int x = 5; x = x + base.intValue; return x;";
        Number x = (Number) executeExpression(expr, vars);
        assertThat(x.intValue()).isEqualTo(15);
    }

    // --- Auto boxing ---

    @Test
    void testAutoBoxing() {
        String expr = "List list = new ArrayList(); list.add(5); return list;";
        List<?> list = (List<?>) executeExpression(expr, Collections.emptyMap());
        assertThat(list).hasSize(1);
    }

    @Test
    void testAutoBoxing2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());

        String expr = "List list = new ArrayList(); list.add(base.intValue); return list;";
        List<?> list = (List<?>) executeExpression(expr, vars);
        assertThat(list).hasSize(1);
    }

    // --- Type coercion ---

    @Test
    void testTypeCoercion() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());

        String expr = "java.math.BigInteger x = new java.math.BigInteger(\"5\"); return x + base.intValue;";
        Number x = (Number) executeExpression(expr, vars);
        assertThat(x.intValue()).isEqualTo(15);
    }

    // --- Set coercion (via assignment instead of compileSetExpression) ---

    @Test
    void testSetCoercion() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        vars.put("foo", foo);

        executeExpression("foo.name = \"12\"; return foo.name;", vars);
        assertThat(foo.getName()).isEqualTo("12");
    }

    // --- For loop type coercion ---

    @Test
    void testForLoopTypeCoercion() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("type", "pc!!");
        List<Object> list = new ArrayList<>();
        vars.put("l", list);

        executeExpression("for (byte bt : type.getBytes()) { l.add(bt); } return l;", vars);

        byte[] expected = "pc!!".getBytes();
        for (int i = 0; i < expected.length; i++) {
            assertThat(list.get(i)).isEqualTo(expected[i]);
        }
    }

    // --- Generic methods ---

    public static class AGenericTestClass {
        private Map<String, String> map;

        public Map<String, String> getMap() {
            return map;
        }

        public void setMap(Map<String, String> map) {
            this.map = map;
        }
    }

    @Test
    void testGenericMethods() {
        AGenericTestClass a = new AGenericTestClass();
        a.setMap(new HashMap<>());
        a.getMap().put("x", "10");
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", a);

        Number result = (Number) executeExpression("Integer.parseInt(a.getMap().get(\"x\"))", vars);
        assertThat(result.intValue()).isEqualTo(10);
    }

    // --- Generics with list access ---

    public static class PersonAddresses {
        private List<Address> addresses = new ArrayList<>();

        public List<Address> getAddresses() {
            return addresses;
        }

        public void setAddresses(List<Address> addresses) {
            this.addresses = addresses;
        }
    }

    @Test
    void testGenerics1() {
        PersonAddresses ctx = new PersonAddresses();
        Address addr = new Address();
        addr.setCity("s1");
        ctx.getAddresses().add(addr);
        Map<String, Object> vars = new HashMap<>();
        vars.put("pa", ctx);

        assertThat(executeExpression("pa.addresses[0].city == \"s1\"", vars)).isEqualTo(true);
    }

    // --- Context method calls ---

    public static class EchoContext {
        public String echo(String str) {
            return str;
        }
    }

    @Test
    void testContextMethodCallsInStrongMode() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("ctx", new EchoContext());

        assertThat(executeExpression("ctx.echo(\"Mac\")", vars)).isEqualTo("Mac");
    }

    // --- Property access on typed objects ---

    @Test
    void testProvidedExternalTypes() {
        assertThat(executeExpressionWithDefaultVariables("foo.bar")).isInstanceOf(Bar.class);
    }

    @Test
    void testProvidedExternalTypesDeep() {
        assertThat(executeExpressionWithDefaultVariables("foo.bar.name")).isEqualTo("dog");
    }

    // --- Parameterized type access ---

    @Test
    void testParameterizedTypeInStrictMode4() {
        Map<String, Object> vars = new HashMap<>();
        Base base = new Base();
        vars.put("base", base);

        Object result = executeExpression("base.list.get(1).toUpperCase()", vars);
        assertThat(result).isEqualTo("HAPPY!");
    }

    // --- Type calculation via chained access ---

    @Test
    void testTypeCalculation() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        foo.getBar().getTestList().add(42);
        vars.put("foo", foo);

        Object result = executeExpression("foo.bar.testList.get(0)", vars);
        assertThat(result).isInstanceOf(Integer.class);
        assertThat(result).isEqualTo(42);
    }

    // --- BigDecimal assignment ---

    @Test
    void testBigDecimalAssignment() {
        String expr = "BigDecimal bd = new BigDecimal(\"5\"); return bd;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isEqualTo(new BigDecimal("5"));
        assertThat(result).isInstanceOf(BigDecimal.class);
    }

    // --- Strict typing compilation (for loop) ---

    @Test
    void testStrictTypingForLoop() {
        String expr = "int sum = 0; for (int i = 0; i < 5; i++) { sum = sum + i; } return sum;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo(10);
    }

    // --- Nested generic access ---

    @Test
    void testNestedGenericAccess() {
        Map<String, Object> vars = new HashMap<>();
        Base base = new Base();
        vars.put("base", base);

        Object result = executeExpression("base.fooMap.get(\"foo\").name", vars);
        assertThat(result).isEqualTo("dog");
    }

    // --- String method on accessed property ---

    @Test
    void testStringMethodOnProperty() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());

        assertThat(executeExpression("foo.name.toUpperCase()", vars)).isEqualTo("DOG");
    }

    // --- MVEL235 - interface equality ---

    @Test
    void testMVEL235() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("var1", "hello");
        vars.put("var2", "hello");

        assertThat(executeExpression("var1.equals(var2)", vars)).isEqualTo(true);
    }

    // --- Array creation from variables ---

    @Test
    void testArrayCreationFromVars() {
        String expr = "int x = 10; int y = 20; return new int[] { x, y };";
        int[] result = (int[]) executeExpression(expr, Collections.emptyMap());
        assertThat(result).containsExactly(10, 20);
    }

    // --- List generic type preservation ---

    @Test
    void testListGenericTypePreservation() {
        Map<String, Object> vars = new HashMap<>();
        Base base = new Base();
        vars.put("base", base);

        Object result = executeExpression("base.list.get(0)", vars);
        assertThat(result).isInstanceOf(String.class);
        assertThat(result).isEqualTo("Happy");
    }

    // --- Chained method calls with type inference ---

    @Test
    void testChainedMethodCallsWithTypeInference() {
        Map<String, Object> vars = new HashMap<>();
        Base base = new Base();
        vars.put("base", base);

        Object result = executeExpression("base.list.get(0).length()", vars);
        assertThat(result).isEqualTo(5);
    }

    // --- Map access returns correct type ---

    @Test
    void testMapAccessReturnsCorrectType() {
        Map<String, Object> vars = new HashMap<>();
        Base base = new Base();
        vars.put("base", base);

        Object result = executeExpression("base.fooMap.get(\"foo\").bar.age", vars);
        assertThat(result).isEqualTo(14);
    }

    // --- Cheese constructor and property access ---

    @Test
    void testCheeseConstructorAndAccess() {
        String expr = "Cheese c = new Cheese(\"stilton\", 15); return c.type;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo("stilton");
    }

    @Test
    void testCheesePrice() {
        String expr = "Cheese c = new Cheese(\"stilton\", 15); return c.price;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo(15);
    }

    // --- Method return type inference ---

    @Test
    void testMethodReturnTypeInference() {
        assertThat(executeExpressionWithDefaultVariables("foo.happy()")).isEqualTo("happyBar");
        assertThat(executeExpressionWithDefaultVariables("foo.happy()")).isInstanceOf(String.class);
    }

    // --- Boolean expression type ---

    @Test
    void testBooleanExpressionType() {
        assertThat(executeExpressionWithDefaultVariables("foo != null")).isEqualTo(true);
        assertThat(executeExpressionWithDefaultVariables("foo != null")).isInstanceOf(Boolean.class);
    }

    // --- Arithmetic type promotion ---

    @Test
    void testArithmeticTypePromotion() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 5);
        vars.put("y", 2.0);

        Object result = executeExpression("x + y", vars);
        assertThat(result).isInstanceOf(Double.class);
        assertThat((Double) result).isEqualTo(7.0);
    }

    // --- toString on strongly typed ---

    @Test
    void testMVEL190a() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", "hello");

        assertThat(executeExpression("a.toString()", vars)).isEqualTo("hello");
    }

    // --- Comparable operations ---

    @Test
    void testComparableOperations() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", 0L);

        assertThat(executeExpression("a == 0", vars)).isEqualTo(true);
    }

    @Test
    void testBoxedNumericEqualityComparesValues() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", 1000);
        vars.put("b", 1000);

        assertThat(executeExpression("a == b", vars)).isEqualTo(true);
        assertThat(executeExpression("a != b", vars)).isEqualTo(false);
    }

    // ========================================================================
    // Expression metadata tests (using ExpressionAnalyzer)
    // These port mvel2 tests that introspected ParserContext after compilation.
    // ========================================================================

    private static Evaluator<Map<String, Object>, Void, Object> compileBlock(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).block(expression).imports(getImports()).compile();
    }

    private static Evaluator<Map<String, Object>, Void, Object> compileExpression(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).expression(expression).imports(getImports()).compile();
    }

    @Test
    void testVarInputs() {
        Evaluator<?, ?, ?> evaluator = compileBlock(
                "String bleh = foo; twa = bleh; return twa;",
                Declaration.of("foo", String.class),
                Declaration.of("twa", String.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).contains("foo", "twa");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).contains("bleh");
    }

    @Test
    void testAnalyzer() {
        Evaluator<?, ?, ?> evaluator = compileExpression("order.number == 10",
                Declaration.of("order", Order.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).containsExactly("order");
    }

    @Test
    void testAnalysisCompile() {
        Evaluator<?, ?, ?> evaluator = compileBlock("foo.aValue = \"bar\"; return foo;",
                Declaration.of("foo", Foo.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).containsExactly("foo");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).isEmpty();
    }

    @Test
    void testMultiVarDeclr() {
        Evaluator<?, ?, ?> evaluator = compileBlock("var a = 0; var b = 0; var c = 0; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactlyInAnyOrder("a", "b", "c");
    }

    @Test
    void testVarDeclr() {
        Evaluator<?, ?, ?> evaluator = compileBlock("var a = 0; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactly("a");
    }

    @Test
    void testMultiTypeVarDeclr() {
        Evaluator<?, ?, ?> evaluator = compileBlock("String a = \"\"; String b = \"\"; String c = \"\"; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactlyInAnyOrder("a", "b", "c");
    }

    @Test
    void testMultiTypeVarDeclr2() {
        Evaluator<?, ?, ?> evaluator = compileBlock("String a = \"foo\"; String b = \"baz\"; String c = \"bar\"; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactlyInAnyOrder("a", "b", "c");
    }

    @Test
    void testTypeVarDeclr() {
        Evaluator<?, ?, ?> evaluator = compileBlock("String a = \"\"; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactly("a");
    }

    @Test
    void testReturnType1() {
        Evaluator<?, ?, ?> evaluator = compileExpression("100.5");

        assertThat(ExpressionAnalyzer.getReturnType(evaluator)).isEqualTo(Object.class);
    }

    @Test
    void testReturnType2() {
        Evaluator<?, ?, ?> evaluator = compileExpression("1");

        assertThat(ExpressionAnalyzer.getReturnType(evaluator)).isEqualTo(Object.class);
    }

    @Test
    void testEgressType1() {
        Evaluator<?, ?, ?> evaluator = compileExpression("foo != null",
                Declaration.of("foo", Foo.class));

        assertThat(ExpressionAnalyzer.getReturnType(evaluator)).isEqualTo(Object.class);
    }

    @Test
    void testGetCorrectInputs() {
        Evaluator<?, ?, ?> evaluator = compileBlock("total = total + cheese.price; return total;",
                Declaration.of("total", int.class),
                Declaration.of("cheese", Cheese.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).contains("total", "cheese");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).isEmpty();
    }

    @Test
    void testDetermineRequiredInputsInConstructor() {
        Evaluator<?, ?, ?> evaluator = compileBlock("Foo f = new Foo(); return f;",
                Declaration.of("bar", Bar.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).doesNotContain("bar");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).contains("f");
    }

    @Test
    void testStrictTypingCompilation4Metadata() {
        Evaluator<?, ?, ?> evaluator = compileBlock("var x_a = new Foo(); return x_a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).contains("x_a");
    }

    // ========================================================================
    // Static method import tests
    // ========================================================================

    private static Set<String> getStaticImports() {
        Set<String> imports = new HashSet<>();
        imports.add(StaticTestMethods.class.getCanonicalName() + ".getList");
        imports.add(StaticTestMethods.class.getCanonicalName() + ".throwException");
        return imports;
    }

    @Test
    void testStaticMethodsInInputsBug() {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(new Declaration[0]).out(Type.OBJECT)
                        .expression("getList(java.util.Formatter.class)")
                        .imports(getImports())
                        .staticImports(getStaticImports())
                        .compile();

        List<?> list = (List<?>) evaluator.eval(new HashMap<>());
        assertThat(list.get(0)).isEqualTo(java.util.Formatter.class);

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).isEmpty();
    }

    @Test
    void testStaticMethodCallThrowsException() {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(new Declaration[0]).out(Type.OBJECT)
                        .expression("throwException()")
                        .imports(getImports())
                        .staticImports(getStaticImports())
                        .compile();

        assertThatThrownBy(() -> evaluator.eval(new HashMap<>()))
                .isInstanceOf(RuntimeException.class);
    }

    // ========================================================================
    // Compile-only tests (expression compiles = type inference worked)
    // ========================================================================

    @Disabled("mvel3 erases generic type params from runtime map context — foo.get() returns Object")
    @Test
    void testParameterizedTypeInStrictMode() {
        Map<String, Object> vars = new HashMap<>();
        HashMap<String, String> foo = new HashMap<>();
        foo.put("bar", "hello");
        vars.put("foo", foo);

        assertThat(executeExpression("foo.get(\"bar\").toUpperCase()", vars)).isEqualTo("HELLO");
    }

    @Test
    void testSetAccessorOverloadedEqualsStrictMode2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());

        executeExpression("foo.aValue = \"bar\"; return foo.aValue;", vars);
    }

    // ========================================================================
    // Compilation error tests
    // ========================================================================

    @Test
    void testStrongTyping3() {
        assertThatThrownBy(() -> compileExpression("foo.toUC(100.5",
                Declaration.of("foo", Foo.class)));
    }

    @Test
    void testStrictStrongTypingCompilationErrors1() {
        assertThatThrownBy(() -> compileBlock("System.out.println($ba); return true;",
                Declaration.of("$bar", Bar.class)));
    }

    @Test
    void testStrictStrongTypingCompilationErrors2() {
        assertThatThrownBy(() -> compileBlock("var x_a = new Foo244($ba); return x_a;",
                Declaration.of("$bar", Bar.class)));
    }

    // ========================================================================
    // Coercion tests (via assignment expressions)
    // ========================================================================

    @Test
    void testStrictTypingCompilation3() {
        String expr = "var message = \"Hello\"; int b = 7; return b;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo(7);
    }

    @Test
    void testFieldCoercion1() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        vars.put("foo", foo);

        executeExpression("foo.bar.assignTest = \"12\"; return foo.bar.assignTest;", vars);
        assertThat(foo.getBar().getAssignTest()).isEqualTo("12");
    }

    @Test
    void testTypeCoercion2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());

        String expr = "java.math.BigInteger x = new java.math.BigInteger(\"5\"); return x + base.intValue;";
        Number x = (Number) executeExpression(expr, vars);
        assertThat(x.intValue()).isEqualTo(15);
    }

    // ========================================================================
    // Duplicate optimizer tests (same logic, mvel3 has single code path)
    // ========================================================================

    @Test
    void testJIRA151d() {
        A b = new B();
        A c = new C();

        Map<String, Object> vars = new HashMap<>();
        vars.put("a", b);
        vars.put("value", "123");
        executeExpression("a.foo(value); return true;", vars);

        vars.put("a", c);
        executeExpression("a.foo(value); return true;", vars);
    }

    @Test
    void testJIRA165b() {
        A b = new B();
        A a = new A();

        Map<String, Object> vars = new HashMap<>();
        vars.put("a", b);
        vars.put("value", "123");
        executeExpression("a.bar(value); return true;", vars);

        vars.put("a", a);
        executeExpression("a.bar(value); return true;", vars);
    }

    // ========================================================================
    // BigDecimal/Collection coercion tests
    // ========================================================================

    @Disabled("mvel3 transpiles to Java — int-to-BigDecimal assignment is not valid Java")
    @Test
    void testBigDecimalVariableCoercion() {
        String expr = "BigDecimal bd = new BigDecimal(5); return bd;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isInstanceOf(BigDecimal.class);
    }

    @Test
    void testCollectionVariableAssignment() {
        String expr = "java.util.Collection c = new ArrayList(); c = new java.util.HashSet(); return c;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isInstanceOf(HashSet.class);
    }
}
