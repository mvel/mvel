package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class FunctionTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    public static class Kitchen {
        public static String greeting() {
            return "Bon Appetit";
        }

        public static Object echo(final Object ingredient) {
            return ingredient;
        }

        public static int combine(final int cups, final int tablespoons) {
            return cups + tablespoons;
        }

        public static int nextServing(final int servings) {
            return servings + 1;
        }

        public static double mixWeights(final double flour, final double sugar) {
            return flour + sugar;
        }

        public static int largerPortion(final int portionA, final int portionB) {
            if (portionA > portionB) {
                return portionA;
            } else {
                return portionB;
            }
        }
    }

    @Override
    public Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add(Kitchen.class.getCanonicalName());
        return imports;
    }

    // --- from FunctionsAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall(ExecutionMode mode) {
        assertEval(mode, "return Kitchen.greeting() + Kitchen.greeting();", "Bon AppetitBon Appetit");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall1(ExecutionMode mode) {
        assertEval(mode, "return Kitchen.greeting() + Kitchen.greeting();", "Bon AppetitBon Appetit");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall3(ExecutionMode mode) {
        assertEval(mode, "var firstName = \"Gordon\"; var lastName = \"Ramsay\"; return (firstName + lastName).toUpperCase();", "GORDONRAMSAY");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall4(ExecutionMode mode) {

        assertEval(mode, "return Kitchen.echo(\"paprika\");", "paprika");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall5(ExecutionMode mode) {

        assertEval(mode, "return Kitchen.combine(7, 3);", 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionDefAndCall6(ExecutionMode mode) {

        assertEval(mode, "return Kitchen.echo(\"oregano\");", "oregano");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void branchesWithReturn(ExecutionMode mode) {

        assertEval(mode, "var portion = Kitchen.largerPortion(20, 30); return portion;", 30);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deepNestedLoopsInFunction(ExecutionMode mode) {

        assertEval(mode, "int servings = 0; int batches = 0; while (servings < 1) { batches++; while (servings < 10) { servings = Kitchen.nextServing(servings); } } "
                         + "if (batches == 1) { return servings; } else { return -1; }", 10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functions5(ExecutionMode mode) {

        assertEval(mode, "return Kitchen.mixWeights(1.5, 5.25);", 6.75);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mvel225(ExecutionMode mode) {
        assertEval(mode, "int plates = 1; plates++; return plates;", 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void functionSemantics(ExecutionMode mode) {

        assertEval(mode, "String recipe = \"\"; return \"risotto\".equals(Kitchen.echo(recipe = \"risotto\")) "
                         + "&& recipe.equals(\"risotto\");", true);
    }

}
