package org.mvel3.tck;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;

class TypeCoercionTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusIntStaysInt(ExecutionMode mode) {
        Object result = eval(mode, "a + b", new HashMap<>(Map.of("a", 3, "b", 4)));
        assertThat(result).isEqualTo(7);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void longPlusLongStaysLong(ExecutionMode mode) {
        Object result = eval(mode, "a + b", new HashMap<>(Map.of("a", 3L, "b", 4L)));
        assertThat(result).isEqualTo(7L);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void doublePlusDoubleStaysDouble(ExecutionMode mode) {
        Object result = eval(mode, "a + b", new HashMap<>(Map.of("a", 3.0, "b", 4.0)));
        assertThat(result).isEqualTo(7.0);
        assertThat(result.getClass()).isEqualTo(Double.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusDoubleWidensToDouble(ExecutionMode mode) {
        Object result = eval(mode, "a + b", new HashMap<>(Map.of("a", 3, "b", 4.0)));
        assertThat(result).isEqualTo(7.0);
        assertThat(result.getClass()).isEqualTo(Double.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusLongWidensToLong(ExecutionMode mode) {
        Object result = eval(mode, "a + b", new HashMap<>(Map.of("a", 3, "b", 4L)));
        assertThat(result).isEqualTo(7L);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intTimesIntStaysInt(ExecutionMode mode) {
        Object result = eval(mode, "a * b", new HashMap<>(Map.of("a", 3, "b", 4)));
        assertThat(result).isEqualTo(12);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intDivIntStaysInt(ExecutionMode mode) {
        Object result = eval(mode, "10 / 3", new HashMap<>());
        assertThat(result).isEqualTo(3);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementPreservesIntType(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5));
        eval(mode, "x++", vars);
        assertThat(vars.get("x")).isEqualTo(6);
        assertThat(vars.get("x").getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementPreservesLongType(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 5L));
        eval(mode, "x++", vars);
        assertThat(vars.get("x")).isEqualTo(6L);
        assertThat(vars.get("x").getClass()).isEqualTo(Long.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundAddPreservesIntType(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("x", 10));
        eval(mode, "{ x += 5; }", vars);
        assertThat(vars.get("x")).isEqualTo(15);
        assertThat(vars.get("x").getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigDecimalNotCreatedFromIntArithmetic(ExecutionMode mode) {
        Object result = eval(mode, "a + b * c",
                                                       new HashMap<>(Map.of("a", 10, "b", 20, "c", 30)));
        assertThat(result).isEqualTo(610);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bigDecimalPreservedWhenInputIsBigDecimal(ExecutionMode mode) {
        Object result = eval(mode, "a + b",
                                                       new HashMap<>(Map.of("a", new java.math.BigDecimal("1.5"), "b", new java.math.BigDecimal("2.5"))));
        assertThat(result).isEqualTo(new java.math.BigDecimal("4.0"));
        assertThat(result.getClass()).isEqualTo(java.math.BigDecimal.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void forLoopIncrementStaysInt(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Map<String, Object> vars = new HashMap<>(Map.of("sum", 0));
        eval(mode, 
                "{ for (int i = 0; i < 100; i++) { sum += i; } }", vars);
        assertThat(vars.get("sum")).isEqualTo(4950);
        assertThat(vars.get("sum").getClass()).isEqualTo(Integer.class);
    }
}
