package org.mvel3.trait.jsonp;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import org.junit.jupiter.api.Test;
import org.mvel3.trait.TraitProxy;

import java.io.StringReader;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JsonPIntegrationTest {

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

    private JsonObject parse(String json) {
        return Json.createReader(new StringReader(json)).readObject();
    }

    @Test
    void autoCastJsonObjectToInterface() {
        JsonObject obj = parse("""
            {"name": "Alice", "age": 30, "active": true}
            """);

        Object proxy = TraitProxy.autoCast(Employee.class, obj);
        assertThat(proxy).isInstanceOf(Employee.class);

        Employee emp = (Employee) proxy;
        assertThat(emp.getName()).isEqualTo("Alice");
        assertThat(emp.getAge()).isEqualTo(30);
        assertThat(emp.isActive()).isTrue();
    }

    @Test
    void nestedJsonObjectAutoProxied() {
        JsonObject obj = parse("""
            {
              "name": "Engineering",
              "manager": {"name": "Bob", "age": 42, "active": true},
              "location": {"city": "London", "zip": "EC2A"}
            }
            """);

        Department dept = (Department) TraitProxy.autoCast(Department.class, obj);
        assertThat(dept.getName()).isEqualTo("Engineering");
        assertThat(dept.getManager().getName()).isEqualTo("Bob");
        assertThat(dept.getLocation().getCity()).isEqualTo("London");
    }

    @Test
    void arrayPropertyElementsProxied() {
        JsonObject obj = parse("""
            {
              "name": "Engineering",
              "manager": {"name": "Bob", "age": 42, "active": true},
              "staff": [
                {"name": "Alice", "age": 30, "active": true},
                {"name": "Charlie", "age": 25, "active": false}
              ]
            }
            """);

        Department dept = (Department) TraitProxy.autoCast(Department.class, obj);
        List<Employee> staff = dept.getStaff();
        assertThat(staff).hasSize(2);
        assertThat(staff.get(0).getName()).isEqualTo("Alice");
        assertThat(staff.get(1).getName()).isEqualTo("Charlie");
        assertThat(staff.get(1).isActive()).isFalse();
    }

    @Test
    void parseJsonStringThenCast() {
        String json = """
            {
              "name": "Inventory Dept",
              "manager": {"name": "Jane", "age": 38, "active": true},
              "location": {"city": "Tokyo", "zip": "100-0001"}
            }
            """;
        JsonObject obj = parse(json);

        Department d = (Department) TraitProxy.autoCast(Department.class, obj);
        assertThat(d.getName()).isEqualTo("Inventory Dept");
        assertThat(d.getManager().getName()).isEqualTo("Jane");
        assertThat(d.getLocation().getZip()).isEqualTo("100-0001");
    }

    @Test
    void schemaRegisteredThenCastViaMetaModel() {
        jakarta.json.JsonObject schema = parse("""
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
        metaModel.registerAccessor(jakarta.json.JsonObject.class, new JsonPDataAccessor());
        org.mvel3.trait.TypeDescriptor td = new JsonPSchemaAdapter().fromSource(schema, "Patient");
        metaModel.register(td);

        jakarta.json.JsonObject data = parse("""
                                             {"name": "Dr. Jones", "age": 45}
                                             """);
        Object proxy = org.mvel3.trait.TraitProxy.create(metaModel, "Patient", data);
        assertThat(proxy).isNotNull();
        assertThat(proxy).isInstanceOf(org.mvel3.trait.TraitView.class);
        org.mvel3.trait.TraitView view = (org.mvel3.trait.TraitView) proxy;
        assertThat(view.get("name")).isEqualTo("Dr. Jones");
        assertThat(view.get("age")).isEqualTo(45);
    }
}
