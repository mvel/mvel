package org.mvel3.eventmatcher;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.interpreter.InterpretedEvaluator;
import org.mvel3.transpiler.context.Declaration;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MatchExpressionTCKTest {

    @SuppressWarnings("unchecked")
    private Object eval(Mode mode, String expression, String varName, Map<String, Object> context) {
        if (mode == Mode.INTERPRETED) {
            return new InterpretedEvaluator<>(expression).eval(context);
        }
        return MVEL.map(Declaration.of(varName, Object.class))
            .out(Object.class).expression(expression)
            .compile(Mode.COMPILED).eval(context);
    }

    // --- Cloud Event Routing ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void cloudRouting_ec2StateChangeBySourceAndDetail(Mode mode) {
        assertThat(eval(mode,
            "match(event) { { source: \"aws.ec2\", detail: { state: \"running\" } } }",
            "event", Map.of("event", Map.of("source", "aws.ec2",
                                    "detail", Map.of("state", "running")))))
            .isEqualTo(true);

        assertThat(eval(mode,
            "match(event) { { source: \"aws.ec2\", detail: { state: \"running\" } } }",
            "event", Map.of("event", Map.of("source", "aws.ec2",
                                    "detail", Map.of("state", "stopped")))))
            .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void cloudRouting_prefixMatchByAwsServiceFamily(Mode mode) {
        assertThat(eval(mode,
            "match(event) { { source: prefix(\"aws.\") } }",
            "event", Map.of("event", Map.of("source", "aws.ec2"))))
            .isEqualTo(true);

        assertThat(eval(mode,
            "match(event) { { source: prefix(\"aws.\") } }",
            "event", Map.of("event", Map.of("source", "gcp.compute"))))
            .isEqualTo(false);
    }

    // --- IoT Sensor Alerts ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void iotSensors_temperatureThreshold(Mode mode) {
        assertThat(eval(mode,
            "match(reading) { { temperature: value > 85.0 } }",
            "reading", Map.of("reading", Map.of("temperature", 90.5))))
            .isEqualTo(true);

        assertThat(eval(mode,
            "match(reading) { { temperature: value > 85.0 } }",
            "reading", Map.of("reading", Map.of("temperature", 22.0))))
            .isEqualTo(false);
    }

    // --- E-Commerce Order Classification ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void ecommerce_customerTierAlternation(Mode mode) {
        assertThat(eval(mode,
            "match(order) { { tier: \"platinum\" | \"gold\" } }",
            "order", Map.of("order", Map.of("tier", "gold"))))
            .isEqualTo(true);

        assertThat(eval(mode,
            "match(order) { { tier: \"platinum\" | \"gold\" } }",
            "order", Map.of("order", Map.of("tier", "bronze"))))
            .isEqualTo(false);
    }

    // --- Security Audit ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void securityAudit_adminActionWithRegexRole(Mode mode) {
        assertThat(eval(mode,
            "match(event) { { action: \"DeleteUser\" | \"ResetPassword\", role: matches(\"^(admin|superadmin)$\") } }",
            "event", Map.of("event", Map.of("action", "DeleteUser", "role", "admin"))))
            .isEqualTo(true);

        assertThat(eval(mode,
            "match(event) { { action: \"DeleteUser\" | \"ResetPassword\", role: matches(\"^(admin|superadmin)$\") } }",
            "event", Map.of("event", Map.of("action", "ViewReport", "role", "viewer"))))
            .isEqualTo(false);
    }

    // --- Healthcare Monitoring ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void healthcare_vitalSignsWithCrossFieldGuard(Mode mode) {
        assertThat(eval(mode,
            "match(vitals) { { heartRate: value > 120, systolic: value > 180 } where heartRate+systolic>310 }",
            "vitals", Map.of("vitals", Map.of("heartRate", 130, "systolic", 190))))
            .isEqualTo(true);

        assertThat(eval(mode,
            "match(vitals) { { heartRate: value > 120, systolic: value > 180 } where heartRate+systolic>310 }",
            "vitals", Map.of("vitals", Map.of("heartRate", 125, "systolic", 182))))
            .isEqualTo(false);
    }

    // --- Conditions With Word Operators ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void sensorQuality_readingSentAsText(Mode mode) {
        String expression = "match(reading) { { temperature: value instanceof String } }";

        assertThat(eval(mode, expression,
            "reading", Map.of("reading", Map.of("temperature", "n/a"))))
            .isEqualTo(true);

        assertThat(eval(mode, expression,
            "reading", Map.of("reading", Map.of("temperature", 21.5))))
            .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void ecommerce_guardOnDeliveryRegionInList(Mode mode) {
        String expression = "match(order) { { total: value > 100 } where region in [\"north east\", \"south\"] }";

        assertThat(eval(mode, expression,
            "order", Map.of("order", Map.of("total", 250, "region", "north east"))))
            .isEqualTo(true);

        assertThat(eval(mode, expression,
            "order", Map.of("order", Map.of("total", 250, "region", "northeast"))))
            .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void healthcare_guardOnNestedFieldWithWordOperator(Mode mode) {
        String expression = "match(visit) { { ward: \"cardiology\" } where patient.heartRate instanceof Integer }";

        assertThat(eval(mode, expression,
            "visit", Map.of("visit", Map.of("ward", "cardiology", "patient", Map.of("heartRate", 72)))))
            .isEqualTo(true);

        assertThat(eval(mode, expression,
            "visit", Map.of("visit", Map.of("ward", "cardiology", "patient", Map.of("heartRate", "not measured")))))
            .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void iotSensors_conditionOverSeveralLinesWithComments(Mode mode) {
        String expression = """
            match(reading) {
              { temperature: value instanceof Double // not "n/a", not {}
                  && value > /* degrees, in {C} */ 85.0
              } where unit
                  instanceof String
            }
            """;

        assertThat(eval(mode, expression,
            "reading", Map.of("reading", Map.of("temperature", 90.5, "unit", "C"))))
            .isEqualTo(true);

        assertThat(eval(mode, expression,
            "reading", Map.of("reading", Map.of("temperature", 22.0, "unit", "C"))))
            .isEqualTo(false);
    }

    // --- Edge Cases ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void missingField_returnsFalse(Mode mode) {
        assertThat(eval(mode,
            "match(event) { { source: \"aws.ec2\" } }",
            "event", Map.of("event", Map.of("other", "value"))))
            .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void multiplePredicatesAllPass(Mode mode) {
        assertThat(eval(mode,
            "match(event) { { source: \"aws.ec2\", region: \"us-east-1\", status: \"active\" } }",
            "event", Map.of("event", Map.of("source", "aws.ec2", "region", "us-east-1", "status", "active"))))
            .isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void onePredicateFails_returnsFalse(Mode mode) {
        assertThat(eval(mode,
            "match(event) { { source: \"aws.ec2\", region: \"us-east-1\" } }",
            "event", Map.of("event", Map.of("source", "aws.ec2", "region", "eu-west-1"))))
            .isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void matchAsTernaryCondition(Mode mode) {
        assertThat(eval(mode,
            "match(event) { { source: \"aws.ec2\" } } ? \"matched\" : \"no\"",
            "event", Map.of("event", Map.of("source", "aws.ec2"))))
            .isEqualTo("matched");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void matchAsVariableName(Mode mode) {
        assertThat(eval(mode,
                        "\"value=\" + match",
                        "match", Map.of("match", "yes")))
                .isEqualTo("value=yes");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void matchExpressionStillWorksAfterIdentifierChange(Mode mode) {
        assertThat(eval(mode,
                        "match(event) { { source: \"aws.ec2\" } }",
                        "event", Map.of("event", Map.of("source", "aws.ec2"))))
                .isEqualTo(true);
    }

}
