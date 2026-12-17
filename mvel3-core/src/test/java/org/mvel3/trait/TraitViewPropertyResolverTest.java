package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TraitViewPropertyResolverTest {

    @Test
    void resolvesPropertyOnTraitView() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Thing", null, Map.of(
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        var view = new TraitView(Map.of("name", "test"), model.getType("Thing"), new MapDataAccessor());
        var resolver = new TraitViewPropertyResolver(model);

        assertThat(resolver.canResolve(view, "name")).isTrue();
        assertThat(resolver.resolve(view, "name")).isEqualTo("test");
    }

    @Test
    void cannotResolveMissingProperty() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Thing", null, Map.of(
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false)
        ), List.of()));

        var view = new TraitView(Map.of("name", "test"), model.getType("Thing"), new MapDataAccessor());
        var resolver = new TraitViewPropertyResolver(model);

        assertThat(resolver.canResolve(view, "undeclared")).isFalse();
    }

    @Test
    void throwsForMissingRequiredProperty() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Strict", null, Map.of(
                "id", new PropertyDescriptor("id", "String", Cardinality.SINGLE, true, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        var view = new TraitView(Map.of(), model.getType("Strict"), new MapDataAccessor());
        var resolver = new TraitViewPropertyResolver(model);

        assertThat(resolver.canResolve(view, "id")).isTrue();
        assertThatThrownBy(() -> resolver.resolve(view, "id"))
                .isInstanceOf(TraitPropertyException.class);
    }

    @Test
    void returnsNullForMissingOptionalProperty() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Loose", null, Map.of(
                "note", new PropertyDescriptor("note", "String", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        var view = new TraitView(Map.of(), model.getType("Loose"), new MapDataAccessor());
        var resolver = new TraitViewPropertyResolver(model);

        assertThat(resolver.canResolve(view, "note")).isTrue();
        assertThat(resolver.resolve(view, "note")).isNull();
    }

    @Test
    void doesNotResolveNonTraitViewTargets() {
        MetaModel model = new MetaModel();
        var resolver = new TraitViewPropertyResolver(model);

        assertThat(resolver.canResolve("plain string", "length")).isFalse();
    }
}
