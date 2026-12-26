package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ProxiedListTest {

    interface Item {
        String name();
    }

    @Test
    void lazyProxiesElementsOnGet() {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Item.class, Item.class.getName()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        List<Object> backing = new ArrayList<>(List.of(
                Map.of("name", "Widget"),
                Map.of("name", "Gadget")
        ));

        var proxied = new ProxiedList<Item>(backing, model, "Item");
        assertThat(proxied.get(0).name()).isEqualTo("Widget");
        assertThat(proxied.get(1).name()).isEqualTo("Gadget");
        assertThat(proxied).hasSize(2);
    }

    @Test
    void writeThroughViaSet() {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Item.class, Item.class.getName()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        List<Object> backing = new ArrayList<>(List.of(
                Map.of("name", "Widget")
        ));

        var proxied = new ProxiedList<Item>(backing, model, "Item");
        Map<String, Object> replacement = Map.of("name", "Replacement");
        proxied.set(0, replacement);
        assertThat(proxied.get(0).name()).isEqualTo("Replacement");
    }

    @Test
    void nullElementPassesThrough() {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Item.class, Item.class.getName()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        List<Object> backing = new ArrayList<>();
        backing.add(null);

        var proxied = new ProxiedList<Item>(backing, model, "Item");
        assertThat(proxied.get(0)).isNull();
    }

    @Test
    void sizeReflectsBacking() {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Item.class, Item.class.getName()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        List<Object> backing = new ArrayList<>(List.of(
                Map.of("name", "A"),
                Map.of("name", "B"),
                Map.of("name", "C")
        ));

        var proxied = new ProxiedList<Item>(backing, model, "Item");
        assertThat(proxied).hasSize(3);
    }
}
