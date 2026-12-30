package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.res.Bar;
import org.mvel3.test.res.Base;
import org.mvel3.test.res.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class MapTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    // --- Map literals ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[:]", Map.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringKeyMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[\"apples\": 1, \"bread\": 2]", Map.of("apples", 1, "bread", 2));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intKeyMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[1: \"January\", 2: \"February\"]", Map.of(1, "January", 2, "February"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapLiteralWithExpressions(ExecutionMode mode) {
        assertEval(mode, "[\"sum\": 1 + 2]", Map.of("sum", 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapLiteralWithVariableKeys(ExecutionMode mode) {
        assertEval(mode, "[k: 42]", Map.of("k", "key"), Map.of("key", 42));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleEntryMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[\"score\": 1]", Map.of("score", 1));
    }

    // --- Map access (key) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapKeyAccess(ExecutionMode mode) {
        assertThat(eval(mode, "map[\"key\"]",
                new HashMap<>(Map.of("map", Map.of("key", "value")))))
                .isEqualTo("value");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapKeyAccessWithVariable(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("map", Map.of("name", "alice"));
        vars.put("k", "name");
        assertThat(eval(mode, "map[k]", vars))
                .isEqualTo("alice");
    }

    @Test
    void mapAccessReturnsCorrectType() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        Object result = executeExpression("base.fooMap.get(\"foo\").bar.age", vars);
        assertThat(result).isEqualTo(14);
    }

    @Test
    void mapWithStrictTyping() {
        Map<String, Object> vars = new HashMap<>();
        Map<String, String> map = new HashMap<>();
        map.put("KEY1", "MSGONE");
        vars.put("map", map);
        vars.put("msg", "MSGONE");
        assertThat(executeExpression("map[\"KEY1\"] == msg", vars)).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapAccessSemantics(ExecutionMode mode) {
        Map<String, Object> innermap = new HashMap<>();
        innermap.put("test", "foo");
        assertEval(mode, "innermap[\"test\"]", Map.of("innermap", (Object) innermap), "foo");
    }

    // --- Inline map creation ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapCreation(ExecutionMode mode) {
        assertThat(mode.eval("var map = [\"mike\":\"sarah\",\"tom\":\"jacquelin\"]; return map.get(\"mike\");", collectionImports(), new HashMap<>())).isEqualTo("sarah");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapCreationWithSpaces(ExecutionMode mode) {
        assertThat(mode.eval("var map = [\"mike\" :\"sarah\"  ,\"tom\"  :\"jacquelin\"  ]; return map.get(\"mike\");", collectionImports(), new HashMap<>())).isEqualTo("sarah");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapCreationIntKey(ExecutionMode mode) {
        assertThat(mode.eval("var map = [1 : \"foo\"]; return map.get(1);", collectionImports(), new HashMap<>())).isEqualTo("foo");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compiledMapStructures(ExecutionMode mode) {
        assertEval(mode, "var m = [\"city\":\"London\"]; return m.containsKey(\"city\");", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void inlineCollectionNestedObjectCreation(ExecutionMode mode) {
        Set<String> imports = collectionImports();
        Map<?, ?> m = (Map<?, ?>) mode.eval("List<Integer> age = [1, 2, 3, 4]; List<String> rating = [\"High\", \"Low\"]; "
                + "return [\"Person.age\" : age, \"Person.rating\" : rating, "
                + "\"Person.something\" : (new String(\"foo\").toUpperCase())];", imports, new HashMap<>());
        assertThat(m.get("Person.something")).isEqualTo("FOO");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void inlineCollectionNestedObjectCreation1(ExecutionMode mode) {
        Map<?, ?> m = (Map<?, ?>) eval(mode, "[new String(\"city\") : new String(\"Paris\")]");
        assertThat(m.get("city")).isEqualTo("Paris");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void inlineCollectionParser1(ExecutionMode mode) {
        Set<String> imports = collectionImports();
        Map<String, Object> m1 = castMap(mode.eval("List<Integer> age = [1, 2, 3, 4]; "
                + "return [\"Person.age\" : age, \"Person.rating\" : \"q\"];", imports, new HashMap<>()));
        assertThat(m1.get("Person.rating")).isEqualTo("q");
    }

    // --- Map modification ---

    @Test
    void mapPropertyCreateCondensed() {
        assertThat(runExpr("var map = new HashMap<String, String>(); map[\"test\"] = \"foo\"; return map[\"test\"];")).isEqualTo("foo");
    }

    @Test
    void mapBindingSemantics2() {
        Map<String, Object> innermap = new HashMap<>();
        innermap.put("test", "foo");
        Map<String, Object> vars = new HashMap<>();
        vars.put("innermap", innermap);
        vars.put("setValue", "bar");
        runExpr("innermap[\"test\"] = setValue", collectionImports(), vars);
        assertThat(runExpr("innermap[\"test\"]", collectionImports(), Map.of("innermap", (Object) innermap))).isEqualTo("bar");
    }

    @Test
    void mapAssignmentNestedExpression() {
        assertThat(runExpr("map[java.lang.Integer.MAX_VALUE] = \"bar\"; return map[java.lang.Integer.MAX_VALUE];",
                collectionImports(), Map.of("map", (Object) new HashMap<>()))).isEqualTo("bar");
    }

    @Test
    void mapAssignmentNestedExpression2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", "bar");
        vars.put("map", new HashMap<>());
        assertThat(runExpr("map[x] = \"foo\"; return map[\"bar\"];", collectionImports(), vars)).isEqualTo("foo");
    }

    // --- Map with list values ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void subListInMap(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("c", "cat");
        Set<String> imports = collectionImports();
        assertThat(mode.eval("List<String> sub = [c, \"pear\"]; Map<String, Object> map = new HashMap<>(); "
                + "map.put(\"test\", \"poo\"); map.put(\"foo\", sub); "
                + "return ((List) map.get(\"foo\")).get(1);", imports, vars)).isEqualTo("pear");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapWithListValues(ExecutionMode mode) {
        // Regression: MVEL-241
        Set<String> imports = collectionImports();
        Map<String, Object> map = castMap(mode.eval("List<Integer> age = [42, 43]; List<String> sex = [\"M\", \"F\"]; "
                + "return [ \"Person.age\" : age,\n\"Person.sex\" : sex ];", imports, new HashMap<>()));
        assertThat(map).hasSize(2);
        assertThat(map).containsKey("Person.age");
        assertThat(map).containsKey("Person.sex");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapWithMultipleListValues(ExecutionMode mode) {
        // Regression: MVEL-242
        Set<String> imports = collectionImports();
        Map<String, Object> map = castMap(mode.eval("List<String> f1 = [\"val1\", \"val2\"]; List<String> f2 = [\"val3\", \"val4\"]; "
                + "List<String> a = [\"f1val1a\", \"f1val1b\"]; List<String> b = [\"f1val2a\", \"f1val2b\"]; "
                + "return [ \"Fact.field1\" : f1, \"Fact.field2\" : f2, \"Fact.field2[field1=val1]\" : a, "
                + "\"Fact.field2[field1=val2]\" : b ];", imports, new HashMap<>()));
        assertThat(map).hasSize(4);
    }

    @Test
    void mapContainingListValue() {
        Set<String> imports = collectionImports();
        List<Object> list = new ArrayList<>();
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", list);
        Object result = runExpr("var m = new HashMap<String, Object>(); var l = new ArrayList<String>(); l.add(\"first\"); "
                        + "m.put(\"content\", l); return list.add(((ArrayList<String>) m[\"content\"])[0]);",
                imports, vars);
        assertThat(result).isEqualTo(true);
        assertThat(list).containsExactly("first");
    }

    @Test
    void mapContainingListValueWithExplicitTypes() {
        Set<String> imports = collectionImports();
        List<Object> list = new ArrayList<>();
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", list);
        Object result = runExpr("HashMap<String, Object> m = new HashMap<String, Object>(); ArrayList<String> l = new ArrayList<String>(); "
                        + "l.add(\"first\"); m.put(\"content\", l); return list.add(((ArrayList<String>) m[\"content\"])[0]);",
                imports, vars);
        assertThat(result).isEqualTo(true);
        assertThat(list).containsExactly("first");
    }

    // --- Map operations ---

    @Test
    void mapOperations() {
        Set<String> imports = collectionImports();
        assertThat(runExpr("var l = new ArrayList<String>(); l.add(\"plop\"); l.add(\"poo\"); var m = new HashMap<String, Object>();"
                        + "m.put(\"foo\", l); m.put(\"cah\", \"mah\"); m.put(\"bar\", \"foo\"); m.put(\"sarah\", \"mike\");"
                        + "m.put(\"edgar\", \"poe\"); if (m.edgar == \"poe\") { return \"\" + ((List) m.get(\"foo\")).get(1) + m.size(); } "
                        + "return null;",
                imports, new HashMap<>())).isEqualTo("poo5");
    }

    // --- Map with complex keys ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapWithObjectVariableAsKey(ExecutionMode mode) {
        Foo foo = new Foo();
        CollectionPerson person = new CollectionPerson();
        person.setObjectKeyMaptributes(new HashMap<>());
        person.getObjectKeyMaptributes().put(person, foo);
        Map<String, Object> vars = new HashMap<>();
        vars.put("person", person);
        vars.put("foo", foo);
        vars.put("$aPerson", person);
        assertEval(mode, "person.objectKeyMaptributes[$aPerson] == foo", vars, true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapWithEnumKey(ExecutionMode mode) {
        Foo foo = new Foo();
        CollectionPerson person = new CollectionPerson();
        Map<Object, Foo> map = new HashMap<>();
        map.put(Triangle.TriFoo.OBTUSE, foo);
        person.setObjectKeyMaptributes(map);
        Set<String> imports = collectionImports(Triangle.class.getCanonicalName());
        Map<String, Object> vars = new HashMap<>();
        vars.put("person", person);
        assertThat(mode.eval("person.objectKeyMaptributes[Triangle.TriFoo.OBTUSE]", imports, vars)).isSameAs(foo);
    }

    @Test
    void mapAccessWithBracketInKey() {
        // Regression: #176
        Map<String, Object> vars = new HashMap<>();
        Map<String, String> innerMap = new HashMap<>();
        innerMap.put("testKey[MyValue=newValue]", "test");
        vars.put("mappo", innerMap);

        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapExpression(
                "mappo[\"testKey[MyValue=newValue]\"]",
                Object.class, Set.of(), Map.of("mappo", Type.type(Map.class)));
        assertThat(eval.eval(vars)).isEqualTo("test");
    }

    @Test
    void mapAccessWithBracketInKeyRepeated() {
        // Regression: #176
        Map<String, Object> vars = new HashMap<>();
        Map<String, String> innerMap = new HashMap<>();
        innerMap.put("testKey[MyValue=newValue]", "test");
        vars.put("mappo", innerMap);

        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapExpression(
                "mappo[\"testKey[MyValue=newValue]\"]",
                Object.class, Set.of(), Map.of("mappo", Type.type(Map.class)));
        assertThat(eval.eval(vars)).isEqualTo("test");
        assertThat(eval.eval(vars)).isEqualTo("test");
    }

    // --- Nested maps ---

    @Test
    void mapNestedInsideList() {
        Set<String> imports = collectionImports(User.class.getCanonicalName());
        @SuppressWarnings("unchecked")
        List<Object> list = (List<Object>) runExpr("var users = [ \"darth\" : new User(\"Darth\", \"Vadar\"),\n"
                + "\"bobba\" : new User(\"Bobba\", \"Feta\") ]; return [ users.get(\"darth\"), users.get(\"bobba\") ];",
                imports, new HashMap<>());
        assertThat(((User) list.get(0)).getFirstName()).isEqualTo("Darth");
        assertThat(((User) list.get(1)).getFirstName()).isEqualTo("Bobba");
    }

    // --- Map property access ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapAccessWithNestedMethodCall(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", pojoWithMapEntry());
        assertEval(mode, "base.map[base.aMethod(1)] == \"one\"", vars, true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapAccessProperty(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new CollectionPOJO());
        assertThat(eval(mode, "base.map.key", vars)).isNull();
    }

    @Test
    void mapAccessWithNestedPropertyAO() {
        Evaluator<Map<String, Object>, Void, Object> evaluator = (Evaluator<Map<String, Object>, Void, Object>)
                new MVEL().compileMapExpression("base.map[base.getKey()] == \"one\"",
                        Object.class, Set.of(), Map.of("base", Type.type(CollectionPOJO.class)));
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", pojoWithMapEntry());
        assertThat(evaluator.eval(vars)).isEqualTo(true);
        assertThat(evaluator.eval(vars)).isEqualTo(true);
    }

    @Test
    void mapAccessWithNestedPropertyRepeated() {
        Evaluator<Map<String, Object>, Void, Object> evaluator = (Evaluator<Map<String, Object>, Void, Object>)
                new MVEL().compileMapExpression("base.map[base.getKey()] == \"one\"",
                        Object.class, Set.of(), Map.of("base", Type.type(CollectionPOJO.class)));
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", pojoWithMapEntry());
        for (int i = 0; i < 500; ++i) {
            assertThat(evaluator.eval(vars)).as("iteration %d", i).isEqualTo(true);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapAccessWithNestedProperty(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", pojoWithMapEntry());
        assertEval(mode, "base.map[base.getKey()] == \"one\"", vars, true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodInvocationWithCollectionElement(ExecutionMode mode) {
        CollectionPOJO pojo = new CollectionPOJO();
        Map<String, Object> vars = new HashMap<>();
        vars.put("pojo", pojo);
        Object result = eval(mode, "pojo.function(pojo.dates.iterator().next().getTime())", vars);
        assertThat(result).isEqualTo(String.valueOf(pojo.getDates().iterator().next().getTime()));
    }

    @Test
    void genericsMap() {
        Map<String, Type<?>> types = new LinkedHashMap<>();
        types.put("triangle", Type.type(Triangle.class));
        new MVEL().compileMapExpression("triangle.deliveries[0].containsKey( \"x\" )", Object.class, Set.of(), types);
    }

    @Test
    void genericsMapGetNotNull() {
        MiscTriangle triangle = new MiscTriangle();
        triangle.getDeliveries().add(new HashMap<>());

        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "triangle.getDeliveries().get(0).get(\"x\") != null",
                Boolean.class, Set.of(), Map.of("triangle", Type.type(MiscTriangle.class)));
        assertThat(eval.eval(Map.of("triangle", triangle))).isFalse();
    }

    // --- Inner classes ---

    public static class User {
        private String firstName;
        private String lastName;
        public User() {}
        public User(String firstName, String lastName) { this.firstName = firstName; this.lastName = lastName; }
        public String getFirstName() { return firstName; }
        public String getLastName() { return lastName; }
    }

    public static class CollectionPOJO {
        private Set<Date> dates = new HashSet<>();
        private Map<String, Object> map = new HashMap<>();
        public CollectionPOJO() { dates.add(new Date()); }
        public Set<Date> getDates() { return dates; }
        public String function(long num) { return String.valueOf(num); }
        public String aMethod(long num) { return String.valueOf(num); }
        public Map<String, Object> getMap() { return map; }
        public String getKey() { return "1"; }
    }

    public static class CollectionPerson {
        private Map<Object, Foo> objectKeyMaptributes;
        public Map<Object, Foo> getObjectKeyMaptributes() { return objectKeyMaptributes; }
        public void setObjectKeyMaptributes(Map<Object, Foo> objectKeyMaptributes) { this.objectKeyMaptributes = objectKeyMaptributes; }
    }

    public static class Triangle {
        public static enum TriFoo {
            INCOMPLETE, UNCLASSIFIED, EQUILATERAL, ISOSCELES, RECTANGLED,
            ISOSCELES_RECTANGLED, ACUTE, OBTUSE;
        }
        private final List<Map<String, Object>> deliveries = new ArrayList<>();
        public List<Map<String, Object>> getDeliveries() { return deliveries; }
    }

    public static class MiscTriangle {
        private java.util.List<Map<String, Object>> deliveries = new java.util.ArrayList<>();
        public java.util.List<Map<String, Object>> getDeliveries() { return deliveries; }
    }

    // --- Helper methods ---

    private static Set<String> getTypesTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        return imports;
    }

    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, getTypesTestImports(), vars);
    }

    private static Set<String> collectionImports(String... extra) {
        Set<String> imports = new LinkedHashSet<>();
        imports.add("java.util.ArrayList");
        imports.add("java.util.List");
        imports.add("java.util.Map");
        imports.add("java.lang.reflect.Array");
        imports.add("java.util.Arrays");
        imports.add("java.util.HashMap");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        imports.add(Cheese.class.getCanonicalName());
        for (String e : extra) { imports.add(e); }
        return imports;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object o) {
        return (Map<String, Object>) o;
    }

    private static CollectionPOJO pojoWithMapEntry() {
        CollectionPOJO pojo = new CollectionPOJO();
        pojo.getMap().put("1", "one");
        return pojo;
    }

    private static Object runExpr(String expression, Set<String> imports, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, imports, vars);
    }

    private static Object runExpr(String expression) {
        return runExpr(expression, collectionImports(), new HashMap<>());
    }

    private static Object runExpr(String expression, Map<String, Object> vars) {
        return runExpr(expression, collectionImports(), vars);
    }
}
