package org.mvel3.trait;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.MVELBuilder;
import org.mvel3.Mode;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the #546 acceptance criteria: casting a Map to an interface
 * auto-proxies without manual MetaModel setup.
 */
public class TraitAutoCastTest {

    public interface Foo {
        Bar bar();
        boolean happy();
    }

    public interface Bar {
        String name();
    }

    @ParameterizedTest(name = "auto-proxy nested map — bar.name [{0}]")
    @EnumSource(Mode.class)
    void autoProxyNestedMapBarName(Mode mode) {
        Map<String, Object> bar = Map.of("name", "dog");
        Map<String, Object> foo = Map.of("bar", bar, "happy", true);

        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);

        Object result = eval(mode, "((Foo) foo).bar().name()", vars,
                Foo.class, Bar.class);

        assertThat(result).isEqualTo("dog");
    }

    @ParameterizedTest(name = "auto-proxy boolean accessor [{0}]")
    @EnumSource(Mode.class)
    void autoProxyBooleanAccessor(Mode mode) {
        Map<String, Object> foo = Map.of("bar", Map.of("name", "dog"), "happy", true);

        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", foo);

        Object result = eval(mode, "((Foo) foo).happy()", vars, Foo.class);

        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest(name = "auto-proxy null returns null [{0}]")
    @EnumSource(Mode.class)
    void autoProxyNullReturnsNull(Mode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", null);

        Object result = eval(mode, "((Foo) foo)", vars, Foo.class);

        assertThat(result).isNull();
    }

    @ParameterizedTest(name = "existing concrete cast unchanged [{0}]")
    @EnumSource(Mode.class)
    void existingConcreteCastUnchanged(Mode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", "hello");

        Object result = eval(mode, "(String) x", vars);

        assertThat(result).isEqualTo("hello");
    }

    private Object eval(Mode mode, String expr, Map<String, Object> vars, Class<?>... traitTypes) {
        MVELBuilder<Map<String, Object>, Void, Object> builder = MVEL.<Object>map(
                        MVELBuilder.TypesBuilder.add("foo", Object.class)
                                .add("x", Object.class))
                .out(Object.class)
                .expression(expr);

        if (traitTypes.length > 0) {
            builder = builder.importing(traitTypes);
        }

        if (mode == Mode.INTERPRETED) {
            return builder.interpreted().compile().eval(vars);
        }
        return builder.compile(Mode.COMPILED).eval(vars);
    }
}
