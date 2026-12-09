package org.mvel3;

import org.junit.jupiter.api.Test;
import org.mvel3.transpiler.context.Declaration;
import org.mvel3.units.Range;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RangeIntegrationTest {

    private static Set<String> defaultImports() {
        Set<String> imports = new HashSet<>();
        imports.add(List.class.getCanonicalName());
        imports.add(ArrayList.class.getCanonicalName());
        imports.add(Map.class.getCanonicalName());
        return imports;
    }

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Declaration<?>... declarations) {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(declarations).out(Type.OBJECT)
                    .expression(expression)
                    .imports(defaultImports())
                    .compile();
        return (T) evaluator.eval(Map.of());
    }

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Map<String, Object> vars, Declaration<?>... declarations) {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(declarations).out(Type.OBJECT)
                    .expression(expression)
                    .imports(defaultImports())
                    .compile();
        return (T) evaluator.eval(vars);
    }

    @Test
    void standaloneClosedRange() {
        Range<Integer> result = eval("1..10");
        assertThat(result.contains(1)).isTrue();
        assertThat(result.contains(10)).isTrue();
        assertThat(result.contains(5)).isTrue();
        assertThat(result.contains(0)).isFalse();
        assertThat(result.contains(11)).isFalse();
    }

    @Test
    void standaloneHalfOpenRange() {
        Range<Integer> result = eval("1..<10");
        assertThat(result.contains(1)).isTrue();
        assertThat(result.contains(9)).isTrue();
        assertThat(result.contains(10)).isFalse();
    }

    @Test
    void inOperatorWithRange() {
        Boolean result = eval("x in 1..10",
                Map.of("x", 5),
                Declaration.of("x", Integer.class));
        assertThat(result).isTrue();
    }

    @Test
    void notInRange() {
        Boolean result = eval("x in 1..10",
                Map.of("x", 15),
                Declaration.of("x", Integer.class));
        assertThat(result).isFalse();
    }

    @Test
    void listSliceInclusive() {
        List<String> result = eval("list[1..3]",
                Map.of("list", new ArrayList<>(List.of("a", "b", "c", "d", "e"))),
                Declaration.of("list", List.class));
        assertThat(result).containsExactly("b", "c", "d");
    }

    @Test
    void listSliceExclusive() {
        List<String> result = eval("list[1..<3]",
                Map.of("list", new ArrayList<>(List.of("a", "b", "c", "d", "e"))),
                Declaration.of("list", List.class));
        assertThat(result).containsExactly("b", "c");
    }

    @Test
    void stringSlice() {
        String result = eval("str[1..3]",
                Map.of("str", "hello"),
                Declaration.of("str", String.class));
        assertThat(result).isEqualTo("ell");
    }

    @Test
    void listSliceOmittedStart() {
        List<Integer> result = eval("list[..2]",
                Map.of("list", new ArrayList<>(List.of(10, 20, 30, 40, 50))),
                Declaration.of("list", List.class));
        assertThat(result).containsExactly(10, 20, 30);
    }

    @Test
    void listSliceOmittedEnd() {
        List<Integer> result = eval("list[2..]",
                Map.of("list", new ArrayList<>(List.of(10, 20, 30, 40, 50))),
                Declaration.of("list", List.class));
        assertThat(result).containsExactly(30, 40, 50);
    }

    @Test
    void listFullCopy() {
        List<Integer> original = new ArrayList<>(List.of(1, 2, 3));
        List<Integer> result = eval("list[..]",
                Map.of("list", original),
                Declaration.of("list", List.class));
        assertThat(result).containsExactly(1, 2, 3);
        assertThat(result).isNotSameAs(original);
    }

    @Test
    void fromEndSingleIndex() {
        Object result = eval("list[^1]",
                Map.of("list", new ArrayList<>(List.of("a", "b", "c"))),
                Declaration.of("list", List.class));
        assertThat(result).isEqualTo("c");
    }

    @Test
    void fromEndSlice() {
        List<String> result = eval("list[^2..]",
                Map.of("list", new ArrayList<>(List.of("a", "b", "c", "d"))),
                Declaration.of("list", List.class));
        assertThat(result).containsExactly("c", "d");
    }
}
