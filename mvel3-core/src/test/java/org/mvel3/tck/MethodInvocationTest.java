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
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.DefaultKnowledgeHelper;
import org.mvel3.test.res.KnowledgeHelper;
import org.mvel3.test.res.RuleBaseImpl;
import org.mvel3.test.res.WorkingMemoryImpl;
import org.mvel3.test.res.ClassProvider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class MethodInvocationTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodCallNoArgs(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("Dune");
        assertEval(mode, "foo.getName()", Map.of("foo", foo), "Dune");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodCallWithArg(ExecutionMode mode) {
        Foo foo = new Foo();
        assertEval(mode, "foo.toUC(\"dune\")", Map.of("foo", foo), "DUNE");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedMethodAndConcat(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setName("Dune");
        Bar bar = new Bar();
        bar.setName("Foundation");
        assertEval(mode, "foo.getName() + bar.getName()", Map.of("foo", foo, "bar", bar), "DuneFoundation");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodOnStringVariable(ExecutionMode mode) {
        assertEval(mode, "title.length()", Map.of("title", "atlas"), 5);
        assertEval(mode, "title.toUpperCase()", Map.of("title", "atlas"), "ATLAS");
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
        assertThat(eval(mode, "new String(\"Dune\")", vars))
                .isEqualTo("Dune");
    }
// --- Object instantiation (from PropertyAccessTest) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void objectInstantiation(ExecutionMode mode) {
        assertEval(mode, "new java.lang.String(\"bradbury\")", "bradbury");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void objectInstantiationWithMethodCall(ExecutionMode mode) {
        assertEval(mode, "new String(\"bradbury\")  . toUpperCase()", "BRADBURY");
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
    void staticMethodCallListOf(ExecutionMode mode) {
        assertThat(eval(mode, "List.of(1, 2, 3)", new HashMap<>()))
                .isEqualTo(List.of(1, 2, 3));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodCallMathMax(ExecutionMode mode) {
        assertThat(eval(mode, "Math.max(shelfCapacity, currentStock)",
                                                  new HashMap<>(Map.of("shelfCapacity", 10, "currentStock", 20))))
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
        vars1.put("catalog", new ArrayList<>(List.of("Dune", "Foundation")));
        assertThat(eval(mode, "catalog.contains(\"Dune\")", vars1)).isEqualTo(true);

        Map<String, Object> vars2 = new HashMap<>();
        vars2.put("catalog", new ArrayList<>(List.of("Neuromancer", "Hyperion")));
        assertThat(eval(mode, "catalog.contains(\"Dune\")", vars2)).isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringMatchesMethodCall(ExecutionMode mode) {
        assertThat(eval(mode, "isbn.matches(\"[a-z]+\")", new HashMap<>(Map.of("isbn", "abcde"))))
                .isEqualTo(true);
        assertThat(eval(mode, "isbn.matches(\"[a-z]+\")", new HashMap<>(Map.of("isbn", "ABCDE"))))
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
// --- Fixtures from CoreMethodResolutionAdaptedTest ---

public static class MethodBean {
    private java.util.Date myDate = new java.util.Date();
    public java.util.Date getToday() { return new java.util.Date(); }
    public java.util.Date getNullDate() { return null; }
    public String getNullString() { return null; }
    public java.util.Date getMyDate() { return myDate; }
    public void setMyDate(java.util.Date myDate) { this.myDate = myDate; }
}

public static class MethodContext {
    private final java.text.SimpleDateFormat dateFormat = new java.text.SimpleDateFormat("MM/dd/yy");
    private MethodBean bean;
    public MethodBean getBean() { return bean; }
    public void setBean(MethodBean bean) { this.bean = bean; }
    public String formatDate(java.util.Date date) { return date == null ? null : dateFormat.format(date); }
    public String formatString(String str) { return str == null ? "<NULL>" : str; }
}

public static class MethodPerson {
    private String name;
    private int age;
    private String likes;
    public MethodPerson() {}
    public MethodPerson(String name, int age) { this.name = name; this.age = age; }
    public MethodPerson(String name, String likes, int age) { this.name = name; this.likes = likes; this.age = age; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}

public static class MethodAddress {
    private String street;
    public MethodAddress(String street) { this.street = street; }
    public String getStreet() { return street; }
}

public static class MethodDrools {
    public void insert(Object obj) {}
}

public static class Model {
    private List latestHeadlines;
    public List getLatestHeadlines() { return latestHeadlines; }
    public void setLatestHeadlines(List latestHeadlines) { this.latestHeadlines = latestHeadlines; }
}

public static class MvelContext {
    public boolean singleCalled;
    public boolean arrayCalled;
    public void methodForTest(String string) { singleCalled = true; }
    public void methodForTest(String[] strings) { arrayCalled = true; }
}

public static class StaticMethods {
    public static <T> boolean is(List<T> arg) { return true; }
    public static boolean is(java.util.Collection arg) { throw new RuntimeException("Wrong method called"); }
    public static List<Object> getList(Class<?> arg) { ArrayList<Object> result = new ArrayList<>(); result.add(arg); return result; }
}

public static class ProcessManager {
    public void startProcess(String name, Map<String, Object> variables) {}
}

public static class KnowledgeRuntimeHelper {
    public ProcessManager getProcessManager() { return new ProcessManager(); }
}

public static class PetStore {
    public List getPets() { List pets = new ArrayList(); pets.add(new Dog()); pets.add(new Cat()); return pets; }
}

public static class Pet {
    public void run() {}
}

public static class Dog extends Pet {}

public static class Cat extends Pet {}

public static class VarargA {
    public int invoke(String s1, String s2, VarargB... bs) { return bs.length; }
    public static int invokeSum(int start, VarargB... bs) { int sum = start; for (VarargB b : bs) { sum += b.getValue(); } return sum; }
}

public static class VarargB {
    private int value;
    public VarargB() {}
    public VarargB(int value) { this.value = value; }
    public int getValue() { return value; }
}

public static class MySet {
    private final java.util.Set<String> set = new java.util.HashSet<>();
    public MySet(String... strings) { add(strings); }
    public void add(String... strings) { for (String s : strings) { set.add(s); } }
    public boolean contains(String s) { return set.contains(s); }
}

public static class MyObj {
    public static String doSomething(MyObj s1, String s2) { return s1 + s2; }
}

public interface InterfaceA {
    InterfaceB getB();
}

public interface InterfaceB {}

public static class ImplementationA implements InterfaceA {
    public ImplementationB getB() { return new ImplementationB(); }
}

public static class ImplementationB implements InterfaceB {
    public int getValue() { return 42; }
}

public static class Overloaded {
    public int method(int i, int j, String s) { return i + j + s.length(); }
    public int method(int i, String s, int j) { return i + s.length() - j; }
    public int method(String s, int i, int j) { return s.length() - i - j; }
}

public static abstract class AbstractBase<T> {
    protected T foo;
    public T getFoo() { return foo; }
}

public static class StringConcrete extends AbstractBase<String> {
    public StringConcrete() { this.foo = new String(); }
}

public static class ARef {
    public static int getSize(String s) { return 0; }
}

public static class BRef extends ARef {
    public static int getSize(String s) { return s.length(); }
}

public static class O1 {
    public O2 getObj() { return new O2(); }
}

public static class O2 extends O3 {}

public abstract static class O3 {
    public String getValue() { return "value"; }
}

public static class Thingy {
    private final String name;
    public Thingy(String name, String version, Object... items) { this.name = name; }
    public Thingy(String name) { this.name = name; }
    public String getName() { return name; }
}

public static class TestHelper {
    public static void method(int id, Object[] arr) {}
    public static void method(Object obj1, Object obj2) {}
}

public static class StaticClassWithStaticMethod {
    public static String getString() { return "hello"; }
}

public static class Triangle {
    private final List<Map<String, Object>> deliveries = new ArrayList<>();
    public List<Map<String, Object>> getDeliveries() { return deliveries; }
}

public static class PojoStatic {
    private String value;
    public PojoStatic(String value) { this.value = value; }
    public PojoStatic() {}
    public String getValue() { return value; }
    public void setValue(String string) { this.value = string; }
}

public static class AStatic {
    public static String Process(String arg) { return arg; }
    public static String process(String... args) {
        StringBuilder result = new StringBuilder();
        if (args == null) { return "null"; }
        for (String arg : args) { result.append(arg); result.append(","); }
        return result.toString();
    }
}

public static class MyVarargTestee {
    private StringBuilder sb = new StringBuilder();
    public MyVarargTestee() {}
    public MyVarargTestee(String arg) { sb.append("singleArgCtor" + arg); }
    public MyVarargTestee(String... arg) { sb.append("multipleArgsCtor" + java.util.Arrays.asList(arg)); }
    public void add(String arg) { sb.append("singleArgMethod" + arg); }
    public void add(String... arg) { sb.append("multipleArgsMethod" + java.util.Arrays.asList(arg)); }
    public String toString() { return sb.toString(); }
}
private static final String CM = "org.mvel3.tck.MethodInvocationTest";
private static final Set<String> NO_IMPORTS = Set.of();

private static Object runExpr(String expression) {
    return runExpr(expression, NO_IMPORTS, new HashMap<>());
}

private static Object runExpr(String expression, Set<String> imports, Map<String, Object> vars) {
    return new MVEL().executeExpression(expression, imports, vars);
}

private static org.mvel3.Evaluator<Map<String, Object>, Void, Object> compileExpr(String expression,
                                                                                    Set<String> imports,
                                                                                    Map<String, org.mvel3.Type<?>> types) {
    if (expression.indexOf(';') > 0) {
        return (org.mvel3.Evaluator<Map<String, Object>, Void, Object>) new MVEL().compileMapBlock(expression, Object.class, imports, types);
    }
    return (org.mvel3.Evaluator<Map<String, Object>, Void, Object>) new MVEL().compileMapExpression(expression, Object.class, imports, types);
}

private static Set<String> methodImports(String... names) {
    return new java.util.LinkedHashSet<>(List.of(names));
}

private static Map<String, Object> methodVars(Object... keyValues) {
    Map<String, Object> vars = new java.util.LinkedHashMap<>();
    for (int i = 0; i < keyValues.length; i += 2) {
        vars.put((String) keyValues[i], keyValues[i + 1]);
    }
    return vars;
}
// --- Migrated from CoreMethodResolutionAdaptedTest (dual-mode) ---

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void covarianceReturnType(ExecutionMode mode) {
    assertEval(mode, "a.b.value", Map.of("a", new ImplementationA()), 42);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void overloadedMethodIntIntString(ExecutionMode mode) {
    Map<String, Object> vars = new HashMap<>(Map.of("o", new Overloaded()));
    assertEval(mode, "o.method(5, 9, \"x\")", vars, 15);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void overloadedMethodIntStringInt(ExecutionMode mode) {
    Map<String, Object> vars = new HashMap<>(Map.of("o", new Overloaded()));
    assertEval(mode, "o.method(5, \"x\", 9)", vars, -3);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void overloadedMethodStringIntInt(ExecutionMode mode) {
    Map<String, Object> vars = new HashMap<>(Map.of("o", new Overloaded()));
    assertEval(mode, "o.method(\"x\", 5, 9)", vars, -13);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void pippoStringWithParen(ExecutionMode mode) {
    assertEval(mode, "new String(\"b)ar\")", "b)ar");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void returnTypeExtendingGenericField(ExecutionMode mode) {
    assertEval(mode, "s.foo.concat(\"bar\")", Map.of("s", new StringConcrete()), "bar");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void returnTypeExtendingGenericGetter(ExecutionMode mode) {
    assertEval(mode, "s.getFoo().concat(\"bar\")", Map.of("s", new StringConcrete()), "bar");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void invokeMethodInAbstractClass(ExecutionMode mode) {
    assertEval(mode, "a.getObj().getValue()", Map.of("a", new O1()), "value");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void nestedClassWithNestedGenericsOnNakedMethodSize(ExecutionMode mode) {
    assertEval(mode, "t.deliveries.size", Map.of("t", new Triangle()), 0);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void nestedClassWithNestedGenericsOnNakedMethodSizeComparison(ExecutionMode mode) {
    assertEval(mode, "t.deliveries.size == 0", Map.of("t", new Triangle()), true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void chainedMethodCallsWithParams(ExecutionMode mode) {
    assertEval(mode, "foo.toUC(\"abcd\").equals(\"ABCD\")", Map.of("foo", new Foo()), true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void contextObjMethodCall(ExecutionMode mode) {
    Bar bar = new Bar();
    bar.setName("Tolkien");
    assertEval(mode, "bar.getName() == \"Tolkien\"", Map.of("bar", bar), true);
}

@Test
void primitiveSubtyping() {
    java.math.BigDecimal result = (java.math.BigDecimal) runExpr("java.math.BigDecimal.valueOf(100)");
    assertThat(result).hasToString("100");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void setAccessorOverloadedEqualsStrictMode(ExecutionMode mode) {
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> eval(mode, "foo.bar = 0", Map.of("foo", new Foo())))
            .isInstanceOf(Exception.class);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void characterLiteralMethodCall(ExecutionMode mode) {
    assertEval(mode, "java.lang.Character.toLowerCase(author.charAt(0)) == 'a'", new HashMap<>(Map.of("author", "Asimov")), true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void contextFieldNotFound(ExecutionMode mode) {
    assertEval(mode, "\"stilton\".equals( cheese.type )", Map.of("cheese", new Cheese()), false);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void literalToStringWithSpace(ExecutionMode mode) {
    assertEval(mode, "\"foo\". hashCode()", "foo".hashCode());
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void methodWithNegativeIntParam(ExecutionMode mode) {
    assertEval(mode, "base.ord(true,-1)", Map.of("base", new Base()), true);
}
// --- Migrated from CoreMethodResolutionAdaptedTest (COMPILED-only) ---

@Test
void methodResolutionWithNullParameter() {
    MethodContext ctx = new MethodContext();
    ctx.setBean(new MethodBean());
    Map<String, Object> vars = methodVars("ctx", ctx);
    assertThat(runExpr("ctx.bean.today", NO_IMPORTS, vars)).isInstanceOf(java.util.Date.class);
    assertThat(runExpr("ctx.formatDate(ctx.bean.today)", NO_IMPORTS, vars)).isNotNull();
    assertThat(runExpr("ctx.formatString(ctx.bean.nullString)", NO_IMPORTS, vars)).isEqualTo("<NULL>");
    assertThat(runExpr("ctx.bean.myDate = ctx.bean.nullDate; return ctx.bean.nullDate;", NO_IMPORTS, vars)).isNull();
    assertThat(runExpr("ctx.formatDate(ctx.bean.myDate)", NO_IMPORTS, vars)).isNull();
    assertThat(runExpr("ctx.formatDate(ctx.bean.nullDate)", NO_IMPORTS, vars)).isNull();
}

@Test
void deepMethod() {
    Map<String, Object> vars = methodVars("foo", new Foo());
    assertThat(runExpr("foo.bar.testList.add(1); return foo.bar.testList.isEmpty();", NO_IMPORTS, vars)).isEqualTo(false);
}

@Test
void sequentialAccessorsThenMethodCall() {
    KnowledgeHelper drools = new DefaultKnowledgeHelper(
            new WorkingMemoryImpl(new RuleBaseImpl()));
    assertThat(runExpr("System.out.println(drools.workingMemory); "
            + "drools.workingMemory.ruleBase.removeRule(\"org.drools.examples\", \"some rule\"); return null;",
            NO_IMPORTS, methodVars("drools", drools))).isNull();
}

@Test
void compileWithNewInsideMethodCall() {
    java.util.LinkedHashMap<String, org.mvel3.Type<?>> types = new java.util.LinkedHashMap<>();
    types.put("p", org.mvel3.Type.type(MethodPerson.class));
    types.put("drools", org.mvel3.Type.type(MethodDrools.class));
    compileExpr("     p.name = \"goober\";\n     System.out.println(p.name);\n     drools.insert(new MethodAddress(\"Latona\")); return null;",
            methodImports(MethodPerson.class.getCanonicalName(), MethodAddress.class.getCanonicalName()), types);
}

@Test
void staticWithExplicitParam() {
    assertThat(runExpr("AStatic.Process(\"10\")", methodImports(AStatic.class.getCanonicalName()), new HashMap<>())).isEqualTo("10");
}

@Test
void staticWithExpressionParam() {
    assertThat(runExpr("AStatic.Process(pojo.value.getClass().getName().toString())",
            methodImports(AStatic.class.getCanonicalName()), methodVars("pojo", new PojoStatic("10")))).isEqualTo("java.lang.String");
}

@Test
void methodResolutionOrder() {
    MvelContext context = new MvelContext();
    runExpr("c.methodForTest(new String[] {\"1\", \"2\"}); c.methodForTest(\"1\"); return null;", NO_IMPORTS, methodVars("c", context));
    assertThat(context.arrayCalled && context.singleCalled).isTrue();
}

@Test
void methodScoring() {
    assertThat(runExpr("StaticMethods.is(StaticMethods.getList(java.util.Formatter.class))",
            methodImports(StaticMethods.class.getCanonicalName()), new HashMap<>())).isEqualTo(true);
}

@Test
void deepMethodNameResolution() {
    assertThat(runExpr("Map<String, Object> variables = [ \"symbol\" : \"RHT\" ]; \n"
            + "drools.getProcessManager().startProcess(\"id\", variables ); return null;",
            methodImports("java.util.Map"), methodVars("drools", new KnowledgeRuntimeHelper()))).isNull();
}

@Test
void methodCaching() {
    assertThat(runExpr("for (Object pet : store.getPets()) { ((Pet) pet).run(); } return null;",
            methodImports(Pet.class.getCanonicalName()), methodVars("store", new PetStore()))).isNull();
}

@Test
void ambiguousGetName() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("foo", new Foo());
    vars.put("Foo244", Foo.class);
    assertThat(runExpr("foo.getClass().getName()", NO_IMPORTS, vars)).isEqualTo(Foo.class.getName());
    assertThat(runExpr("Foo244.getName()", NO_IMPORTS, vars)).isEqualTo(Foo.class.getName());
}

@Test
void varArgsCompile() {
    org.mvel3.Evaluator<Map<String, Object>, Void, Object> evaluator = compileExpr("String.format(\"\")", NO_IMPORTS, new HashMap<>());
    assertThat(evaluator.eval(new HashMap<>())).isEqualTo("");
}

@Test
void nakedMethodCall() {
    assertThat((Long) runExpr("long tm = System.currentTimeMillis(); return tm;")).isGreaterThan(0L);
    assertThat(runExpr("foo.happy", NO_IMPORTS, methodVars("foo", new Foo()))).isEqualTo("happyBar");
}

@Test
void interfaceMethodCallWithSpace() {
    DefaultKnowledgeHelper helper = new DefaultKnowledgeHelper();
    Cheese                 cheese = new Cheese("stilton", 15);
    runExpr("drools.retract (cheese); return null;", NO_IMPORTS, methodVars("drools", helper, "cheese", cheese));
    assertThat(helper.retracted.get(0)).isSameAs(cheese);
}

@Test
void methodCallWithSpaces() {
    String[] expressions = {
        "Foo f = new Foo(); f.setBoolTest( true )   ; return f.isBoolTest();",
        "Foo f = new Foo(); f . setBoolTest( true ) ; return f.isBoolTest();",
        "Foo f = new Foo(); f. setBoolTest( true )  ; return f.isBoolTest();",
        "Foo f = new Foo(); f .setBoolTest( true )  ; return f.isBoolTest();",
        "Foo f = new Foo(); f.boolTest = true   ; return f.isBoolTest();",
        "Foo f = new Foo(); f . boolTest = true ; return f.isBoolTest();",
        "Foo f = new Foo(); f. boolTest = true  ; return f.isBoolTest();",
        "Foo f = new Foo(); f .boolTest = true  ; return f.isBoolTest();"
    };
    for (String expression : expressions) {
        assertThat(runExpr(expression, methodImports(Foo.class.getCanonicalName()), new HashMap<>()))
                .as(expression).isEqualTo(true);
    }
}

@Test
void varArgsParams() {
    Set<String> imports = methodImports(AStatic.class.getCanonicalName());
    assertThat(runExpr("AStatic.process((String) null)", imports, new HashMap<>())).isEqualTo(AStatic.process((String) null));
    assertThat(runExpr("AStatic.process(\"hello\",\"world\")", imports, new HashMap<>())).isEqualTo("hello,world,");
    assertThat(runExpr("AStatic.process()", imports, new HashMap<>())).isEqualTo("");
    assertThat(runExpr("AStatic.process(null)", imports, new HashMap<>())).isEqualTo("null");
    assertThat(runExpr("String.format(\"xxx\")")).isEqualTo("xxx");
    assertThat(runExpr("String.format(\"%010d\", 123)")).isEqualTo(String.format("%010d", 123));
    assertThat(runExpr("Object[] a = new Object[1]; a[0] = 123; return String.format(\"%010d\", a);"))
            .isEqualTo(String.format("%010d", 123));
    assertThat(runExpr("int a = 123; return String.format(\"%010d\", a);")).isEqualTo(String.format("%010d", 123));
    assertThat(runExpr("int a = 123; int b = 456; return String.format(\"%010d -- %010d\", a, b);"))
            .isEqualTo(String.format("%010d -- %010d", 123, 456));
    assertThat(runExpr("Object[] a = new Object[2]; a[0] = 123; a[1] = 456; return String.format(\"%010d -- %010d\", a);"))
            .isEqualTo(String.format("%010d -- %010d", 123, 456));
    assertThat(runExpr("String.format(\"%010d -- %010d\", 123, 456)")).isEqualTo(String.format("%010d -- %010d", 123, 456));
}

@Test
void typedVarArgsParams() {
    Set<String> imports = methodImports(VarargA.class.getCanonicalName(), VarargB.class.getCanonicalName());
    assertThat(runExpr("new VarargA().invoke(\"s1\", \"s2\")", imports, new HashMap<>())).isEqualTo(0);
    assertThat(runExpr("VarargA.invokeSum(3)", imports, new HashMap<>())).isEqualTo(3);
    assertThat(runExpr("new VarargA().invoke(\"s1\", \"s2\", new VarargB(), new VarargB(), new VarargB())", imports, new HashMap<>())).isEqualTo(3);
    assertThat(runExpr("VarargA.invokeSum(3, new VarargB(4), new VarargB(5))", imports, new HashMap<>())).isEqualTo(12);
}

@Test
void typedVarArgsConstructor() {
    MySet result = (MySet) runExpr("new MySet(\"s1\", \"s2\")", methodImports(MySet.class.getCanonicalName()), new HashMap<>());
    assertThat(result.contains("s1")).isTrue();
    assertThat(result.contains("s2")).isTrue();
}

@Test
void staticMethodsInvocationWithNullArg() {
    assertThat(runExpr("MyObj.doSomething(null, \"abc\")", methodImports(MyObj.class.getCanonicalName()), new HashMap<>())).isEqualTo(null + "abc");
}

    @Test
    void staticMethodInvocation() {
        Set<String>         imports = methodImports(ARef.class.getCanonicalName(), BRef.class.getCanonicalName());
        Map<String, Object> vars    = methodVars("value", "1234");
        assertThat(runExpr("ARef.getSize(value)", imports, vars)).isEqualTo(0);
        assertThat(runExpr("BRef.getSize(value)", imports, vars)).isEqualTo(4);
    }

@Test
void invokeVarargConstructor() {
    Thingy result = (Thingy) runExpr("new Thingy(name)", methodImports(Thingy.class.getCanonicalName()), methodVars("name", "test"));
    assertThat(result.getName()).isEqualTo("test");
}

@Test
void emptyVarargConstructor() {
    assertThat(runExpr("new " + CM + ".MySet()")).isNotNull();
}

@Test
void emptyVarargMethod() {
    assertThat(runExpr("m.add(); return null;", NO_IMPORTS, methodVars("m", new MySet()))).isNull();
}

@Test
void constructorError() {
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> compileExpr(
            "TestHelper.method(new MethodPerson(\"bob\", 30), new MethodPerson(\"mark\", 40, 999, 55, 10));",
            methodImports(TestHelper.class.getCanonicalName(), MethodPerson.class.getCanonicalName()), new HashMap<>()))
            .hasMessageContaining("no suitable constructor");
}

@Test
void emptyConstructorWithSpace() {
    compileExpr("getString( )", methodImports("static " + StaticClassWithStaticMethod.class.getCanonicalName() + ".getString"),
            new HashMap<>());
}

@Test
void inlineConstructorWithBlock() {
    Cheese source = new Cheese();
    source.setType("stilton");
    Cheese cheese = (Cheese) runExpr("Cheese cheese = new Cheese(); with (cheese) { type = $c.type; } return cheese;",
            methodImports(Cheese.class.getCanonicalName()), methodVars("$c", source));
    assertThat(cheese.getType()).isEqualTo("stilton");
}

@Test
void systemOutOnPrivateClass() {
    assertThat(runExpr("System.out.println(\"Hello World\"); return null;")).isNull();
}

@Test
void systemOutPrint() {
    assertThat(runExpr("int a = 0;\r\nSystem.out.println(\"This is a test\"); return null;")).isNull();
}

@Test
void propertyVerifierShouldNotLoopIndefinitely() {
    java.util.LinkedHashMap<String, org.mvel3.Type<?>> types = new java.util.LinkedHashMap<>();
    types.put("$list", org.mvel3.Type.type(List.class));
    types.put("model", org.mvel3.Type.type(Model.class));
    compileExpr("\t\tmodel.latestHeadlines = $list;\n model.latestHeadlines.add( 0, (model.latestHeadlines[2]) ); return null;",
            NO_IMPORTS, types);
}

@Test
void compileParserContextShouldNotLoopIndefinitely() {
    java.util.LinkedHashMap<String, org.mvel3.Type<?>> types = new java.util.LinkedHashMap<>();
    types.put("message", org.mvel3.Type.type(Object.class));
    types.put("m", org.mvel3.Type.type(org.mvel3.test.res.Message.class));
    compileExpr("System.out.println( message );\nm.setMessage( \"Goodbye cruel world\" );\n"
                    + "System.out.println(m.getStatus());\nm.setStatus( Message.GOODBYE ); return null;",
            methodImports(org.mvel3.test.res.Message.class.getCanonicalName()), types);
}

@Test
void forLoopWithSpaces() {
    java.util.LinkedHashMap<String, org.mvel3.Type<?>> types = new java.util.LinkedHashMap<>();
    types.put("strings", org.mvel3.Type.type(List.class, "<String>"));
    String expression = "for (   String   s : strings ) {\n  return s;\n} return null;";
    assertThat(compileExpr(expression, NO_IMPORTS, types).eval(methodVars("strings", java.util.Arrays.asList("test")))).isEqualTo("test");
}

// --- Migrated from VarargAdaptedTest ---

@Test
void singleArgMethodPreference() {
    MyVarargTestee testee = new MyVarargTestee();
    new MVEL().executeExpression("testee.add(\"a\"); return null;", methodImports(MyVarargTestee.class.getCanonicalName()), Collections.singletonMap("testee", testee));
    assertThat(testee.toString()).isEqualTo("singleArgMethoda");
}

@Test
void varargMethod() {
    MyVarargTestee testee = new MyVarargTestee();
    new MVEL().executeExpression("testee.add(\"a\", \"b\"); return null;", methodImports(MyVarargTestee.class.getCanonicalName()), Collections.singletonMap("testee", testee));
    assertThat(testee.toString()).isEqualTo("multipleArgsMethod[a, b]");
}

@Test
void noArgCtorPreference() {
    MyVarargTestee result = (MyVarargTestee) new MVEL().executeExpression(
            "new MyVarargTestee()", methodImports(MyVarargTestee.class.getCanonicalName()), Collections.emptyMap());
    assertThat(result.toString()).isEqualTo("");
}

@Test
void singleArgCtorPreference() {
    MyVarargTestee result = (MyVarargTestee) new MVEL().executeExpression(
            "new MyVarargTestee(\"a\")", methodImports(MyVarargTestee.class.getCanonicalName()), Collections.emptyMap());
    assertThat(result.toString()).isEqualTo("singleArgCtora");
}

@Test
void varargCtor() {
    MyVarargTestee result = (MyVarargTestee) new MVEL().executeExpression(
            "new MyVarargTestee(\"a\", \"b\")", methodImports(MyVarargTestee.class.getCanonicalName()), Collections.emptyMap());
    assertThat(result.toString()).isEqualTo("multipleArgsCtor[a, b]");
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
        vars.put("title", "Dune");
        assertThat(executeExpression("title.toString()", vars)).isEqualTo("Dune");
    }

    @Test
    void equalsMethodCall() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("title", "Dune");
        vars.put("titleCopy", "Dune");
        assertThat(executeExpression("title.equals(titleCopy)", vars)).isEqualTo(true);
    }

    @Test
    void stringBuilderForLoopAppend() {
        String script = "var sb = new StringBuilder(); for (int i = 0; i < 2; i++) { sb.append(i); } return sb.toString();";
        assertThat(executeExpression(script, Collections.emptyMap())).isEqualTo("01");
    }

    @Test
    void stringLiteralMemberReference() {
        String script = "if (\"test\".matches(\"[0-9]\")) { return false; } else { var sqf = new SimpleDateFormat(\"yyyyMMdd\"); return true; }";
        assertThat(executeExpression(script, Collections.emptyMap())).isEqualTo(true);
    }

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


// --- from CoreMiscAdaptedTest ---

@Test
void staticMethodInvocationOnInnerClass() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("value", "1234");

    Evaluator<Map<String, Object>, Void, Integer> evalA = new MVEL().compileMapExpression(
            "MiscARef.getSize(value)", Integer.class,
            Set.of(MiscARef.class.getCanonicalName()),
            Map.of("value", Type.type(String.class)));
    Evaluator<Map<String, Object>, Void, Integer> evalB = new MVEL().compileMapExpression(
            "MiscBRef.getSize(value)", Integer.class,
            Set.of(MiscBRef.class.getCanonicalName()),
            Map.of("value", Type.type(String.class)));
    assertThat(evalA.eval(vars)).isEqualTo(0);
    assertThat(evalB.eval(vars)).isEqualTo(4);
}

@Test
void arrayMethodParameters() {
    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "MiscTestHelper.method(1, new String[]{\"a\", \"b\"});"
            + " MiscTestHelper.method(2, new String[]{new String(\"a\"), new String(\"b\")});"
            + " MiscTestHelper.method(3, new MiscFooz[]{new MiscFooz(\"a\"), new MiscFooz(\"b\")});"
            + " return null;",
            Object.class,
            Set.of(MiscTestHelper.class.getCanonicalName(), MiscFooz.class.getCanonicalName()),
            Map.of());
    eval.eval(Map.of());
}

@Test
void arrayMethodParameters2() {
    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "MiscTestHelper.method(1, new String[]{\"a\", \"b\"});"
            + " MiscTestHelper.method(2, new String[]{\"a\", \"b\"});"
            + " MiscTestHelper.method(3, new MiscFooz[]{new MiscFooz(\"a\"), new MiscFooz(\"b\")});"
            + " return null;",
            Object.class,
            Set.of(MiscTestHelper.class.getCanonicalName(), MiscFooz.class.getCanonicalName()),
            Map.of());
    eval.eval(Map.of());
}

// --- from CoreRegressionAdaptedTest ---

@Test
void overloadedSetterStringToArray() {
    // Regression: #103
    RegressionMvelContext mvelContext = new RegressionMvelContext();
    Map<String, Object> map = new HashMap<>();
    map.put("ctx", mvelContext);

    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "ctx.setRegkeys(\"foo\"); return null;",
            Object.class, Set.of(), Map.of("ctx", Type.type(RegressionMvelContext.class)));
    eval.eval(map);
    eval.eval(map);
    assertThat(mvelContext.regkeys).isEqualTo(new String[]{"foo"});
}


@Test
void staticMethodByFullyQualifiedName() {
    // Regression: #113
    Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
            "org.mvel3.tck.MethodInvocationTest.minim(new double[] {456.2, 2.3}) == 2.3",
            Boolean.class, Set.of(), Map.of());
    assertThat(eval.eval(Map.of())).isTrue();
}

@Test
void inheritedMethodCallRepeated() {
    // Regression: #151
    RegressionBz b = new RegressionBz();
    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "a.foo(value); return null;",
            Object.class, Set.of(),
            Map.of("a", Type.type(RegressionBz.class), "value", Type.type(String.class)));
    Map<String, Object> variables = new HashMap<>();
    variables.put("a", b);
    variables.put("value", "123");
    for (int i = 0; i < 100; i++) {
        eval.eval(variables);
    }
}

@Test
void inheritedMethodCallRepeatedAlternate() {
    // Regression: #151
    RegressionBz b = new RegressionBz();
    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "a.foo(value); return null;",
            Object.class, Set.of(),
            Map.of("a", Type.type(RegressionBz.class), "value", Type.type(String.class)));
    Map<String, Object> variables = new HashMap<>();
    variables.put("a", b);
    variables.put("value", "123");
    for (int i = 0; i < 100; i++) {
        eval.eval(variables);
    }
}

@Test
void packagePrivateClassMethodCall() {
    // Regression: #156
    ClassProvider provider = new ClassProvider();

    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "provider.getPrivate().foo(); return null;",
            Object.class, Set.of(), Map.of("provider", Type.type(ClassProvider.class)));
    HashMap<String, Object> vars = new HashMap<>();
    vars.put("provider", provider);
    eval.eval(vars);
}

@Test
void packagePrivateClassMethodCallRepeated() {
    // Regression: #156
    ClassProvider provider = new ClassProvider();

    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "provider.getPrivate().foo(); return null;",
            Object.class, Set.of(), Map.of("provider", Type.type(ClassProvider.class)));
    HashMap<String, Object> vars = new HashMap<>();
    vars.put("provider", provider);
    eval.eval(vars);
    eval.eval(vars);
}

@Test
void publicClassMethodCallRepeated() {
    // Regression: #156
    ClassProvider provider = new ClassProvider();

    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "provider.getPublic().foo(); return null;",
            Object.class, Set.of(), Map.of("provider", Type.type(ClassProvider.class)));
    HashMap<String, Object> vars = new HashMap<>();
    vars.put("provider", provider);
    eval.eval(vars);
    eval.eval(vars);
}

// --- from FailureAdaptedTest ---

@Test
void errorUtilShouldNotThrowNPE() {
    assertThatThrownBy(() -> new MVEL().compileMapExpression(
            "new org.mvel3.tck.MethodInvocationTest$FailurePerson()",
            Object.class, Set.of(), Map.of()))
            .isInstanceOf(Exception.class)
            .isNotInstanceOf(NullPointerException.class);
}

public static class FailurePerson {
    @SuppressWarnings("unused")
    private String name;
    public FailurePerson(String name) { this.name = name; }
}

public static class MiscARef {
    public static int getSize(String s) { return 0; }
}

public static class MiscBRef extends MiscARef {
    public static int getSize(String s) { return s.length(); }
}

public static class MiscTestHelper {
    public static void method(int id, Object[] arr) {
        System.out.println(id + " -> " + arr.length);
    }
    public static void method(Object obj1, Object obj2) {
        System.out.println(obj1 + "-> " + obj2);
    }
}

public static class MiscFooz {
    public MiscFooz(String id) {}
}

public static class RegressionAz {
    public void foo(String s) {}
}

public static class RegressionBz extends RegressionAz {
}

public static class RegressionMvelContext {
    public String[] regkeys;
    public void setRegkeys(String[] regkeys) { this.regkeys = regkeys; }
    public void setRegkeys(String regkey) { this.regkeys = regkey.split(","); }
}


// === #662: Primitive static dispatch parity ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void primitiveIntToStringE2E(ExecutionMode mode) {
        assertEval(mode, "int pageCount = 42; return pageCount.toString();", "42");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void primitiveDoubleToStringE2E(ExecutionMode mode) {
        assertEval(mode, "double rating = 3.14; return rating.toString();", "3.14");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void primitiveIntCompareToE2E(ExecutionMode mode) {
        assertEval(mode, "int pageCount = 42; int minPages = 10; return pageCount.compareTo(minPages);", 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void primitiveIntHashCodeE2E(ExecutionMode mode) {
        assertEval(mode, "int pageCount = 42; return pageCount.hashCode();", 42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void primitiveIntEqualsE2E(ExecutionMode mode) {
        assertEval(mode, "int pageCount = 42; return pageCount.equals(42);", true);
    }


    public static double minim(double[] tab) {
    double min = Float.MAX_VALUE;
    for (int i = 0; i < tab.length; i++) {
        if (min > tab[i]) min = tab[i];
    }
    return min;
}
}
