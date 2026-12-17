package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.IdentityHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SubjectKeyedMapDataAccessorTest {

    @Test
    void getAndSetBySubject() {
        Map<Object, Map<String, Object>> store = new IdentityHashMap<>();
        SubjectKeyedMapDataAccessor accessor = new SubjectKeyedMapDataAccessor(store);

        Object subject = new Object();
        accessor.set(subject, "salary", 75000.0);

        assertThat(accessor.get(subject, "salary")).isEqualTo(75000.0);
        assertThat(accessor.has(subject, "salary")).isTrue();
        assertThat(accessor.has(subject, "missing")).isFalse();
    }

    @Test
    void differentSubjectsIsolated() {
        Map<Object, Map<String, Object>> store = new IdentityHashMap<>();
        SubjectKeyedMapDataAccessor accessor = new SubjectKeyedMapDataAccessor(store);

        Object alice = new Object();
        Object bob = new Object();
        accessor.set(alice, "salary", 75000.0);
        accessor.set(bob, "salary", 80000.0);

        assertThat(accessor.get(alice, "salary")).isEqualTo(75000.0);
        assertThat(accessor.get(bob, "salary")).isEqualTo(80000.0);
    }

    @Test
    void missingSubjectReturnsNull() {
        Map<Object, Map<String, Object>> store = new IdentityHashMap<>();
        SubjectKeyedMapDataAccessor accessor = new SubjectKeyedMapDataAccessor(store);

        assertThat(accessor.get(new Object(), "salary")).isNull();
        assertThat(accessor.has(new Object(), "salary")).isFalse();
        assertThat(accessor.propertyNames(new Object())).isEmpty();
    }

    @Test
    void propertyNamesReturnsSubjectKeys() {
        Map<Object, Map<String, Object>> store = new IdentityHashMap<>();
        SubjectKeyedMapDataAccessor accessor = new SubjectKeyedMapDataAccessor(store);

        Object subject = new Object();
        accessor.set(subject, "salary", 75000.0);
        accessor.set(subject, "department", "Eng");

        assertThat(accessor.propertyNames(subject)).containsExactlyInAnyOrder("salary", "department");
    }
}
