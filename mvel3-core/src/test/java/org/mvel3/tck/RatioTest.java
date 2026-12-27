package org.mvel3.tck;

import org.mvel3.Mode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.ClassManager;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.units.ratio.RatioUnits;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class RatioTest implements DualModeTest {

    private static final Set<String> STATIC_IMPORTS = Set.of(
            RatioUnits.class.getCanonicalName() + ".pct",
            RatioUnits.class.getCanonicalName() + ".percent",
            RatioUnits.class.getCanonicalName() + ".bps",
            RatioUnits.class.getCanonicalName() + ".permille",
            RatioUnits.class.getCanonicalName() + ".ppm"
    );

    @Override
    public Set<String> getImports() {
        Set<String> imports = new HashSet<>(DualModeTest.super.getImports());
        imports.add(RatioUnits.class.getCanonicalName());
        return imports;
    }

    @SuppressWarnings("unchecked")
    private Object evalTyped(ExecutionMode mode, String expr, Map<String, Object> vars,
                                org.mvel3.transpiler.context.Declaration<?>... declarations) {
        var builder = MVEL.map(declarations).out(Type.OBJECT)
                    .expression(expr)
                    .imports(getImports())
                    .staticImports(STATIC_IMPORTS)
                    .classManager(new ClassManager())
                    .classLoader(ClassLoader.getSystemClassLoader());
        Evaluator<Map<String, Object>, Void, Object> evaluator = builder.compile(Mode.valueOf(mode.name()));
        return evaluator.eval(new HashMap<>(vars));
    }

    @SuppressWarnings("unchecked")
    private Object evalTypedBlock(ExecutionMode mode, String expr, Map<String, Object> vars,
                                     org.mvel3.transpiler.context.Declaration<?>... declarations) {
        var builder = MVEL.map(declarations).out(Type.OBJECT)
                          .block(expr)
                          .imports(getImports())
                          .staticImports(STATIC_IMPORTS)
                          .classManager(new ClassManager())
                          .classLoader(ClassLoader.getSystemClassLoader());
        Evaluator<Map<String, Object>, Void, Object> evaluator = builder.compile(Mode.valueOf(mode.name()));
        return evaluator.eval(new HashMap<>(vars));
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void percentBareSuffix(ExecutionMode mode) {
        Object result = evalTyped(mode, "20pct", Map.of());
        assertThat(result).isInstanceOf(org.mvel3.units.Quantity.class);
        org.mvel3.units.Quantity<?> q = (org.mvel3.units.Quantity<?>) result;
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("0.20"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void perMilleBareSuffix(ExecutionMode mode) {
        Object result = evalTyped(mode, "5permille", Map.of());
        assertThat(result).isInstanceOf(org.mvel3.units.Quantity.class);
        org.mvel3.units.Quantity<?> q = (org.mvel3.units.Quantity<?>) result;
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("0.005"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ppmBareSuffix(ExecutionMode mode) {
        Object result = evalTyped(mode, "100ppm", Map.of());
        assertThat(result).isInstanceOf(org.mvel3.units.Quantity.class);
        org.mvel3.units.Quantity<?> q = (org.mvel3.units.Quantity<?>) result;
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("0.000100"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigDecimalTimesPercent(ExecutionMode mode) {
        Object result = evalTyped(mode, "price * 20pct",
                Map.of("price", new BigDecimal("100.00")),
                org.mvel3.transpiler.context.Declaration.of("price", BigDecimal.class));
        assertThat(result).isInstanceOf(BigDecimal.class);
        assertThat((BigDecimal) result).isEqualByComparingTo(new BigDecimal("20.00"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void priceWithTax(ExecutionMode mode) {
        Object result = evalTypedBlock(mode, "BigDecimal taxAmount = price * 20pct; return price + taxAmount;",
                Map.of("price", new BigDecimal("100.00")),
                org.mvel3.transpiler.context.Declaration.of("price", BigDecimal.class));
        assertThat(result).isInstanceOf(BigDecimal.class);
        assertThat((BigDecimal) result).isEqualByComparingTo(new BigDecimal("120.00"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void percentIsDimensionless(ExecutionMode mode) {
        Object result = evalTyped(mode, "20pct", Map.of());
        org.mvel3.units.Quantity<?> q = (org.mvel3.units.Quantity<?>) result;
        assertThat(q.dims().isDimensionless()).isTrue();
    }
}
