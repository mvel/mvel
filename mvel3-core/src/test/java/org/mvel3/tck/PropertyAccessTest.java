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
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static java.lang.System.currentTimeMillis;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
        map.put("testImpl", new TestImpl());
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

    public static class DerivedClass extends Base {
    }

    public static class A226 {
        public Map<String, Object> map = null;

        public Map<String, Object> getMap() {return map;}
    }

    public static class Data {
        private final Collection<Object> list;

        public Data(List<Object> list)      {this.list = list;}

        public Collection<Object> getList() {return list;}
    }

    public static class Service {
        private void hello() {System.out.println("hello world");}
    }

    public static class TestImpl implements TestInterface {
        public String getName() {return "FOOBAR!";}

        public boolean isFoo()  {return true;}
    }


    private static Map<String, Object> createBaseVars() {
        Map<String, Object> map  = new HashMap<>();
        Base                base = new Base();
        map.put("base", base);
        map.put("fun", base.fun);
        map.put("funMap", base.funMap);
        map.put("foo", new Foo());
        map.put("c", "cat");
        map.put("testImpl", new TestImpl());
        map.put("derived", new DerivedClass());
        return map;
    }

    private static final Set<String> BASE_IMPORTS = Set.of(
            Foo.class.getCanonicalName(),
            Bar.class.getCanonicalName(),
            Base.class.getCanonicalName(),
            "java.util.Map",
            "java.util.HashMap",
            "java.util.Hashtable",
            "java.util.ArrayList",
            "java.util.List");

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleProperty(ExecutionMode mode) {
        assertEval(mode, "fun", createBaseVars(), false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodOnValue(ExecutionMode mode) {
        assertEval(mode, "foo.bar.name.toUpperCase()", createBaseVars(), "DOG");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodOnValueWithSpaces(ExecutionMode mode) {
        assertEval(mode, "foo. bar. name.toUpperCase()", createBaseVars(), "DOG");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void simplePropertyAccess(ExecutionMode mode) {
        assertEval(mode, "foo.bar.name", createBaseVars(), "dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void publicFieldDataProperty(ExecutionMode mode) {
        assertEval(mode, "base.DATA", createBaseVars(), "cat");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void propertyViaDerivedClass(ExecutionMode mode) {
        assertEval(mode, "derived.data", createBaseVars(), "cat");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void throughInterface(ExecutionMode mode) {
        assertEval(mode, "testImpl.name", createBaseVars(), "FOOBAR!");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void throughInterfaceBoolean(ExecutionMode mode) {
        assertEval(mode, "testImpl.foo", createBaseVars(), true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void uninitializedInt(ExecutionMode mode) {
        assertEval(mode, "base.sarahl", createBaseVars(), 0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapAccessWithMethodCall(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve cast on raw Map value");
        assertEval(mode, "((Foo) funMap[\"foo\"]).happy()", createBaseVars(), "happyBar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodAccessHappy(ExecutionMode mode) {
        assertEval(mode, "foo.happy()", createBaseVars(), "happyBar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodAccessToUC(ExecutionMode mode) {
        assertEval(mode, "foo.toUC( \"fubar\" )", createBaseVars(), "FUBAR");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodAccessEqualityCheck(ExecutionMode mode) {
        assertEval(mode, "base.equalityCheck(c, \"cat\")", createBaseVars(), true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodAccessReadBackNull(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve method with null argument");
        Map<String, Object> vars = createBaseVars();
        assertThat(eval(mode, "base.readBack(null)", vars)).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodAccessAppendTwoStrings(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve method with null argument");
        assertEval(mode, "base.appendTwoStrings(null, \"test\")", createBaseVars(), "nulltest");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodAccessEqualityCheckWithWhitespace(ExecutionMode mode) {
        assertEval(mode, "   base.equalityCheck(   c  \n  ,   \n   \"cat\"      )   ", createBaseVars(), true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compiledMethodCallGetClass(ExecutionMode mode) {
        assertEval(mode, "c.getClass()", createBaseVars(), String.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapAccessWithCast(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve cast on raw Map value");
        assertEval(mode, "((Foo) funMap[\"foo\"]).bar.name", createBaseVars(), "dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapAccessViaGet(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve cast on raw Map value");
        assertEval(mode, "((Foo) funMap.get(\"foo\")).bar.name", createBaseVars(), "dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void literalPassThroughTrue(ExecutionMode mode) {
        assertEval(mode, "true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void literalPassThroughFalse(ExecutionMode mode) {
        assertEval(mode, "false", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void literalPassThroughNull(ExecutionMode mode) {
        assertThat(eval(mode, "null")).isNull();
    }

    @Test
    @Disabled("chor-operator: chained 'or' not representable in MVEL3")
    void literalReduction() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void strAppend(ExecutionMode mode) {
        assertEval(mode, "\"foo\" + \"bar\" + \"car\"", "foobarcar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void strAppendMixed(ExecutionMode mode) {
        assertEval(mode, "\"foobar\" + \"car\" + 1", "foobarcar1");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringEscapingQuotes(ExecutionMode mode) {
        assertEval(mode, "\"\\\"Mike Brock\\\"\"", "\"Mike Brock\"");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringEscapingApostrophe(ExecutionMode mode) {
        assertEval(mode, "\"MVEL's Parser is Fast\"", "MVEL's Parser is Fast");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void objectInstantiation(ExecutionMode mode) {
        assertEval(mode, "new java.lang.String(\"foobie\")", "foobie");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void objectInstantiationWithMethodCall(ExecutionMode mode) {
        assertEval(mode, "new String(\"foobie\")  . toUpperCase()", "FOOBIE");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void objectInstantiationInstanceof(ExecutionMode mode) {
        assertEval(mode, "new String() instanceof String", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void objectInstantiationDateFormat(ExecutionMode mode) {
        assertThat(eval(mode, "new java.text.SimpleDateFormat(\"yyyy\").format(new java.util.Date(System.currentTimeMillis()))"))
                .isInstanceOf(String.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void objectCreationInteger(ExecutionMode mode) {
        assertEval(mode, "new Integer( 6 )", 6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void thisReference(ExecutionMode mode) {
        assertThat(eval(mode, "base", createBaseVars())).isInstanceOf(Base.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void thisReferenceMap(ExecutionMode mode) {
        assertThat(eval(mode, "base.funMap", createBaseVars())).isInstanceOf(Map.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void thisReferenceInMethodCall(ExecutionMode mode) {
        assertEval(mode, "Integer.parseInt(base.number)", createBaseVars(), 101);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void thisReferenceInConstructor(ExecutionMode mode) {
        assertEval(mode, "new String(base.number)", createBaseVars(), "101");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticNamespaceCall(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve FQ class literal");
        assertEval(mode, "java.util.ArrayList.class", java.util.ArrayList.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticNamespaceClassWithMethod(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "COMPILED: unresolved FQ static method call on java.lang.String");
        assertEval(mode, "java.lang.String.valueOf(\"FooBar\")", "FooBar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticNamespaceClassWithField(ExecutionMode mode) {
        assertEval(mode, "java.lang.Integer.MAX_VALUE", Integer.MAX_VALUE);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticNamespaceClassWithFieldShortName(ExecutionMode mode) {
        assertEval(mode, "Integer.MAX_VALUE", Integer.MAX_VALUE);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticFieldAsMethodParam(ExecutionMode mode) {
        assertEval(mode, "String.valueOf(Integer.MAX_VALUE)", String.valueOf(Integer.MAX_VALUE));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayLengthStringArray(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve .length on arrays");
        assertEval(mode, "base.stringArray.length", createBaseVars(), 5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayLengthIntArray(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve .length on arrays");
        assertEval(mode, "base.intArray.length", createBaseVars(), 5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compileTimeLiteralReduction(ExecutionMode mode) {
        assertEval(mode, "10 * 100", 1000);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodFromLiteral(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with try/catch/return not supported");
        assertEval(mode, "try { return String.valueOf(Class.forName(\"java.lang.String\").getName()); } catch (ClassNotFoundException e) { return null; }", String.class.getName());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringAsCollectionCharAt(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        assertEval(mode, "var abc = \"foo\"; return abc.charAt(1);", 'o');
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void virtProperty(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        Map<String, Object> vars = new HashMap<>();
        vars.put("mp", new HashMap<>(Map.of("test", "foo")));
        assertEval(mode, "mp.put(\"test\", \"bar\"); return mp.get(\"test\");", vars, "bar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void reflectionCache(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
        assertEval(mode, "foo.happy(); return foo.bar.happy();", createBaseVars(), "happyBar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nonHashMapImplMapPut(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Object result = eval(mode, "var map = new java.util.Hashtable(); map.put(\"foo\", \"bar\"); return map;");
        assertThat(result).isInstanceOf(Hashtable.class);
        assertThat(((Map<?, ?>) result).get("foo")).isEqualTo("bar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullListMapArrayValue(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        assertThat(eval(mode, "var m = new HashMap<String, Object>(); m.put(\"test1\", null); return m.get(\"test1\");")).isNull();
        assertThat(eval(mode, "var l = new ArrayList<Object>(); l.add(null); return l.get(0);")).isNull();
        assertThat(eval(mode, "var arr = new Object[1]; return arr[0];")).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeMapGet(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("SessionSetupRequest", new HashMap<String, Float>());
        assertThat(eval(mode, "SessionSetupRequest.get(\"latitude\")", vars)).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void publicStaticField(ExecutionMode mode) {
        assertEval(mode, "org.mvel3.Foo.STATIC_BAR", new Foo().STATIC_BAR);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void infiniteLoopMapAccess(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", new HashMap<String, Object>());
        assertThatThrownBy(() -> eval(mode, "a[\"b\"][\"c\"]", vars)).isInstanceOf(RuntimeException.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void infiniteLoopNullMap(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", new A226());
        assertThatThrownBy(() -> eval(mode, "a.map[\"foo\"]", vars)).isInstanceOf(RuntimeException.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void privateMethodAccess(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("service", new Service());
        assertThatThrownBy(() -> eval(mode, "service.hello()", vars))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    @Disabled("static-input-type: compiled expression reused with different input type not representable")
    void dynamicDeop() {
    }

    @Test
    @Disabled("static-input-type: compiled expression reused with different input type not representable")
    void staleReflectiveCollectionAccessor() {
    }

    @Test
    void interfaceResolution() {
        Map<String, Object> vars = createBaseVars();
        Foo                 foo  = (Foo) vars.get("foo");
        Evaluator<Map<String, Object>, Void, Object> ex = new MVEL().compileMapExpression(
                "foo.collectionTest.size()", Object.class, BASE_IMPORTS, MVEL.getTypeMap(vars));
        foo.setCollectionTest(new HashSet<>());
        Object result1 = ex.eval(vars);
        foo.setCollectionTest(new ArrayList<>());
        Object result2 = ex.eval(vars);
        assertThat(result2).isEqualTo(result1);
    }

    @Test
    void nullSafeWithDynamicOptimizer() {
        Map<String, Object> vars = createBaseVars();
        ((Foo) vars.get("foo")).setBar(null);
        Evaluator<Map<String, Object>, Void, Object> compiled = new MVEL().compileMapExpression(
                "foo.bar != null ? foo.bar.name : null", Object.class, BASE_IMPORTS, MVEL.getTypeMap(vars));
        for (int i = 1; i < 100; i++) {
            assertThat(compiled.eval(vars)).isNull();
        }
    }

    @Test
    void mvel226NullMapTernary() {
        A226                a    = new A226();
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", a);
        String ex = "a.map != null ? a.map.get(\"foo\") : null";
        Evaluator<Map<String, Object>, Void, Object> compiled = new MVEL().compileMapExpression(
                ex, Object.class, BASE_IMPORTS, MVEL.getTypeMap(vars));
        assertThat(compiled.eval(vars)).isNull();
        a.map = Collections.singletonMap("foo", "bar");
        assertThat(compiled.eval(vars)).isEqualTo("bar");
        a.map = null;
        assertThat(compiled.eval(vars)).isNull();
    }

    @Test
    void staleReflectiveCollectionIsEmptyAccessor() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("data", new Data(new ArrayList<>()));
        Evaluator<Map<String, Object>, Void, Object> compiled = new MVEL().compileMapExpression(
                "data.list.empty", Object.class, BASE_IMPORTS, MVEL.getTypeMap(vars));
        assertThat(compiled.eval(vars)).isEqualTo(true);
        vars.put("data", new Data(Collections.emptyList()));
        assertThat(compiled.eval(vars)).isEqualTo(true);
        vars.put("data", new Data(Collections.emptyList()));
        assertThat(compiled.eval(vars)).isEqualTo(true);
        vars.put("data", new Data(new ArrayList<>()));
        assertThat(compiled.eval(vars)).isEqualTo(true);
    }

    @Test
    void mvel308MapEntryIteration() {
        Map<String, Object> target = new HashMap<>();
        target.put("value", "notnull");
        Map<String, Object> ctx = new HashMap<>();
        ctx.put("_target", target);
        Map<String, Object> updates = new HashMap<>();
        updates.put("value", null);
        Map<String, Object> vars = new HashMap<>();
        vars.put("updates", updates);
        vars.put("ctx", ctx);
        Evaluator<Map<String, Object>, Void, Object> compiled = new MVEL().compileMapBlock(
                "Map<String, Object> t = (Map<String, Object>) ctx.get(\"_target\");"
                + " for (Object o : updates.entrySet()) {"
                + " Map.Entry<String, Object> field = (Map.Entry<String, Object>) o; t.put(field.getKey(), field.getValue()); }"
                + " return null;",
                Object.class, BASE_IMPORTS, MVEL.getTypeMap(vars));
        for (int i = 0; i < 100; i++) {
            compiled.eval(vars);
        }
        assertThat(target.get("value")).isNull();
    }

    @Test
    void collectionEmptyRepeated() {
        Map<String, Object> properties = new HashMap<>();
        properties.put("validationIssues", new ArrayList<Object>());
        Evaluator<Map<String, Object>, Void, Object> compiled = new MVEL().compileMapExpression(
                "validationIssues.empty", Object.class, BASE_IMPORTS, MVEL.getTypeMap(properties));
        int trueCount = 0;
        int count     = 1000;
        for (int i = 0; i < count; i++) {
            if ((Boolean) compiled.eval(properties)) {
                trueCount++;
            }
        }
        assertThat(trueCount).isEqualTo(count);
    }

    @Test
    void privateMethodCompiled() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("service", new Service());
        assertThatThrownBy(() -> new MVEL().compileMapExpression(
                "service.hello()", Object.class, BASE_IMPORTS, MVEL.getTypeMap(vars)))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("private access");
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
