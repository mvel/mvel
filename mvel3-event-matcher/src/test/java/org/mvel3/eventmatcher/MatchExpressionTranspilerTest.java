package org.mvel3.eventmatcher;

import org.mvel3.transpiler.context.Declaration;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MatchExpressionTranspilerTest {

    private Object eval(String expression, String varName, Map<String, Object> context) {
        return MVEL.map(Declaration.of(varName, Object.class))
            .out(Object.class).expression(expression)
            .compile(Mode.COMPILED).eval(context);
    }

    @Test
    void cloudRouting_exactSourceMatch() {
        assertThat(eval(
            "match(event) { { source: \"aws.ec2\" } }",
            "event", Map.of("event", Map.of("source", "aws.ec2"))))
            .isEqualTo(true);
    }

    @Test
    void cloudRouting_nonMatchingSource() {
        assertThat(eval(
            "match(event) { { source: \"aws.ec2\" } }",
            "event", Map.of("event", Map.of("source", "aws.s3"))))
            .isEqualTo(false);
    }

    @Test
    void cloudRouting_nestedDetailMatch() {
        assertThat(eval(
            "match(event) { { source: \"aws.ec2\", detail: { state: \"running\" } } }",
            "event", Map.of("event", Map.of("source", "aws.ec2",
                                    "detail", Map.of("state", "running")))))
            .isEqualTo(true);
    }

    @Test
    void ecommerce_tierAlternation() {
        assertThat(eval(
            "match(order) { { tier: \"platinum\" | \"gold\" } }",
            "order", Map.of("order", Map.of("tier", "gold"))))
            .isEqualTo(true);
    }

    @Test
    void cloudRouting_prefixMatch() {
        assertThat(eval(
            "match(event) { { source: prefix(\"aws.\") } }",
            "event", Map.of("event", Map.of("source", "aws.ec2"))))
            .isEqualTo(true);
    }

    @Test
    void security_regexMatch() {
        assertThat(eval(
            "match(event) { { id: matches(\"^[0-9]+$\") } }",
            "event", Map.of("event", Map.of("id", "12345"))))
            .isEqualTo(true);
    }

    @Test
    void iotSensor_expressionPredicate() {
        assertThat(eval(
            "match(reading) { { temperature: value > 85.0 } }",
            "reading", Map.of("reading", Map.of("temperature", 90.5))))
            .isEqualTo(true);
    }

    @Test
    void healthcare_whereClausePass() {
        assertThat(eval(
            "match(vitals) { { heartRate: value > 120, systolic: value > 180 } where heartRate+systolic>310 }",
            "vitals", Map.of("vitals", Map.of("heartRate", 130, "systolic", 190))))
            .isEqualTo(true);
    }

    @Test
    void matchAsTernaryCondition() {
        assertThat(eval(
            "match(event) { { source: \"aws.ec2\" } } ? \"matched\" : \"no\"",
            "event", Map.of("event", Map.of("source", "aws.ec2"))))
            .isEqualTo("matched");
    }
}
