package org.mvel3.units;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TupleTypeRegistryTest {

    private final TupleTypeRegistry registry = new TupleTypeRegistry();
    private final ClassLoader       cl       = getClass().getClassLoader();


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

    @Test
    void reifyCachesSameInstance() {
        ReifiedType r1 = registry.reify("(String, Integer)", cl);
        ReifiedType r2 = registry.reify("(String, Integer)", cl);
        assertThat(r1).isSameAs(r2);
    }

    @Test
    void reifyParsesCorrectly() {
        ReifiedType type = registry.reify("Map<String, Integer>", cl);
        assertThat(type.rawType()).isEqualTo(java.util.Map.class);
        assertThat(type.arity()).isEqualTo(2);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
        assertThat(type.typeArg(1).rawType()).isEqualTo(Integer.class);
    }

    @Test
    void reifyInternsKeyBeforeParsing() {
        String      key  = registry.resolve("(String, Boolean)");
        ReifiedType type = registry.reify("(String, Boolean)", cl);
        assertThat(type.signatureKey()).isSameAs(key);
    }

    @Test
    void separateRegistriesReifyIndependently() {
        TupleTypeRegistry other = new TupleTypeRegistry();
        ReifiedType       r1    = registry.reify("List<String>", cl);
        ReifiedType       r2    = other.reify("List<String>", cl);
        assertThat(r1).isEqualTo(r2);
        assertThat(r1).isNotSameAs(r2);
    }
}
