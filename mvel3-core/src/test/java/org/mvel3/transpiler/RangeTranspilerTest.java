package org.mvel3.transpiler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.TranspilerTest;

import static org.assertj.core.api.Assertions.assertThat;

class RangeTranspilerTest implements TranspilerTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    private void rangeTest(String inputExpression, String expectedResult) {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Range");
            ctx.addImport("org.mvel3.units.Progression");
        }, inputExpression, expectedResult);
    }

    @Test
    void standaloneClosedRange() {
        rangeTest("1..10", "return Range.closed(1, 10);");
    }

    @Test
    void standaloneHalfOpenRange() {
        rangeTest("1..<10", "return Range.closedOpen(1, 10);");
    }

    @Test
    void standaloneProgression() {
        rangeTest("1..10 step 2", "return Progression.of(1, 10, 2);");
    }

    @Test
    void rangeWithVariableEndpoints() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Range");
            ctx.addDeclaration("start", Integer.class);
            ctx.addDeclaration("end", Integer.class);
        }, "start..end", "return Range.closed(start, end);");
    }

    @Test
    void inOperatorWithClosedRange() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Range");
            ctx.addDeclaration("x", Integer.class);
        }, "x in 1..10", "return Range.closed(1, 10).contains(x);");
    }

    @Test
    void inOperatorWithHalfOpenRange() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Range");
            ctx.addDeclaration("x", Integer.class);
        }, "x in 1..<10", "return Range.closedOpen(1, 10).contains(x);");
    }

    @Test
    void autoImportRangeOnClosedRange() {
        test(ctx -> {}, "1..10", "return Range.closed(1, 10);",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.Range"))).isTrue());
    }

    @Test
    void autoImportProgressionOnStep() {
        test(ctx -> {}, "1..10 step 2", "return Progression.of(1, 10, 2);",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.Progression"))).isTrue());
    }

    @Test
    void autoImportRangeOnInOperator() {
        test(ctx -> {
                 ctx.addDeclaration("x", Integer.class);
             }, "x in 1..10", "return Range.closed(1, 10).contains(x);",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.Range"))).isTrue());
    }

    @Test
    void listSliceInclusive() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[1..3]", "return new ArrayList<>(list.subList(1, 4));");
    }

    @Test
    void listSliceExclusive() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[1..<3]", "return new ArrayList<>(list.subList(1, 3));");
    }

    @Test
    void stringSliceInclusive() {
        test(ctx -> {
            ctx.addDeclaration("str", String.class);
        }, "str[1..3]", "return str.substring(1, 4);");
    }

    @Test
    void stringSliceExclusive() {
        test(ctx -> {
            ctx.addDeclaration("str", String.class);
        }, "str[1..<3]", "return str.substring(1, 3);");
    }

    @Test
    void sliceOmittedStart() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[..3]", "return new ArrayList<>(list.subList(0, 4));");
    }

    @Test
    void sliceOmittedEnd() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[2..]", "return new ArrayList<>(list.subList(2, list.size()));");
    }

    @Test
    void sliceFullCopy() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[..]", "return new ArrayList<>(list);");
    }

    @Test
    void fromEndSingleIndex() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[^1]", "return list.get(list.size() - 1);");
    }

    @Test
    void fromEndSlice() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[^3..]", "return new ArrayList<>(list.subList(list.size() - 3, list.size()));");
    }

    @Test
    void sliceWithStep() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[0..<10 step 2]", "return MvelCollections.slice(list, 0, 10, 2, false);");
    }

    @Test
    void stringSliceWithStep() {
        test(ctx -> {
            ctx.addDeclaration("str", String.class);
        }, "str[0..<6 step 2]", "return MvelCollections.sliceString(str, 0, 6, 2, false);");
    }

    @Test
    void sliceFullWithStep() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[.. step 2]", "return MvelCollections.slice(list, 0, list.size(), 2, true);");
    }

    @Test
    void intArraySliceInclusive() {
        test(ctx -> {
            ctx.addDeclaration("arr", int[].class);
        }, "arr[1..3]", "return java.util.Arrays.copyOfRange(arr, 1, 4);");
    }

    @Test
    void intArraySliceExclusive() {
        test(ctx -> {
            ctx.addDeclaration("arr", int[].class);
        }, "arr[1..<3]", "return java.util.Arrays.copyOfRange(arr, 1, 3);");
    }


    @Test
    void listSliceInclusiveWithStep() {
        test(ctx -> {
            ctx.addDeclaration("list", java.util.List.class);
        }, "list[1..5 step 2]", "return MvelCollections.slice(list, 1, 5, 2, true);");
    }

    @Test
    void fromEndOnArray() {
        test(ctx -> {
            ctx.addDeclaration("arr", int[].class);
        }, "arr[^1]", "return arr[arr.length - 1];");
    }

}
