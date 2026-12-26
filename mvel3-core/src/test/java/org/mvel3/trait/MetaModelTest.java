package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MetaModelTest {

    @Test
    void registerAndLookupByName() {
        var model = new MetaModel();
        var td = new TypeDescriptor("Person", null, Map.of(
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false)
        ), List.of());
        model.register(td);
        assertThat(model.getType("Person")).isSameAs(td);
    }

    @Test
    void registerDuplicateNameThrows() {
        var model = new MetaModel();
        var td1 = new TypeDescriptor("Person", null, Map.of(), List.of());
        var td2 = new TypeDescriptor("Person", null, Map.of(), List.of());
        model.register(td1);
        assertThatThrownBy(() -> model.register(td2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void supertypesMustBeRegisteredFirst() {
        var model = new MetaModel();
        var employee = new TypeDescriptor("Employee", null, Map.of(), List.of("Person"));
        assertThatThrownBy(() -> model.register(employee))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void isSubtypeWalksHierarchy() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("Person", null, Map.of(), List.of()));
        model.register(new TypeDescriptor("Employee", null, Map.of(), List.of("Person")));
        model.register(new TypeDescriptor("Manager", null, Map.of(), List.of("Employee")));

        assertThat(model.isSubtype("Manager", "Person")).isTrue();
        assertThat(model.isSubtype("Person", "Manager")).isFalse();
        assertThat(model.isSubtype("Manager", "Manager")).isTrue();
    }

    @Test
    void findPropertyWalksSupertypeChain() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("Person", null, Map.of(
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false)
        ), List.of()));
        model.register(new TypeDescriptor("Employee", null, Map.of(
                "salary", new PropertyDescriptor("salary", "double", Cardinality.SINGLE, false, true)
        ), List.of("Person")));

        assertThat(model.findProperty("Employee", "salary").name()).isEqualTo("salary");
        assertThat(model.findProperty("Employee", "name").name()).isEqualTo("name");
        assertThat(model.findProperty("Employee", "missing")).isNull();
    }

    @Test
    void findPropertyChildShadowsParent() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("Base", null, Map.of(
                "x", new PropertyDescriptor("x", "String", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.register(new TypeDescriptor("Child", null, Map.of(
                "x", new PropertyDescriptor("x", "int", Cardinality.SINGLE, true, true)
        ), List.of("Base")));

        assertThat(model.findProperty("Child", "x").typeName()).isEqualTo("int");
    }

    @Test
    void findAccessorResolutionOrder() {
        var model = new MetaModel();
        var mapAccessor = new MapDataAccessor();
        model.registerAccessor(Map.class, mapAccessor);

        Map<String, Object> map = new HashMap<>();
        assertThat(model.findAccessor(map)).isSameAs(mapAccessor);
        assertThat(model.findAccessor("not a map")).isNull();
    }

    @Test
    void collectJavaInterfacesFromHierarchy() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("Person", Person.class, Map.of(), List.of()));
        model.register(new TypeDescriptor("Employee", Employee.class, Map.of(), List.of("Person")));

        List<Class<?>> ifaces = model.collectJavaInterfaces("Employee");
        assertThat(ifaces).contains(Employee.class, Person.class);
    }

    @Test
    void linkJavaTypeAssociatesClassWithExistingTypeDescriptor() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("com.example.Employee", null,
                                          Map.of("name", new PropertyDescriptor("name", "java.lang.String",
                                                                                Cardinality.SINGLE, true, true)),
                                          List.of()));

        assertThat(model.getType("com.example.Employee").javaType()).isNull();

        model.linkJavaType("com.example.Employee", java.io.Serializable.class);

        TypeDescriptor linked = model.getType("com.example.Employee");
        assertThat(linked.javaType()).isEqualTo(java.io.Serializable.class);
        assertThat(linked.name()).isEqualTo("com.example.Employee");
        assertThat(linked.properties()).containsKey("name");
        assertThat(model.getTypeForClass(java.io.Serializable.class)).isNotNull();
        assertThat(model.getTypeForClass(java.io.Serializable.class).name())
                .isEqualTo("com.example.Employee");
    }

    @Test
    void linkJavaTypeThrowsForUnknownType() {
        var model = new MetaModel();
        assertThatThrownBy(() -> model.linkJavaType("unknown", java.io.Serializable.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not registered");
    }

    @Test
    void linkJavaTypeThrowsIfAlreadyLinked() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("com.example.Foo", Runnable.class,
                                          Map.of(), List.of()));
        assertThatThrownBy(() -> model.linkJavaType("com.example.Foo", java.io.Serializable.class))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already has javaType");
    }


    interface Person {
        String name();
    }

    interface Employee extends Person {
        String department();
    }
}
