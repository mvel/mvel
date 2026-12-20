package org.mvel3.units.ratio;

import org.junit.jupiter.api.Test;
import org.mvel3.transpiler.TranspilerTest;

class RatioTranspilerTest implements TranspilerTest {

    @Test
    void percentBareSuffix() {
        test(ctx -> {
            ctx.addStaticImport(RatioUnits.class.getCanonicalName() + ".pct");
        }, "20pct", "return pct(\"20\");");
    }

    @Test
    void basisPointFunctionCall() {
        test(ctx -> {
            ctx.addStaticImport(RatioUnits.class.getCanonicalName() + ".bps");
        }, "bps(\"50\")", "return bps(\"50\");");
    }

    @Test
    void perMilleBareSuffix() {
        test(ctx -> {
            ctx.addStaticImport(RatioUnits.class.getCanonicalName() + ".permille");
        }, "5permille", "return permille(\"5\");");
    }

    @Test
    void ppmBareSuffix() {
        test(ctx -> {
            ctx.addStaticImport(RatioUnits.class.getCanonicalName() + ".ppm");
        }, "100ppm", "return ppm(\"100\");");
    }


    @Test
    void bigDecimalTimesPercentTranspiles() {
        test(ctx -> {
            ctx.addStaticImport(RatioUnits.class.getCanonicalName() + ".pct");
            ctx.addDeclaration("price", java.math.BigDecimal.class);
        }, "price * 20pct", "return price.multiply(pct(\"20\").siValue());");
    }

}
