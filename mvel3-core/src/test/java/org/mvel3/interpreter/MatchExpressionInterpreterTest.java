package org.mvel3.interpreter;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MatchExpressionInterpreterTest {

    private Object eval(String expression, Map<String, Object> context) {
        return new InterpretedEvaluator<>(expression).eval(context);
    }

    @Test
    void cloudRouting_exactSourceMatch() {
        assertThat(eval(
            "match(event) { { source: \"aws.ec2\" } }",
            Map.of("event", Map.of("source", "aws.ec2"))))
            .isEqualTo(true);
    }

    @Test
    void cloudRouting_nonMatchingSource() {
        assertThat(eval(
            "match(event) { { source: \"aws.ec2\" } }",
            Map.of("event", Map.of("source", "aws.s3"))))
            .isEqualTo(false);
    }

    @Test
    void cloudRouting_nestedDetailMatch() {
        assertThat(eval(
            "match(event) { { source: \"aws.ec2\", detail: { state: \"running\" } } }",
            Map.of("event", Map.of("source", "aws.ec2",
                                    "detail", Map.of("state", "running")))))
            .isEqualTo(true);
    }

    @Test
    void ecommerce_tierAlternation() {
        assertThat(eval(
            "match(order) { { tier: \"platinum\" | \"gold\" } }",
            Map.of("order", Map.of("tier", "gold"))))
            .isEqualTo(true);
    }

    @Test
    void cloudRouting_prefixMatch() {
        assertThat(eval(
            "match(event) { { source: prefix(\"aws.\") } }",
            Map.of("event", Map.of("source", "aws.ec2"))))
            .isEqualTo(true);
    }

    @Test
    void security_regexMatch() {
        assertThat(eval(
            "match(event) { { id: matches(\"^[0-9]+$\") } }",
            Map.of("event", Map.of("id", "12345"))))
            .isEqualTo(true);
    }

    @Test
    void iotSensor_expressionPredicate() {
        assertThat(eval(
            "match(reading) { { temperature: value > 85.0 } }",
            Map.of("reading", Map.of("temperature", 90.5))))
            .isEqualTo(true);
    }

    @Test
    void healthcare_whereClausePass() {
        assertThat(eval("""
            match(vitals) {
              { heartRate: value > 120, systolic: value > 180
              } where heartRate + systolic > 310
            }
            """,
            Map.of("vitals", Map.of("heartRate", 130, "systolic", 190))))
            .isEqualTo(true);
    }

    @Test
    void healthcare_whereClauseFail() {
        assertThat(eval("""
            match(vitals) {
              { heartRate: value > 120, systolic: value > 180
              } where heartRate + systolic > 310
            }
            """,
            Map.of("vitals", Map.of("heartRate", 125, "systolic", 182))))
            .isEqualTo(false);
    }

    @Test
    void matchAsTernaryCondition() {
        assertThat(eval(
            "match(event) { { source: \"aws.ec2\" } } ? \"matched\" : \"no\"",
            Map.of("event", Map.of("source", "aws.ec2"))))
            .isEqualTo("matched");
    }
}
