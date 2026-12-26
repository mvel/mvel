package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
        mm.register(new InterfaceSchemaAdapter().fromSource(Employee.class, Employee.class.getName()));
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

    @Test
    void proxiedListRoundTripPreservesDynamicStore() {
        MetaModel mm = buildModel();
        Person alice = new Person("Alice", 30);
        Map<String, Object> aliceStore = new HashMap<>(Map.of("salary", 75000.0, "department", "Eng"));
        Person bob = new Person("Bob", 25);
        Map<String, Object> bobStore = new HashMap<>(Map.of("salary", 80000.0, "department", "Sales"));

        Employee empAlice = (Employee) TraitProxy.create(mm, "Employee", alice, aliceStore);
        Employee empBob = (Employee) TraitProxy.create(mm, "Employee", bob, bobStore);

        List<Object> backing = new ArrayList<>(List.of(empAlice, empBob));
        ProxiedList<Employee> list = new ProxiedList<>(backing, mm, "Employee");

        Employee retrieved = list.get(0);
        assertThat(retrieved.getName()).isEqualTo("Alice");
        assertThat(retrieved.getSalary()).isEqualTo(75000.0);

        Employee retrieved2 = list.get(1);
        assertThat(retrieved2.getName()).isEqualTo("Bob");
        assertThat(retrieved2.getSalary()).isEqualTo(80000.0);
    }

    @Test
    void eagerCastabilityRejectsMissingRequiredDynamicProperty() {
        MetaModel mm = new MetaModel();
        mm.registerAccessor(Person.class, new ReflectiveDataAccessor());
        mm.registerAccessor(Map.class, new MapDataAccessor());
        mm.register(new TypeDescriptor("StrictEmployee", Employee.class, Map.of(
            "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false),
            "age", new PropertyDescriptor("age", "int", Cardinality.SINGLE, false, false),
            "salary", new PropertyDescriptor("salary", "double", Cardinality.SINGLE, true, false),
            "department", new PropertyDescriptor("department", "String", Cardinality.SINGLE, false, false)
        ), List.of()));

        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("department", "Engineering"));

        assertThatThrownBy(() -> TraitProxy.create(mm, "StrictEmployee", person, store))
            .isInstanceOf(TraitPropertyException.class)
            .hasMessageContaining("salary");
    }

    interface MutableEmployee {
        String getName();
        void setName(String name);
        double getSalary();
    }

    static class MutablePerson {
        private String name;
        MutablePerson(String name) { this.name = name; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
    }

    @Test
    void coreSetterDispatchesToCoreMutator() {
        MetaModel mm = new MetaModel();
        mm.registerAccessor(MutablePerson.class, new ReflectiveDataAccessor());
        mm.registerAccessor(Map.class, new MapDataAccessor());
        mm.register(new InterfaceSchemaAdapter().fromSource(MutableEmployee.class, MutableEmployee.class.getName()));

        MutablePerson person = new MutablePerson("Alice");
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0));

        MutableEmployee emp = (MutableEmployee) TraitProxy.create(mm, "MutableEmployee", person, store);
        assertThat(emp.getName()).isEqualTo("Alice");

        emp.setName("Bob");
        assertThat(emp.getName()).isEqualTo("Bob");
        assertThat(person.getName()).isEqualTo("Bob");
    }

    // --- Bare-name getters (non-record classes with accessor-style methods) ---

    interface Contact {
        String name();

        int age();

        String email();
    }

    static class BareNamePerson {
        private final String name;
        private final int    age;

        BareNamePerson(String name, int age) {
                                                 this.name = name;
                                                 this.age  = age;
                                             }

        public String name()                 {return name;}

        public int age()                     {return age;}
    }

    @Test
    void bareNameGetterRoutesToCore() {
        MetaModel mm = new MetaModel();
        mm.registerAccessor(BareNamePerson.class, new ReflectiveDataAccessor());
        mm.registerAccessor(Map.class, new MapDataAccessor());
        mm.register(new InterfaceSchemaAdapter().fromSource(Contact.class, Contact.class.getName()));

        BareNamePerson person     = new BareNamePerson("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("email", "alice@example.com"));

        Contact contact = (Contact) TraitProxy.create(mm, "Contact", person, store);
        assertThat(contact.name()).isEqualTo("Alice");
        assertThat(contact.age()).isEqualTo(30);
        assertThat(contact.email()).isEqualTo("alice@example.com");
    }

    @Test
    void reflectiveAccessorFindsBareNameGetters() {
        ReflectiveDataAccessor accessor = new ReflectiveDataAccessor();
        BareNamePerson         person   = new BareNamePerson("Bob", 25);
        assertThat(accessor.get(person, "name")).isEqualTo("Bob");
        assertThat(accessor.get(person, "age")).isEqualTo(25);
        assertThat(accessor.has(person, "name")).isTrue();
        assertThat(accessor.has(person, "age")).isTrue();
    }

    // --- Supertype property inheritance in RoutingTable ---

    interface Named {
        String getName();
    }

    interface Aged {
        int getAge();
    }

    interface FullProfile extends Named, Aged {
        String getEmail();
    }

    @Test
    void routingTableIncludesSupertypeProperties() {
        MetaModel mm = new MetaModel();
        mm.registerAccessor(Person.class, new ReflectiveDataAccessor());
        mm.registerAccessor(Map.class, new MapDataAccessor());

        TypeDescriptor namedTd = new TypeDescriptor("Named", Named.class,
                                                    Map.of("name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false)),
                                                    List.of());
        TypeDescriptor agedTd = new TypeDescriptor("Aged", Aged.class,
                                                   Map.of("age", new PropertyDescriptor("age", "int", Cardinality.SINGLE, false, false)),
                                                   List.of());
        TypeDescriptor profileTd = new TypeDescriptor("FullProfile", FullProfile.class,
                                                      Map.of("email", new PropertyDescriptor("email", "String", Cardinality.SINGLE, false, false)),
                                                      List.of("Named", "Aged"));

        mm.register(namedTd);
        mm.register(agedTd);
        mm.register(profileTd);

        Person              person = new Person("Alice", 30);
        Map<String, Object> store  = new HashMap<>(Map.of("email", "alice@example.com"));

        FullProfile profile = (FullProfile) TraitProxy.create(mm, "FullProfile", person, store);
        assertThat(profile.getName()).isEqualTo("Alice");
        assertThat(profile.getAge()).isEqualTo(30);
        assertThat(profile.getEmail()).isEqualTo("alice@example.com");
    }


}
