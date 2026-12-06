package org.mvel3.tck;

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

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.ClassManager;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.compat.mvel2.res.Cheese;
import org.mvel3.compat.mvel2.res.Cheesery;
import org.mvel3.compat.mvel2.res.MyClass;
import org.mvel3.compat.mvel2.res.MyInterface;
import org.mvel3.compat.mvel2.res.Status;
import org.mvel3.compat.mvel2.res.User;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

public class ImportTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    private static Set<String> imports(final String... names) {
        return new LinkedHashSet<>(List.of(names));
    }

    @Disabled("pre-existing: Unsolved symbol List — FQCN resolution in COMPILED mode")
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

    @Disabled("pre-existing: Unsolved symbol List — FQCN resolution in COMPILED mode")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedChainedMethodCall(ExecutionMode mode) {
        Object result = eval(mode, "java.util.List.of(1, 2, 3).size()", new HashMap<>());
        assertThat(result).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unresolvedFqcnThrows(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "different error message for unresolved FQCN");
        assertThat(catchThrowable(
                () -> eval(mode, "com.nonexistent.Foo", new HashMap<>())))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Cannot resolve type");
    }

    // --- from CoreImportsAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void whileUsingImports(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat((Boolean) mode.eval("List list = new ArrayList(); return list.isEmpty();",
                imports("java.util.ArrayList", "java.util.List"), new HashMap<>())).isTrue();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void importReturnsClass(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("return HashMap.class;", imports("java.util.HashMap"), new HashMap<>())).isEqualTo(HashMap.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void importArrayCreation(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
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
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("Math.sqrt(4)", Set.of(), new HashMap<>())).isEqualTo(2.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void cheeseConstructor(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("Cheese cheese = new Cheese(\"cheddar\", 15); return cheese;",
                imports(Cheese.class.getCanonicalName()), new HashMap<>())).isInstanceOf(Cheese.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImports(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("return HashMap.class;", imports("java.util.*"), new HashMap<>())).isEqualTo(HashMap.class);
        assertThat(mode.eval("var map = new HashMap(); return map.size();", imports("java.util.*"), new HashMap<>()))
                .isEqualTo(0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImports3(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        final String expression = "HashMap map = new HashMap(); return map.size();";
        assertThat(mode.eval(expression, imports("java.util.*"), new HashMap<>())).isEqualTo(0);
        assertThat(mode.eval(expression, imports("java.util.*"), new HashMap<>())).isEqualTo(0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsInList(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        final List<?> list = (List<?>) mode.eval("[ new User(\"Bobba\", \"Feta\") ]",
                imports("org.mvel3.compat.mvel2.res.*"), new HashMap<>());
        final User user = (User) list.get(0);
        assertThat(user.getFirstName()).isEqualTo("Bobba");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsInMap(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        final Map<?, ?> map = (Map<?, ?>) mode.eval("[ \"bobba\" : new User(\"Bobba\", \"Feta\") ]",
                imports("org.mvel3.compat.mvel2.res.*"), new HashMap<>());
        final User user = (User) map.get("bobba");
        assertThat(user.getFirstName()).isEqualTo("Bobba");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsOnNestedExpressions(ExecutionMode mode) {
        final Cheesery p1 = new Cheesery("bobbo", new Cheese("cheddar", 15));
        final Cheesery p2 = (Cheesery) mode.eval("new Cheesery(\"bobbo\", new Cheese(\"cheddar\", 15))",
                imports("org.mvel3.compat.mvel2.res.Cheesery", "org.mvel3.compat.mvel2.res.Cheese"), new HashMap<>());
        assertThat(p2).isEqualTo(p1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsWithNullConstructorParam(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        final Cheesery p1 = new Cheesery("bobbo", null);
        final Cheesery p2 = (Cheesery) mode.eval("new Cheesery(\"bobbo\", null)",
                imports("org.mvel3.compat.mvel2.res.*"), new HashMap<>());
        assertThat(p2).isEqualTo(p1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImportsWithNullConstructorParamWithStrongType(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        final Cheesery p1 = new Cheesery("bobbo", null);
        final Cheesery p2 = (Cheesery) mode.eval("new Cheesery(\"bobbo\", null)",
                imports("org.mvel3.compat.mvel2.res.*"), new HashMap<>());
        assertThat(p2).isEqualTo(p1);
    }

    @Test
    void dynamicImportsWithIdentifierSameAsClassWithDiffCase() {
        final Map<String, Type<?>> types = new LinkedHashMap<>();
        types.put("bar", Type.type(ArrayList.class));
        new MVEL().compileMapExpression("bar.add(\"hello\")", Object.class,
                imports("org.mvel3.compat.mvel2.res.*"), types);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedAssignment(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("java.util.Map map = new java.util.HashMap(); map.put(\"conan\", \"foobar\"); return map[\"conan\"];",
                Set.of(), new HashMap<>()))
                .isEqualTo("foobar");
    }

    @Disabled("pre-existing: FQCN resolution of Integer.MIN_VALUE")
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
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("org.mvel3.compat.mvel2.AbstractTest.Message.GOODBYE",
                Set.of(), new HashMap<>())).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticNestedWithImport(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("Message.GOODBYE",
                imports("org.mvel3.compat.mvel2.AbstractTest.Message"), new HashMap<>())).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticNestedWithMethodCall(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        final Map<String, Object> vars = new HashMap<>();
        vars.put("$msg", new org.mvel3.compat.mvel2.AbstractTest.Message());
        final org.mvel3.compat.mvel2.AbstractTest.Message msg = (org.mvel3.compat.mvel2.AbstractTest.Message) mode.eval(
                "Item item = new Item( \"Some Item\"); $msg.addItem( item ); return $msg;",
                imports("org.mvel3.compat.mvel2.AbstractTest.Message", "org.mvel3.compat.mvel2.AbstractTest.Item"), vars);
        final org.mvel3.compat.mvel2.AbstractTest.Item item = (org.mvel3.compat.mvel2.AbstractTest.Item) msg.getItems().get(0);
        assertThat(item.getName()).isEqualTo("Some Item");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lateResolveOfClass(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        System.out.println(mode.eval("System.out.println(new Foo()); return null;",
                imports(org.mvel3.compat.mvel2.res.Foo.class.getCanonicalName()), new HashMap<>()));
    }

    @Disabled("class-alias: `Foo244 = String; new Foo244(..)` has no MVEL3 equivalent")
    @Test
    void classAliasing() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dynamicImports2(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("return BufferedReader.class;", imports("java.io.*"), new HashMap<>()))
                .isEqualTo(java.io.BufferedReader.class);
    }

    @Disabled("pre-existing: FQCN resolution")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedTypeAndCast(ExecutionMode mode) {
        assertThat(mode.eval("java.lang.Integer number = java.lang.Integer.valueOf(\"1\"); return number;",
                Set.of(), new HashMap<>())).isEqualTo(1);
    }

    @Disabled("MVEL3 reads Fruit.Apple (instance inner class) as a member of an instance; only .class works")
    @Test
    void innerClassReference() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void innerClassReferenceStatic(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("return ImportTest.Fruit.Apple.class;",
                imports(ImportTest.class.getCanonicalName()), new HashMap<>()))
                .isEqualTo(Fruit.Apple.class);
    }

    @Disabled("pre-existing: cannot resolve enum constant MY_ENUM on interface")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void enumSupport(ExecutionMode mode) {
        final MyInterface myInterface = new MyClass();
        myInterface.setType(MyInterface.MY_ENUM.TWO, true);
        final Map<String, Object> vars = new HashMap<>();
        vars.put("myInterface", myInterface);
        final boolean isType = (Boolean) mode.eval("myInterface.isType(org.mvel3.compat.mvel2.res.MyInterface.MY_ENUM.ONE)",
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
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("Triangle.Foo.OBTUSE", imports(Triangle.class.getCanonicalName()), new HashMap<>()))
                .isEqualTo(Triangle.Foo.OBTUSE);
    }

    @Disabled("external-jar-classloader: EventRequest.Status.ACTIVE is read as the property `status`; the jar is not found without directory entries")
    @Test
    void nestedEnumFromJar() throws Exception {
        final URL resource = getClass().getResource("/eventing-example.jar");
        assertThat(resource).isNotNull();
        final URLClassLoader loader = new URLClassLoader(new URL[]{resource}, getClass().getClassLoader());
        final Class<?> er = loader.loadClass("org.drools.examples.eventing.EventRequest");
        assertThat(er).isNotNull();
        new MVEL().compileMapExpression("EventRequest.Status.ACTIVE", Object.class, imports(er.getCanonicalName()),
                new LinkedHashMap<>(), new ClassManager(), loader);
    }

    @Disabled("pre-existing: FQCN enum resolution")
    @Test
    void fullyQualifiedEnums() {
        final String str = "System.out.println( STATIC_ENUM.FOO ); \n" +
                "System.out.println( org.mvel3.compat.mvel2.res.MyInterface.STATIC_ENUM.BAR );\n" +
                "System.out.println( org.mvel3.compat.mvel2.res.MyInterface.MyInnerInterface.INNER_STATIC_ENUM.BAR );\n" +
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
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        final Object result = mode.eval("new Status( Status.START )", imports("org.mvel3.compat.mvel2.res.*"), new HashMap<>());
        assertThat(result).isEqualTo(new Status(Status.START));
        assertThat(new Status(Status.STOP)).isNotEqualTo(result);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofOnInnerClass(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        final Map<String, Object> vars = new HashMap<>();
        vars.put("value", new ARef());
        assertThat(mode.eval("value instanceof ARef", imports(ARef.class.getCanonicalName()), vars)).isEqualTo(true);
        assertThat(mode.eval("value instanceof " + ARef.class.getCanonicalName(), imports(ARef.class.getCanonicalName()), vars))
                .isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofWithPackageImport(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        final Map<String, Object> vars = new HashMap<>();
        vars.put("value", new ImportTest());
        assertThat(mode.eval("value instanceof ImportTest", imports("org.mvel3.tck.*"), vars)).isEqualTo(true);
        assertThat(mode.eval("value instanceof " + ImportTest.class.getCanonicalName(),
                imports("org.mvel3.tck.*"), vars)).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceofWithPackageImportAndInnerClass(ExecutionMode mode) {
        Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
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
}
