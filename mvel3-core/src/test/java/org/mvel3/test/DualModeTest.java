package org.mvel3.test;

import org.mvel3.test.res.Bar;
import org.mvel3.test.res.Foo;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public interface DualModeTest {

    default Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.util.Set");
        imports.add("java.util.LinkedHashSet");
        imports.add("java.math.BigDecimal");
        imports.add("org.mvel3.collections.MvelIterable");
        imports.add("org.mvel3.collections.MvelIterables");
        imports.add("org.mvel3.collections.MVELConstraintViolationException");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        return imports;
    }

    default Object eval(ExecutionMode mode, String expr, Map<String, Object> vars) {
        return mode.eval(expr, getImports(), vars);
    }

    default Object eval(ExecutionMode mode, String expr, Map<String, org.mvel3.Type<?>> types, Map<String, Object> vars) {
        return mode.eval(expr, getImports(), types, vars);
    }

    default Object eval(ExecutionMode mode, String expr) {
        return eval(mode, expr, new HashMap<>());
    }

    default void assertEval(ExecutionMode mode, String expr, Map<String, Object> vars, Object expected) {
        Object result = mode.eval(expr, getImports(), new HashMap<>(vars));
        assertThat(result)
                .as("[%s] %s → expected %s but got %s", mode, expr, expected, result)
                .isEqualTo(expected);
    }

    default void assertEval(ExecutionMode mode, String expr, Object expected) {
        assertEval(mode, expr, new HashMap<>(), expected);
    }

    default void assertEvalLambda(ExecutionMode mode, String expr, Map<String, Object> vars, Object expected) {
        assertEval(mode, expr, vars, expected);
    }
}
