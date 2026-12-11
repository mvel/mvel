package org.mvel3;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TupleTranspilerTest implements TranspilerTest {

    private void tupleTest(String inputExpression, String expectedResult) {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Tuple2");
            ctx.addImport("org.mvel3.units.Tuple3");
            ctx.addImport("org.mvel3.units.Tuple4");
        }, inputExpression, expectedResult);
    }

    @Test
    void tuple2Literal() {
        tupleTest("(\"Alice\", 42)", "return Tuple2.of(\"Alice\", 42);");
    }

    @Test
    void tuple3Literal() {
        tupleTest("(1, 2, 3)", "return Tuple3.of(1, 2, 3);");
    }

    @Test
    void tuple4Literal() {
        tupleTest("(1, 2, 3, 4)", "return Tuple4.of(1, 2, 3, 4);");
    }

    @Test
    void tupleWithExpressions() {
        tupleTest("(1 + 2, 3 * 4)", "return Tuple2.of(1 + 2, 3 * 4);");
    }

    @Test
    void tupleWithVariables() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Tuple2");
            ctx.addDeclaration("name", String.class);
            ctx.addDeclaration("age", Integer.class);
        }, "(name, age)", "return Tuple2.of(name, age);");
    }

    @Test
    void tupleAssignedToVar() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Tuple2");
        }, "var t = (\"Alice\", 42);", "var t = Tuple2.of(\"Alice\", 42);");
    }

    @Test
    void autoImportTuple2() {
        test(ctx -> {}, "(\"a\", \"b\")", "return Tuple2.of(\"a\", \"b\");",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.Tuple2"))).isTrue());
    }

    @Test
    void autoImportTuple3() {
        test(ctx -> {}, "(1, 2, 3)", "return Tuple3.of(1, 2, 3);",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.Tuple3"))).isTrue());
    }
}
