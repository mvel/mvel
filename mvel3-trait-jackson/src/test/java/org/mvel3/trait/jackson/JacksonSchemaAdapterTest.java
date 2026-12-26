package org.mvel3.trait.jackson;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TypeDescriptor;

import static org.assertj.core.api.Assertions.assertThat;

class JacksonSchemaAdapterTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final JacksonSchemaAdapter adapter = new JacksonSchemaAdapter();

    @Test
    void flatObjectSchema() throws Exception {
        JsonNode schema = MAPPER.readTree("""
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
        assertThat(name.cardinality()).isEqualTo(Cardinality.SINGLE);

        PropertyDescriptor age = td.properties().get("age");
        assertThat(age.typeName()).isEqualTo("Integer");
        assertThat(age.required()).isFalse();

        PropertyDescriptor salary = td.properties().get("salary");
        assertThat(salary.typeName()).isEqualTo("Double");

        PropertyDescriptor active = td.properties().get("active");
        assertThat(active.typeName()).isEqualTo("Boolean");
    }

    @Test
    void namedSchema() throws Exception {
        JsonNode schema = MAPPER.readTree("""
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
    void arrayPropertySchema() throws Exception {
        JsonNode schema = MAPPER.readTree("""
            {
              "title": "Department",
              "type": "object",
              "properties": {
                "name": {"type": "string"},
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
    void nestedObjectPropertySchema() throws Exception {
        JsonNode schema = MAPPER.readTree("""
            {
              "title": "Employee",
              "type": "object",
              "properties": {
                "name": {"type": "string"},
                "address": {
                  "title": "Address",
                  "type": "object",
                  "properties": {
                    "city": {"type": "string"},
                    "zip": {"type": "string"}
                  }
                }
              }
            }
            """);

        TypeDescriptor td = adapter.fromSource(schema);
        PropertyDescriptor address = td.properties().get("address");
        assertThat(address.typeName()).isEqualTo("Address");
        assertThat(address.cardinality()).isEqualTo(Cardinality.SINGLE);
    }

    @Test
    void refToDefsResolvesTypeName() throws Exception {
        JsonNode schema = MAPPER.readTree("""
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

        TypeDescriptor     td      = adapter.fromSource(schema);
        PropertyDescriptor address = td.properties().get("address");
        assertThat(address.typeName()).isEqualTo("Address");
        assertThat(address.cardinality()).isEqualTo(Cardinality.SINGLE);
    }

    @Test
    void refToDefinitionsResolvesTypeName() throws Exception {
        JsonNode schema = MAPPER.readTree("""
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

        TypeDescriptor     td       = adapter.fromSource(schema);
        PropertyDescriptor customer = td.properties().get("customer");
        assertThat(customer.typeName()).isEqualTo("Customer");
    }

    @Test
    void refInArrayItemsResolvesTypeName() throws Exception {
        JsonNode schema = MAPPER.readTree("""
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

        TypeDescriptor     td        = adapter.fromSource(schema);
        PropertyDescriptor employees = td.properties().get("employees");
        assertThat(employees.cardinality()).isEqualTo(Cardinality.LIST);
        assertThat(employees.typeName()).isEqualTo("Employee");
    }

    @Test
    void refWithTitleUsesTitle() throws Exception {
        JsonNode schema = MAPPER.readTree("""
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

        TypeDescriptor     td       = adapter.fromSource(schema);
        PropertyDescriptor location = td.properties().get("location");
        assertThat(location.typeName()).isEqualTo("Location");
    }


}
