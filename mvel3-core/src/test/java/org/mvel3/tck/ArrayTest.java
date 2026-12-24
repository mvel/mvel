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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mvel3.test.KnownIssues.assumeCompiledLambdasWork;

public class ArrayTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    // --- Array creation ---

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
    void arrayCreationWithLength(ExecutionMode mode) {
        Set<String> imports = collectionImports();
        assertThat(mode.eval("Array.getLength(new String[] {\"foo\", \"bar\"})", imports, new HashMap<>())).isEqualTo(2);
    }

    // --- Sized array creation ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newStringArraySized(ExecutionMode mode) {
        assertThat(eval(mode, "new String[5]")).isInstanceOf(String[].class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newStringArrayVerifyLength(ExecutionMode mode) {
        assertEval(mode, "var xStr = new String[5]; return xStr.length == 5;", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void sizeOnInlineArray(ExecutionMode mode) {
        assertEval(mode, "new int[] {1,2,3}.length", 3);
    }

    @Test
    void arrayLength() {
        new MVEL().compileMapExpression("x.length", Object.class, Set.of(),
                Map.of("x", Type.type(String[].class)));
    }

    // --- Array access (index) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayElementAccessAfterCreation(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("arr", new int[]{10, 20, 30});
        assertThat(eval(mode, "arr[1]", vars)).isEqualTo(20);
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
    void arrayAccessorAssign(ExecutionMode mode) {
        assertEval(mode, "var a = new String[] {\"f00\", \"bar\"}; a[0] = \"foo\"; return a[0];", "foo");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void inlineArrayIndexAccess(ExecutionMode mode) {
        assertEval(mode, "new String[] {\"foo\", \"test\"}[1]", "test");
    }

    // --- Array initialization ---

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

    // --- Array coercion ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayCoercion(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        assertEval(mode, "return base.funMethod(new String[] {\"gonk\", \"foo\"});", vars, "gonk");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayCoercion2(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        assertEval(mode, "return base.sum(new int[] {2,2,2,2,2});", vars, 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayElementAssignWithCoercion(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);
        vars.put("value", 12);
        eval(mode, "foo.bar.intarray[0] = value; return null;", vars);
        assertThat(foo.getBar().getIntarray()[0].intValue()).isEqualTo(12);
    }

    // --- Multi-dimensional arrays ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayCreation2d(ExecutionMode mode) {
        assertEval(mode, "var arrayTest = new int[][] {{1, 2, 3}, {2, 1, 0}}; return arrayTest[1][2];", 0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringArray2dAssignAndAccess(ExecutionMode mode) {
        assertEval(mode, "var xStr = new String[5][5]; xStr[4][0] = \"foo\"; return xStr[4][0];", "foo");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringArray2dInnerLength(ExecutionMode mode) {
        assertEval(mode, "var xStr = new String[5][10]; xStr[4][0] = \"foo\"; return xStr[4].length;", 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayCreation2dStringDates(ExecutionMode mode) {
        String[][] s = (String[][]) eval(mode, "new String[][] {{\"2008-04-01\", \"2008-05-10\"}, {\"2007-03-01\", \"2007-02-12\"}}");
        assertThat(s[1][0]).isEqualTo("2007-03-01");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void arrayCreation2dNoSpace(ExecutionMode mode) {
        String[][] s = (String[][]) eval(mode, "new String[][]{{\"2008-04-01\", \"2008-05-10\"}, {\"2007-03-01\", \"2007-02-12\"}}");
        assertThat(s[1][0]).isEqualTo("2007-03-01");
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
        Map<String, Object> vars = new HashMap<>();
        vars.put("array", new Double[2][2]);
        assertEval(mode, "array[1][1] = 42.0;\nreturn array[1][1];", vars, 42.0);
    }

    // --- Array forEach ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void inlineArrayForEach(ExecutionMode mode) {
        assertEval(mode, "var counterX = 0; for (var item : new int[] {1,2,3,4,5,6,7,8,9,10}) { counterX++; } "
                + "return counterX + 1;", 11);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void inlineArrayForEach2(ExecutionMode mode) {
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

    // --- Array binding ---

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
    void objectArrayAssignAndPrint() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapBlock(
                "Object[] a = new Object[3]; a[0] = \"a\"; a[1] = \"b\"; a[2] = \"c\";"
                + " System.out.println(java.util.Arrays.toString(a)); return null;",
                Object.class, Set.of(), Map.of());
        eval.eval(Map.of());
    }

    // --- MVEL array types [T] ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mvelArrayTypePrimitiveE2E(ExecutionMode mode) {
        assertEval(mode, "[int] x = [1, 2, 3]; return x;", new int[]{1, 2, 3});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mvelArrayTypeStringE2E(ExecutionMode mode) {
        assertEval(mode, "[String] x = [\"a\", \"b\"]; return x;", new String[]{"a", "b"});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void javaArrayTypeLiteralE2E(ExecutionMode mode) {
        assertEval(mode, "String[] x = [\"hello\", \"world\"]; return x;", new String[]{"hello", "world"});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void varArrayInferIntE2E(ExecutionMode mode) {
        assertEval(mode, "var[] x = [1, 2, 3]; return x;", new int[]{1, 2, 3});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mvelArrayType2DPrimitiveE2E(ExecutionMode mode) {
        assertEval(mode, "[[int]] x = [[1, 2], [3, 4]]; return x;",
                   new int[][]{{1, 2}, {3, 4}});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mvelArrayType2DStringE2E(ExecutionMode mode) {
        assertEval(mode, "[[String]] x = [[\"a\", \"b\"], [\"c\"]]; return x;",
                   new String[][]{{"a", "b"}, {"c"}});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void javaArrayType2DPrimitiveE2E(ExecutionMode mode) {
        assertEval(mode, "int[][] x = [[1, 2], [3, 4]]; return x;",
                   new int[][]{{1, 2}, {3, 4}});
    }

    // --- Array collection methods (filter, map, sort, sum, etc.) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArrayFilterE2E(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        assertEval(mode, "int[] a = [1, 2, 3, 4, 5]; return a.filter(x -> x > 3);", new int[]{4, 5});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArrayMapE2E(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        assertEval(mode, "int[] a = [1, 2, 3]; return a.map(x -> x * 10);", new int[]{10, 20, 30});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArraySortedE2E(ExecutionMode mode) {
        assertEval(mode, "int[] a = [3, 1, 4, 1, 5]; return a.sorted();", new int[]{1, 1, 3, 4, 5});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArraySumE2E(ExecutionMode mode) {
        assertEval(mode, "int[] a = [1, 2, 3, 4, 5]; return a.sum();", 15);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArrayFilterMapChainE2E(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        assertEval(mode, "int[] a = [1, 2, 3, 4, 5]; return a.filter(x -> x > 2).map(x -> x * 10);", new int[]{30, 40, 50});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArrayCountE2E(ExecutionMode mode) {
        assertEval(mode, "int[] a = [1, 2, 3]; return a.count();", 3L);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArrayMinE2E(ExecutionMode mode) {
        assertEval(mode, "int[] a = [3, 1, 4]; return a.min();", 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArrayMaxE2E(ExecutionMode mode) {
        assertEval(mode, "int[] a = [3, 1, 4]; return a.max();", 4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArrayAnyMatchE2E(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        assertEval(mode, "int[] a = [1, 2, 3]; return a.anyMatch(x -> x > 2);", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArrayAllMatchE2E(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        assertEval(mode, "int[] a = [2, 4, 6]; return a.allMatch(x -> x % 2 == 0);", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intArrayNoneMatchE2E(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        assertEval(mode, "int[] a = [1, 3, 5]; return a.noneMatch(x -> x % 2 == 0);", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringArrayFilterE2E(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        assertEval(mode, "String[] a = new String[] {\"Alice\", \"Bob\", \"Charlie\"}; return a.filter(x -> x.startsWith(\"A\"));", new String[]{"Alice"});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringArraySortedE2E(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        assertEval(mode, "String[] a = new String[] {\"Charlie\", \"Alice\", \"Bob\"}; return a.sorted();", new String[]{"Alice", "Bob", "Charlie"});
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringArrayFilterSortedChainE2E(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        assertEval(mode, "String[] a = new String[] {\"Charlie\", \"Alice\", \"Bob\", \"Anna\"}; return a.filter(x -> x.startsWith(\"A\")).sorted();", new String[]{"Alice", "Anna"});
    }

    // --- Error cases ---

    @Test
    void badArrayInitThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapExpression("new int[] {1.5}", Object.class, Set.of(), Map.of()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void typeMismatchInArrayThrows() {
        assertThatThrownBy(() -> new MVEL().executeExpression(
                "String x = \"foo\"; int y = 2; return new int[] { x, y };", Set.of(), Map.of()))
                .isInstanceOf(Exception.class);
    }

    // --- Inner classes ---

    public static final class Target {
        private int _attribute;
        public Target(int attribute_) { _attribute = attribute_; }
        public int getAttribute() { return _attribute; }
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

    private static Object runExpr(String expression, Set<String> imports, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, imports, vars);
    }
}
