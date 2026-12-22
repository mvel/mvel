package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DataAccessorProviderTest {

    public interface Employee {
        String getName();
        int getAge();
    }

    public interface Department {
        String getName();
        Employee getManager();
        List<Employee> getStaff();
    }

    public static class FakeDocument {
        private final Map<String, Object> data;

        public FakeDocument(Map<String, Object> data) {
            this.data = data;
        }

        public Map<String, Object> data() {
            return data;
        }
    }

    public static class FakeDocumentAccessor implements DataAccessor {
        @Override
        @SuppressWarnings("unchecked")
        public Object get(Object target, String property) {
            Object value = ((FakeDocument) target).data().get(property);
            if (value instanceof Map<?, ?> m) {
                return new FakeDocument((Map<String, Object>) m);
            }
            if (value instanceof List<?> list) {
                return list.stream()
                    .map(e -> e instanceof Map<?, ?> m ? new FakeDocument((Map<String, Object>) m) : e)
                    .toList();
            }
            return value;
        }

        @Override
        public void set(Object target, String property, Object value) {
            ((FakeDocument) target).data().put(property, value);
        }

        @Override
        public boolean has(Object target, String property) {
            return ((FakeDocument) target).data().containsKey(property);
        }

        @Override
        public Set<String> propertyNames(Object target) {
            return ((FakeDocument) target).data().keySet();
        }
    }

    @Test
    void autoCastWorksWithNonMapAccessor() {
        FakeDocument doc = new FakeDocument(Map.of("name", "Alice", "age", 30));
        Object proxy = TraitProxy.autoCast(Employee.class, doc);
        assertThat(proxy).isNotNull();
        assertThat(proxy).isInstanceOf(Employee.class);
        Employee emp = (Employee) proxy;
        assertThat(emp.getName()).isEqualTo("Alice");
        assertThat(emp.getAge()).isEqualTo(30);
    }

    @Test
    void autoCastNestedNonMapObjectProxied() {
        FakeDocument doc = new FakeDocument(Map.of(
            "name", "Engineering",
            "manager", Map.of("name", "Bob", "age", 42)
        ));
        Object proxy = TraitProxy.autoCast(Department.class, doc);
        assertThat(proxy).isNotNull();
        Department dept = (Department) proxy;
        assertThat(dept.getName()).isEqualTo("Engineering");
        assertThat(dept.getManager()).isNotNull();
        assertThat(dept.getManager().getName()).isEqualTo("Bob");
    }

    @Test
    void autoCastListPropertyElementsProxied() {
        FakeDocument doc = new FakeDocument(Map.of(
            "name", "Engineering",
            "manager", Map.of("name", "Bob", "age", 42),
            "staff", List.of(
                Map.of("name", "Alice", "age", 30),
                Map.of("name", "Charlie", "age", 25)
            )
        ));
        Object proxy = TraitProxy.autoCast(Department.class, doc);
        assertThat(proxy).isNotNull();
        Department dept = (Department) proxy;
        assertThat(dept.getStaff()).hasSize(2);
        assertThat(dept.getStaff().get(0).getName()).isEqualTo("Alice");
        assertThat(dept.getStaff().get(1).getName()).isEqualTo("Charlie");
    }

    @Test
    void existingMapAutoCastStillWorks() {
        Map<String, Object> map = Map.of("name", "Alice", "age", 30);
        Object proxy = TraitProxy.autoCast(Employee.class, map);
        assertThat(proxy).isNotNull();
        Employee emp = (Employee) proxy;
        assertThat(emp.getName()).isEqualTo("Alice");
        assertThat(emp.getAge()).isEqualTo(30);
    }
}
