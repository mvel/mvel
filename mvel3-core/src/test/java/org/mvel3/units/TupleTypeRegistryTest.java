package org.mvel3.units;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TupleTypeRegistryTest {

    private final TupleTypeRegistry registry = new TupleTypeRegistry();

    @Test
    void buildKeyFromClasses() {
        String key = TupleTypeRegistry.buildKey(String.class, Integer.class);
        assertThat(key).isEqualTo("(String, Integer)");
    }

    @Test
    void buildKeyThreeComponents() {
        String key = TupleTypeRegistry.buildKey(String.class, Integer.class, Boolean.class);
        assertThat(key).isEqualTo("(String, Integer, Boolean)");
    }

    @Test
    void resolveDeduplicatesFromClasses() {
        String key1 = registry.resolve(String.class, Integer.class);
        String key2 = registry.resolve(String.class, Integer.class);
        assertThat(key1).isSameAs(key2);
    }

    @Test
    void resolveDeduplicatesFromString() {
        String key1 = registry.resolve("(String, Integer)");
        String key2 = registry.resolve("(String, Integer)");
        assertThat(key1).isSameAs(key2);
    }

    @Test
    void resolveFromClassesAndStringConverge() {
        String fromClasses = registry.resolve(String.class, Integer.class);
        String fromString  = registry.resolve("(String, Integer)");
        assertThat(fromClasses).isSameAs(fromString);
    }

    @Test
    void differentTypesProduceDifferentKeys() {
        String key1 = registry.resolve(String.class, Integer.class);
        String key2 = registry.resolve(Integer.class, String.class);
        assertThat(key1).isNotEqualTo(key2);
    }

    @Test
    void separateRegistriesDeduplicateIndependently() {
        TupleTypeRegistry other = new TupleTypeRegistry();
        String            key1  = registry.resolve(String.class, Integer.class);
        String            key2  = other.resolve(String.class, Integer.class);
        assertThat(key1).isEqualTo(key2);
        assertThat(key1).isNotSameAs(key2);
    }
}
