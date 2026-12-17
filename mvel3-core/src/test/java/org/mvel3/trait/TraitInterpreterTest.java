package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import org.mvel3.MVEL;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TraitInterpreterTest {

    interface Foo {
        String bar();
    }

    interface Bar {
        String name();
    }

    interface FooWithNested {
        Bar bar();
        boolean happy();
    }

    @Test
    void castMapToInterfaceInInterpreted() {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Foo.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> context = new HashMap<>();
        context.put("data", Map.of("bar", "hello"));

        Object result = MVEL.<Object>map()
                .out(Object.class)
                .expression("((Foo) data).bar()")
                .importing(Foo.class)
                .metaModel(model)
                .interpreted()
                .compile()
                .eval(context);

        assertThat(result).isEqualTo("hello");
    }

    @Test
    void nestedMapProxyInInterpreted() {
        MetaModel model = new MetaModel();
        var adapter = new InterfaceSchemaAdapter();
        model.register(adapter.fromSource(Bar.class));
        model.register(adapter.fromSource(FooWithNested.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> bar = Map.of("name", "dog");
        Map<String, Object> foo = Map.of("bar", bar, "happy", true);
        Map<String, Object> context = new HashMap<>();
        context.put("data", foo);

        Object result = MVEL.<Object>map()
                .out(Object.class)
                .expression("((FooWithNested) data).bar().name()")
                .importing(FooWithNested.class, Bar.class)
                .metaModel(model)
                .interpreted()
                .compile()
                .eval(context);

        assertThat(result).isEqualTo("dog");
    }

    @Test
    void requiredPropertyMissingThrows() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Strict", Strict.class, Map.of(
                "id", new PropertyDescriptor("id", "String", Cardinality.SINGLE, true, false)
                                                                        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> context = new HashMap<>();
        context.put("data", Map.of());

        assertThatThrownBy(() -> MVEL.<Object>map()
                                     .out(Object.class)
                                     .expression("((Strict) data).id()")
                                     .importing(Strict.class)
                                     .metaModel(model)
                                     .interpreted()
                                     .compile()
                                     .eval(context))
                .hasRootCauseInstanceOf(TraitPropertyException.class);
    }

    interface Strict {
        String id();
    }
}
