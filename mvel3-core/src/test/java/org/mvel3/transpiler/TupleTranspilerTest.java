package org.mvel3.transpiler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mvel3.TranspilerTest;
import org.mvel3.parser.antlr4.mveltojavaparser.VariableConverter;

import static org.assertj.core.api.Assertions.assertThat;

class TupleTranspilerTest implements TranspilerTest {

    @BeforeEach
    void resetCounter() {
        VariableConverter.resetDestructuringCounter();
    }

    private void tupleTest(String inputExpression, String expectedResult) {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Tuple2");
            ctx.addImport("org.mvel3.units.Tuple3");
            ctx.addImport("org.mvel3.units.Tuple4");
        }, inputExpression, expectedResult);
    }

    @Test
    void tuple2Literal() {
        tupleTest("(\"Alice\", 42)", "return Tuple2.of(\"Alice\", 42, \"(String, Integer)\");");
    }

    @Test
    void tuple3Literal() {
        tupleTest("(1, 2, 3)", "return Tuple3.of(1, 2, 3, \"(Integer, Integer, Integer)\");");
    }

    @Test
    void tuple4Literal() {
        tupleTest("(1, 2, 3, 4)", "return Tuple4.of(1, 2, 3, 4, \"(Integer, Integer, Integer, Integer)\");");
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
        }, "var t = (\"Alice\", 42);", "var t = Tuple2.of(\"Alice\", 42, \"(String, Integer)\");");
    }

    @Test
    void autoImportTuple2() {
        test(ctx -> {}, "(\"a\", \"b\")", "return Tuple2.of(\"a\", \"b\", \"(String, String)\");",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.Tuple2"))).isTrue());
    }

    @Test
    void autoImportTuple3() {
        test(ctx -> {}, "(1, 2, 3)", "return Tuple3.of(1, 2, 3, \"(Integer, Integer, Integer)\");",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.Tuple3"))).isTrue());
    }

    @Test
    void destructureTuple2() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Tuple2");
        }, "var (a, b) = (\"Alice\", 42); a;",
           "var __tuple_0 = Tuple2.of(\"Alice\", 42, \"(String, Integer)\"); var a = __tuple_0.component1(); var b = __tuple_0.component2(); a;");
    }

    @Test
    void destructureWithDiscard() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.Tuple3");
        }, "var (a, _, c) = (1, 2, 3); c;",
           "var __tuple_0 = Tuple3.of(1, 2, 3, \"(Integer, Integer, Integer)\"); var a = __tuple_0.component1(); var c = __tuple_0.component3(); c;");
    }

    @Test
    void tupleTypeInVariableDeclaration() {
        test("(String, Integer) pair = (\"Alice\", 42); pair;",
             "Tuple2<String, Integer> pair = Tuple2.of(\"Alice\", 42, \"(String, Integer)\"); pair;");
    }

    @Test
    void tuple3TypeInVariableDeclaration() {
        test("(String, Integer, Boolean) triple = (\"Alice\", 42, true); triple;",
             "Tuple3<String, Integer, Boolean> triple = Tuple3.of(\"Alice\", 42, true, \"(String, Integer, Boolean)\"); triple;");
    }

    @Test
    void nestedTupleType() {
        test("((String, Integer), Boolean) nested = ((\"Alice\", 42), true); nested;",
             "Tuple2<Tuple2<String, Integer>, Boolean> nested = Tuple2.of(Tuple2.of(\"Alice\", 42, \"(String, Integer)\"), true, \"(Tuple2<String,Integer>, Boolean)\"); nested;");
    }

    @Test
    void tupleTypeAutoImport() {
        test(ctx -> {}, "(String, Integer) pair = (\"Alice\", 42); pair;",
             "Tuple2<String, Integer> pair = Tuple2.of(\"Alice\", 42, \"(String, Integer)\"); pair;",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.Tuple2"))).isTrue());
    }

    @Test
    void tupleTypeEmitsSignatureKey() {
        test("(String, Integer) pair = (\"Alice\", 42); pair;",
             "Tuple2<String, Integer> pair = Tuple2.of(\"Alice\", 42, \"(String, Integer)\"); pair;");
    }

    @Test
    void tupleTypeArray() {
        test("(String, Integer)[] pairs; pairs;",
             "Tuple2<String, Integer>[] pairs; pairs;");
    }


}
