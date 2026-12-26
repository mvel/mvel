package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.Type;
import org.mvel3.test.res.HashTagOverloads;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** <code>value#tag</code> must call the overload that Java would pick, not the first one that reflection lists. */
class HashTagOverloadTest {

    private static Object eval(Mode mode, String expression, Map<String, Type<?>> types, Map<String, Object> vars) {
        return MVEL.<Object>map(Declaration.from(types))
                   .<Object>out(Object.class)
                   .expression(expression)
                   .imports(Set.of())
                   .staticImports(Set.of(HashTagOverloads.class.getCanonicalName() + ".kind",
                                         HashTagOverloads.class.getCanonicalName() + ".wide",
                                         HashTagOverloads.class.getCanonicalName() + ".either"))
                   .compile(mode)
                   .eval(new HashMap<>(vars));
    }

    // Variables, not literals: of a number literal the text is passed, to keep its exact decimal value.
    @ParameterizedTest
    @CsvSource({"s#kind, String", "i#kind, int", "l#kind, long", "d#kind, double", "b#kind, Object", "i#wide, double 5.0"})
    void picksTheOverloadThatFits(String expression, String expected) {
        Map<String, Type<?>> types = Map.of("s", Type.type(String.class), "i", Type.type(int.class), "l", Type.type(long.class),
                                            "d", Type.type(double.class), "b", Type.type(boolean.class));
        Map<String, Object> vars = Map.of("s", "x", "i", 5, "l", 5L, "d", 2.5, "b", true);

        assertThat(eval(Mode.COMPILED, expression, types, vars)).isEqualTo(expected);
        assertThat(eval(Mode.INTERPRETED, expression, types, vars)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"5#kind", "5L#kind", "2.5#kind", "2.5d#kind"})
    void passesTheTextOfANumberLiteral(String expression) {
        assertThat(eval(Mode.COMPILED, expression, Map.of(), Map.of())).isEqualTo("String");
        assertThat(eval(Mode.INTERPRETED, expression, Map.of(), Map.of())).isEqualTo("String");
    }

    @Test
    void ambiguousCallIsReported() {
        assertThatThrownBy(() -> eval(Mode.INTERPRETED, "\"x\"#either", Map.of(), Map.of()))
                .hasMessageContaining("ambiguous");
    }

    @Test
    void noFittingOverloadIsReported() {
        assertThatThrownBy(() -> eval(Mode.INTERPRETED, "true#wide", Map.of(), Map.of()))
                .hasMessageContaining("Cannot apply '#' modifier with tag 'wide'");
    }
}
