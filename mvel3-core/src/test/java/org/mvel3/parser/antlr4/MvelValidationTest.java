package org.mvel3.parser.antlr4;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mvel3.Mode;
import org.mvel3.MVEL;
import org.mvel3.MVELParseException;
import org.mvel3.parser.MvelParser;

import java.util.HashMap;
import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MvelValidationTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    enum Mode {
        COMPILED {
            Object eval(String expr) {
                return MVEL.executeExpression(org.mvel3.Mode.COMPILED, expr, new HashSet<>(), new HashMap<>());
            }
        },
        INTERPRETED {
            Object eval(String expr) {
                return MVEL.executeExpression(org.mvel3.Mode.INTERPRETED, expr, new HashSet<>(), new HashMap<>());
            }
        };
        abstract Object eval(String expr);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void emptyExpressionThrowsMvelParseException(Mode mode) {
        assertThatThrownBy(() -> mode.eval(""))
                .isInstanceOf(MVELParseException.class)
                .hasMessageContaining("Empty");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void whitespaceOnlyExpressionThrowsMvelParseException(Mode mode) {
        assertThatThrownBy(() -> mode.eval("   "))
                .isInstanceOf(MVELParseException.class);
    }
}
