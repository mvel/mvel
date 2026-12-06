package org.mvel3.api;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;

class APITest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @Test
    void mvelEvalSimpleExpression() {
        assertThat(MVEL.eval("x + y", Map.of("x", 10, "y", 20))).isEqualTo(30);
    }
    @Test
    void mvelEvalPropertyAccess() {
        Foo foo = new Foo();
        foo.setName("test");
        assertThat(MVEL.eval("foo.name", Map.of("foo", foo))).isEqualTo("test");
    }
    @Test
    void mvelEvalTernary() {
        assertThat(MVEL.eval("x > 5 ? \"big\" : \"small\"", Map.of("x", 10))).isEqualTo("big");
    }
    @Test
    void mvelEvalStringConcat() {
        assertThat(MVEL.eval("\"Hello \" + name", Map.of("name", "world"))).isEqualTo("Hello world");
    }
}
