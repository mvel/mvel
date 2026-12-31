package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StreamingEventParserTest {

    private final StreamingEventParser parser = new StreamingEventParser();

    private EventMatcher<String> streamingMatcher() {
        return EventMatcher.create(new StreamingEventParser());
    }

    // ── Parser unit tests ───────────────────────────────────────────────

    @Test
    void flatObject_pushesAllFields() {
        Map<String, Object> flat = new LinkedHashMap<>();
        Map<String, Object> original = parser.parse(
                "{\"source\": \"aws.ec2\", \"count\": 42, \"active\": true}",
                flat::put);

        assertThat(flat).containsEntry("source", "aws.ec2");
        assertThat(flat).containsEntry("count", 42);
        assertThat(flat).containsEntry("active", true);
        assertThat(original).containsKey("source");
    }

    @Test
    void nestedObject_pushesDotPaths() {
        Map<String, Object> flat = new LinkedHashMap<>();
        parser.parse(
                "{\"detail\": {\"state\": \"running\", \"region\": \"us-east-1\"}}",
                flat::put);

        assertThat(flat).containsEntry("detail.state", "running");
        assertThat(flat).containsEntry("detail.region", "us-east-1");
        assertThat(flat).doesNotContainKey("detail");
    }

    @Test
    void deeplyNested_threeLevels() {
        Map<String, Object> flat = new LinkedHashMap<>();
        parser.parse("{\"a\": {\"b\": {\"c\": \"deep\"}}}", flat::put);

        assertThat(flat).containsEntry("a.b.c", "deep");
    }

    @Test
    void numericTypes_intLongFloat() {
        Map<String, Object> flat = new LinkedHashMap<>();
        parser.parse("{\"i\": 42, \"l\": 9999999999, \"f\": 3.14}", flat::put);

        assertThat(flat.get("i")).isInstanceOf(Integer.class);
        assertThat(flat.get("l")).isInstanceOf(Long.class);
        assertThat(flat.get("f")).isInstanceOf(Double.class);
    }

    @Test
    void booleanAndNull() {
        Map<String, Object> flat = new LinkedHashMap<>();
        parser.parse("{\"yes\": true, \"no\": false, \"nil\": null}", flat::put);

        assertThat(flat).containsEntry("yes", true);
        assertThat(flat).containsEntry("no", false);
        assertThat(flat).containsEntry("nil", null);
    }

    @Test
    void arrayField_treatedAsLeafValue() {
        Map<String, Object> flat = new LinkedHashMap<>();
        Map<String, Object> original = parser.parse(
                "{\"tags\": [\"a\", \"b\", \"c\"]}", flat::put);

        assertThat(flat).containsKey("tags");
        assertThat(flat.get("tags")).asList().containsExactly("a", "b", "c");
        assertThat(original.get("tags")).asList().containsExactly("a", "b", "c");
    }

    @Test
    void returnsOriginalNestedStructure() {
        Map<String, Object> flat = new LinkedHashMap<>();
        Map<String, Object> original = parser.parse(
                "{\"source\": \"aws.ec2\", \"detail\": {\"state\": \"running\"}}",
                flat::put);

        assertThat(original).containsKey("detail");
        assertThat(original.get("detail")).isInstanceOf(Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> detail = (Map<String, Object>) original.get("detail");
        assertThat(detail).containsEntry("state", "running");
    }

    @Test
    void malformedJson_throwsException() {
        Map<String, Object> flat = new LinkedHashMap<>();
        assertThatThrownBy(() -> parser.parse("{broken json", flat::put))
                .hasMessageContaining("Failed to parse JSON");
    }

    @Test
    void nonObjectRoot_throwsException() {
        Map<String, Object> flat = new LinkedHashMap<>();
        assertThatThrownBy(() -> parser.parse("[1, 2, 3]", flat::put))
                .hasMessageContaining("Expected JSON object");
    }

    // ── Parity with tree parser on EventMatcher scenarios ───────────────

    @Test
    void parity_exactMatch() {
        var matcher = streamingMatcher();
        matcher.addRule("ec2-running", "{ source: \"aws.ec2\", detail.state: \"running\" }");
        matcher.addRule("ec2-stopped", "{ source: \"aws.ec2\", detail.state: \"stopped\" }");

        assertThat(matcher.match("""
            {"source": "aws.ec2", "detail": {"state": "running", "instanceId": "i-abc123"}}
            """)).containsExactly("ec2-running");

        assertThat(matcher.match("""
            {"source": "aws.ec2", "detail": {"state": "stopped", "instanceId": "i-abc123"}}
            """)).containsExactly("ec2-stopped");
    }

    @Test
    void parity_prefixMatch() {
        var matcher = streamingMatcher();
        matcher.addRule("aws-compute", "{ source: prefix(\"aws.e\") }");

        assertThat(matcher.match("{\"source\": \"aws.ec2\"}"))
                .containsExactly("aws-compute");
    }

    @Test
    void parity_numericExpression() {
        var matcher = streamingMatcher();
        matcher.addRule("overheat", "{ sensor.temperature: value > 85.0 }");

        assertThat(matcher.match("""
            {"sensor": {"temperature": 90.5, "humidity": 45.0}}
            """)).containsExactly("overheat");

        assertThat(matcher.match("""
            {"sensor": {"temperature": 22.0, "humidity": 55.0}}
            """)).isEmpty();
    }

    @Test
    void parity_whereClause() {
        var matcher = streamingMatcher();
        matcher.addRule("critical", """
            { patient.heartRate: value > 120,
              patient.bloodPressureSystolic: value > 180
            } where patient.heartRate + patient.bloodPressureSystolic > 310
            """);

        assertThat(matcher.match("""
            {"patient": {"heartRate": 130, "bloodPressureSystolic": 190}}
            """)).containsExactly("critical");

        assertThat(matcher.match("""
            {"patient": {"heartRate": 125, "bloodPressureSystolic": 182}}
            """)).isEmpty();
    }

    @Test
    void parity_multipleRulesMatch() {
        var matcher = streamingMatcher();
        matcher.addRule("aws-any", "{ source: prefix(\"aws.\") }");
        matcher.addRule("ec2-any", "{ source: \"aws.ec2\" }");
        matcher.addRule("ec2-running", "{ source: \"aws.ec2\", detail.state: \"running\" }");

        assertThat(matcher.match("""
            {"source": "aws.ec2", "detail": {"state": "running"}}
            """)).containsExactlyInAnyOrder("aws-any", "ec2-any", "ec2-running");
    }

    @Test
    void parity_exactOr() {
        var matcher = streamingMatcher();
        matcher.addRule("vip", "{ customer.tier: \"platinum\" | \"gold\" }");

        assertThat(matcher.match("""
            {"customer": {"tier": "platinum", "name": "Alice"}}
            """)).containsExactly("vip");

        assertThat(matcher.match("""
            {"customer": {"tier": "silver", "name": "Bob"}}
            """)).isEmpty();
    }
}
