package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.Type;
import org.mvel3.test.res.Overloads;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The interpreter must call the overload that javac picks in compiled mode. Reflection lists the overloads in an
 * unspecified order, so there are enough of them here that taking the first one that fits cannot pass.
 */
class OverloadTest {

    private static final Map<String, Type<?>> TYPES = Map.of(
            "o", Type.type(Overloads.class), "s", Type.type(String.class), "b", Type.type(StringBuilder.class),
            "i", Type.type(int.class), "l", Type.type(long.class), "d", Type.type(double.class), "z", Type.type(boolean.class),
            "names", Type.type(List.class, "<String>"), "numbers", Type.type(List.class, "<Integer>"));

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Overloads.of(s)                                    | String
            Overloads.of(b)                                    | CharSequence
            Overloads.of(i)                                    | long
            Overloads.of(l)                                    | long
            Overloads.of(d)                                    | double
            Overloads.of(z)                                    | Object
            o.on(s)                                            | String
            o.on(b)                                            | CharSequence
            o.on(i)                                            | long
            o.on(l)                                            | long
            o.on(d)                                            | double
            o.on(z)                                            | Object
            new Overloads(s).constructor                       | String
            new Overloads(b).constructor                       | CharSequence
            new Overloads(i).constructor                       | long
            new Overloads(d).constructor                       | double
            new Overloads(z).constructor                       | Object
            Overloads.fn(x -> x)                               | Function a
            Overloads.fn((x, y) -> y)                          | BiFunction b
            Overloads.any(i, s)                                | Object...
            Math.max(i, l)                                     | 7
            Math.max(i, d)                                     | 5.0
            String.valueOf(i)                                  | 5
            String.valueOf(z)                                  | true
            names.stream().map(String::valueOf).toList()       | [x, y]
            numbers.stream().map(String::valueOf).toList()     | [3, 4]
            """)
    void picksTheSameOverloadAsJavac(String expression, String expected) {
        for (Mode mode : Mode.values()) {
            Map<String, Object> vars = new HashMap<>(Map.of(
                    "o", new Overloads(""), "s", "x", "b", new StringBuilder("x"), "i", 5, "l", 7L, "d", 2.5, "z", true,
                    "names", List.of("x", "y"), "numbers", List.of(3, 4)));
            Object result = MVEL.<Object>map(Declaration.from(TYPES))
                                .<Object>out(Object.class)
                                .expression(expression)
                                .imports(Set.of(Overloads.class.getCanonicalName(), List.class.getCanonicalName()))
                                .compile(mode)
                                .eval(vars);
            assertThat(String.valueOf(result)).as(mode + " " + expression).isEqualTo(expected);
        }
    }
}
