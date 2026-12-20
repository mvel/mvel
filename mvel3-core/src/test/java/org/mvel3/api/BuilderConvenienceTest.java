package org.mvel3.api;

import org.junit.jupiter.api.Test;
import org.mvel3.MVEL;
import org.mvel3.Type;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BuilderConvenienceTest {

    // --- Type.of() tests ---

    @Test
    void typeOfSingleClass() {
        Type<List> t = Type.of(List.class, String.class);
        assertThat(t.getClazz()).isEqualTo(List.class);
        assertThat(t.getGenerics()).isEqualTo("<java.lang.String>");
    }

    @Test
    void typeOfTwoClasses() {
        Type<Map> t = Type.of(Map.class, String.class, Integer.class);
        assertThat(t.getClazz()).isEqualTo(Map.class);
        assertThat(t.getGenerics()).isEqualTo("<java.lang.String, java.lang.Integer>");
    }

    @Test
    void typeOfMixedClassAndString() {
        Type<Map> t = Type.of(Map.class, String.class, "List<Foo>");
        assertThat(t.getClazz()).isEqualTo(Map.class);
        assertThat(t.getGenerics()).isEqualTo("<java.lang.String, List<Foo>>");
    }

    @Test
    void typeOfNoParams() {
        Type<String> t = Type.of(String.class);
        assertThat(t.getClazz()).isEqualTo(String.class);
        assertThat(t.getGenerics()).isEmpty();
    }

    // --- .var() convenience tests ---

    @Test
    void varConvenienceOnWithBuilder() {
        var evaluator = MVEL.<Object>map()
                            .var("x", Integer.class)
                            .var("y", String.class)
                            .<Object>out(Object.class)
                            .expression("x")
                            .compile();
        Map<String, Object> vars = Map.of("x", 42, "y", "hello");
        assertThat(evaluator.eval(vars)).isEqualTo(42);
    }

    @Test
    void varConvenienceWithGenerics() {
        var evaluator = MVEL.<Object>map()
                .var("items", List.class, "<java.lang.String>")
                .<Object>out(Object.class)
                .expression("items.size()")
                .compile();
        Map<String, Object> vars = Map.of("items", List.of("a", "b", "c"));
        assertThat(evaluator.eval(vars)).isEqualTo(3);
    }

    // --- Default imports tests ---

    @Test
    void defaultImportsIncludeJavaUtil() {
        var evaluator = MVEL.<Object>map()
                .var("x", Integer.class)
                .<Object>out(Object.class)
                .expression("new ArrayList()")
                .compile();
        Object result = evaluator.eval(Map.of("x", 1));
        assertThat(result).isInstanceOf(java.util.ArrayList.class);
    }

    @Test
    void defaultImportsIncludeJavaLang() {
        var evaluator = MVEL.<Object>map()
                .var("x", String.class)
                .<Object>out(Object.class)
                .expression("Integer.valueOf(42)")
                .compile();
        Object result = evaluator.eval(Map.of("x", "hello"));
        assertThat(result).isEqualTo(42);
    }

    // --- Default ClassManager/ClassLoader tests ---

    @Test
    void compileWithoutExplicitClassManagerOrClassLoader() {
        var evaluator = MVEL.<Object>map()
                .var("x", Integer.class)
                .<Object>out(Object.class)
                .expression("x + 1")
                .compile();
        assertThat(evaluator.eval(Map.of("x", 5))).isEqualTo(6);
    }
}
