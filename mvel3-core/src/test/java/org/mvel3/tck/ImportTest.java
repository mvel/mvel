package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.ClassManager;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.Cheese;
import org.mvel3.test.res.Cheesery;
import org.mvel3.test.res.Foo;
import org.mvel3.test.res.MyClass;
import org.mvel3.test.res.MyInterface;
import org.mvel3.test.res.Person;
import org.mvel3.test.res.Status;
import org.mvel3.test.res.User;
import org.mvel3.transpiler.context.Declaration;

import java.math.BigDecimal;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

public class ImportTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    private static Set<String> imports(final String... names) {
        return new LinkedHashSet<>(List.of(names));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedStaticMethodCall(ExecutionMode mode) {
        Object result = eval(mode, "java.util.List.of(1, 2, 3)", new HashMap<>());
        assertThat(result).isEqualTo(List.of(1, 2, 3));
        assertThat(result).isInstanceOf(List.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedStaticField(ExecutionMode mode) {
        assertThat(eval(mode, "java.lang.Integer.MAX_VALUE", new HashMap<>()))
                .isEqualTo(Integer.MAX_VALUE);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedChainedMethodCall(ExecutionMode mode) {
        Object result = eval(mode, "java.util.List.of(1, 2, 3).size()", new HashMap<>());
        assertThat(result).isEqualTo(3);
    }

    /** A class can be created by its full name, without an import; the type arguments belong to the last part of it. */
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedGenericClassWithDiamond(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        Object stock = eval(mode, "new java.util.TreeMap<>(java.util.Map.of(\"apples\", 12))", vars);
        assertThat(stock).isInstanceOf(java.util.TreeMap.class).isEqualTo(Map.of("apples", 12));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedGenericClassWithTypeArguments(ExecutionMode mode) {
        Object basket = eval(mode, "new java.util.ArrayList<String>(java.util.List.of(\"pears\", \"plums\"))", new HashMap<>());
        assertThat(basket).isInstanceOf(ArrayList.class).isEqualTo(List.of("pears", "plums"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedGenericClassNamedThroughItsOuterClass(ExecutionMode mode) {
        Object entry = eval(mode, "new java.util.AbstractMap.SimpleEntry<String, Integer>(\"apples\", 12)", new HashMap<>());
        assertThat(entry).isEqualTo(Map.entry("apples", 12));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unresolvedFqcnThrows(ExecutionMode mode) {
        assertThat(catchThrowable(
                () -> eval(mode, "com.nonexistent.Foo", new HashMap<>())))
                .isInstanceOf(RuntimeException.class)
                .satisfies(e -> assertThat(e.getMessage()).satisfiesAnyOf(m -> assertThat(m).contains("Cannot resolve type"), m -> assertThat(m).contains("unresolved")));
    }

    // --- from CoreImportsAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void whileUsingImports(ExecutionMode mode) {
        assertThat((Boolean) mode.eval("List list = new ArrayList(); return list.isEmpty();",
                imports("java.util.ArrayList", "java.util.List"), new HashMap<>())).isTrue();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void importArrayCreation(ExecutionMode mode) {
        final HashMap[] maps = (HashMap[]) mode.eval("HashMap[] maps = new HashMap[10]; return maps;",
                imports("java.util.*"), new HashMap<>());
        assertThat(maps).hasSize(10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unusedPackageImport(ExecutionMode mode) {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("person", new MyPerson("Mario"));
        assertThat((Boolean) mode.eval("person.getName().equals(\"Mario\")", imports("java.util.*"), vars)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticImport(ExecutionMode mode) {

        assertThat(mode.eval("Math.sqrt(4)", Set.of(), new HashMap<>())).isEqualTo(2.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void cheeseConstructor(ExecutionMode mode) {
        assertThat(mode.eval("Cheese cheese = new Cheese(\"cheddar\", 15); return cheese;",
                imports(Cheese.class.getCanonicalName()), new HashMap<>())).isInstanceOf(Cheese.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImports(ExecutionMode mode) {
        assertThat(mode.eval("var map = new HashMap(); return map.size();", imports("java.util.*"), new HashMap<>()))
                .isEqualTo(0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImports3(ExecutionMode mode) {
        final String expression = "HashMap map = new HashMap(); return map.size();";
        assertThat(mode.eval(expression, imports("java.util.*"), new HashMap<>())).isEqualTo(0);
        assertThat(mode.eval(expression, imports("java.util.*"), new HashMap<>())).isEqualTo(0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsInList(ExecutionMode mode) {
        final List<?> list = (List<?>) mode.eval("[ new User(\"Bobba\", \"Feta\") ]",
                imports("org.mvel3.test.res.*"), new HashMap<>());
        final User user = (User) list.get(0);
        assertThat(user.getFirstName()).isEqualTo("Bobba");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsInMap(ExecutionMode mode) {
        final Map<?, ?> map = (Map<?, ?>) mode.eval("[ \"bobba\" : new User(\"Bobba\", \"Feta\") ]",
                imports("org.mvel3.test.res.*"), new HashMap<>());
        final User user = (User) map.get("bobba");
        assertThat(user.getFirstName()).isEqualTo("Bobba");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsOnNestedExpressions(ExecutionMode mode) {
        final Cheesery p1 = new Cheesery("bobbo", new Cheese("cheddar", 15));
        final Cheesery p2 = (Cheesery) mode.eval("new Cheesery(\"bobbo\", new Cheese(\"cheddar\", 15))",
                imports("org.mvel3.test.res.Cheesery", "org.mvel3.test.res.Cheese"), new HashMap<>());
        assertThat(p2).isEqualTo(p1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsWithNullConstructorParam(ExecutionMode mode) {
        final Cheesery p1 = new Cheesery("bobbo", null);
        final Cheesery p2 = (Cheesery) mode.eval("new Cheesery(\"bobbo\", null)",
                imports("org.mvel3.test.res.*"), new HashMap<>());
        assertThat(p2).isEqualTo(p1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsWithNullConstructorParamWithStrongType(ExecutionMode mode) {
        final Cheesery p1 = new Cheesery("bobbo", null);
        final Cheesery p2 = (Cheesery) mode.eval("new Cheesery(\"bobbo\", null)",
                imports("org.mvel3.test.res.*"), new HashMap<>());
        assertThat(p2).isEqualTo(p1);
    }

    @Test
    void dynamicImportsWithIdentifierSameAsClassWithDiffCase() {
        final Map<String, Type<?>> types = new LinkedHashMap<>();
        types.put("bar", Type.type(ArrayList.class));
        new MVEL().compileMapExpression("bar.add(\"hello\")", Object.class,
                imports("org.mvel3.test.res.*"), types);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedAssignment(ExecutionMode mode) {
        assertThat(mode.eval("java.util.Map map = new java.util.HashMap(); map.put(\"conan\", \"foobar\"); return map[\"conan\"];",
                Set.of(), new HashMap<>()))
                .isEqualTo("foobar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fqcnWithStaticInList(ExecutionMode mode) {
        assertThat(mode.eval("var list = [java.lang.Integer.MIN_VALUE]; return list[0];",
                Set.of(), new HashMap<>()))
                .isEqualTo(Integer.MIN_VALUE);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticNested(ExecutionMode mode) {
        assertThat(mode.eval("org.mvel3.test.res.Message.GOODBYE",
                Set.of(), new HashMap<>())).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticNestedWithImport(ExecutionMode mode) {
        assertThat(mode.eval("Message.GOODBYE",
                imports("org.mvel3.test.res.Message"), new HashMap<>())).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticNestedWithMethodCall(ExecutionMode mode) {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("$msg", new org.mvel3.test.res.Message());
        final org.mvel3.test.res.Message msg = (org.mvel3.test.res.Message) mode.eval(
                "Item item = new Item( \"Some Item\"); $msg.addItem( item ); return $msg;",
                imports("org.mvel3.test.res.Message", "org.mvel3.test.res.Item"), vars);
        final org.mvel3.test.res.Item item = (org.mvel3.test.res.Item) msg.getItems().get(0);
        assertThat(item.getName()).isEqualTo("Some Item");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lateResolveOfClass(ExecutionMode mode) {
        System.out.println(mode.eval("System.out.println(new Foo()); return null;",
                                     imports(Foo.class.getCanonicalName()), new HashMap<>()));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedTypeAndCast(ExecutionMode mode) {
        assertThat(mode.eval("java.lang.Integer number = java.lang.Integer.valueOf(\"1\"); return number;",
                Set.of(), new HashMap<>())).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void innerClassReference(ExecutionMode mode) {
        Object result = mode.eval("new Fruit.Apple()",
                                  imports(Fruit.class.getCanonicalName()), new HashMap<>());
        assertThat(result).isInstanceOf(Fruit.Apple.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enumSupport(ExecutionMode mode) {
        final MyInterface myInterface = new MyClass();
        myInterface.setType(MyInterface.MY_ENUM.TWO, true);
        final Map<String, Object> vars = new HashMap<>();
        vars.put("myInterface", myInterface);
        final boolean isType = (Boolean) mode.eval("myInterface.isType(org.mvel3.test.res.MyInterface.MY_ENUM.ONE)",
                Set.of(), vars);
        assertThat(isType).isFalse();
    }

    @Test
    void javaLangImport() {
        new MVEL().compileMapBlock("Exception e = null; return e;", Object.class, Set.of(), new LinkedHashMap<>());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedEnum(ExecutionMode mode) {

        assertThat(mode.eval("Triangle.Foo.OBTUSE", imports(Triangle.class.getCanonicalName()), new HashMap<>()))
                .isEqualTo(Triangle.Foo.OBTUSE);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classRefUnwrappedInMethodArgument(ExecutionMode mode) {
        assertThat(mode.eval(
                "Triangle.className(Triangle.Foo)",
                imports(Triangle.class.getCanonicalName()), new HashMap<>()))
                .isEqualTo("Foo");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classRefUnwrappedInVarDeclaration(ExecutionMode mode) {
        assertThat(mode.eval(
                "var x = Triangle.Foo; Triangle.className(x);",
                imports(Triangle.class.getCanonicalName()), new HashMap<>()))
                .isEqualTo("Foo");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void classRefUnwrappedInAssignment(ExecutionMode mode) {
        assertThat(mode.eval(
                "x = Triangle.Foo; Triangle.className(x);",
                imports(Triangle.class.getCanonicalName()), new HashMap<>()))
                .isEqualTo("Foo");
    }


    @Test
    void nestedEnumFromJar() throws Exception {
        final URL resource = getClass().getResource("/eventing-example.jar");
        assertThat(resource).isNotNull();
        final URLClassLoader loader = new URLClassLoader(new URL[]{resource}, getClass().getClassLoader());
        final Class<?>       er     = loader.loadClass("org.drools.examples.eventing.EventRequest");
        assertThat(er).isNotNull();
        new MVEL().compileMapExpression("EventRequest.Status.ACTIVE", Object.class, imports(er.getCanonicalName()),
                                        new LinkedHashMap<>(), new ClassManager(), loader);
    }


    @Test
    void fullyQualifiedEnums() {
        final String str = "System.out.println( STATIC_ENUM.FOO ); \n" +
                "System.out.println( org.mvel3.test.res.MyInterface.STATIC_ENUM.BAR );\n" +
                "System.out.println( org.mvel3.test.res.MyInterface.MyInnerInterface.INNER_STATIC_ENUM.BAR );\n" +
                "System.out.println( RoundingMode.UP );\n" +
                "System.out.println( java.math.RoundingMode.DOWN );\n" +
                "return null;";
        final Map<String, Type<?>> types = new LinkedHashMap<>();
        types.put("thisObj", Type.type(MyInterface.class));
        new MVEL().compileMapBlock(str, Object.class,
                imports(MyInterface.STATIC_ENUM.class.getCanonicalName(), java.math.RoundingMode.class.getCanonicalName()),
                types);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void packageImportEnum(ExecutionMode mode) {
        final Object result = mode.eval("new Status( Status.START )", imports("org.mvel3.test.res.*"), new HashMap<>());
        assertThat(result).isEqualTo(new Status(Status.START));
        assertThat(new Status(Status.STOP)).isNotEqualTo(result);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofOnInnerClass(ExecutionMode mode) {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("value", new ARef());
        assertThat(mode.eval("value instanceof ARef", imports(ARef.class.getCanonicalName()), vars)).isEqualTo(true);
        assertThat(mode.eval("value instanceof " + ARef.class.getCanonicalName(), imports(ARef.class.getCanonicalName()), vars))
                .isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofWithPackageImport(ExecutionMode mode) {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("value", new ImportTest());
        assertThat(mode.eval("value instanceof ImportTest", imports("org.mvel3.tck.*"), vars)).isEqualTo(true);
        assertThat(mode.eval("value instanceof " + ImportTest.class.getCanonicalName(),
                imports("org.mvel3.tck.*"), vars)).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofWithPackageImportAndInnerClass(ExecutionMode mode) {
        final Map<String, Object> vars = new HashMap<>();
        vars.put("value", new ARef());
        assertThat(mode.eval("value instanceof ARef", imports(ARef.class.getCanonicalName()), vars)).isEqualTo(true);
        assertThat(mode.eval("value instanceof " + ARef.class.getCanonicalName(), imports(ARef.class.getCanonicalName()), vars))
                .isEqualTo(true);
    }

    // --- from StaticMethodImportAdaptedTest ---

    @Test
    void staticMethodImportJava() {
        Set<String> matcherImports = Set.of(
                MatcherAssert.class.getCanonicalName(),
                IsEqual.class.getCanonicalName(),
                IsInstanceOf.class.getCanonicalName(),
                CoreMatcher.class.getCanonicalName(),
                Is.class.getCanonicalName());

        MatcherAssert.assertThat(150, CoreMatcher.is(150));
        new MVEL().executeExpression("MatcherAssert.assertThat(\"xxx\", 150, CoreMatcher.is(150)); return null;",
                matcherImports, Collections.emptyMap());
        MatcherAssert.assertThat(150, CoreMatcher.is(IsEqual.equalTo(150)));
        new MVEL().executeExpression("MatcherAssert.assertThat(\"xxx\", 150, CoreMatcher.is(IsEqual.equalTo(150))); return null;",
                matcherImports, Collections.emptyMap());

        try {
            MatcherAssert.assertThat(149, CoreMatcher.is(150));
            org.junit.jupiter.api.Assertions.fail("should have thrown exception");
        } catch (AssertionError e) {
        }
        try {
            new MVEL().executeExpression("MatcherAssert.assertThat(149, CoreMatcher.is(150)); return null;",
                    matcherImports, Collections.emptyMap());
            org.junit.jupiter.api.Assertions.fail("should have thrown exception");
        } catch (AssertionError e) {
        }

        try {
            MatcherAssert.assertThat(149, CoreMatcher.is(IsEqual.equalTo(150)));
            org.junit.jupiter.api.Assertions.fail("should have thrown exception");
        } catch (AssertionError e) {
        }
        try {
            new MVEL().executeExpression("MatcherAssert.assertThat(149, CoreMatcher.is(IsEqual.equalTo(150))); return null;",
                    matcherImports, Collections.emptyMap());
            org.junit.jupiter.api.Assertions.fail("should have thrown exception");
        } catch (AssertionError e) {
        }

        MatcherAssert.assertThat("yoda", CoreMatcher.is("yoda"));
        new MVEL().executeExpression("MatcherAssert.assertThat(\"yoda\", CoreMatcher.is(\"yoda\")); return null;",
                matcherImports, Collections.emptyMap());

        MatcherAssert.assertThat("yoda", CoreMatcher.is(IsEqual.equalTo("yoda")));
        new MVEL().executeExpression("MatcherAssert.assertThat(\"yoda\", CoreMatcher.is(IsEqual.equalTo(\"yoda\"))); return null;",
                matcherImports, Collections.emptyMap());

        try {
            MatcherAssert.assertThat("darth", CoreMatcher.is("yoda"));
            org.junit.jupiter.api.Assertions.fail("should have thrown exception");
        } catch (AssertionError e) {
        }
        try {
            new MVEL().executeExpression("MatcherAssert.assertThat(\"darth\", CoreMatcher.is(\"yoda\")); return null;",
                    matcherImports, Collections.emptyMap());
            org.junit.jupiter.api.Assertions.fail("should have thrown exception");
        } catch (AssertionError e) {
        }

        MatcherAssert.assertThat("yoda", CoreMatcher.is(IsInstanceOf.instanceOf(String.class)));
        new MVEL().executeExpression("MatcherAssert.assertThat(\"yoda\", CoreMatcher.is(IsInstanceOf.instanceOf(String.class))); return null;",
                matcherImports, Collections.emptyMap());

        MatcherAssert.assertThat("yoda", CoreMatcher.is(String.class));
        new MVEL().executeExpression("MatcherAssert.assertThat(\"yoda\", CoreMatcher.is(String.class)); return null;",
                matcherImports, Collections.emptyMap());
    }

    // --- inner classes ---

    public static class MyPerson {
        private final String name;

        public MyPerson(final String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }
    }

    public static class Fruit {
        public static class Apple {
        }
    }

    public static class ARef {
        public static int getSize(final String s) {
            return 0;
        }
    }

    public static class Triangle {
        public enum Foo {
            INCOMPLETE, UNCLASSIFIED,
            EQUILATERAL, ISOSCELES, RECTANGLED, ISOSCELES_RECTANGLED, ACUTE, OBTUSE
        }

        public static String className(Class<?> cls) {
            return cls.getSimpleName();
        }

    }

    // --- matcher framework from StaticMethodImportAdaptedTest ---

    public interface Matcher<T> {
        boolean matches(Object item);
    }

    public static class MatcherAssert {
        public static <T> void assertThat(T actual, Matcher<? super T> matcher) {
            if (!matcher.matches(actual)) {
                throw new AssertionError();
            }
        }

        public static <T> void assertThat(String reason, T actual, Matcher<? super T> matcher) {
            if (!matcher.matches(actual)) {
                throw new AssertionError(reason);
            }
        }
    }

    public static class CoreMatcher {
        public static <T> Matcher<T> is(Matcher<T> matcher) {
            return Is.<T>is(matcher);
        }

        public static <T> Matcher<T> is(T value) {
            return Is.<T>is(value);
        }

        public static <T> Matcher<T> is(java.lang.Class<T> type) {
            return Is.<T>is(type);
        }
    }

    public static class Is<T> implements Matcher<T> {
        private final Matcher<T> matcher;

        public Is(Matcher<T> matcher) {
            this.matcher = matcher;
        }

        public boolean matches(Object arg) {
            return matcher.matches(arg);
        }

        public static <T> Matcher<T> is(Matcher<T> matcher) {
            return new Is<T>(matcher);
        }

        public static <T> Matcher<T> is(T value) {
            return is(IsEqual.equalTo(value));
        }

        public static <T> Matcher<T> is(Class<T> type) {
            final Matcher<T> typeMatcher = IsInstanceOf.instanceOf(type);
            return is(typeMatcher);
        }
    }

    public static class IsEqual<T> implements Matcher<T> {
        private final Object object;

        public IsEqual(T equalArg) {
            object = equalArg;
        }

        public boolean matches(Object arg) {
            return areEqual(arg, object);
        }

        public static <T> Matcher<T> equalTo(T operand) {
            return new IsEqual<T>(operand);
        }

        private static boolean areEqual(Object o1, Object o2) {
            if (o1 == null) {
                return o2 == null;
            } else if (o2 != null && o1.getClass().isArray()) {
                return o2.getClass().isArray() && areArraysEqual(o1, o2);
            } else {
                return o1.equals(o2);
            }
        }

        private static boolean areArraysEqual(Object o1, Object o2) {
            return java.lang.reflect.Array.getLength(o1) == java.lang.reflect.Array.getLength(o2)
                    && areArrayElementsEqual(o1, o2);
        }

        private static boolean areArrayElementsEqual(Object o1, Object o2) {
            for (int i = 0; i < java.lang.reflect.Array.getLength(o1); i++) {
                if (!areEqual(java.lang.reflect.Array.get(o1, i), java.lang.reflect.Array.get(o2, i))) return false;
            }
            return true;
        }
    }

    public static class IsInstanceOf implements Matcher<Object> {
        private final Class<?> matchableClass;

        public IsInstanceOf(Class<?> expectedClass) {
            this.matchableClass = matchableClass(expectedClass);
        }

        public boolean matches(Object item) {
            return item != null && matchableClass.isInstance(item);
        }

        private static Class<?> matchableClass(Class<?> expectedClass) {
            if (boolean.class.equals(expectedClass)) return Boolean.class;
            if (byte.class.equals(expectedClass)) return Byte.class;
            if (char.class.equals(expectedClass)) return Character.class;
            if (double.class.equals(expectedClass)) return Double.class;
            if (float.class.equals(expectedClass)) return Float.class;
            if (int.class.equals(expectedClass)) return Integer.class;
            if (long.class.equals(expectedClass)) return Long.class;
            if (short.class.equals(expectedClass)) return Short.class;
            return expectedClass;
        }

        @SuppressWarnings("unchecked")
        public static <T> Matcher<T> instanceOf(Class<?> type) {
            return (Matcher<T>) new IsInstanceOf(type);
        }

        @SuppressWarnings("unchecked")
        public static <T> Matcher<T> any(Class<T> type) {
            return (Matcher<T>) new IsInstanceOf(type);
        }
    }

    /** What the compiler adds by itself, a conversion for example, does not need an import in the expression. */
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void conversions_needNoImports(ExecutionMode mode) {
        assertThat(pay(mode, "employee.salary = 43")).isEqualTo(new BigDecimal("43"));
        assertThat(pay(mode, "employee.salary = 43.5")).isEqualTo(new BigDecimal("43.5"));
        assertThat(pay(mode, "employee.salary = \"43.5\"")).isEqualTo(new BigDecimal("43.5"));
        assertThat(pay(mode, "employee.salary += 1")).isEqualTo(new BigDecimal("11"));
        assertThat(pay(mode, "employee.salary++; employee.salary")).isEqualTo(new BigDecimal("11"));
        assertThat(pay(mode, "employee.salary + 1")).isEqualTo(new BigDecimal("11"));
        assertThat(pay(mode, "employee.salary * 1.5")).isEqualTo(new BigDecimal("15.0"));
        assertThat(pay(mode, "employee.salary > 9")).isEqualTo(true);
        assertThat(pay(mode, "employee.salary == 10")).isEqualTo(true);
        assertThat(pay(mode, "-employee.salary")).isEqualTo(new BigDecimal("-10"));
        assertThat(pay(mode, "employee.setSalary(7); employee.salary")).isEqualTo(new BigDecimal("7"));
        assertThat(pay(mode, "5I + 0.5")).isEqualTo(new BigDecimal("5.5"));
        assertThat(pay(mode, "[1, 2].map(day -> day + 1).toList()")).isEqualTo(List.of(2, 3));
        assertThat(pay(mode, "[\"mon\": 8][\"mon\"]")).isEqualTo(8);
    }

    private static Object pay(ExecutionMode mode, String statements) {
        Person employee = new Person("Ann");
        employee.setSalary(BigDecimal.TEN);
        int last = statements.lastIndexOf("; ") + 1;
        String block = statements.substring(0, last) + " return " + statements.substring(last) + ";";
        return MVEL.<Object>map(Declaration.from(Map.of("employee", Type.type(Person.class))))
                   .<Object>out(Object.class)
                   .block(block)
                   .imports(Set.of())
                   .compile(Mode.valueOf(mode.name()))
                   .eval(new HashMap<>(Map.of("employee", employee)));
    }
}
