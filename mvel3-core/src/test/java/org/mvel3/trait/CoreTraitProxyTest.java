package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CoreTraitProxyTest {

    interface Employee {
        String getName();
        int getAge();
        double getSalary();
        String getDepartment();
    }

    static class Person {
        private final String name;
        private final int age;
        Person(String name, int age) { this.name = name; this.age = age; }
        public String getName() { return name; }
        public int getAge() { return age; }
    }

    private MetaModel buildModel() {
        MetaModel mm = new MetaModel();
        mm.registerAccessor(Person.class, new ReflectiveDataAccessor());
        mm.registerAccessor(Map.class, new MapDataAccessor());
        mm.register(new InterfaceSchemaAdapter().fromSource(Employee.class));
        return mm;
    }

    @Test
    void corePropertyRoutesToGetter() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp.getName()).isEqualTo("Alice");
        assertThat(emp.getAge()).isEqualTo(30);
    }

    @Test
    void dynamicPropertyRoutesToStore() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp.getSalary()).isEqualTo(75000.0);
        assertThat(emp.getDepartment()).isEqualTo("Engineering");
    }

    @Test
    void coreWinsOnDuplicate() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of(
            "salary", 75000.0, "department", "Engineering",
            "name", "Bob"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp.getName()).isEqualTo("Alice");
    }

    @Test
    void nullDynamicStoreThrows() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);

        assertThatThrownBy(() -> TraitProxy.create(mm, "Employee", person, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("dynamicStore must not be null");
    }

    @Test
    void traitTargetReturnsCore() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(((TraitProxied) emp).traitTarget()).isSameAs(person);
    }

    @Test
    void coreDynamicProxiedExposesReferences() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp).isInstanceOf(CoreDynamicProxied.class);
        CoreDynamicProxied cdp = (CoreDynamicProxied) emp;
        assertThat(cdp.traitCore()).isSameAs(person);
        assertThat(cdp.traitDynamicStore()).isSameAs(store);
    }

    @Test
    void equalityFollowsCore() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store1 = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));
        Map<String, Object> store2 = new HashMap<>(Map.of("salary", 90000.0, "department", "Sales"));

        Employee emp1 = (Employee) TraitProxy.create(mm, "Employee", person, store1);
        Employee emp2 = (Employee) TraitProxy.create(mm, "Employee", person, store2);

        assertThat(emp1).isEqualTo(emp2);
        assertThat(emp1.hashCode()).isEqualTo(emp2.hashCode());
    }

    @Test
    void routingTableCachedPerCoreClass() {
        MetaModel mm = buildModel();

        RoutingTable rt1 = mm.getOrBuildRoutingTable(mm.getType("Employee"), Person.class);
        RoutingTable rt2 = mm.getOrBuildRoutingTable(mm.getType("Employee"), Person.class);
        assertThat(rt1).isSameAs(rt2);
    }

    @Test
    void dynamicWriteThrough() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp.getSalary()).isEqualTo(75000.0);

        store.put("salary", 90000.0);
        assertThat(emp.getSalary()).isEqualTo(90000.0);
    }

    @Test
    void missingOptionalDynamicPropertyReturnsDefault() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp.getSalary()).isEqualTo(0.0);
        assertThat(emp.getDepartment()).isEqualTo("Engineering");
    }

    @Test
    void toStringIncludesTypeName() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Eng"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp.toString()).startsWith("Employee@");
    }
}
