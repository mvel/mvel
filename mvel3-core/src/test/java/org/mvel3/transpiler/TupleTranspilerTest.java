package org.mvel3.transpiler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mvel3.parser.antlr4.mveltojavaparser.VariableConverter;

import static org.assertj.core.api.Assertions.assertThat;

class TupleTranspilerTest implements TranspilerTest {

    @BeforeEach
    void resetCounter() {
        VariableConverter.resetDestructuringCounter();
    }

    private void tupleTest(String inputExpression, String expectedResult) {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.BaseTuple.Tuple2");
            ctx.addImport("org.mvel3.units.BaseTuple.Tuple3");
            ctx.addImport("org.mvel3.units.BaseTuple.Tuple4");
            ctx.addImport("org.mvel3.units.BaseTuple");
        }, inputExpression, expectedResult);
    }

    @Test
    void tuple2Literal() {
        tupleTest("(\"Alice\", 42)", "return BaseTuple.withKey(new Tuple2<>(\"Alice\", 42), \"(String, Integer)\");");
    }

    @Test
    void tuple3Literal() {
        tupleTest("(1, 2, 3)", "return BaseTuple.withKey(new Tuple3<>(1, 2, 3), \"(Integer, Integer, Integer)\");");
    }

    @Test
    void tuple4Literal() {
        tupleTest("(1, 2, 3, 4)", "return BaseTuple.withKey(new Tuple4<>(1, 2, 3, 4), \"(Integer, Integer, Integer, Integer)\");");
    }

    @Test
    void tupleWithExpressions() {
        tupleTest("(1 + 2, 3 * 4)", "return new Tuple2<>(1 + 2, 3 * 4);");
    }

    @Test
    void tupleWithVariables() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.BaseTuple.Tuple2");
            ctx.addImport("org.mvel3.units.BaseTuple");
            ctx.addDeclaration("name", String.class);
            ctx.addDeclaration("age", Integer.class);
        }, "(name, age)", "return BaseTuple.withKey(new Tuple2<>(name, age), \"(String, Integer)\");");
    }

    @Test
    void tupleAssignedToVar() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.BaseTuple.Tuple2");
            ctx.addImport("org.mvel3.units.BaseTuple");
        }, "var t = (\"Alice\", 42);", "var t = BaseTuple.withKey(new Tuple2<>(\"Alice\", 42), \"(String, Integer)\");");
    }

    @Test
    void autoImportTuple2() {
        test(ctx -> {}, "(\"a\", \"b\")", "return BaseTuple.withKey(new Tuple2<>(\"a\", \"b\"), \"(String, String)\");",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.BaseTuple.Tuple2"))).isTrue());
    }

    @Test
    void autoImportTuple3() {
        test(ctx -> {}, "(1, 2, 3)", "return BaseTuple.withKey(new Tuple3<>(1, 2, 3), \"(Integer, Integer, Integer)\");",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.BaseTuple.Tuple3"))).isTrue());
    }

    @Test
    void destructureTuple2() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.BaseTuple.Tuple2");
            ctx.addImport("org.mvel3.units.BaseTuple");
        }, "var (a, b) = (\"Alice\", 42); a;",
           "var __tuple_0 = BaseTuple.withKey(new Tuple2<>(\"Alice\", 42), \"(String, Integer)\"); var a = __tuple_0.getA(); var b = __tuple_0.getB(); a;");
    }

    @Test
    void destructureWithDiscard() {
        test(ctx -> {
            ctx.addImport("org.mvel3.units.BaseTuple.Tuple3");
            ctx.addImport("org.mvel3.units.BaseTuple");
        }, "var (a, _, c) = (1, 2, 3); c;",
           "var __tuple_0 = BaseTuple.withKey(new Tuple3<>(1, 2, 3), \"(Integer, Integer, Integer)\"); var a = __tuple_0.getA(); var c = __tuple_0.getC(); c;");
    }

    @Test
    void tupleTypeInVariableDeclaration() {
        test("(String, Integer) pair = (\"Alice\", 42); pair;",
             "Tuple2<String, Integer> pair = BaseTuple.withKey(new Tuple2<>(\"Alice\", 42), \"(String, Integer)\"); pair;");
    }

    @Test
    void tuple3TypeInVariableDeclaration() {
        test("(String, Integer, Boolean) triple = (\"Alice\", 42, true); triple;",
             "Tuple3<String, Integer, Boolean> triple = BaseTuple.withKey(new Tuple3<>(\"Alice\", 42, true), \"(String, Integer, Boolean)\"); triple;");
    }

    @Test
    void nestedTupleType() {
        test("((String, Integer), Boolean) nested = ((\"Alice\", 42), true); nested;",
             "Tuple2<Tuple2<String, Integer>, Boolean> nested = new Tuple2<>(BaseTuple.withKey(new Tuple2<>(\"Alice\", 42), \"(String, Integer)\"), true); nested;");
    }

    @Test
    void tupleTypeAutoImport() {
        test(ctx -> {}, "(String, Integer) pair = (\"Alice\", 42); pair;",
             "Tuple2<String, Integer> pair = BaseTuple.withKey(new Tuple2<>(\"Alice\", 42), \"(String, Integer)\"); pair;",
             result -> assertThat(result.getUnit().getImports().stream()
                                        .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.BaseTuple.Tuple2"))).isTrue());
    }

    @Test
    void tupleTypeEmitsSignatureKey() {
        test("(String, Integer) pair = (\"Alice\", 42); pair;",
             "Tuple2<String, Integer> pair = BaseTuple.withKey(new Tuple2<>(\"Alice\", 42), \"(String, Integer)\"); pair;");
    }

    @Test
    void tupleTypeArray() {
        test("(String, Integer)[] pairs; pairs;",
             "Tuple2<String, Integer>[] pairs; pairs;");
    }
}
