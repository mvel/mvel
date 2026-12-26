package org.mvel3.trait.jackson;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.mvel3.trait.TraitProxy;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JacksonIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public interface Employee {
        String getName();
        int getAge();
        boolean isActive();
    }

    public interface Address {
        String getCity();
        String getZip();
    }

    public interface Department {
        String getName();
        Employee getManager();
        Address getLocation();
        List<Employee> getStaff();
    }

    @Test
    void autoCastJsonNodeToInterface() {
        ObjectNode node = MAPPER.createObjectNode()
            .put("name", "Alice")
            .put("age", 30)
            .put("active", true);

        Object proxy = TraitProxy.autoCast(Employee.class, node);
        assertThat(proxy).isInstanceOf(Employee.class);

        Employee emp = (Employee) proxy;
        assertThat(emp.getName()).isEqualTo("Alice");
        assertThat(emp.getAge()).isEqualTo(30);
        assertThat(emp.isActive()).isTrue();
    }

    @Test
    void nestedJsonObjectAutoProxied() {
        ObjectNode location = MAPPER.createObjectNode()
            .put("city", "London")
            .put("zip", "EC2A");
        ObjectNode manager = MAPPER.createObjectNode()
            .put("name", "Bob")
            .put("age", 42)
            .put("active", true);
        ObjectNode dept = MAPPER.createObjectNode()
            .put("name", "Engineering");
        dept.set("manager", manager);
        dept.set("location", location);

        Department d = (Department) TraitProxy.autoCast(Department.class, dept);
        assertThat(d.getName()).isEqualTo("Engineering");
        assertThat(d.getManager().getName()).isEqualTo("Bob");
        assertThat(d.getManager().getAge()).isEqualTo(42);
        assertThat(d.getLocation().getCity()).isEqualTo("London");
    }

    @Test
    void arrayPropertyElementsProxied() {
        ObjectNode emp1 = MAPPER.createObjectNode().put("name", "Alice").put("age", 30).put("active", true);
        ObjectNode emp2 = MAPPER.createObjectNode().put("name", "Charlie").put("age", 25).put("active", false);
        ObjectNode manager = MAPPER.createObjectNode().put("name", "Bob").put("age", 42).put("active", true);
        ObjectNode dept = MAPPER.createObjectNode().put("name", "Engineering");
        dept.set("manager", manager);
        dept.putArray("staff").add(emp1).add(emp2);

        Department d = (Department) TraitProxy.autoCast(Department.class, dept);
        List<Employee> staff = d.getStaff();
        assertThat(staff).hasSize(2);
        assertThat(staff.get(0).getName()).isEqualTo("Alice");
        assertThat(staff.get(0).getAge()).isEqualTo(30);
        assertThat(staff.get(1).getName()).isEqualTo("Charlie");
        assertThat(staff.get(1).isActive()).isFalse();
    }

    @Test
    void parseJsonStringThenCast() throws Exception {
        String json = """
            {
              "name": "Medical Records",
              "manager": {"name": "Dr. Smith", "age": 55, "active": true},
              "location": {"city": "Boston", "zip": "02101"}
            }
            """;
        ObjectNode node = (ObjectNode) MAPPER.readTree(json);

        Department d = (Department) TraitProxy.autoCast(Department.class, node);
        assertThat(d.getName()).isEqualTo("Medical Records");
        assertThat(d.getManager().getName()).isEqualTo("Dr. Smith");
        assertThat(d.getLocation().getCity()).isEqualTo("Boston");
    }

    @Test
    void schemaRegisteredThenCastViaMetaModel() throws Exception {
        com.fasterxml.jackson.databind.JsonNode schema = MAPPER.readTree("""
                                                                         {
                                                                           "title": "Patient",
                                                                           "type": "object",
                                                                           "properties": {
                                                                             "name": {"type": "string"},
                                                                             "age": {"type": "integer"}
                                                                           },
                                                                           "required": ["name"]
                                                                         }
                                                                         """);

        org.mvel3.trait.MetaModel metaModel = new org.mvel3.trait.MetaModel();
        metaModel.registerAccessor(com.fasterxml.jackson.databind.JsonNode.class, new JacksonDataAccessor());
        org.mvel3.trait.TypeDescriptor td = new JacksonSchemaAdapter().fromSource(schema, "Patient");
        metaModel.register(td);

        ObjectNode data  = MAPPER.createObjectNode().put("name", "Dr. Jones").put("age", 45);
        Object     proxy = org.mvel3.trait.TraitProxy.create(metaModel, "Patient", data);
        assertThat(proxy).isNotNull();
        assertThat(proxy).isInstanceOf(org.mvel3.trait.TraitView.class);
        org.mvel3.trait.TraitView view = (org.mvel3.trait.TraitView) proxy;
        assertThat(view.get("name")).isEqualTo("Dr. Jones");
        assertThat(view.get("age")).isEqualTo(45);
    }
}
