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

    @Test
    void lookingUpBareNameGetterDoesNotChangePropertyNames() {
        var accessor = new ReflectiveDataAccessor();
        var ticket = new SupportTicket("Printer on fire");
        var before = java.util.Set.copyOf(accessor.propertyNames(ticket));

        assertThat(accessor.has(ticket, "cancel")).isTrue();
        assertThat(accessor.get(ticket, "priority")).isEqualTo(1);

        assertThat(accessor.propertyNames(ticket)).isEqualTo(before)
                .contains("title").doesNotContain("cancel", "priority");
    }

    @Test
    void bareNameGetterCanBeLookedUpWhileIteratingPropertyNames() {
        var accessor = new ReflectiveDataAccessor();
        var ticket = new SupportTicket("Printer on fire");
        var seen = new java.util.ArrayList<String>();

        for (String property : accessor.propertyNames(ticket)) {
            assertThat(accessor.get(ticket, "priority")).isEqualTo(1);
            seen.add(property);
        }

        assertThat(seen).containsExactlyElementsOf(accessor.propertyNames(ticket));
    }

    /** cancel() looks like a bare-name getter but has a side effect, so it must not be listed as a property. */
    public static class SupportTicket {
        private final String title;
        private boolean cancelled;

        public SupportTicket(String title) { this.title = title; }

        public String getTitle() { return title; }
        public int priority() { return 1; }
        public boolean cancel() { cancelled = true; return cancelled; }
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

    public static class Unordered {
        private Object size;
        public String getZeta() {return "z";}
        public String getMid() {return "m";}
        public boolean isBeta() {return true;}
        public String getAlpha() {return "a";}
        public String getOmega() {return "o";}
        public String getEpsilon() {return "e";}
        public int getSize() {return (int) size;}
        public void setSize(String v) {size = "wrong " + v;}
        public void setSize(int v) {size = v;}
        public void setSize(Object v) {size = "wrong " + v;}
        public void setSize(Integer v) {size = "wrong " + v;}
    }

    @Test
    void reflective_propertiesAreListedByName() {
        // reflection lists the methods in an order that can change from run to run
        assertThat(new ReflectiveDataAccessor().propertyNames(new Unordered()))
                .containsExactly("alpha", "beta", "class", "epsilon", "mid", "omega", "size", "zeta");
    }

    @Test
    void reflective_usesTheSetterThatMatchesTheGetter() {
        Unordered target = new Unordered();
        new ReflectiveDataAccessor().set(target, "size", 3);
        assertThat(target.getSize()).isEqualTo(3);
    }
}
