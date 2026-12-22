package org.mvel3.trait.jackson;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JacksonDataAccessorTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private JacksonDataAccessor accessor;

    @BeforeEach
    void setUp() {
        accessor = new JacksonDataAccessor();
    }

    @Test
    void getStringProperty() {
        ObjectNode node = MAPPER.createObjectNode().put("name", "Alice");
        assertThat(accessor.get(node, "name")).isEqualTo("Alice");
    }

    @Test
    void getIntegerProperty() {
        ObjectNode node = MAPPER.createObjectNode().put("age", 30);
        Object age = accessor.get(node, "age");
        assertThat(age).isEqualTo(30);
        assertThat(age).isInstanceOf(Integer.class);
    }

    @Test
    void getLongProperty() {
        ObjectNode node = MAPPER.createObjectNode().put("population", 8_000_000_000L);
        Object pop = accessor.get(node, "population");
        assertThat(pop).isEqualTo(8_000_000_000L);
        assertThat(pop).isInstanceOf(Long.class);
    }

    @Test
    void getDoubleProperty() {
        ObjectNode node = MAPPER.createObjectNode().put("temperature", 36.6);
        Object temp = accessor.get(node, "temperature");
        assertThat(temp).isEqualTo(36.6);
        assertThat(temp).isInstanceOf(Double.class);
    }

    @Test
    void getBooleanProperty() {
        ObjectNode node = MAPPER.createObjectNode().put("active", true);
        Object active = accessor.get(node, "active");
        assertThat(active).isEqualTo(true);
        assertThat(active).isInstanceOf(Boolean.class);
    }

    @Test
    void getNullProperty() {
        ObjectNode node = MAPPER.createObjectNode();
        node.putNull("status");
        assertThat(accessor.get(node, "status")).isNull();
    }

    @Test
    void getAbsentProperty() {
        ObjectNode node = MAPPER.createObjectNode().put("name", "Alice");
        assertThat(accessor.get(node, "missing")).isNull();
    }

    @Test
    void getNestedObjectReturnsRawObjectNode() {
        ObjectNode address = MAPPER.createObjectNode().put("city", "London");
        ObjectNode employee = MAPPER.createObjectNode().put("name", "Alice");
        employee.set("address", address);

        Object result = accessor.get(employee, "address");
        assertThat(result).isInstanceOf(ObjectNode.class);
        assertThat(((ObjectNode) result).get("city").asText()).isEqualTo("London");
    }

    @Test
    void getArrayPropertyReturnsList() {
        ObjectNode node = MAPPER.createObjectNode();
        node.putArray("tags").add("java").add("mvel");

        Object result = accessor.get(node, "tags");
        assertThat(result).isInstanceOf(List.class);
        assertThat((List<Object>) result).containsExactly("java", "mvel");
    }

    @Test
    void getArrayOfObjectsReturnListOfObjectNodes() {
        ObjectNode emp1 = MAPPER.createObjectNode().put("name", "Alice");
        ObjectNode emp2 = MAPPER.createObjectNode().put("name", "Bob");
        ObjectNode dept = MAPPER.createObjectNode().put("name", "Engineering");
        dept.putArray("staff").add(emp1).add(emp2);

        Object result = accessor.get(dept, "staff");
        assertThat(result).isInstanceOf(List.class);
        List<?> staff = (List<?>) result;
        assertThat(staff).hasSize(2);
        assertThat(staff.get(0)).isInstanceOf(ObjectNode.class);
    }

    @Test
    void setProperty() {
        ObjectNode node = MAPPER.createObjectNode().put("name", "Alice");
        accessor.set(node, "name", "Bob");
        assertThat(node.get("name").asText()).isEqualTo("Bob");
    }

    @Test
    void setNewProperty() {
        ObjectNode node = MAPPER.createObjectNode();
        accessor.set(node, "department", "Engineering");
        assertThat(node.get("department").asText()).isEqualTo("Engineering");
    }

    @Test
    void hasProperty() {
        ObjectNode node = MAPPER.createObjectNode().put("name", "Alice");
        assertThat(accessor.has(node, "name")).isTrue();
        assertThat(accessor.has(node, "missing")).isFalse();
    }

    @Test
    void hasDistinguishesNullFromAbsent() {
        ObjectNode node = MAPPER.createObjectNode();
        node.putNull("present");
        assertThat(accessor.has(node, "present")).isTrue();
        assertThat(accessor.has(node, "absent")).isFalse();
    }

    @Test
    void propertyNames() {
        ObjectNode node = MAPPER.createObjectNode()
            .put("name", "Alice")
            .put("age", 30)
            .put("active", true);
        assertThat(accessor.propertyNames(node)).containsExactlyInAnyOrder("name", "age", "active");
    }
}
