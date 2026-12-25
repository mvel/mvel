package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DataAccessorTest {

    @Test
    void mapAccessorGetAndSet() {
        var accessor = new MapDataAccessor();
        Map<String, Object> map = new HashMap<>(Map.of("name", "Alice"));

        assertThat(accessor.get(map, "name")).isEqualTo("Alice");
        accessor.set(map, "age", 30);
        assertThat(accessor.get(map, "age")).isEqualTo(30);
    }

    @Test
    void mapAccessorHasAndPropertyNames() {
        var accessor = new MapDataAccessor();
        Map<String, Object> map = new HashMap<>(Map.of("name", "Alice", "active", true));

        assertThat(accessor.has(map, "name")).isTrue();
        assertThat(accessor.has(map, "missing")).isFalse();
        assertThat(accessor.propertyNames(map)).containsExactlyInAnyOrder("name", "active");
    }

    @Test
    void mapAccessorDistinguishesAbsentFromNull() {
        var accessor = new MapDataAccessor();
        Map<String, Object> map = new HashMap<>();
        map.put("present", null);

        assertThat(accessor.has(map, "present")).isTrue();
        assertThat(accessor.get(map, "present")).isNull();
        assertThat(accessor.has(map, "absent")).isFalse();
    }

    @Test
    void reflectiveAccessorGetAndSet() {
        var accessor = new ReflectiveDataAccessor();
        var person = new TestPerson("Alice", 30);

        assertThat(accessor.get(person, "name")).isEqualTo("Alice");
        accessor.set(person, "name", "Bob");
        assertThat(accessor.get(person, "name")).isEqualTo("Bob");
    }

    @Test
    void reflectiveAccessorHas() {
        var accessor = new ReflectiveDataAccessor();
        var person = new TestPerson("Alice", 30);

        assertThat(accessor.has(person, "name")).isTrue();
        assertThat(accessor.has(person, "nonexistent")).isFalse();
    }

    @Test
    void reflectiveAccessorBareNameGetters() {
        var accessor = new ReflectiveDataAccessor();
        var fluent = new FluentPerson();

        assertThat(accessor.has(fluent, "name")).isTrue();
        assertThat(accessor.get(fluent, "name")).isEqualTo("Alice");
        assertThat(accessor.get(fluent, "active")).isEqualTo(true);
        assertThat(accessor.propertyNames(fluent)).containsExactlyInAnyOrder("name", "active");
    }

    @Test
    void reflectiveAccessorRecordAndDerivedGetters() {
        var accessor = new ReflectiveDataAccessor();
        var person = new PersonRecord("Alice", 30);

        assertThat(accessor.get(person, "name")).isEqualTo("Alice");
        assertThat(accessor.get(person, "label")).isEqualTo("Alice:30");
        assertThat(accessor.propertyNames(person))
                .containsExactlyInAnyOrder("name", "age", "label");
    }

    public record PersonRecord(String name, int age) {
        public String getLabel() { return name + ":" + age; }
    }

    public static class FluentPerson {
        public String name() { return "Alice"; }
        public boolean active() { return true; }
    }

    public static class TestPerson {
        private String name;
        private int age;

        public TestPerson(String name, int age) {
            this.name = name;
            this.age = age;
        }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public int getAge() { return age; }
        public void setAge(int age) { this.age = age; }
    }
}
