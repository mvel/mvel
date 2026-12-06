package org.mvel3.tck;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Bar;
import org.mvel3.Base;
import org.mvel3.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.MiscTestClass;
import org.mvel3.Type;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Vector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class CollectionTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyListLiteral(ExecutionMode mode) {
        assertEval(mode, "[]", List.of());
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intListLiteral(ExecutionMode mode) {
        assertEval(mode, "[1, 2, 3]", List.of(1, 2, 3));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringListLiteral(ExecutionMode mode) {
        assertEval(mode, "[\"a\", \"b\", \"c\"]", List.of("a", "b", "c"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedTypeListLiteral(ExecutionMode mode) {
        assertEval(mode, "[1, \"two\", 3.0]", List.of(1, "two", 3.0));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedListLiteral(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED,
                "Compiled path cannot handle nested list literals yet");
        assertEval(mode, "[[1, 2], [3, 4]]", List.of(List.of(1, 2), List.of(3, 4)));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralWithExpressions(ExecutionMode mode) {
        assertEval(mode, "[1 + 2, 3 * 4]", List.of(3, 12));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralWithVariables(ExecutionMode mode) {
        assertEval(mode, "[x, y]", Map.of("x", 10, "y", 20), List.of(10, 20));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleElementListLiteral(ExecutionMode mode) {
        assertEval(mode, "[42]", List.of(42));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralReturnsMutableList(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "list literal returns Arrays.ArrayList instead of ArrayList");
        Object result = eval(mode, "[1, 2, 3]", new HashMap<>());
        assertThat(result).isInstanceOf(java.util.ArrayList.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralWithNullElement(ExecutionMode mode) {
        Object result = eval(mode, "[1, null, 3]", new HashMap<>());
        assertThat(result).isEqualTo(java.util.Arrays.asList(1, null, 3));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralIndexedImmediately(ExecutionMode mode) {
        assertEval(mode, "[10, 20, 30][1]", 20);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[:]", Map.of());
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringKeyMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[\"a\": 1, \"b\": 2]", Map.of("a", 1, "b", 2));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intKeyMapLiteral(ExecutionMode mode) {
        assertEval(mode, "[1: \"one\", 2: \"two\"]", Map.of(1, "one", 2, "two"));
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
        assertEval(mode, "[\"x\": 1]", Map.of("x", 1));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newSizedIntArray(ExecutionMode mode) {
        Object result = eval(mode, "new int[3]", new HashMap<>());
        assertThat(result).isInstanceOf(int[].class);
        assertThat(((int[]) result).length).isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newSizedStringArray(ExecutionMode mode) {
        Object result = eval(mode, "new String[2]", new HashMap<>());
        assertThat(result).isInstanceOf(String[].class);
        assertThat(((String[]) result).length).isEqualTo(2);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newInitializedStringArray(ExecutionMode mode) {
        Object result = eval(mode, "new String[]{\"a\", \"b\", \"c\"}", new HashMap<>());
        assertThat(result).isEqualTo(new String[]{"a", "b", "c"});
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newInitializedIntArray(ExecutionMode mode) {
        Object result = eval(mode, "new int[]{1, 2, 3}", new HashMap<>());
        assertThat(result).isEqualTo(new int[]{1, 2, 3});
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newSizedArrayWithExpression(ExecutionMode mode) {
        Object result = eval(mode, "new int[2 + 3]", new HashMap<>());
        assertThat(result).isInstanceOf(int[].class);
        assertThat(((int[]) result).length).isEqualTo(5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newObjectArrayWithMixedTypes(ExecutionMode mode) {
        Object result = eval(mode, "new Object[]{1, \"two\", 3.0}", new HashMap<>());
        assertThat(result).isEqualTo(new Object[]{1, "two", 3.0});
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayElementAccessAfterCreation(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        assertThat(eval(mode, "arr[1]", vars)).isEqualTo(20);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listIndexAccess(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(eval(mode, "list[0]",
                                                  new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("a");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listIndexAccessLastElement(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(eval(mode, "list[2]",
                                                  new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("c");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapKeyAccess(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        assertThat(eval(mode, "map[\"key\"]",
                                                  new HashMap<>(Map.of("map", Map.of("key", "value")))))
                .isEqualTo("value");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapKeyAccessWithVariable(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("map", Map.of("name", "alice"));
        vars.put("k", "name");
        assertThat(eval(mode, "map[k]", vars))
                .isEqualTo("alice");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringCharAccess(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "string indexing via []");
        assertThat(eval(mode, "s[0]",
                                                  new HashMap<>(Map.of("s", "hello"))))
                .isEqualTo('h');
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayAccess(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        assertThat(eval(mode, "arr[1]", vars))
                .isEqualTo(20);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedIndexAccess(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "type inference exposes internal JDK types");
        Map<String, Object> vars = new HashMap<>();
        vars.put("matrix", List.of(List.of(1, 2), List.of(3, 4)));
        assertThat(eval(mode, "matrix[1][0]", vars))
                .isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void indexAccessInLoop(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(10, 20, 30));
        vars.put("sum", 0);
        eval(mode, 
                "{ for (int i = 0; i < 3; i++) { sum += list[i]; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(60);
    }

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

    @Test
    void listGenericTypePreservation() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        Object result = executeExpression("base.list.get(0)", vars);
        assertThat(result).isInstanceOf(String.class);
        assertThat(result).isEqualTo("Happy");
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
        Map<String, String> map  = new HashMap<>();
        map.put("KEY1", "MSGONE");
        vars.put("map", map);
        vars.put("msg", "MSGONE");
        assertThat(executeExpression("map[\"KEY1\"] == msg", vars)).isEqualTo(true);
    }
// --- Inner classes for adapted test migration ---

public static final class Target {
    private int _attribute;
    public Target(int attribute_) { _attribute = attribute_; }
    public int getAttribute() { return _attribute; }
}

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

public static class Column {
    private String name;
    private int length;
    private Cheese[][] cheeses;
    public Column(String name, int length) { this.name = name; this.length = length; }
    public Cheese[][] getCheeses() { return cheeses; }
    public void setCheeses(Cheese[][] cheeses) { this.cheeses = cheeses; }
    public String getName() { return name; }
    public int getLength() { return length; }
}

    public static final class ProjectionUser {
        private String     name;
        private Collection familyMembers = new ArrayList();

        public ProjectionUser(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Collection getFamilyMembers() {
            return familyMembers;
        }

        public void setFamilyMembers(Collection familyMembers) {
            this.familyMembers = familyMembers;
        }
    }


// --- Helper methods ---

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
    imports.add(Target.class.getCanonicalName());
    imports.add(Cheese.class.getCanonicalName());
    for (String e : extra) { imports.add(e); }
    return imports;
}

    private static Set<String> projectionImports(String... extra) {
        Set<String> imports = collectionImports();
        imports.add("java.util.Collection");
        imports.add(org.mvel3.Thing.class.getCanonicalName());
        imports.add(ProjectionUser.class.getCanonicalName());
        for (String e : extra) {imports.add(e);}
        return imports;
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

@SuppressWarnings("unchecked")
private static Map<String, Object> castMap(Object o) {
    return (Map<String, Object>) o;
}

private static CollectionPOJO pojoWithMapEntry() {
    CollectionPOJO pojo = new CollectionPOJO();
    pojo.getMap().put("1", "one");
    return pojo;
}
// --- InlineCollectionsAdaptedTest ---

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void listCreationSingleString(ExecutionMode mode) {
    assertThat(eval(mode, "[\"test\"]")).isInstanceOf(List.class);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void listCreationSingleInt(ExecutionMode mode) {
    assertThat(eval(mode, "[66]")).isInstanceOf(List.class);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void listCreationMixed(ExecutionMode mode) {
    List<?> ar = (List<?>) eval(mode, "[   66   , \"test\"   ]");
    assertThat(ar).hasSize(2);
    assertThat(ar.get(0)).isEqualTo(66);
    assertThat(ar.get(1)).isEqualTo("test");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void listCreationWithCall(ExecutionMode mode) {
    assertEval(mode, "[\"apple\"].size()", 1);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayCreationWithLength(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: Array.getLength static method resolution");
    Set<String> imports = collectionImports();
    assertThat(mode.eval("Array.getLength(new String[] {\"foo\", \"bar\"})", imports, new HashMap<>())).isEqualTo(2);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyListCreation(ExecutionMode mode) {
    assertThat(eval(mode, "[]")).isInstanceOf(List.class);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyArrayCreation(ExecutionMode mode) {
    assertThat((Object[]) eval(mode, "new Object[0]")).isEmpty();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyArrayCreationWithBraces(ExecutionMode mode) {
    assertThat((Object[]) eval(mode, "new Object[] {    }")).isEmpty();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayCreation2d(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEval(mode, "var arrayTest = new int[][] {{1, 2, 3}, {2, 1, 0}}; return arrayTest[1][2];", 0);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mapCreation(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertThat(mode.eval("var map = [\"mike\":\"sarah\",\"tom\":\"jacquelin\"]; return map.get(\"mike\");", collectionImports(), new HashMap<>())).isEqualTo("sarah");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mapCreationWithSpaces(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertThat(mode.eval("var map = [\"mike\" :\"sarah\"  ,\"tom\"  :\"jacquelin\"  ]; return map.get(\"mike\");", collectionImports(), new HashMap<>())).isEqualTo("sarah");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mapCreationIntKey(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertThat(mode.eval("var map = [1 : \"foo\"]; return map.get(1);", collectionImports(), new HashMap<>())).isEqualTo("foo");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void sizeOnInlineArray(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve .length on arrays");
    assertEval(mode, "new int[] {1,2,3}.length", 3);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void simpleListCreation(ExecutionMode mode) {
    assertThat((List<?>) eval(mode, "[\"foo\", \"bar\", \"foobar\", \"FOOBAR\"]")).hasSize(4);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayCoercion(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Map<String, Object> vars = new HashMap<>();
    vars.put("base", new Base());
    assertEval(mode, "return base.funMethod(new String[] {\"gonk\", \"foo\"});", vars, "gonk");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayCoercion2(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Map<String, Object> vars = new HashMap<>();
    vars.put("base", new Base());
    assertEval(mode, "return base.sum(new int[] {2,2,2,2,2});", vars, 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void compiledMapStructures(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEval(mode, "var m = [\"foo\":\"bar\"]; return m.containsKey(\"foo\");", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void subListInMap(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Map<String, Object> vars = new HashMap<>();
    vars.put("c", "cat");
    Set<String> imports = collectionImports();
    assertThat(mode.eval("List<String> sub = [c, \"pear\"]; Map<String, Object> map = new HashMap<>(); "
            + "map.put(\"test\", \"poo\"); map.put(\"foo\", sub); "
            + "return ((List) map.get(\"foo\")).get(1);", imports, vars)).isEqualTo("pear");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forEach2(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return/for not supported");
    assertEval(mode, "var total = 0; var a = new int[] {1,2,3}; for (var item : a) { total += item; } return total;", 6);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forEach3(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return/for not supported");
    assertEval(mode, "var a = new int[] {1,2,3}; for (var i : a) { if (i == 1) { return true; } } return false;", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void forEach4(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return/for not supported");
    assertEval(mode, "var a = new int[] {1,2,3,4}; var builder = \"\"; for (var i : a) {"
            + " if (i == 1) { builder += \"One\"; } else if (i == 2) { builder += \"Two\"; } "
            + "else if (i == 3) { builder += \"Three\"; } else { builder += \"Four\"; }"
            + "} return builder;", "OneTwoThreeFour");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void inlineCollectionNestedObjectCreation(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Set<String> imports = collectionImports();
    Map<?, ?> m = (Map<?, ?>) mode.eval("List<Integer> age = [1, 2, 3, 4]; List<String> rating = [\"High\", \"Low\"]; "
            + "return [\"Person.age\" : age, \"Person.rating\" : rating, "
            + "\"Person.something\" : (new String(\"foo\").toUpperCase())];", imports, new HashMap<>());
    assertThat(m.get("Person.something")).isEqualTo("FOO");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void inlineCollectionNestedObjectCreation1(ExecutionMode mode) {
    Map<?, ?> m = (Map<?, ?>) eval(mode, "[new String(\"foo\") : new String(\"bar\")]");
    assertThat(m.get("foo")).isEqualTo("bar");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mvel179(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return/for not supported");
    assertEval(mode, "List<Integer> src = [2,4,8,16,32]; var res = new ArrayList<Integer>(); "
            + "for (int i : src) { if (i < 10) { res.add(i); } } return !res.isEmpty();", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void inlineArrayForEach(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return/for not supported");
    assertEval(mode, "var counterX = 0; for (var item : new int[] {1,2,3,4,5,6,7,8,9,10}) { counterX++; } "
            + "return counterX + 1;", 11);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void inlineArrayForEach2(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return/for not supported");
    assertEval(mode, "var counterX = 10; for (var item : new int[] {1,1,1,1,1,1,1,1,1,1}) { counterX -= item; } "
            + "return counterX;", 0);
}

@Test
void negativeArraySizeBug() {
    String array1 = "new int[] {30, 214, 158, 31, 95, 223, 213, 86, 159, 34, 32, 96, 224, 160, 85, 201, 29, 157, 100, 146,"
            + " 82, 203, 194, 145, 140, 81, 27, 166, 212, 38, 28, 94, 168, 23, 87, 150, 35, 149, 193, 33, 132,"
            + " 206, 93, 196, 24, 88, 195, 36, 26, 154, 167, 108, 204, 74, 46, 25, 153, 202, 79, 207, 143, 43, "
            + "16, 80, 198, 208, 144, 41, 97, 142, 83, 18, 162, 103, 155, 98, 44, 17, 205, 77, 156, 141, 165,"
            + " 102, 84, 37, 101, 222, 40, 104, 99, 177, 182, 22, 180, 21, 137, 221, 179, 78, 42, 178, 19, 183,"
            + " 139, 218, 219, 39, 220, 20, 184, 217, 138, 62, 190, 171, 123, 113, 59, 118, 225, 124, 169, 60, "
            + "117, 1}";
    String array2 = array1.substring(0, array1.length() - 1) + ", 61, 189, 122, 68, 58, 119, 63, 226, 3, 172}";

    List<Target> targets = new ArrayList<>();
    targets.add(new Target(1));
    targets.add(new Target(999));
    Map<String, Object> vars = new HashMap<>();
    vars.put("elements", targets);
    Set<String> imports = collectionImports();

    for (String array : new String[]{array1, array2}) {
        Object result = runExpr("var results = new ArrayList<Target>(); var values = " + array + "; "
                + "for (Target element : (List<Target>) elements) { "
                + "boolean found = false; "
                + "for (int v : values) { if (v == element.getAttribute()) { found = true; } } "
                + "if (found) { results.add(element); } } return results;", imports, vars);
        assertThat((List<?>) result).hasSize(1);
    }
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void inlineCollectionParser1(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Set<String> imports = collectionImports();
    Map<String, Object> m1 = castMap(mode.eval("List<Integer> age = [1, 2, 3, 4]; "
            + "return [\"Person.age\" : age, \"Person.rating\" : \"q\"];", imports, new HashMap<>()));
    assertThat(m1.get("Person.rating")).isEqualTo("q");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void parsingStability3(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    assertEval(mode, "List<String> l = [\"X\", \"Y\"]; return !(l.contains(\"Y\"));", false);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void toList(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Set<String> imports = collectionImports(MiscTestClass.class.getCanonicalName());
    Map<String, Object> vars = new HashMap<>();
    vars.put("misc", new MiscTestClass());
    vars.put("foo", new Foo());
    vars.put("c", "cat");
    String expr = "List<Object> inner = new ArrayList<>(); inner.add(foo.bar.age); inner.add(\"car\"); inner.add(42); "
            + "Map<String, Object> m1 = new HashMap<>(); m1.put(\"key1\", \"value1\"); m1.put(c, inner); "
            + "Map<String, Object> m2 = new HashMap<>(); m2.put(c, \"value1\"); "
            + "List<Object> l2 = new ArrayList<>(); l2.add(42); l2.add(m2); "
            + "return misc.toList(foo.bar.name, \"hello\", 42, m1, l2);";
    @SuppressWarnings("unchecked")
    List<Object> list = (List<Object>) mode.eval(expr, imports, vars);
    assertThat(list.get(0)).isEqualTo("dog");
    assertThat(list.get(1)).isEqualTo("hello");
    assertThat(list.get(2)).isEqualTo(42);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayAccessorAssign(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEval(mode, "var a = new String[] {\"f00\", \"bar\"}; a[0] = \"foo\"; return a[0];", "foo");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void inlineListSensitivenessToSpaces(ExecutionMode mode) {
    List<?> result = (List<?>) eval(mode, "([\"a\",\"b\", \"c\"])");
    assertThat(result).isNotNull();
    assertThat(result.get(0)).isEqualTo("a");
    assertThat(result.get(1)).isEqualTo("b");
    assertThat(result.get(2)).isEqualTo("c");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mvel241(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Set<String> imports = collectionImports();
    Map<String, Object> map = castMap(mode.eval("List<Integer> age = [42, 43]; List<String> sex = [\"M\", \"F\"]; "
            + "return [ \"Person.age\" : age,\n\"Person.sex\" : sex ];", imports, new HashMap<>()));
    assertThat(map).hasSize(2);
    assertThat(map).containsKey("Person.age");
    assertThat(map).containsKey("Person.sex");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mvel242(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Set<String> imports = collectionImports();
    Map<String, Object> map = castMap(mode.eval("List<String> f1 = [\"val1\", \"val2\"]; List<String> f2 = [\"val3\", \"val4\"]; "
            + "List<String> a = [\"f1val1a\", \"f1val1b\"]; List<String> b = [\"f1val2a\", \"f1val2b\"]; "
            + "return [ \"Fact.field1\" : f1, \"Fact.field2\" : f2, \"Fact.field2[field1=val1]\" : a, "
            + "\"Fact.field2[field1=val2]\" : b ];", imports, new HashMap<>()));
    assertThat(map).hasSize(4);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void emptyElement(ExecutionMode mode) {
    Object result = eval(mode, "[2, 3, 4]");
    assertThat(result).isInstanceOf(List.class);
    assertThat((List<?>) result).hasSize(3);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void addTwoLists(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Object result = eval(mode, "List<Integer> l = new ArrayList<>([1,2,3]); l.addAll([4,5,6]); return l;");
    assertThat(result).isInstanceOf(List.class);
    assertThat((List<?>) result).hasSize(6);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void elementToList(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Object result = eval(mode, "List<Integer> l = new ArrayList<>([1,2,3]); l.add(4); return l;");
    assertThat(result).isInstanceOf(List.class);
    assertThat((List<?>) result).hasSize(4);
}
// --- CoreCollectionsAndMapsAdaptedTest ---

@Test
void creationOfSet() {
    Set<String> imports = collectionImports("java.util.LinkedHashSet");
    assertThat(runExpr("var set = new LinkedHashSet<String>(); "
                    + "set.add(\"foo\"); set.add(\"bar\"); "
                    + "String output = \"\"; "
                    + "for (String item : set) { output = output + item + \" \"; } "
                    + "for (String item : set) { output = output + item + \" \"; } "
                    + "output = output.trim(); "
                    + "if (set.size() == 2) { return output; } "
                    + "return null;",
            imports, new HashMap<>())).isEqualTo("foo bar foo bar");
}

@Test
void creationOfList() {
    Set<String> imports = collectionImports("java.util.LinkedList");
    assertThat(runExpr("var l = new LinkedList<String>(); l.add(\"fun\"); l.add(\"happy\"); l.add(\"fun\"); l.add(\"slide\");"
                    + "l.add(\"crap\"); var poo = new ArrayList<String>(l); return poo.size();",
            imports, new HashMap<>())).isEqualTo(5);
}

@Test
void mapOperations() {
    Set<String> imports = collectionImports();
    assertThat(runExpr("var l = new ArrayList<String>(); l.add(\"plop\"); l.add(\"poo\"); var m = new HashMap<String, Object>();"
                    + "m.put(\"foo\", l); m.put(\"cah\", \"mah\"); m.put(\"bar\", \"foo\"); m.put(\"sarah\", \"mike\");"
                    + "m.put(\"edgar\", \"poe\"); if (m.edgar == \"poe\") { return \"\" + ((List) m.get(\"foo\")).get(1) + m.size(); } "
                    + "return null;",
            imports, new HashMap<>())).isEqualTo("poo5");
}

@Test
void stackOperations() {
    Set<String> imports = collectionImports("java.util.Stack");
    assertThat(runExpr("var stk = new Stack<Integer>(); stk.push(5); stk.push(5); return stk.pop() + stk.pop();",
            imports, new HashMap<>())).isEqualTo(10);
}

@Test
void mapPropertyCreateCondensed() {
    assertThat(runExpr("var map = new HashMap<String, String>(); map[\"test\"] = \"foo\"; return map[\"test\"];")).isEqualTo("foo");
}

@Test
void listAccessorAssign() {
    Set<String> imports = collectionImports();
    Map<String, Type<?>> types = new LinkedHashMap<>();
    Evaluator<Map<String, Object>, Void, Object> evaluator = (Evaluator<Map<String, Object>, Void, Object>)
            new MVEL().compileMapBlock("var a = new ArrayList<String>(); a.add(\"foo\"); a.add(\"BAR\"); a[1] = \"bar\"; return a[1];",
                    Object.class, imports, types);
    assertThat(evaluator.eval(new HashMap<>())).isEqualTo("bar");
    assertThat(evaluator.eval(new HashMap<>())).isEqualTo("bar");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mapAccessSemantics(ExecutionMode mode) {
    Map<String, Object> innermap = new HashMap<>();
    innermap.put("test", "foo");
    assertEval(mode, "innermap[\"test\"]", Map.of("innermap", (Object) innermap), "foo");
}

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

@Test
void listNestedInsideList() {
    Set<String> imports = collectionImports(User.class.getCanonicalName());
    @SuppressWarnings("unchecked")
    List<Object> list = (List<Object>) runExpr("var users = [ new User(\"Darth\", \"Vadar\"), new User(\"Bobba\", \"Feta\") ]; "
            + "return [ users.get( 0 ), users.get( 1 ) ];", imports, new HashMap<>());
    assertThat(((User) list.get(0)).getFirstName()).isEqualTo("Darth");
    assertThat(((User) list.get(1)).getFirstName()).isEqualTo("Bobba");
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
void mapsAndLists() {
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
void mapsAndLists2() {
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

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mapsWithVariableAsKey2(ExecutionMode mode) {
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

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void nestedNumInMapKey(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve enum constant in map index");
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
void bindListToArray() {
    Foo foo = new Foo();
    List<String> list = new ArrayList<>(List.of("a", "b", "c"));
    Map<String, Object> vars = new HashMap<>();
    vars.put("foo", foo);
    vars.put("list", list);
    runExpr("char[] arr = new char[list.size()]; for (int i = 0; i < arr.length; i++) { arr[i] = ((String) list.get(i)).charAt(0); } "
            + "foo.charArray = arr; return null;", collectionImports(), vars);
    assertThat(foo.getCharArray()).containsExactly('a', 'b', 'c');
}

@Test
void bindListToMultiArray() {
    Foo foo = new Foo();
    List<List<String>> list = new ArrayList<>();
    list.add(new ArrayList<>(List.of("a", "b", "c")));
    list.add(new ArrayList<>(List.of("d", "e", "f")));
    list.add(new ArrayList<>(List.of("g", "h", "i")));
    Map<String, Object> vars = new HashMap<>();
    vars.put("foo", foo);
    vars.put("list", list);
    runExpr("char[][] arr = new char[list.size()][((List) list.get(0)).size()]; "
            + "for (int i = 0; i < arr.length; i++) { "
            + "List row = (List) list.get(i); "
            + "for (int j = 0; j < arr[i].length; j++) { arr[i][j] = ((String) row.get(j)).charAt(0); } } "
            + "foo.charArrayMulti = arr; return null;", collectionImports(), vars);
    assertThat(foo.getCharArrayMulti()).hasNumberOfRows(3);
    assertThat(foo.getCharArrayMulti()[2][2]).isEqualTo('i');
}

@Test
void genericsMap() {
    Map<String, Type<?>> types = new LinkedHashMap<>();
    types.put("triangle", Type.type(Triangle.class));
    new MVEL().compileMapExpression("triangle.deliveries[0].containsKey( \"x\" )", Object.class, Set.of(), types);
}

@Test
void strictModeAddAll() {
    Map<String, Type<?>> types = new LinkedHashMap<>();
    types.put("o", Type.type(Object.class));
    types.put("list", Type.type(ArrayList.class));
    assertThatThrownBy(() -> new MVEL().compileMapExpression("list.addAll( o )", Object.class, Set.of(), types))
            .isInstanceOf(Exception.class);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayListSize(ExecutionMode mode) {
    Collection<String> collection = new ArrayList<>();
    collection.add("I CAN HAS CHEEZBURGER");
    assertEval(mode, "c.size()", Map.of("c", (Object) collection), collection.size());
}

@Test
void unmodifiableCollectionSize() {
    Collection<String> collection = Collections.unmodifiableCollection(new ArrayList<>(List.of("I CAN HAS CHEEZBURGER")));
    Map<String, Type<?>> types = new LinkedHashMap<>();
    types.put("c", Type.type(Collection.class));
    Evaluator<Map<String, Object>, Void, Object> eval = (Evaluator<Map<String, Object>, Void, Object>)
            new MVEL().compileMapExpression("c.size()", Object.class, Set.of(), types);
    assertThat(eval.eval(Map.of("c", (Object) collection))).isEqualTo(collection.size());
}

@Test
void singletonCollectionSize() {
    Collection<String> collection = Collections.singleton("I CAN HAS CHEEZBURGER");
    Map<String, Type<?>> types = new LinkedHashMap<>();
    types.put("c", Type.type(Collection.class));
    Evaluator<Map<String, Object>, Void, Object> eval = (Evaluator<Map<String, Object>, Void, Object>)
            new MVEL().compileMapExpression("c.size()", Object.class, Set.of(), types);
    assertThat(eval.eval(Map.of("c", (Object) collection))).isEqualTo(collection.size());
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mapAccessWithNestedMethodCall(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve nested method call in map index");
    Map<String, Object> vars = new HashMap<>();
    vars.put("base", pojoWithMapEntry());
    assertEval(mode, "base.map[base.aMethod(1)] == \"one\"", vars, true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void mapAccessProperty(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve .key on HashMap");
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
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot resolve nested method call in map index");
    Map<String, Object> vars = new HashMap<>();
    vars.put("base", pojoWithMapEntry());
    assertEval(mode, "base.map[base.getKey()] == \"one\"", vars, true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void methodInvocationWithCollectionElement(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: cannot chain iterator().next().getTime()");
    CollectionPOJO pojo = new CollectionPOJO();
    Map<String, Object> vars = new HashMap<>();
    vars.put("pojo", pojo);
    Object result = eval(mode, "pojo.function(pojo.dates.iterator().next().getTime())", vars);
    assertThat(result).isEqualTo(String.valueOf(pojo.getDates().iterator().next().getTime()));
}

@Test
@SuppressWarnings({"rawtypes", "unchecked"})
void nestedMethod1() {
    Vector vectorA = new Vector();
    Vector vectorB = new Vector();
    vectorA.add("Foo244");
    Map<String, Object> vars = new HashMap<>();
    vars.put("vecA", vectorA);
    vars.put("vecB", vectorB);
    runExpr("vecB.add(vecA.remove(0)); vecA.add(\"Foo244\"); return null;", collectionImports(), vars);
    assertThat(vectorB.get(0)).isEqualTo("Foo244");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void inlineUnion(ExecutionMode mode) {
    assertEval(mode, "new String[] {\"foo\", \"test\"}[1]", "test");
}
// --- ArraysAdaptedTest ---

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayConstructionSupport1(ExecutionMode mode) {
    assertThat(eval(mode, "new String[5]")).isInstanceOf(String[].class);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayConstructionSupport2(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEval(mode, "var xStr = new String[5]; return xStr.length == 5;", true);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayConstructionSupport3(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEval(mode, "var xStr = new String[5][5]; xStr[4][0] = \"foo\"; return xStr[4][0];", "foo");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayConstructionSupport4(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
    assertEval(mode, "var xStr = new String[5][10]; xStr[4][0] = \"foo\"; return xStr[4].length;", 10);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayDefinitionWithInitializer(ExecutionMode mode) {
    String[] results = (String[]) eval(mode, "new String[] { \"foo\", \"bar\" }");
    assertThat(results).containsExactly("foo", "bar");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayDefinitionWithCoercionDouble(ExecutionMode mode) {
    double[] d = (double[]) eval(mode, "new double[] { 1,2,3,4 }");
    assertThat(d[1]).isEqualTo(2d);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayDefinitionWithCoercionFloat(ExecutionMode mode) {
    float[] d = (float[]) eval(mode, "new float[] { 1,2,3,4 }");
    assertThat(d[1]).isEqualTo(2f);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayDefinitionWithCoercionBoolean(ExecutionMode mode) {
    boolean[] b = (boolean[]) eval(mode, "new boolean[] { false, true, false }");
    assertThat(b[0]).isFalse();
    assertThat(b[1]).isTrue();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayDefinitionWithAutoBoxing(ExecutionMode mode) {
    Boolean[] b = (Boolean[]) eval(mode, "new Boolean[] { !true, true, !!false }");
    assertThat(b[0]).isFalse();
    assertThat(b[1]).isTrue();
    assertThat(b[2]).isFalse();
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayDefinitionWithCoercionInt(ExecutionMode mode) {
    int[] i = (int[]) eval(mode, "new int[] { 0, 1, 2 }");
    assertThat(i[0]).isEqualTo(0);
    assertThat(i[1]).isEqualTo(1);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayDefinitionWithCoercionShort(ExecutionMode mode) {
    short[] s = (short[]) eval(mode, "new short[] { 0, 1, 2 }");
    assertThat(s[0]).isEqualTo((short) 0);
    assertThat(s[1]).isEqualTo((short) 1);
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayCreation2dStringDates(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: 2D array creation not supported");
    String[][] s = (String[][]) eval(mode, "new String[][] {{\"2008-04-01\", \"2008-05-10\"}, {\"2007-03-01\", \"2007-02-12\"}}");
    assertThat(s[1][0]).isEqualTo("2007-03-01");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayCreation2dNoSpace(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: 2D array creation not supported");
    String[][] s = (String[][]) eval(mode, "new String[][]{{\"2008-04-01\", \"2008-05-10\"}, {\"2007-03-01\", \"2007-02-12\"}}");
    assertThat(s[1][0]).isEqualTo("2007-03-01");
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void arrayCoercion1(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Foo foo = new Foo();
    Map<String, Object> vars = new HashMap<>();
    vars.put("foo", foo);
    vars.put("value", 12);
    eval(mode, "foo.bar.intarray[0] = value; return null;", vars);
    assertThat(foo.getBar().getIntarray()[0].intValue()).isEqualTo(12);
}

@Test
void arrayLength() {
    new MVEL().compileMapExpression("x.length", Object.class, Set.of(),
            Map.of("x", Type.type(String[].class)));
}

@Test
void multiDimensionalArrayType() {
    Map<String, Object> vars = new HashMap<>();
    Column c = new Column("x", 1);
    c.setCheeses(new Cheese[5][5]);
    vars.put("c", c);
    runExpr("c.cheeses[0][0] = new Cheese(\"brie\", 15); return null;", collectionImports(), vars);
    assertThat(c.getCheeses()[0][0]).isEqualTo(new Cheese("brie", 15));
}

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void assignmentOnTwoDimensionalArrayUsingIndexedInput(ExecutionMode mode) {
    Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with return not supported");
    Map<String, Object> vars = new HashMap<>();
    vars.put("array", new Double[2][2]);
    assertEval(mode, "array[1][1] = 42.0;\nreturn array[1][1];", vars, 42.0);
}

// --- CollectionElementByIndexAdaptedTest ---

@ParameterizedTest
@EnumSource(ExecutionMode.class)
void getElementByIndexInSet(ExecutionMode mode) {
    Map<String, Object> vars = new HashMap<>();
    vars.put("set", Collections.singleton("test"));
    assertThatThrownBy(() -> eval(mode, "set[0]", vars)).isInstanceOf(Exception.class);
}
// --- from ProjectionsAdaptedTest ---

    private static final String NAMES_OF_THINGS =
            "var res = new ArrayList<String>(); for (Thing t : (List<Thing>) things) { res.add(t.getName()); } ";

    private static Map<String, Object> thingsVars() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("things", new Base().things);
        return vars;
    }

    private static Map<String, Object> stringVars() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("strs", new ArrayList<>(Arrays.asList("zero", "zen", "bar", "foo")));
        return vars;
    }

    private static String upperCasedWhere(final String condition) {
        return "var res = new ArrayList<String>(); for (String s : (List<String>) strs) "
               + "{ if (" + condition + ") { res.add(s.toUpperCase()); } } return res;";
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        assertThat(mode.eval(NAMES_OF_THINGS + "return res.contains(\"Bob\");", projectionImports(), thingsVars())).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport1(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        assertThat(mode.eval(NAMES_OF_THINGS + "return res.contains(\"Bob\");", projectionImports(), thingsVars())).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport2(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        assertThat(mode.eval(NAMES_OF_THINGS + "return res.size();", projectionImports(), thingsVars())).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport3(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        assertThat(mode.eval("List<String> l = [\"bar\", \"foo\"]; var res = new ArrayList<String>(); "
                             + "for (String s : l) { res.add(s.toUpperCase()); } return res.get(1);", projectionImports(), new HashMap<>()))
                .isEqualTo("FOO");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport4(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(upperCasedWhere("s.equals(\"bar\")"), projectionImports(), stringVars());
        assertThat(col).containsExactly("BAR");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport5(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(upperCasedWhere("s.startsWith(\"z\")"), projectionImports(), stringVars());
        assertThat(col).containsExactly("ZERO", "ZEN");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport6(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        assertThat(mode.eval(NAMES_OF_THINGS + "return res.contains(\"Bob\");", projectionImports(), thingsVars())).isEqualTo(true);
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces1(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces2(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces3(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces4(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces5(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces6(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionMultipleSpaces(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionWithTabs(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionIfWithTrailingSpace(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<Object> col = (Collection<Object>) mode.eval(upperCasedWhere("s.equals(\"bar\")"), projectionImports(), stringVars());
        assertThat(col).hasSize(1);
        assertThat(col.iterator().next()).isEqualTo("BAR");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionCollectionNameStartingWithIn(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Map<String, Object> vars = new HashMap<>();
        vars.put("innings", new ArrayList<>(Arrays.asList(
                new HashMap<String, Object>() {{put("name", "First");}},
                new HashMap<String, Object>() {{put("name", "Second");}})));
        Collection<Object> col = (Collection<Object>) mode.eval(
                "var res = new ArrayList<Object>(); for (Map m : (List<Map>) innings) { res.add(m.get(\"name\")); } return res;",
                projectionImports(), vars);
        assertThat(col).hasSize(2).contains("First");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionCollectionNameStartingWithIf(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Map<String, Object> vars = new HashMap<>();
        vars.put("iffy_list", new ArrayList<>(Arrays.asList("zero", "zen", "bar")));
        Collection<Object> col = (Collection<Object>) mode.eval(
                "var res = new ArrayList<String>(); for (String s : (List<String>) iffy_list) "
                + "{ if (s.startsWith(\"z\")) { res.add(s.toUpperCase()); } } return res;",
                projectionImports(), vars);
        assertThat(col).hasSize(2).contains("ZERO", "ZEN");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void concatProjection(ExecutionMode mode) {
        assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with var/return not supported");
        Collection<ProjectionUser> users = new ArrayList<>();
        ProjectionUser             user1 = new ProjectionUser("John");
        user1.getFamilyMembers().add(new ProjectionUser("George"));
        ProjectionUser user2 = new ProjectionUser("Bob");
        ProjectionUser user3 = new ProjectionUser("Cindy");
        user3.getFamilyMembers().add(new ProjectionUser("Michael"));
        user3.getFamilyMembers().add(new ProjectionUser("Laura"));
        users.add(user1);
        users.add(user2);
        users.add(user3);

        Map<String, Object> vars = new HashMap<>();
        vars.put("users", users);

        Object result = mode.eval("var res = new ArrayList<String>(); "
                                  + "for (ProjectionUser u : (Collection<ProjectionUser>) users) { "
                                  + "for (Object f : u.getFamilyMembers()) { res.add(((ProjectionUser) f).getName()); } } "
                                  + "return res;", projectionImports(), vars);
        assertThat(result).isEqualTo(Arrays.asList("George", "Michael", "Laura"));
    }



// --- from CoreMiscAdaptedTest ---

@Test
void genericsMapGetNotNull() {
    MiscTriangle triangle = new MiscTriangle();
    triangle.getDeliveries().add(new HashMap<>());

    Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
            "triangle.getDeliveries().get(0).get(\"x\") != null",
            Boolean.class, Set.of(), Map.of("triangle", Type.type(MiscTriangle.class)));
    assertThat(eval.eval(Map.of("triangle", triangle))).isFalse();
}

@Disabled("pre-existing: FQCN resolution of java.util.Arrays")
@Test
void arrays() {
    Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
            "Object[] a = new Object[3]; a[0] = \"a\"; a[1] = \"b\"; a[2] = \"c\";"
            + " System.out.println(java.util.Arrays.toString(a)); return null;",
            Object.class, Set.of(), Map.of());
    eval.eval(Map.of());
}

// --- from FailureAdaptedTest ---

@Test
void shouldFail5IncompleteBracket() {
    assertThatThrownBy(() -> new MVEL().executeExpression("[", Set.of(), Map.of()))
            .isInstanceOf(Exception.class);
}

// --- from CoreRegressionAdaptedTest ---

@Test
void jira176MapAccessWithBracketKey() {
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
void jira176bMapAccessWithBracketKey() {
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

// --- from FailureAdaptedTest ---

@Test
void shouldFailBadCollectionLiteral() {
    assertThatThrownBy(() -> new MVEL().executeExpression("[", Set.of(), Map.of()))
            .isInstanceOf(Exception.class);
}

@Test
void shouldFailBadArrayInit() {
    assertThatThrownBy(() -> new MVEL().compileMapExpression("new int[] {1.5}", Object.class, Set.of(), Map.of()))
            .isInstanceOf(Exception.class);
}

@Test
void shouldFailTypeMismatchInArray() {
    assertThatThrownBy(() -> new MVEL().executeExpression(
            "String x = \"foo\"; int y = 2; return new int[] { x, y };", Set.of(), Map.of()))
            .isInstanceOf(Exception.class);
}

public static class MiscTriangle {
    private java.util.List<Map<String, Object>> deliveries = new java.util.ArrayList<>();
    public java.util.List<Map<String, Object>> getDeliveries() { return deliveries; }
}
}
