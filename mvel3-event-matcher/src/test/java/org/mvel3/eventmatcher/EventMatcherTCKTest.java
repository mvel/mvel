package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EventMatcherTCKTest {

    // --- Cloud Event Routing ---

    @Test
    void cloudRouting_ec2StateChangeBySourceAndDetail() {
        var matcher = EventMatcher.create();
        matcher.addRule("ec2-running", "{ source: \"aws.ec2\", detail.state: \"running\" }");
        matcher.addRule("ec2-stopped", "{ source: \"aws.ec2\", detail.state: \"stopped\" }");
        matcher.addRule("s3-upload", "{ source: \"aws.s3\", detail.eventName: \"PutObject\" }");

        assertThat(matcher.match("""
            {"source": "aws.ec2", "detail": {"state": "running", "instanceId": "i-abc123"}}
            """)).containsExactly("ec2-running");

        assertThat(matcher.match("""
            {"source": "aws.ec2", "detail": {"state": "stopped", "instanceId": "i-abc123"}}
            """)).containsExactly("ec2-stopped");

        assertThat(matcher.match("""
            {"source": "aws.s3", "detail": {"eventName": "PutObject", "bucket": "my-bucket"}}
            """)).containsExactly("s3-upload");

        assertThat(matcher.match("""
            {"source": "aws.lambda", "detail": {"functionName": "my-func"}}
            """)).isEmpty();
    }

    @Test
    void cloudRouting_prefixMatchByAwsServiceFamily() {
        var matcher = EventMatcher.create();
        matcher.addRule("aws-compute", "{ source: prefix(\"aws.e\") }");
        matcher.addRule("aws-storage", "{ source: prefix(\"aws.s\") }");

        assertThat(matcher.match("""
            {"source": "aws.ec2"}
            """)).containsExactly("aws-compute");

        assertThat(matcher.match("""
            {"source": "aws.ecs"}
            """)).containsExactly("aws-compute");

        assertThat(matcher.match("""
            {"source": "aws.s3"}
            """)).containsExactly("aws-storage");
    }

    // --- IoT Sensor Alerts ---

    @Test
    void iotSensors_temperatureThresholdAlert() {
        var matcher = EventMatcher.create();
        matcher.addRule("overheat", "{ sensor.temperature: value > 85.0 }");
        matcher.addRule("freezing", "{ sensor.temperature: value < 0.0 }");

        assertThat(matcher.match("""
            {"sensor": {"temperature": 90.5, "humidity": 45.0, "sensorId": "TH-001"}}
            """)).containsExactly("overheat");

        assertThat(matcher.match("""
            {"sensor": {"temperature": -5.2, "humidity": 80.0, "sensorId": "TH-002"}}
            """)).containsExactly("freezing");

        assertThat(matcher.match("""
            {"sensor": {"temperature": 22.0, "humidity": 55.0, "sensorId": "TH-003"}}
            """)).isEmpty();
    }

    // --- E-Commerce Order Classification ---

    @Test
    void ecommerce_customerTierMatching() {
        var matcher = EventMatcher.create();
        matcher.addRule("vip-order",
            "{ customer.tier: \"platinum\" | \"gold\" }");
        matcher.addRule("standard-order",
            "{ customer.tier: \"silver\" | \"bronze\" }");

        assertThat(matcher.match("""
            {"customer": {"tier": "platinum", "name": "Alice"}, "total": 299.99}
            """)).containsExactly("vip-order");

        assertThat(matcher.match("""
            {"customer": {"tier": "bronze", "name": "Bob"}, "total": 19.99}
            """)).containsExactly("standard-order");
    }

    // --- Healthcare Monitoring ---

    @Test
    void healthcare_vitalSignsWithCrossFieldGuard() {
        var matcher = EventMatcher.create();
        matcher.addRule("critical-vitals", """
            { patient.heartRate: value > 120,
              patient.bloodPressureSystolic: value > 180
            } where patient.heartRate + patient.bloodPressureSystolic > 310
            """);

        assertThat(matcher.match("""
            {"patient": {"heartRate": 130, "bloodPressureSystolic": 190, "name": "Jane"}}
            """)).containsExactly("critical-vitals");

        assertThat(matcher.match("""
            {"patient": {"heartRate": 125, "bloodPressureSystolic": 182, "name": "Bob"}}
            """)).as("both individual thresholds met but combined not high enough").isEmpty();

        assertThat(matcher.match("""
            {"patient": {"heartRate": 80, "bloodPressureSystolic": 120, "name": "Carol"}}
            """)).isEmpty();
    }

    // --- Multiple Rules Match Same Event ---

    @Test
    void multipleRulesMatchSameEvent_cloudwatchAlert() {
        var matcher = EventMatcher.create();
        matcher.addRule("aws-any", "{ source: prefix(\"aws.\") }");
        matcher.addRule("ec2-any", "{ source: \"aws.ec2\" }");
        matcher.addRule("ec2-running", "{ source: \"aws.ec2\", detail.state: \"running\" }");

        assertThat(matcher.match("""
            {"source": "aws.ec2", "detail": {"state": "running"}}
            """)).containsExactlyInAnyOrder("aws-any", "ec2-any", "ec2-running");

        assertThat(matcher.match("""
            {"source": "aws.ec2", "detail": {"state": "stopped"}}
            """)).containsExactlyInAnyOrder("aws-any", "ec2-any");

        assertThat(matcher.match("""
            {"source": "aws.s3", "detail": {"eventName": "GetObject"}}
            """)).containsExactly("aws-any");
    }

    // --- Edge Cases ---

    @Test
    void noRulesMatch_emptyResult() {
        var matcher = EventMatcher.create();
        matcher.addRule("specific", "{ source: \"very.specific.source\" }");

        assertThat(matcher.match("""
            {"source": "completely.different", "data": {"key": "value"}}
            """)).isEmpty();
    }

    @Test
    void largeEventFewConstraints_partialMatch() {
        var matcher = EventMatcher.create();
        matcher.addRule("simple-check", "{ status: \"active\" }");

        assertThat(matcher.match(Map.of(
            "status", "active",
            "field1", "value1",
            "field2", "value2",
            "field3", "value3",
            "field4", "value4",
            "field5", "value5"
        ))).containsExactly("simple-check");
    }

    @Test
    void nullValuesInEvent_noMatchNoCrash() {
        var matcher = EventMatcher.create();
        matcher.addRule("temp-check", "{ temperature: value > 100.0 }");

        var event = new java.util.HashMap<String, Object>();
        event.put("temperature", null);
        event.put("source", "sensor");

        assertThat(matcher.match(event)).isEmpty();
    }

    // --- Security Audit ---

    @Test
    void securityAudit_matchSensitiveFieldPatterns() {
        var matcher = EventMatcher.create();
        matcher.addRule("admin-action",
            "{ action: \"DeleteUser\" | \"ModifyPermissions\" | \"ResetPassword\" }");
        matcher.addRule("elevated-role",
            "{ actor.role: \"admin\" | \"superadmin\" }");

        assertThat(matcher.match("""
            {"action": "DeleteUser", "actor": {"role": "admin", "name": "ops-bot"}}
            """)).containsExactlyInAnyOrder("admin-action", "elevated-role");

        assertThat(matcher.match("""
            {"action": "ViewReport", "actor": {"role": "viewer", "name": "analyst"}}
            """)).isEmpty();
    }
// --- Regex Matching ---

    @Test
    void regex_simpleDigitPattern() {
        var matcher = EventMatcher.create();
        matcher.addRule("numeric-id", "{ id: matches(\"^[0-9]+$\") }");

        assertThat(matcher.match(Map.of("id", "12345")))
                .containsExactly("numeric-id");
        assertThat(matcher.match(Map.of("id", "abc123")))
                .isEmpty();
    }

    @Test
    void regex_patternWithBackslashSequences() {
        var matcher = EventMatcher.create();
        // Regex: \d{3}-\d{4} — digit sequences separated by hyphen
        matcher.addRule("phone-suffix", "{ phone: matches(\"\\\\d{3}-\\\\d{4}\") }");

        assertThat(matcher.match(Map.of("phone", "555-1234")))
                .containsExactly("phone-suffix");
        assertThat(matcher.match(Map.of("phone", "abc-defg")))
                .isEmpty();
    }

    @Test
    void regex_patternWithQuotesDoesNotCauseInjection() {
        var matcher = EventMatcher.create();
        // Regex contains escaped quote — would break string concatenation approach
        matcher.addRule("quoted-value", "{ field: matches(\"^value\\\"end$\") }");

        assertThat(matcher.match(Map.of("field", "value\"end")))
                .containsExactly("quoted-value");
        assertThat(matcher.match(Map.of("field", "value-end")))
                .isEmpty();
    }

}
