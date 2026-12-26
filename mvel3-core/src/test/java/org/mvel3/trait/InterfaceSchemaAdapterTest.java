package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InterfaceSchemaAdapterTest {

    interface SimpleEmployee {
        String getName();
        boolean isActive();
        void setName(String name);
    }

    interface RecordStyleEmployee {
        String name();
        int age();
        List<String> skills();
    }

    interface WithCommand {
        String name();
        @TraitCommand boolean close();
    }

    interface WithDefault {
        String name();
        default String greeting() { return "Hello, " + name(); }
    }

    @Test
    void javaBeanGetterBecomesReadProperty() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(SimpleEmployee.class, SimpleEmployee.class.getName());
        assertThat(td.name()).isEqualTo("SimpleEmployee");
        assertThat(td.javaType()).isEqualTo(SimpleEmployee.class);

        var nameProp = td.properties().get("name");
        assertThat(nameProp).isNotNull();
        assertThat(nameProp.typeName()).isEqualTo("String");
        assertThat(nameProp.writable()).isTrue();

        var activeProp = td.properties().get("active");
        assertThat(activeProp).isNotNull();
        assertThat(activeProp.typeName()).isEqualTo("boolean");
    }

    @Test
    void recordStyleMethodBecomesProperty() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(RecordStyleEmployee.class, RecordStyleEmployee.class.getName());
        assertThat(td.properties()).containsKeys("name", "age", "skills");
        assertThat(td.properties().get("skills").cardinality()).isEqualTo(Cardinality.LIST);
        assertThat(td.properties().get("skills").typeName()).isEqualTo("String");
    }

    @Test
    void traitCommandMethodExcluded() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(WithCommand.class, WithCommand.class.getName());
        assertThat(td.properties()).containsKey("name");
        assertThat(td.properties()).doesNotContainKey("close");
    }

    @Test
    void defaultMethodExcluded() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(WithDefault.class, WithDefault.class.getName());
        assertThat(td.properties()).containsKey("name");
        assertThat(td.properties()).doesNotContainKey("greeting");
    }

    @Test
    void requiredDefaultsFalse() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(SimpleEmployee.class, SimpleEmployee.class.getName());
        assertThat(td.properties().get("name").required()).isFalse();
    }
}
