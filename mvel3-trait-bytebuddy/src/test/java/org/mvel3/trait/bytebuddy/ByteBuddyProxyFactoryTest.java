package org.mvel3.trait.bytebuddy;

import org.junit.jupiter.api.Test;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.CoreDynamicProxied;
import org.mvel3.trait.MapDataAccessor;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.ReflectiveDataAccessor;
import org.mvel3.trait.TraitProxied;
import org.mvel3.trait.TraitProxy;
import org.mvel3.trait.TypeDescriptor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ByteBuddyProxyFactoryTest {

    public static abstract class Vehicle {
        public abstract String make();
        public abstract int year();
    }

    @Test
    void proxyAbstractClassDelegatesToMap() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Vehicle", Vehicle.class, Map.of(
                "make", new PropertyDescriptor("make", "String", Cardinality.SINGLE, false, false),
                "year", new PropertyDescriptor("year", "int", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());
        model.setAbstractClassProxyFactory(new ByteBuddyProxyFactory());

        Map<String, Object> data = Map.of("make", "Toyota", "year", 2024);
        Object proxy = TraitProxy.create(model, "Vehicle", data);

        assertThat(proxy).isInstanceOf(Vehicle.class);
        assertThat(proxy).isInstanceOf(TraitProxied.class);
        assertThat(((Vehicle) proxy).make()).isEqualTo("Toyota");
        assertThat(((Vehicle) proxy).year()).isEqualTo(2024);
    }

    @Test
    void proxyClassCachingPreventsDuplicateGeneration() {
        var factory = new ByteBuddyProxyFactory();
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Vehicle", Vehicle.class, Map.of(
                "make", new PropertyDescriptor("make", "String", Cardinality.SINGLE, false, false),
                "year", new PropertyDescriptor("year", "int", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        var accessor = new MapDataAccessor();
        var td = model.getType("Vehicle");
        Object p1 = factory.create(model, td, accessor, Map.of("make", "A", "year", 1));
        Object p2 = factory.create(model, td, accessor, Map.of("make", "B", "year", 2));

        assertThat(p1.getClass()).isSameAs(p2.getClass());
    }

    @Test
    void proxyImplementsTraitProxied() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Vehicle", Vehicle.class, Map.of(
                "make", new PropertyDescriptor("make", "String", Cardinality.SINGLE, false, false),
                "year", new PropertyDescriptor("year", "int", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());
        model.setAbstractClassProxyFactory(new ByteBuddyProxyFactory());

        Map<String, Object> data = Map.of("make", "Honda", "year", 2023);
        Object proxy = TraitProxy.create(model, "Vehicle", data);

        assertThat(((TraitProxied) proxy).traitTarget()).isSameAs(data);
    }

    public static abstract class AbstractEmployee {
        public abstract String getName();
        public abstract double getSalary();
    }

    public static class PersonCore {
        private final String name;
        public PersonCore(String name) { this.name = name; }
        public String getName() { return name; }
    }

    @Test
    void coreDynamicProxyRoutesCorrectly() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("AbstractEmployee", AbstractEmployee.class, Map.of(
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false),
                "salary", new PropertyDescriptor("salary", "double", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.registerAccessor(PersonCore.class, new ReflectiveDataAccessor());
        model.registerAccessor(Map.class, new MapDataAccessor());
        model.setAbstractClassProxyFactory(new ByteBuddyProxyFactory());

        PersonCore core = new PersonCore("Alice");
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0));

        Object proxy = TraitProxy.create(model, "AbstractEmployee", core, store);
        assertThat(proxy).isInstanceOf(AbstractEmployee.class);
        assertThat(proxy).isInstanceOf(CoreDynamicProxied.class);
        assertThat(((AbstractEmployee) proxy).getName()).isEqualTo("Alice");
        assertThat(((AbstractEmployee) proxy).getSalary()).isEqualTo(75000.0);
        assertThat(((CoreDynamicProxied) proxy).traitCore()).isSameAs(core);
        assertThat(((CoreDynamicProxied) proxy).traitDynamicStore()).isSameAs(store);
    }

    public static abstract class AbstractManager {
        public abstract int getAge();
        public abstract Vehicle getCompanyCar();
    }

    @Test
    void coreDynamicProxyCoercesNumbersAndProxiesNestedMaps() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Vehicle", Vehicle.class, Map.of(
                "make", new PropertyDescriptor("make", "String", Cardinality.SINGLE, false, false),
                "year", new PropertyDescriptor("year", "int", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.register(new TypeDescriptor("AbstractManager", AbstractManager.class, Map.of(
                "age", new PropertyDescriptor("age", "int", Cardinality.SINGLE, false, false),
                "companyCar", new PropertyDescriptor("companyCar", "Vehicle", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.registerAccessor(PersonCore.class, new ReflectiveDataAccessor());
        model.registerAccessor(Map.class, new MapDataAccessor());
        model.setAbstractClassProxyFactory(new ByteBuddyProxyFactory());

        Map<String, Object> store = new HashMap<>();
        store.put("age", 42L);
        store.put("companyCar", Map.of("make", "Volvo", "year", 2022));

        AbstractManager proxy = (AbstractManager) TraitProxy.create(model, "AbstractManager",
                new PersonCore("Bob"), store);

        assertThat(proxy.getAge()).isEqualTo(42);
        assertThat(proxy.getCompanyCar()).isInstanceOf(Vehicle.class);
        assertThat(proxy.getCompanyCar().make()).isEqualTo("Volvo");
    }
}
