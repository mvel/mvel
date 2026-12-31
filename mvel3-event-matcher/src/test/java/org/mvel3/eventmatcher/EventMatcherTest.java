package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;
import org.mvel3.MVELParseException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventMatcherTest {

    @Test
    void matchJsonString_ec2EventRouting() {
        var matcher = EventMatcher.create();
        matcher.addRule("ec2-running",
            "{ source: \"aws.ec2\", detail.state: \"running\" }");

        assertThat(matcher.match("""
            {"source": "aws.ec2", "detail": {"state": "running"}}
            """)).containsExactly("ec2-running");

        assertThat(matcher.match("""
            {"source": "aws.s3", "detail": {"state": "running"}}
            """)).isEmpty();
    }

    @Test
    void matchMapEvent_noJsonParsing() {
        var matcher = EventMatcher.create();
        matcher.addRule("temp-alert", "{ temperature: value > 100.0 }");

        assertThat(matcher.match(Map.of("temperature", 105.0)))
            .containsExactly("temp-alert");
        assertThat(matcher.match(Map.of("temperature", 95.0))).isEmpty();
    }

    @Test
    void multipleRulesEndToEnd_hospitalMonitoring() {
        var matcher = EventMatcher.create();
        matcher.addRule("fever",
            "{ patient.temperature: value > 38.5 }");
        matcher.addRule("tachycardia",
            "{ patient.heartRate: value > 100 }");
        matcher.addRule("critical", """
            { patient.temperature: value > 39.0,
              patient.heartRate: value > 120
            } where patient.temperature + patient.heartRate > 160
            """);

        assertThat(matcher.match("""
            {"patient": {"temperature": 39.5, "heartRate": 130, "name": "Jane"}}
            """)).containsExactlyInAnyOrder("fever", "tachycardia", "critical");

        assertThat(matcher.match("""
            {"patient": {"temperature": 37.0, "heartRate": 80, "name": "Bob"}}
            """)).isEmpty();
    }

    @Test
    void prefixMatch_awsSourceFamily() {
        var matcher = EventMatcher.create();
        matcher.addRule("aws-any", "{ source: prefix(\"aws.\") }");

        assertThat(matcher.match("""
            {"source": "aws.ec2"}
            """)).containsExactly("aws-any");
        assertThat(matcher.match("""
            {"source": "aws.s3"}
            """)).containsExactly("aws-any");
        assertThat(matcher.match("""
            {"source": "gcp.compute"}
            """)).isEmpty();
    }

    @Test
    void orAlternatives_eventStates() {
        var matcher = EventMatcher.create();
        matcher.addRule("active", "{ state: \"running\" | \"starting\" }");

        assertThat(matcher.match(Map.of("state", "running"))).containsExactly("active");
        assertThat(matcher.match(Map.of("state", "starting"))).containsExactly("active");
        assertThat(matcher.match(Map.of("state", "stopped"))).isEmpty();
    }

    @Test
    void invalidPattern_throwsAtAddRuleTime() {
        var matcher = EventMatcher.create();
        assertThatThrownBy(() -> matcher.addRule("bad", "not a pattern"))
            .isInstanceOf(MVELParseException.class);
    }

    @Test
    void nestedJsonEvent_deepFields() {
        var matcher = EventMatcher.create();
        matcher.addRule("deep-match",
            "{ detail: { instance: { state: \"running\" } } }");

        assertThat(matcher.match("""
            {"detail": {"instance": {"state": "running"}}}
            """)).containsExactly("deep-match");

        assertThat(matcher.match("""
            {"detail": {"instance": {"state": "stopped"}}}
            """)).isEmpty();
    }
}
