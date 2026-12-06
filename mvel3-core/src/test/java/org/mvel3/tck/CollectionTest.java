package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Bar;
import org.mvel3.Base;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CollectionTest implements DualModeTest {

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
}
