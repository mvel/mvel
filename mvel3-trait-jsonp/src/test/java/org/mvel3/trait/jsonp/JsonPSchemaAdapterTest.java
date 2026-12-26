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

        TypeDescriptor td = adapter.fromSource(schema, "com.example.TestType");
        assertThat(td.name()).isEqualTo("com.example.TestType");
        assertThat(td.properties()).hasSize(4);

        PropertyDescriptor name = td.properties().get("name");
        assertThat(name.typeName()).isEqualTo("java.lang.String");
        assertThat(name.required()).isTrue();

        PropertyDescriptor age = td.properties().get("age");
        assertThat(age.typeName()).isEqualTo("java.lang.Integer");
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

        TypeDescriptor td = adapter.fromSource(schema, "com.example.TestType");
        assertThat(td.name()).isEqualTo("com.example.TestType");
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

        TypeDescriptor td = adapter.fromSource(schema, "com.example.TestType");
        PropertyDescriptor tags = td.properties().get("tags");
        assertThat(tags.cardinality()).isEqualTo(Cardinality.LIST);
        assertThat(tags.typeName()).isEqualTo("java.lang.String");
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

        TypeDescriptor td = adapter.fromSource(schema, "com.example.TestType");
        PropertyDescriptor address = td.properties().get("address");
        assertThat(address.typeName()).isEqualTo("Address");
    }

    @Test
    void refToDefsResolvesTypeName() {
        JsonObject schema = parse("""
                                  {
                                    "title": "Employee",
                                    "type": "object",
                                    "properties": {
                                      "name": {"type": "string"},
                                      "address": {"$ref": "#/$defs/Address"}
                                    },
                                    "$defs": {
                                      "Address": {
                                        "type": "object",
                                        "properties": {
                                          "city": {"type": "string"},
                                          "zip": {"type": "string"}
                                        }
                                      }
                                    }
                                  }
                                  """);

        TypeDescriptor     td      = adapter.fromSource(schema, "com.example.TestType");
        PropertyDescriptor address = td.properties().get("address");
        assertThat(address.typeName()).isEqualTo("Address");
        assertThat(address.cardinality()).isEqualTo(Cardinality.SINGLE);
    }

    @Test
    void refToDefinitionsResolvesTypeName() {
        JsonObject schema = parse("""
                                  {
                                    "title": "Order",
                                    "type": "object",
                                    "properties": {
                                      "customer": {"$ref": "#/definitions/Customer"}
                                    },
                                    "definitions": {
                                      "Customer": {
                                        "type": "object",
                                        "properties": {
                                          "name": {"type": "string"}
                                        }
                                      }
                                    }
                                  }
                                  """);

        TypeDescriptor     td       = adapter.fromSource(schema, "com.example.TestType");
        PropertyDescriptor customer = td.properties().get("customer");
        assertThat(customer.typeName()).isEqualTo("Customer");
    }

    @Test
    void refInArrayItemsResolvesTypeName() {
        JsonObject schema = parse("""
                                  {
                                    "title": "Department",
                                    "type": "object",
                                    "properties": {
                                      "employees": {
                                        "type": "array",
                                        "items": {"$ref": "#/$defs/Employee"}
                                      }
                                    },
                                    "$defs": {
                                      "Employee": {
                                        "type": "object",
                                        "properties": {
                                          "name": {"type": "string"}
                                        }
                                      }
                                    }
                                  }
                                  """);

        TypeDescriptor     td        = adapter.fromSource(schema, "com.example.TestType");
        PropertyDescriptor employees = td.properties().get("employees");
        assertThat(employees.cardinality()).isEqualTo(Cardinality.LIST);
        assertThat(employees.typeName()).isEqualTo("Employee");
    }

    @Test
    void refWithTitleUsesTitle() {
        JsonObject schema = parse("""
                                  {
                                    "type": "object",
                                    "properties": {
                                      "location": {"$ref": "#/$defs/Loc"}
                                    },
                                    "$defs": {
                                      "Loc": {
                                        "title": "Location",
                                        "type": "object",
                                        "properties": {
                                          "lat": {"type": "number"},
                                          "lon": {"type": "number"}
                                        }
                                      }
                                    }
                                  }
                                  """);

        TypeDescriptor     td       = adapter.fromSource(schema, "com.example.TestType");
        PropertyDescriptor location = td.properties().get("location");
        assertThat(location.typeName()).isEqualTo("Location");
    }


}
