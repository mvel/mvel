package org.mvel3.trait.jsonp;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonPDataAccessorTest {

    private JsonPDataAccessor accessor;

    @BeforeEach
    void setUp() {
        accessor = new JsonPDataAccessor();
    }

    private JsonObject parse(String json) {
        return Json.createReader(new StringReader(json)).readObject();
    }

    @Test
    void getStringProperty() {
        JsonObject obj = parse("""
            {"name": "Alice"}
            """);
        assertThat(accessor.get(obj, "name")).isEqualTo("Alice");
    }

    @Test
    void getIntegerProperty() {
        JsonObject obj = parse("""
            {"age": 30}
            """);
        Object age = accessor.get(obj, "age");
        assertThat(age).isEqualTo(30);
        assertThat(age).isInstanceOf(Integer.class);
    }

    @Test
    void getLongProperty() {
        JsonObject obj = parse("""
            {"population": 8000000000}
            """);
        Object pop = accessor.get(obj, "population");
        assertThat(pop).isEqualTo(8_000_000_000L);
        assertThat(pop).isInstanceOf(Long.class);
    }

    @Test
    void getDoubleProperty() {
        JsonObject obj = parse("""
            {"temperature": 36.6}
            """);
        Object temp = accessor.get(obj, "temperature");
        assertThat(temp).isInstanceOf(Double.class);
    }

    @Test
    void getBooleanProperty() {
        JsonObject obj = parse("""
            {"active": true}
            """);
        assertThat(accessor.get(obj, "active")).isEqualTo(true);
    }

    @Test
    void getNullProperty() {
        JsonObject obj = parse("""
            {"status": null}
            """);
        assertThat(accessor.get(obj, "status")).isNull();
    }

    @Test
    void getAbsentProperty() {
        JsonObject obj = parse("""
            {"name": "Alice"}
            """);
        assertThat(accessor.get(obj, "missing")).isNull();
    }

    @Test
    void getNestedObjectReturnsRawJsonObject() {
        JsonObject obj = parse("""
            {"address": {"city": "London", "zip": "EC2A"}}
            """);
        Object result = accessor.get(obj, "address");
        assertThat(result).isInstanceOf(JsonObject.class);
        assertThat(((JsonObject) result).getString("city")).isEqualTo("London");
    }

    @Test
    void getArrayPropertyReturnsList() {
        JsonObject obj = parse("""
            {"tags": ["java", "mvel"]}
            """);
        Object result = accessor.get(obj, "tags");
        assertThat(result).isInstanceOf(List.class);
        assertThat((List<Object>) result).containsExactly("java", "mvel");
    }

    @Test
    void setThrowsUnsupported() {
        JsonObject obj = parse("""
            {"name": "Alice"}
            """);
        assertThatThrownBy(() -> accessor.set(obj, "name", "Bob"))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void hasProperty() {
        JsonObject obj = parse("""
            {"name": "Alice"}
            """);
        assertThat(accessor.has(obj, "name")).isTrue();
        assertThat(accessor.has(obj, "missing")).isFalse();
    }

    @Test
    void propertyNames() {
        JsonObject obj = parse("""
            {"name": "Alice", "age": 30, "active": true}
            """);
        assertThat(accessor.propertyNames(obj)).containsExactlyInAnyOrder("name", "age", "active");
    }
}
