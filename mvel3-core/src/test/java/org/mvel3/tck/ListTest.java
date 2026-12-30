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
import org.mvel3.test.res.ArgCollector;
import org.mvel3.test.res.Thing;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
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

public class ListTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    // --- List literals ---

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
        assertEval(mode, "[\"eggs\", \"milk\", \"bread\"]", List.of("eggs", "milk", "bread"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedTypeListLiteral(ExecutionMode mode) {
        assertEval(mode, "[1, \"kg\", 3.0]", List.of(1, "kg", 3.0));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedListLiteral(ExecutionMode mode) {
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
        assertEval(mode, "[width, height]", Map.of("width", 10, "height", 20), List.of(10, 20));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleElementListLiteral(ExecutionMode mode) {
        assertEval(mode, "[42]", List.of(42));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralReturnsMutableList(ExecutionMode mode) {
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

    // --- List access (index) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listIndexAccess(ExecutionMode mode) {
        assertThat(eval(mode, "list[0]",
                new HashMap<>(Map.of("list", List.of("eggs", "milk", "bread")))))
                .isEqualTo("eggs");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listIndexAccessLastElement(ExecutionMode mode) {
        assertThat(eval(mode, "list[2]",
                new HashMap<>(Map.of("list", List.of("eggs", "milk", "bread")))))
                .isEqualTo("bread");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringCharAccess(ExecutionMode mode) {
        assertThat(eval(mode, "greeting[0]",
                new HashMap<>(Map.of("greeting", "hello"))))
                .isEqualTo('h');
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedIndexAccess(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("matrix", List.of(List.of(1, 2), List.of(3, 4)));
        assertThat(eval(mode, "matrix[1][0]", vars))
                .isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void indexAccessInLoop(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of(10, 20, 30));
        vars.put("sum", 0);
        eval(mode,
                "{ for (int i = 0; i < 3; i++) { sum += list[i]; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(60);
    }

    @Test
    void listGenericTypePreservation() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        Object result = executeExpression("base.list.get(0)", vars);
        assertThat(result).isInstanceOf(String.class);
        assertThat(result).isEqualTo("Happy");
    }

    // --- Inline list creation ---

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
    void emptyListCreation(ExecutionMode mode) {
        assertThat(eval(mode, "[]")).isInstanceOf(List.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void simpleListCreation(ExecutionMode mode) {
        assertThat((List<?>) eval(mode, "[\"north\", \"south\", \"east\", \"west\"]")).hasSize(4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void inlineListSensitivenessToSpaces(ExecutionMode mode) {
        List<?> result = (List<?>) eval(mode, "([\"red\",\"green\", \"blue\"])");
        assertThat(result).isNotNull();
        assertThat(result.get(0)).isEqualTo("red");
        assertThat(result.get(1)).isEqualTo("green");
        assertThat(result.get(2)).isEqualTo("blue");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyElement(ExecutionMode mode) {
        Object result = eval(mode, "[2, 3, 4]");
        assertThat(result).isInstanceOf(List.class);
        assertThat((List<?>) result).hasSize(3);
    }

    // --- List modification ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void addTwoLists(ExecutionMode mode) {
        Object result = eval(mode, "List<Integer> l = new ArrayList<>([1,2,3]); l.addAll([4,5,6]); return l;");
        assertThat(result).isInstanceOf(List.class);
        assertThat((List<?>) result).hasSize(6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void elementToList(ExecutionMode mode) {
        Object result = eval(mode, "List<Integer> l = new ArrayList<>([1,2,3]); l.add(4); return l;");
        assertThat(result).isInstanceOf(List.class);
        assertThat((List<?>) result).hasSize(4);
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
    void listFilterWithForLoop(ExecutionMode mode) {
        // Regression: MVEL-179
        assertEval(mode, "List<Integer> src = [2,4,8,16,32]; var res = new ArrayList<Integer>(); "
                + "for (int i : src) { if (i < 10) { res.add(i); } } return !res.isEmpty();", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listContainsNegation(ExecutionMode mode) {
        assertEval(mode, "List<String> l = [\"X\", \"Y\"]; return !(l.contains(\"Y\"));", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void toList(ExecutionMode mode) {
        Set<String> imports = collectionImports(ArgCollector.class.getCanonicalName());
        Map<String, Object> vars = new HashMap<>();
        vars.put("misc", new ArgCollector());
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

    // --- Set literals ---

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

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void setLiteralE2E(ExecutionMode mode) {
        assertEval(mode, "Set<String> x = [\"a\", \"b\"]; return x;", new LinkedHashSet<>(Arrays.asList("a", "b")));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void getElementByIndexInSet(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("set", Collections.singleton("test"));
        assertThatThrownBy(() -> eval(mode, "set[0]", vars)).isInstanceOf(Exception.class);
    }

    // --- Collection operations ---

    @Test
    void creationOfList() {
        Set<String> imports = collectionImports("java.util.LinkedList");
        assertThat(runExpr("var l = new LinkedList<String>(); l.add(\"fun\"); l.add(\"happy\"); l.add(\"fun\"); l.add(\"slide\");"
                        + "l.add(\"crap\"); var poo = new ArrayList<String>(l); return poo.size();",
                imports, new HashMap<>())).isEqualTo(5);
    }

    @Test
    void stackOperations() {
        Set<String> imports = collectionImports("java.util.Stack");
        assertThat(runExpr("var stk = new Stack<Integer>(); stk.push(5); stk.push(5); return stk.pop() + stk.pop();",
                imports, new HashMap<>())).isEqualTo(10);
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

    @Test
    void strictModeAddAll() {
        Map<String, Type<?>> types = new LinkedHashMap<>();
        types.put("o", Type.type(Object.class));
        types.put("list", Type.type(ArrayList.class));
        assertThatThrownBy(() -> new MVEL().compileMapExpression("list.addAll( o )", Object.class, Set.of(), types))
                .isInstanceOf(Exception.class);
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
    @SuppressWarnings({"rawtypes", "unchecked"})
    void vectorAddRemove() {
        Vector vectorA = new Vector();
        Vector vectorB = new Vector();
        vectorA.add("Foo244");
        Map<String, Object> vars = new HashMap<>();
        vars.put("vecA", vectorA);
        vars.put("vecB", vectorB);
        runExpr("vecB.add(vecA.remove(0)); vecA.add(\"Foo244\"); return null;", collectionImports(), vars);
        assertThat(vectorB.get(0)).isEqualTo("Foo244");
    }

    // --- Projections ---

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
        assertThat(mode.eval(NAMES_OF_THINGS + "return res.contains(\"Bob\");", projectionImports(), thingsVars())).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport1(ExecutionMode mode) {
        assertThat(mode.eval(NAMES_OF_THINGS + "return res.contains(\"Bob\");", projectionImports(), thingsVars())).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport2(ExecutionMode mode) {
        assertThat(mode.eval(NAMES_OF_THINGS + "return res.size();", projectionImports(), thingsVars())).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport3(ExecutionMode mode) {
        assertThat(mode.eval("List<String> l = [\"bar\", \"foo\"]; var res = new ArrayList<String>(); "
                             + "for (String s : l) { res.add(s.toUpperCase()); } return res.get(1);", projectionImports(), new HashMap<>()))
                .isEqualTo("FOO");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport4(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(upperCasedWhere("s.equals(\"bar\")"), projectionImports(), stringVars());
        assertThat(col).containsExactly("BAR");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport5(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(upperCasedWhere("s.startsWith(\"z\")"), projectionImports(), stringVars());
        assertThat(col).containsExactly("ZERO", "ZEN");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionSupport6(ExecutionMode mode) {
        assertThat(mode.eval(NAMES_OF_THINGS + "return res.contains(\"Bob\");", projectionImports(), thingsVars())).isEqualTo(true);
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces1(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces2(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces3(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces4(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces5(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionStandaloneWithSpaces6(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionMultipleSpaces(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionWithTabs(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(NAMES_OF_THINGS + "return res;", projectionImports(), thingsVars());
        assertThat(col).hasSize(3).contains("Bob");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionIfWithTrailingSpace(ExecutionMode mode) {
        Collection<Object> col = (Collection<Object>) mode.eval(upperCasedWhere("s.equals(\"bar\")"), projectionImports(), stringVars());
        assertThat(col).hasSize(1);
        assertThat(col.iterator().next()).isEqualTo("BAR");
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void projectionCollectionNameStartingWithIn(ExecutionMode mode) {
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
        Collection<ProjectionUser> users = new ArrayList<>();
        ProjectionUser user1 = new ProjectionUser("John");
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

    // --- Error cases ---

    @Test
    void incompleteBracketThrows() {
        assertThatThrownBy(() -> new MVEL().executeExpression("[", Set.of(), Map.of()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void incompleteBracketThrowsAlternate() {
        assertThatThrownBy(() -> new MVEL().executeExpression("[", Set.of(), Map.of()))
                .isInstanceOf(Exception.class);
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

    public static final class ProjectionUser {
        private String name;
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

    private static Set<String> projectionImports(String... extra) {
        Set<String> imports = collectionImports();
        imports.add("java.util.Collection");
        imports.add(Thing.class.getCanonicalName());
        imports.add(ProjectionUser.class.getCanonicalName());
        for (String e : extra) { imports.add(e); }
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
}
