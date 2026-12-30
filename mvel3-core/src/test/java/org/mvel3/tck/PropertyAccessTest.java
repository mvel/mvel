package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.res.Address;
import org.mvel3.test.res.Bar;
import org.mvel3.test.res.Base;
import org.mvel3.test.res.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.test.res.Person;
import org.mvel3.test.res.SampleBean;
import org.mvel3.test.res.TestInterface;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Property access, null-safety, and elvis operators — tested through real estate listings
 * where properties have addresses, prices, and agent details that may be missing.
 */
public class PropertyAccessTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intVariableAccess(ExecutionMode mode) {
        assertEval(mode, "bedrooms", Map.of("bedrooms", 42), 42);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringVariableAccess(ExecutionMode mode) {
        assertEval(mode, "neighborhood", Map.of("neighborhood", "hello"), "hello");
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
        Foo listing = new Foo();
        listing.setName("test");
        Map<String, Object> vars = new HashMap<>();
        vars.put("listing", listing);
        vars.put("minLength", 3);
        assertEval(mode, "listing.name.length() > minLength ? \"long\" : \"short\"", vars, "long");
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
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        Map<String, Type<?>> types = Map.of("foo", Type.type(Foo.class));
        assertThat(eval(mode, "foo?.bar", types, vars)).isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafePropertyOnNonNull(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "foo?.name", vars)).isEqualTo("dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeMethodOnNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("zipCode", null);
        Map<String, Type<?>> types = Map.of("zipCode", Type.type(String.class));
        assertThat(eval(mode, "zipCode?.length()", types, vars)).isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeMethodOnNonNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("zipCode", "hello"));
        assertThat(eval(mode, "zipCode?.length()", vars)).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedNullSafeAllNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        Map<String, Type<?>> types = Map.of("foo", Type.type(Foo.class));
        assertThat(eval(mode, "foo?.bar?.name", types, vars)).isNull();
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedNullSafeFirstNonNull(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setBar(null);
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        assertThat(eval(mode, "foo?.bar?.name", vars)).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeInTernary(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("zipCode", null);
        Map<String, Type<?>> types = Map.of("zipCode", Type.type(String.class));
        assertThat(eval(mode, "zipCode?.length() != null ? zipCode?.length() : -1", types, vars))
                .isEqualTo(-1);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeOnNonNullChainedMethodResult(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "foo?.bar?.name", vars)).isEqualTo("dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void elvisReturnsLeftWhenNonNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("name", "Mark"));
        assertThat(eval(mode, "name ?: \"unknown\"", vars)).isEqualTo("Mark");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void elvisReturnsRightWhenNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("name", null);
        assertThat(eval(mode, "name ?: \"unknown\"", vars)).isEqualTo("unknown");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void elvisWithNullSafeChain(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        Map<String, Type<?>> types = Map.of("foo", Type.type(Foo.class));
        assertThat(eval(mode, "foo?.name ?: \"default\"", types, vars)).isEqualTo("default");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void elvisWithNonNullChain(ExecutionMode mode) {
        Foo                 foo  = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "foo?.name ?: \"default\"", vars)).isEqualTo("dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullAssertOnNonNull(ExecutionMode mode) {
        Foo                 foo  = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "foo!.name", vars)).isEqualTo("dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullAssertOnNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);
        Map<String, Type<?>> types = Map.of("foo", Type.type(Foo.class));
        assertThatThrownBy(() -> eval(mode, "foo!.name", types, vars))
                .isInstanceOf(RuntimeException.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullAssertMethodOnNonNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("zipCode", "hello"));
        assertThat(eval(mode, "zipCode!.length()", vars)).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullAssertMethodOnNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("zipCode", null);
        Map<String, Type<?>> types = Map.of("zipCode", Type.type(String.class));
        assertThatThrownBy(() -> eval(mode, "zipCode!.length()", types, vars))
                .isInstanceOf(RuntimeException.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullAssertChained(ExecutionMode mode) {
        Foo                 foo  = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "foo!.bar!.name", vars)).isEqualTo("dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullSafeThenNullAssert(ExecutionMode mode) {
        Foo                 foo  = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "foo?.bar!.name", vars)).isEqualTo("dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullAssertWithElvis(ExecutionMode mode) {
        Foo                 foo  = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        assertThat(eval(mode, "foo!.name ?: \"default\"", vars)).isEqualTo("dog");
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
        return org.mvel3.test.res.TestFixtures.createTestMap();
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

        Map<String, Object> vars = createBaseVars();
        assertThat(eval(mode, "base.readBack(null)", vars)).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodAccessAppendTwoStrings(ExecutionMode mode) {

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
        assertEval(mode, "((Foo) funMap[\"foo\"]).bar.name", createBaseVars(), "dog");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapAccessViaGet(ExecutionMode mode) {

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
    void staticNamespaceClassWithMethod(ExecutionMode mode) {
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

        assertEval(mode, "base.stringArray.length", createBaseVars(), 5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayLengthIntArray(ExecutionMode mode) {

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
        assertEval(mode, "try { return String.valueOf(Class.forName(\"java.lang.String\").getName()); } catch (ClassNotFoundException e) { return null; }", String.class.getName());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringAsCollectionCharAt(ExecutionMode mode) {
        assertEval(mode, "var zipCode = \"foo\"; return zipCode.charAt(1);", 'o');
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void virtProperty(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("config", new HashMap<>(Map.of("test", "foo")));
        assertEval(mode, "config.put(\"test\", \"bar\"); return config.get(\"test\");", vars, "bar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void reflectionCache(ExecutionMode mode) {
        assertEval(mode, "foo.happy(); return foo.bar.happy();", createBaseVars(), "happyBar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nonHashMapImplMapPut(ExecutionMode mode) {
        Object result = eval(mode, "var map = new java.util.Hashtable(); map.put(\"foo\", \"bar\"); return map;");
        assertThat(result).isInstanceOf(Hashtable.class);
        assertThat(((Map<?, ?>) result).get("foo")).isEqualTo("bar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullListMapArrayValue(ExecutionMode mode) {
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
        assertEval(mode, Foo.class.getName() + ".STATIC_BAR", new Foo().STATIC_BAR);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void infiniteLoopMapAccess(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("details", new HashMap<String, Object>());
        assertThatThrownBy(() -> eval(mode, "details[\"b\"][\"c\"]", vars)).isInstanceOf(RuntimeException.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void infiniteLoopNullMap(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("record", new A226());
        assertThatThrownBy(() -> eval(mode, "record.map[\"foo\"]", vars)).isInstanceOf(RuntimeException.class);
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
    void ternaryWithNullMapField() {
        // Regression: MVEL-226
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
    void mapEntrySetIterationRepeated() {
        // Regression: MVEL-308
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
    void genericMapInference() {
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
    void mapValueTypeInference() {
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
    void genericListPropertyAccess() {
        PersonAddresses ctx  = new PersonAddresses();
        Address         addr = new Address();
        addr.setCity("s1");
        ctx.getAddresses().add(addr);
        Map<String, Object> vars = new HashMap<>();
        vars.put("pa", ctx);
        assertThat(executeExpression("pa.addresses[0].city == \"s1\"", vars)).isEqualTo(true);
    }

    // --- from MutationsAdaptedTest ---

    @Test
    void complexExpressionWithList() {
        assertThat(executeExpression("var street = \"foo\"; var city = \"bar\"; var state = \"jim\"; var parts = [street, city, state]; return parts.get(1);", new HashMap<>()))
                .isEqualTo("bar");
    }

    @Test
    void mutationAssignment() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        assertThat(executeExpression("base.populate(); var blahfoo = \"sarah\"; return blahfoo == \"sarah\";", vars))
                .isEqualTo(true);
    }

    @Test
    void mutationAssignment2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        assertThat(executeExpression("base.populate(); var blahfoo = base.barfoo; return blahfoo;", vars))
                .isEqualTo("sarah");
    }

    @Test
    void mutationAssignment3() {
        assertThat(executeExpression("var blah = 5; return blah;", new HashMap<>()).getClass()).isEqualTo(Integer.class);
    }

    @Test
    void mutationAssignment4() {
        assertThat(executeExpression("var sqft = 100 + 1 + 1; return sqft;", new HashMap<>())).isEqualTo(102);
    }

    @Test
    void mutationAssignment6() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        vars.put("array", new String[]{"", "blip"});
        vars.put("zero", 0);
        assertThat(executeExpression("array[zero] = array[zero+1]; return array[zero];", vars)).isEqualTo("blip");
    }
// --- Property mutation with coercion (from TypeCoercionTest) ---

    @Test
    void setCoercion() {
        final Foo                 foo  = new Foo();
        final Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("setValue", "12");
        executeExpression("foo.name = setValue; return null;", vars);
        assertThat(foo.getName()).isEqualTo("12");
    }

    @Test
    void setCoercion2() {
        final Foo                 foo  = new Foo();
        final Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("setValue", "12");
        executeExpression("foo.sampleBean.map2[\"bleh\"] = Integer.valueOf(setValue); return null;", vars);
        assertThat(foo.getSampleBean().getMap2().get("bleh").intValue()).isEqualTo(12);
    }

    @Test
    void listCoercion() {
        final Foo foo = new Foo();
        foo.getBar().getTestList().add(Integer.valueOf(-1));
        final Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("setValue", "13");
        executeExpression("foo.bar.testList.set(0, Integer.valueOf(setValue)); return null;", vars);
        assertThat(foo.getBar().getTestList().get(0).intValue()).isEqualTo(13);
    }

    @Test
    void fieldCoercion1() {
        final Foo                 foo  = new Foo();
        final Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("setValue", 12);
        executeExpression("foo.bar.assignTest = String.valueOf(setValue); return null;", vars);
        assertThat(foo.getBar().getAssignTest()).isEqualTo("12");
    }


    @Test
    void constructorSubstring() {
        assertThat(executeExpression("var address = \"foobar\"; return new String(address.toCharArray(), 0, 3);", new HashMap<>())).isEqualTo("foo");
    }

    @Test
    void staticVarAssignment() {
        assertThat(executeExpression("String mikeBrock = \"1\"; return mikeBrock;", new HashMap<>())).isEqualTo("1");
    }

    @Test
    void functionPointer() {
        assertThat(executeExpression("return Math.sqrt(4);", new HashMap<>())).isEqualTo(2.0);
    }

    @Test
    void qualifiedStaticTyping() {
        Object val = executeExpression("java.math.BigDecimal askingPrice = new java.math.BigDecimal( 10.0 ); java.math.BigDecimal closingCost = new java.math.BigDecimal( 10.0 ); java.math.BigDecimal totalCost = askingPrice + closingCost; return totalCost; ", new HashMap<>());
        assertThat(val).isEqualTo(new java.math.BigDecimal(20));
    }

    @Test
    void unQualifiedStaticTyping() {
        Object val = executeExpression("BigDecimal askingPrice = new BigDecimal( 10.0 ); BigDecimal closingCost = new BigDecimal( 10.0 ); BigDecimal totalCost = askingPrice + closingCost; return totalCost; ", new HashMap<>());
        assertThat(val).isEqualTo(new java.math.BigDecimal(20));
    }

    @Test
    void subExpressionIndexer() {
        assertThat(executeExpression("var listings = new HashMap<String, String>(); listings.put(\"foo\", \"bar\"); var key = \"foo\"; return listings[key];", new HashMap<>()))
                .isEqualTo("bar");
    }

    @Test
    void assignListToBean() {
        MockClass mock = new MockClass();
        Map<String, Object> vars = new HashMap<>();
        vars.put("mock", mock);
        executeExpression("mock.values = [0, 1, 2, 3, 4]; return null;", vars);
        assertThat(mock.getValues()).hasSize(5);
    }

    // --- from MvelCompileExpNullSafeAdaptedTest ---

    private static final String NULL_FIRST_NAME_EXPRESSION =
            "int count = 0;"
            + " if (parentGroup != null) {"
            + "   for (NullSafeParent p : parentGroup.getParentList()) {"
            + "     if (p.getChild() != null && p.getChild().getFirstName() != null) { count++; }"
            + "   }"
            + " }"
            + " return parentGroup != null && count > 0;";

    private static final Set<String> NULL_SAFE_IMPORTS = Set.of(
            NullSafeChild.class.getCanonicalName(),
            NullSafeParent.class.getCanonicalName(),
            NullSafeParentGroup.class.getCanonicalName(),
            NullSafeStringConverter.class.getCanonicalName(),
            "java.util.Map");

    private static Evaluator<Map<String, Object>, Void, Object> compileParentGroup(NullSafeParentGroup sample) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("parentGroup", sample);
        return new MVEL().compileMapBlock(NULL_FIRST_NAME_EXPRESSION, Object.class, NULL_SAFE_IMPORTS, MVEL.getTypeMap(vars));
    }

    private static NullSafeParent parentWith(NullSafeChild child) {
        NullSafeParent parent = new NullSafeParent();
        parent.setChild(child);
        return parent;
    }

    private static NullSafeChild childWith(String firstName) {
        NullSafeChild child = new NullSafeChild();
        child.setFirstName(firstName);
        return child;
    }

    private static NullSafeParentGroup groupOf(NullSafeParent... parents) {
        NullSafeParentGroup group = new NullSafeParentGroup();
        List<NullSafeParent> list = new ArrayList<>();
        Collections.addAll(list, parents);
        group.setParentList(list);
        return group;
    }

    @Test
    void compileNullSafeNullFirst() {
        Evaluator<Map<String, Object>, Void, Object> compiled = compileParentGroup(groupOf());
        NullSafeParentGroup pGroup = groupOf(parentWith(null));
        assertThat(compiled.eval(Collections.singletonMap("parentGroup", pGroup))).isEqualTo(false);
        pGroup = groupOf(parentWith(childWith("vlaa")), parentWith(childWith(null)));
        assertThat(compiled.eval(Collections.singletonMap("parentGroup", pGroup))).isEqualTo(true);
    }

    @Test
    void compileNullSafeNullSecond() {
        Evaluator<Map<String, Object>, Void, Object> compiled = compileParentGroup(groupOf());
        NullSafeParentGroup pGroup = groupOf(parentWith(childWith("vlaa")), parentWith(childWith(null)));
        assertThat(compiled.eval(Collections.singletonMap("parentGroup", pGroup))).isEqualTo(true);
        pGroup = groupOf(parentWith(null));
        assertThat(compiled.eval(Collections.singletonMap("parentGroup", pGroup))).isEqualTo(false);
    }

    @Test
    void nullSafeVariableOverlap() {
        String expected = "You got me!";
        Map<String, Object> foo = new HashMap<>();
        Map<String, Object> bar = Collections.singletonMap("baz", expected);
        foo.put("bar", null);
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("baz", "no, over here!");
        Evaluator<Map<String, Object>, Void, Object> compiled = new MVEL().compileMapExpression(
                "foo.get(\"bar\") != null ? ((Map) foo.get(\"bar\")).get(\"baz\") : null",
                Object.class, NULL_SAFE_IMPORTS, MVEL.getTypeMap(vars));
        assertThat(compiled.eval(vars)).isNull();
        foo.put("bar", bar);
        assertThat(compiled.eval(vars)).isEqualTo(expected);
    }

    @Test
    void nullSafeWithVariableAsMapKey() {
        String expected = "You got me!";
        Map<String, Object> foo = new HashMap<>();
        Map<String, Object> bar = Collections.singletonMap("baz", expected);
        foo.put("bar", null);
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("myvar", "baz");
        Evaluator<Map<String, Object>, Void, Object> compiled = new MVEL().compileMapExpression(
                "foo.get(\"bar\") != null ? ((Map) foo.get(\"bar\")).get(myvar) : null",
                Object.class, NULL_SAFE_IMPORTS, MVEL.getTypeMap(vars));
        assertThat(compiled.eval(vars)).isNull();
        foo.put("bar", bar);
        assertThat(compiled.eval(vars)).isEqualTo(expected);
    }

    @Test
    void nullSafeWithVariableAsMethodArg() {
        Map<String, Object> foo = new HashMap<>();
        foo.put("bar", null);
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("myvar", "hello");
        Evaluator<Map<String, Object>, Void, Object> compiled = new MVEL().compileMapExpression(
                "foo.get(\"bar\") != null ? ((NullSafeStringConverter) foo.get(\"bar\")).convert(myvar) : null",
                Object.class, NULL_SAFE_IMPORTS, MVEL.getTypeMap(vars));
        assertThat(compiled.eval(vars)).isNull();
        foo.put("bar", new NullSafeStringConverter());
        assertThat(compiled.eval(vars)).isEqualTo("HELLO");
    }

    // --- from TypesAndInferenceAdaptedTest (property access) ---

    @Test
    void castPropertyAccessNonNull() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertThat(executeExpression("((" + Bar.class.getName() + ") foo.getBar()).name != null", vars)).isEqualTo(true);
    }

    @Test
    void mapWithStrictTyping() {
        Map<String, Object> map = new HashMap<>();
        map.put("KEY1", "MSGONE");
        Map<String, Object> vars = new HashMap<>();
        vars.put("$msg", "MSGONE");
        vars.put("map", map);
        assertThat(executeExpression("map[\"KEY1\"] == $msg", vars)).isEqualTo(true);
    }

    @Test
    void mapAsContextWithStrictTyping() {
        Map<String, Object> ctxMap = new HashMap<>();
        ctxMap.put("KEY1", "MSGONE");
        Map<String, Object> vars = new HashMap<>();
        vars.put("$msg", "MSGONE");
        vars.put("ctxMap", ctxMap);
        assertThat(executeExpression("ctxMap[\"KEY1\"] == $msg", vars)).isEqualTo(true);
    }

    @Test
    void setAccessorOverloadedEqualsStrictMode2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertThat(executeExpression("foo.aValue = \"bar\"", vars)).isEqualTo("bar");
    }

    // --- inner classes from absorbed tests ---

    public static class MockClass {
        List values;
        public List getValues() { return values; }
        public void setValues(List values) { this.values = values; }
    }

    public static class NullSafeStringConverter {
        public String convert(String value) { return value.toUpperCase(); }
    }

    public static class NullSafeChild {
        private String firstName;
        private String lastName;
        public String getFirstName() { return firstName; }
        public void setFirstName(String firstName) { this.firstName = firstName; }
        public String getLastName() { return lastName; }
        public void setLastName(String lastName) { this.lastName = lastName; }
    }

    public static class NullSafeParent {
        private NullSafeChild child;
        public NullSafeChild getChild() { return child; }
        public void setChild(NullSafeChild child) { this.child = child; }
    }

    public static class NullSafeParentGroup {
        private List<NullSafeParent> parentList;
        public List<NullSafeParent> getParentList() { return parentList; }
        public void setParentList(List<NullSafeParent> parentList) { this.parentList = parentList; }
    }









// --- from CoreMiscAdaptedTest ---

@Test
void differentImplSameCompile() {
    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapExpression(
            "record.funMap[\"hello\"]",
            Object.class, Set.of(), Map.of("record", Type.type(Base.class)));
    Map<String, Object> testMap = new HashMap<>();

    for (int idx = 0; idx < 100; idx++) {
        Base entry = new Base();
        entry.funMap.put("hello", "dog");
        testMap.put("record", entry);
        assertThat(eval.eval(testMap)).isEqualTo("dog");

        entry = new Base();
        entry.funMap.put("hello", "cat");
        testMap.put("record", entry);
        assertThat(eval.eval(testMap)).isEqualTo("cat");
    }
}

@Test
void deepProperty() {
    MiscMyBean bean = new MiscMyBean();
    bean.setVar(4);
    Map<String, Object> innerMap = new HashMap<>();
    innerMap.put("bean", bean);
    Map<String, Object> context = new HashMap<>();
    context.put("map", innerMap);

    Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
            "((MiscMyBean) map[\"bean\"]).getVar()",
            Integer.class,
            Set.of(MiscMyBean.class.getCanonicalName()),
            Map.of("map", Type.type(Map.class)));
    assertThat(eval.eval(context)).isEqualTo(4);
}

@Test
void deepPropertyRepeatedCompile() {
    MiscMyBean bean = new MiscMyBean();
    bean.setVar(4);
    Map<String, Object> innerMap = new HashMap<>();
    innerMap.put("bean", bean);
    Map<String, Object> context = new HashMap<>();
    context.put("map", innerMap);

    Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
            "((MiscMyBean) map[\"bean\"]).getVar()",
            Integer.class,
            Set.of(MiscMyBean.class.getCanonicalName()),
            Map.of("map", Type.type(Map.class)));
    assertThat(eval.eval(context)).isEqualTo(4);
}

@Test
void nullSafe() {
    Foo foo = new Foo();

    Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
            "foo.getBar() == null || foo.getBar().getName() == null",
            Boolean.class, Set.of(), Map.of("foo", Type.type(Foo.class)));

    Map<String, Object> map = new HashMap<>();
    foo.setBar(new Bar());
    map.put("foo", foo);
    assertThat(eval.eval(map)).isFalse();

    foo.setBar(null);
    assertThat(eval.eval(map)).isTrue();
}

@Test
void nullSafeBarNameNull() {
    Foo foo = new Foo();
    Bar bar = new Bar();
    foo.setBar(bar);
    bar.setName(null);

    Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
            "foo.getBar() == null || foo.getBar().getName() == null",
            Boolean.class, Set.of(), Map.of("foo", Type.type(Foo.class)));

    Map<String, Object> map = new HashMap<>();
    map.put("foo", foo);
    assertThat(eval.eval(map)).isTrue();

    bar.setName("x");
    assertThat(eval.eval(map)).isFalse();
}

@Test
void contextAssignments() {
    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "foo.setName(\"bar\"); return null;",
            Object.class, Set.of(), Map.of("foo", Type.type(Foo.class)));
    Foo foo = new Foo();
    eval.eval(Map.of("foo", foo));
    assertThat(foo.getName()).isEqualTo("bar");
}

@Test
void fieldNameWithUnderscore() {
    MiscUnderscore underscore = new MiscUnderscore();

    Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
            "u.get_id() == \"test\"",
            Boolean.class,
            Set.of(MiscUnderscore.class.getCanonicalName()),
            Map.of("u", Type.type(MiscUnderscore.class)));
    assertThat(eval.eval(Map.of("u", underscore))).isTrue();
}

// --- from CoreRegressionAdaptedTest ---

@Test
void ternaryNullSafeNestedProperty() {
    // Regression: MVEL-221
    RegressionA221 a1 = new RegressionA221();
    a1.setB(new RegressionB221());
    RegressionA221 a2 = new RegressionA221();

    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapExpression(
            "a.getB() != null ? a.getB().getC() : null",
            Object.class, Set.of(), Map.of("a", Type.type(RegressionA221.class)));

    assertThat(eval.eval(Map.of("a", a2))).isNull();
    assertThat(eval.eval(Map.of("a", a1))).isEqualTo("something");
}

public static class MiscMyBean {
    private int var;
    public int getVar() { return var; }
    public void setVar(int var) { this.var = var; }
}

public static class MiscUnderscore {
    public String get_id() { return "test"; }
}

public static class RegressionA221 {
    private RegressionB221 b;
    public RegressionB221 getB() { return b; }
    public void setB(RegressionB221 b) { this.b = b; }
}

public static class RegressionB221 {
    private String c = "something";
    public String getC() { return c; }
}

    // What follows a null-safe step is applied to its result, whichever way that went.

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aStepAfterANullSafeOne_isAppliedToItsResult(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("employee", Type.type(Person.class));
        Person ann = new Person("Ann", new Person("Zoe"));
        ann.setAge(41);

        assertThat(eval(mode, "employee?.name.length()", types, new HashMap<>(Map.of("employee", ann)))).isEqualTo(3);
        assertThat(eval(mode, "employee?.parent?.name.toUpperCase()", types, new HashMap<>(Map.of("employee", ann)))).isEqualTo("ZOE");
        assertThat(eval(mode, "employee?.getParent().name", types, new HashMap<>(Map.of("employee", ann)))).isEqualTo("Zoe");
        assertThat(eval(mode, "employee?.name + \"!\"", types, new HashMap<>(Map.of("employee", ann)))).isEqualTo("Ann!");
        assertThat(eval(mode, "employee?.age + 1", types, new HashMap<>(Map.of("employee", ann)))).isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aNullSafeStepOnNull_insideALargerExpression(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("employee", Type.type(Person.class));
        Person ann = new Person("Ann");

        assertThat(eval(mode, "employee?.parent?.name == null", types, new HashMap<>(Map.of("employee", ann)))).isEqualTo(true);
        assertThat(eval(mode, "employee?.parent?.name + \"!\"", types, new HashMap<>(Map.of("employee", ann)))).isEqualTo("null!");
        assertThatThrownBy(() -> eval(mode, "employee?.parent.name", types, new HashMap<>(Map.of("employee", ann)))).isInstanceOf(RuntimeException.class);
    }
}
