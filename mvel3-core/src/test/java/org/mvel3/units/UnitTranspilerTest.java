package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.transpiler.TranspilerTest;
import org.mvel3.units.temporal.TemporalUnits;

class UnitTranspilerTest implements TranspilerTest {

    @Test
    void bareSuffix_5s_transpilesToMethodCall() {
        test("var x = 5s;",
             "var x = s(\"5\");");
    }

    @Test
    void bareSuffix_5ms_transpilesToMethodCall() {
        test("var x = 5ms;",
             "var x = ms(\"5\");");
    }

    @Test
    void hashOnNumeric_transpilesToMethodCall() {
        test("var x = 5#s;",
             "var x = s(\"5\");");
    }

    @Test
    void hashOnString_transpilesToMethodCall() {
        test("var x = \"5\"#s;",
             "var x = s(\"5\");");
    }

    @Test
    void bareSuffix_floatLiteral_3point14s_transpilesToMethodCall() {
        test("var x = 3.14s;",
             "var x = s(\"3.14\");");
    }

    // --- d/f/l suffix shadowing via imports ---

    @Test
    void doubleSuffix_5d_withoutImport_remainsJavaDouble() {
        test("var x = 5d;",
             "var x = 5d;");
    }

    @Test
    void doubleSuffix_5d_withImport_becomesUnitCall() {
        test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".d"),
             "var x = 5d;",
             "var x = d(\"5\");");
    }

    @Test
    void floatSuffix_3point14f_withoutImport_remainsJavaFloat() {
        test("var x = 3.14f;",
             "var x = 3.14f;");
    }

    @Test
    void longSuffix_42L_withoutImport_remainsJavaLong() {
        test("var x = 42L;",
             "var x = 42L;");
    }
// --- Quantity operator overloading ---

    @Test
    void quantity_addition_transpilesToAdd() {
        test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
             "var x = 5s + 3s;",
             "var x = s(\"5\").add(s(\"3\"));");
    }

    @Test
    void quantity_subtraction_transpilesToSubtract() {
        test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
             "var x = 5s - 3s;",
             "var x = s(\"5\").subtract(s(\"3\"));");
    }

    @Test
    void quantity_multiply_transpilesToMultiplyBy() {
        test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
             "var x = 5s * 3s;",
             "var x = s(\"5\").multiplyBy(s(\"3\"));");
    }

    @Test
    void quantity_divide_transpilesToDivideBy() {
        test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
             "var x = 10s / 2s;",
             "var x = s(\"10\").divideBy(s(\"2\"));");
    }


// --- Point operator lowering ---

    @Test
    void point_subtraction_transpilesToDistance() {
        test(ctx -> {
                 ctx.addStaticImport(org.mvel3.units.temperature.TemperatureUnits.class.getCanonicalName() + ".*");
             },
             "var x = 20celsius - 10celsius;",
             "var x = celsius(\"20\").distance(celsius(\"10\"));");
    }

    @Test
    void point_plusQuantity_transpilesToShift() {
        test(ctx -> {
                 ctx.addStaticImport(org.mvel3.units.temperature.TemperatureUnits.class.getCanonicalName() + ".*");
                 ctx.addStaticImport(org.mvel3.units.Spaces.class.getCanonicalName() + ".*");
             },
             "var x = 20celsius + 5celsius#delta;",
             "var x = celsius(\"20\").shift(delta(celsius(\"5\")));");
    }

    @Test
    void point_minusQuantity_transpilesToUnshift() {
        test(ctx -> {
                 ctx.addStaticImport(org.mvel3.units.temperature.TemperatureUnits.class.getCanonicalName() + ".*");
                 ctx.addStaticImport(org.mvel3.units.Spaces.class.getCanonicalName() + ".*");
             },
             "var x = 20celsius - 5celsius#delta;",
             "var x = celsius(\"20\").unshift(delta(celsius(\"5\")));");
    }

    // --- Uncertainty operator ---

    @Test
    void plusMinus_transpilesToUncertainQuantityOf() {
        test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
             "var x = 5s ± 1s;",
             "var x = UncertainQuantity.of(s(\"5\"), s(\"1\"));");
    }

    @Test
    void plusMinus_lowerPrecedenceThanAdditive() {
        test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
             "var x = 5s + 3s ± 1s;",
             "var x = UncertainQuantity.of(s(\"5\").add(s(\"3\")), s(\"1\"));");
    }

    // --- UncertainQuantity operator overloading ---

    @Test
    void uncertainQuantity_addition_transpilesToAdd() {
        test(ctx -> {
                 ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*");
                 ctx.addImport(org.mvel3.units.UncertainQuantity.class.getCanonicalName());
             },
             "var x = (5s ± 1s) + (3s ± 2s);",
             "var x = (UncertainQuantity.of(s(\"5\"), s(\"1\"))).add(UncertainQuantity.of(s(\"3\"), s(\"2\")));");
    }

    @Test
    void uncertainQuantity_subtraction_transpilesToSubtract() {
        test(ctx -> {
                 ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*");
                 ctx.addImport(org.mvel3.units.UncertainQuantity.class.getCanonicalName());
             },
             "var x = (5s ± 1s) - (3s ± 2s);",
             "var x = (UncertainQuantity.of(s(\"5\"), s(\"1\"))).subtract(UncertainQuantity.of(s(\"3\"), s(\"2\")));");
    }

    @Test
    void uncertainQuantity_multiplyBy_transpilesToMultiplyBy() {
        test(ctx -> {
                 ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*");
                 ctx.addImport(org.mvel3.units.UncertainQuantity.class.getCanonicalName());
             },
             "var x = (5s ± 1s) * (3s ± 2s);",
             "var x = (UncertainQuantity.of(s(\"5\"), s(\"1\"))).multiplyBy(UncertainQuantity.of(s(\"3\"), s(\"2\")));");
    }

    @Test
    void uncertainQuantity_divideBy_transpilesToDivideBy() {
        test(ctx -> {
                 ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*");
                 ctx.addImport(org.mvel3.units.UncertainQuantity.class.getCanonicalName());
             },
             "var x = (10s ± 1s) / (2s ± 1s);",
             "var x = (UncertainQuantity.of(s(\"10\"), s(\"1\"))).divideBy(UncertainQuantity.of(s(\"2\"), s(\"1\")));");
    }
}
