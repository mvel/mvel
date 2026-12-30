package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.res.Bar;
import org.mvel3.test.res.Base;
import org.mvel3.test.res.Cheese;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CastAndConversionTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void castIntToDouble(ExecutionMode mode) {
        assertThat(eval(mode, "(double) price",
                                                  new HashMap<>(Map.of("price", 42))))
                .isEqualTo(42.0);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void castDoubleToInt(ExecutionMode mode) {
        assertThat(eval(mode, "(int) temperature",
                                                  new HashMap<>(Map.of("temperature", 3.14))))
                .isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void castToString(ExecutionMode mode) {
        assertThat(eval(mode, "(String) errorCode",
                                                  new HashMap<>(Map.of("errorCode", 42))))
                .isEqualTo("42");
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
        imports.add(Cheese.class.getCanonicalName());
        return imports;
    }

    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, getTypesTestImports(), vars);
    }

    @Test
    void typeCast3() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertThat(executeExpression("((Bar) foo.getBar()).name != null", vars)).isEqualTo(true);
    }

    @Test
    void autoBoxing() {
        String  expr = "List list = new ArrayList(); list.add(5); return list;";
        List<?> list = (List<?>) executeExpression(expr, Collections.emptyMap());
        assertThat(list).hasSize(1);
    }

    @Test
    void autoBoxing2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", new Base());
        String  expr = "List list = new ArrayList(); list.add(base.intValue); return list;";
        List<?> list = (List<?>) executeExpression(expr, vars);
        assertThat(list).hasSize(1);
    }

    @Test
    void forLoopTypeCoercion() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("type", "pc!!");
        List<Object> list = new ArrayList<>();
        vars.put("l", list);
        executeExpression("for (byte bt : type.getBytes()) { l.add(bt); } return l;", vars);
        byte[] expected = "pc!!".getBytes();
        assertThat(list).hasSize(expected.length);
        for (int i = 0; i < expected.length; i++) {
            assertThat(list.get(i)).isEqualTo(expected[i]);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aCastBeforeAnOperator(ExecutionMode mode) {
        // (Integer) stock + 1 is not a call of an operator named "stock"
        assertThat(eval(mode, "{ Object stock = 5; (Integer) stock + 1; }")).isEqualTo(6);
        assertThat(eval(mode, "{ Object stock = 5; (Integer) stock - 1; }")).isEqualTo(4);
        assertThat(eval(mode, "{ Object stock = 5; (java.lang.Integer) stock + 1; }")).isEqualTo(6);
        assertThat(eval(mode, "{ Object stock = 5; ((Integer) stock + 1) * 2; }")).isEqualTo(12);
        assertThat(eval(mode, "{ Object sku = \"pear\"; (String) sku + 1; }")).isEqualTo("pear1");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aCastOfAnElement(ExecutionMode mode) {
        assertThat(eval(mode, "{ List stock = new ArrayList(); stock.add(5); (Integer) stock[0]; }")).isEqualTo(5);
    }
}
