package org.mvel3.tck;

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

class CastAndConversionTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void castIntToDouble(ExecutionMode mode) {
        assertThat(eval(mode, "(double) x",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(42.0);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void castDoubleToInt(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "cast conversions");
        assertThat(eval(mode, "(int) x",
                                                  new HashMap<>(Map.of("x", 3.14))))
                .isEqualTo(3);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void castToString(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "cast conversions");
        assertThat(eval(mode, "(String) x",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo("42");
    }
}
