package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TraitProxyTest {

    interface Employee {
        String name();
        int age();
        boolean isActive();
    }

    interface Department {
        String name();
    }

    interface EmployeeWithDept {
        String name();
        Department department();
    }

    @Test
    void proxyDelegatesGettersToMap() {
        MetaModel model = buildModel();
        Map<String, Object> map = Map.of("name", "Alice", "age", 30, "active", true);

        Employee emp = (Employee) TraitProxy.create(model, "Employee", map);
        assertThat(emp.name()).isEqualTo("Alice");
        assertThat(emp.age()).isEqualTo(30);
        assertThat(emp.isActive()).isTrue();
    }

    @Test
    void proxyNestedAutoProxy() {
        MetaModel model = new MetaModel();
        var adapter = new InterfaceSchemaAdapter();
        model.register(adapter.fromSource(Department.class, Department.class.getName()));
        model.register(adapter.fromSource(EmployeeWithDept.class, EmployeeWithDept.class.getName()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> dept = Map.of("name", "Engineering");
        Map<String, Object> emp = Map.of("name", "Alice", "department", dept);

        EmployeeWithDept proxy = (EmployeeWithDept) TraitProxy.create(model, "EmployeeWithDept", emp);
        assertThat(proxy.name()).isEqualTo("Alice");
        assertThat(proxy.department().name()).isEqualTo("Engineering");
    }

    @Test
    void proxyNullTargetReturnsNull() {
        MetaModel model = buildModel();
        assertThat(TraitProxy.create(model, "Employee", null)).isNull();
    }

    @Test
    void proxyNoAccessorThrowsConfigException() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Foo", null, Map.of(), java.util.List.of()));

        assertThatThrownBy(() -> TraitProxy.create(model, "Foo", "a string"))
                .isInstanceOf(TraitConfigurationException.class);
    }

    @Test
    void metaModelOnlyTypeReturnsTraitView() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Thing", null, Map.of(
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false)
        ), java.util.List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Object result = TraitProxy.create(model, "Thing", Map.of("name", "test"));
        assertThat(result).isInstanceOf(TraitView.class);
    }

    @Test
    void proxyToStringAndEqualsAndHashCode() {
        MetaModel model = buildModel();
        Map<String, Object> map = Map.of("name", "Alice", "age", 30, "active", true);

        Employee emp1 = (Employee) TraitProxy.create(model, "Employee", map);
        Employee emp2 = (Employee) TraitProxy.create(model, "Employee", map);
        assertThat(emp1.toString()).contains("Employee");
        assertThat(emp1).isEqualTo(emp2);
        assertThat(emp1.hashCode()).isEqualTo(emp2.hashCode());
    }

    @Test
    void proxyImplementsTraitProxied() {
        MetaModel model = buildModel();
        Map<String, Object> map = Map.of("name", "Alice", "age", 30, "active", true);

        Object proxy = TraitProxy.create(model, "Employee", map);
        assertThat(proxy).isInstanceOf(TraitProxied.class);
        assertThat(((TraitProxied) proxy).traitTarget()).isSameAs(map);
    }

    private MetaModel buildModel() {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Employee.class, Employee.class.getName()));
        model.registerAccessor(Map.class, new MapDataAccessor());
        return model;
    }
}
