package org.mvel3.trait.jsonp;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import org.junit.jupiter.api.Test;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TypeDescriptor;

import java.io.StringReader;

import static org.assertj.core.api.Assertions.assertThat;

class JsonPSchemaAdapterTest {

    private final JsonPSchemaAdapter adapter = new JsonPSchemaAdapter();

    private JsonObject parse(String json) {
        return Json.createReader(new StringReader(json)).readObject();
    }

    @Test
    void flatObjectSchema() {
        JsonObject schema = parse("""
            {
              "type": "object",
              "properties": {
                "name": {"type": "string"},
                "age": {"type": "integer"},
                "salary": {"type": "number"},
                "active": {"type": "boolean"}
              },
              "required": ["name"]
            }
            """);

        TypeDescriptor td = adapter.fromSource(schema);
        assertThat(td.name()).isEqualTo("Root");
        assertThat(td.properties()).hasSize(4);

        PropertyDescriptor name = td.properties().get("name");
        assertThat(name.typeName()).isEqualTo("String");
        assertThat(name.required()).isTrue();

        PropertyDescriptor age = td.properties().get("age");
        assertThat(age.typeName()).isEqualTo("Integer");
        assertThat(age.required()).isFalse();
    }

    @Test
    void namedSchema() {
        JsonObject schema = parse("""
            {
              "title": "Employee",
              "type": "object",
              "properties": {
                "name": {"type": "string"}
              }
            }
            """);

        TypeDescriptor td = adapter.fromSource(schema);
        assertThat(td.name()).isEqualTo("Employee");
    }

    @Test
    void arrayPropertySchema() {
        JsonObject schema = parse("""
            {
              "title": "Department",
              "type": "object",
              "properties": {
                "tags": {
                  "type": "array",
                  "items": {"type": "string"}
                }
              }
            }
            """);

        TypeDescriptor td = adapter.fromSource(schema);
        PropertyDescriptor tags = td.properties().get("tags");
        assertThat(tags.cardinality()).isEqualTo(Cardinality.LIST);
        assertThat(tags.typeName()).isEqualTo("String");
    }

    @Test
    void nestedObjectPropertySchema() {
        JsonObject schema = parse("""
            {
              "title": "Employee",
              "type": "object",
              "properties": {
                "address": {
                  "title": "Address",
                  "type": "object",
                  "properties": {
                    "city": {"type": "string"}
                  }
                }
              }
            }
            """);

        TypeDescriptor td = adapter.fromSource(schema);
        PropertyDescriptor address = td.properties().get("address");
        assertThat(address.typeName()).isEqualTo("Address");
    }
}
