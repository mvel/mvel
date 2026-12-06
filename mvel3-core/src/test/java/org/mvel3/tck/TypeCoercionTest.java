package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Bar;
import org.mvel3.Base;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class TypeCoercionTest implements DualModeTest {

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

    private static Set<String> getTypesTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add("java.math.BigInteger");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        return imports;
    }

    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, getTypesTestImports(), vars);
    }

    @Test
    void typeCoercionBigIntegerPlusInt() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        String expr = "java.math.BigInteger x = new java.math.BigInteger(\"5\"); return x + base.intValue;";
        Number x    = (Number) executeExpression(expr, vars);
        assertThat(x.intValue()).isEqualTo(15);
    }

    @Disabled("mvel3 erases generic type params from runtime map context — foo.get() returns Object")
    @Test
    void parameterizedTypeInStrictMode() {
        Map<String, Object>     vars = new HashMap<>();
        HashMap<String, String> foo  = new HashMap<>();
        foo.put("bar", "hello");
        vars.put("foo", foo);
        assertThat(executeExpression("foo.get(\"bar\").toUpperCase()", vars)).isEqualTo("HELLO");
    }

    @Disabled("mvel3 transpiles to Java — int-to-BigDecimal assignment is not valid Java")
    @Test
    void bigDecimalVariableCoercion() {
        String expr   = "BigDecimal bd = new BigDecimal(5); return bd;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isInstanceOf(BigDecimal.class);
    }

    @Test
    void varTypeInference() {
        String expr   = "var x_a = new Foo(); return x_a;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isInstanceOf(Foo.class);
    }

    public static class FactWithFloat {
        private final float floatValue;
        private final Float floatObjectValue;

        public FactWithFloat(float floatValue) {
            this.floatValue       = floatValue;
            this.floatObjectValue = floatValue;
        }

        public float getFloatValue()       {return floatValue;}

        public Float getFloatObjectValue() {return floatObjectValue;}
    }

    @Test
    void floatPrimitiveComparison() {
        Set<String> imports = new HashSet<>(getTypesTestImports());
        imports.add(FactWithFloat.class.getCanonicalName());
        Map<String, Object> vars = Collections.singletonMap("fact", new FactWithFloat(15.1f));
        assertThat(new MVEL().executeExpression("fact.floatValue == 15.1f", imports, vars)).isEqualTo(true);
    }

    @Test
    void floatObjectComparison() {
        Set<String> imports = new HashSet<>(getTypesTestImports());
        imports.add(FactWithFloat.class.getCanonicalName());
        Map<String, Object> vars = Collections.singletonMap("fact", new FactWithFloat(15.1f));
        assertThat(new MVEL().executeExpression("fact.floatObjectValue == 15.1f", imports, vars)).isEqualTo(true);
    }

    @Test
    void classLiteral() {
        assertThat(new MVEL().executeExpression("String.class")).isEqualTo(String.class);
    }
}
