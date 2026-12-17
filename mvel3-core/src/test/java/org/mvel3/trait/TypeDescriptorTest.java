package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TypeDescriptorTest {

    @Test
    void typeDescriptorEnforcesImmutableProperties() {
        Map<String, PropertyDescriptor> props = new HashMap<>();
        props.put("name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false));
        TypeDescriptor td = new TypeDescriptor("Person", null, props, List.of());

        assertThatThrownBy(() -> td.properties().put("age",
                new PropertyDescriptor("age", "int", Cardinality.SINGLE, false, true)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void typeDescriptorEnforcesImmutableSupertypes() {
        List<String> supers = new ArrayList<>(List.of("Person"));
        TypeDescriptor td = new TypeDescriptor("Employee", null, Map.of(), supers);

        assertThatThrownBy(() -> td.supertypes().add("Manager"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void typeDescriptorDefensiveCopyPreventsExternalMutation() {
        Map<String, PropertyDescriptor> props = new HashMap<>();
        props.put("name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false));
        TypeDescriptor td = new TypeDescriptor("Person", null, props, List.of());

        props.put("injected", new PropertyDescriptor("injected", "String", Cardinality.SINGLE, false, false));
        assertThat(td.properties()).doesNotContainKey("injected");
    }

    @Test
    void traitPropertyExceptionCarriesContext() {
        var ex = new TraitPropertyException("salary", "Employee",
                Map.of("name", "Alice"));
        assertThat(ex.propertyName()).isEqualTo("salary");
        assertThat(ex.typeName()).isEqualTo("Employee");
        assertThat(ex.target()).isInstanceOf(Map.class);
        assertThat(ex.getMessage()).contains("salary").contains("Employee");
    }

    @Test
    void propertyDescriptorWritableFlag() {
        var ro = new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false);
        var rw = new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, true);
        assertThat(ro.writable()).isFalse();
        assertThat(rw.writable()).isTrue();
    }
}
