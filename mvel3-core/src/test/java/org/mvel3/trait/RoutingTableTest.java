package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RoutingTableTest {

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

    @Test
    void corePropertiesMarkedAsHardFields() {
        MetaModel mm = new MetaModel();
        InterfaceSchemaAdapter adapter = new InterfaceSchemaAdapter();
        mm.register(adapter.fromSource(Employee.class, Employee.class.getName()));

        RoutingTable rt = RoutingTable.build(
            mm.getType("Employee"), Person.class,
            mm.collectJavaInterfaces("Employee"));

        assertThat(rt.isCore(rt.getOrdinal("name"))).isTrue();
        assertThat(rt.isCore(rt.getOrdinal("age"))).isTrue();
        assertThat(rt.isCore(rt.getOrdinal("salary"))).isFalse();
        assertThat(rt.isCore(rt.getOrdinal("department"))).isFalse();
    }

    @Test
    void methodOrdinalLookupByIdentity() throws Exception {
        MetaModel mm = new MetaModel();
        InterfaceSchemaAdapter adapter = new InterfaceSchemaAdapter();
        mm.register(adapter.fromSource(Employee.class, Employee.class.getName()));

        RoutingTable rt = RoutingTable.build(
            mm.getType("Employee"), Person.class,
            mm.collectJavaInterfaces("Employee"));

        Method getName = Employee.class.getMethod("getName");
        int ordinal = rt.getOrdinal(getName);
        assertThat(rt.propertyNames()[ordinal]).isEqualTo("name");
        assertThat(rt.isCore(ordinal)).isTrue();
    }

    @Test
    void allPropertiesHaveOrdinals() {
        MetaModel mm = new MetaModel();
        mm.register(new InterfaceSchemaAdapter().fromSource(Employee.class, Employee.class.getName()));

        RoutingTable rt = RoutingTable.build(
            mm.getType("Employee"), Person.class,
            mm.collectJavaInterfaces("Employee"));

        assertThat(rt.size()).isEqualTo(4);
        assertThat(rt.getOrdinal("name")).isGreaterThanOrEqualTo(0);
        assertThat(rt.getOrdinal("age")).isGreaterThanOrEqualTo(0);
        assertThat(rt.getOrdinal("salary")).isGreaterThanOrEqualTo(0);
        assertThat(rt.getOrdinal("department")).isGreaterThanOrEqualTo(0);
    }

    @Test
    void unknownPropertyReturnsNegativeOrdinal() {
        MetaModel mm = new MetaModel();
        mm.register(new InterfaceSchemaAdapter().fromSource(Employee.class, Employee.class.getName()));

        RoutingTable rt = RoutingTable.build(
            mm.getType("Employee"), Person.class,
            mm.collectJavaInterfaces("Employee"));

        assertThat(rt.getOrdinal("nonExistent")).isLessThan(0);
    }

    @Test
    void noCoreClassMeansAllDynamic() {
        MetaModel mm = new MetaModel();
        mm.register(new InterfaceSchemaAdapter().fromSource(Employee.class, Employee.class.getName()));

        RoutingTable rt = RoutingTable.build(
            mm.getType("Employee"), Object.class,
            mm.collectJavaInterfaces("Employee"));

        for (int i = 0; i < rt.size(); i++) {
            assertThat(rt.isCore(i)).isFalse();
        }
    }
}
