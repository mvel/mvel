package org.mvel3.tck;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Foo;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class ImportTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedStaticMethodCall(ExecutionMode mode) {
        Object result = eval(mode, "java.util.List.of(1, 2, 3)", new HashMap<>());
        assertThat(result).isEqualTo(List.of(1, 2, 3));
        assertThat(result).isInstanceOf(List.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedStaticField(ExecutionMode mode) {
        assertThat(eval(mode, "java.lang.Integer.MAX_VALUE", new HashMap<>()))
                .isEqualTo(Integer.MAX_VALUE);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullyQualifiedChainedMethodCall(ExecutionMode mode) {
        Object result = eval(mode, "java.util.List.of(1, 2, 3).size()", new HashMap<>());
        assertThat(result).isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unresolvedFqcnThrows(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "different error message for unresolved FQCN");
        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                () -> eval(mode, "com.nonexistent.Foo", new HashMap<>())))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Cannot resolve type");
    }
}
