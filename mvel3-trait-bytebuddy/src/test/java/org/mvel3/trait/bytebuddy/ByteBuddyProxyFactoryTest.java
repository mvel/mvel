package org.mvel3.trait.bytebuddy;

import org.junit.jupiter.api.Test;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.MapDataAccessor;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TraitProxied;
import org.mvel3.trait.TraitProxy;
import org.mvel3.trait.TypeDescriptor;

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
}
