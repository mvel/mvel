package org.mvel3.pattern;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class StructuralPatternEvaluatorTest {

    @Test
    void exactMatch_cloudSourceAws() {
        var pattern = new StructuralPattern(
            List.of(new FieldPredicate("source", PredicateType.EXACT, "aws.ec2")),
            Optional.empty());

        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("source", "aws.ec2"))).isTrue();
    }

    @Test
    void exactMatch_wrongValue_returnsFalse() {
        var pattern = new StructuralPattern(
            List.of(new FieldPredicate("source", PredicateType.EXACT, "aws.ec2")),
            Optional.empty());

        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("source", "aws.s3"))).isFalse();
    }

    @Test
    void exactOrAlternation_customerTier() {
        var pattern = new StructuralPattern(
            List.of(new FieldPredicate("tier", PredicateType.EXACT_OR,
                List.of("platinum", "gold"))),
            Optional.empty());

        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("tier", "gold"))).isTrue();
        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("tier", "bronze"))).isFalse();
    }

    @Test
    void prefixMatch_awsServiceFamily() {
        var pattern = new StructuralPattern(
            List.of(new FieldPredicate("source", PredicateType.PREFIX, "aws.")),
            Optional.empty());

        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("source", "aws.ec2"))).isTrue();
        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("source", "gcp.compute"))).isFalse();
    }

    @Test
    void regexMatch_numericId() {
        var pattern = new StructuralPattern(
            List.of(new FieldPredicate("id", PredicateType.REGEX, "^[0-9]+$")),
            Optional.empty());

        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("id", "12345"))).isTrue();
        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("id", "abc123"))).isFalse();
    }

    @Test
    void expressionPredicate_temperatureThreshold() {
        var pattern = new StructuralPattern(
            List.of(new FieldPredicate("temperature", PredicateType.EXPRESSION, "value > 85.0")),
            Optional.empty());

        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("temperature", 90.5))).isTrue();
        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("temperature", 22.0))).isFalse();
    }

    @Test
    void nestedFieldPaths_ec2DetailState() {
        var pattern = new StructuralPattern(
            List.of(
                new FieldPredicate("source", PredicateType.EXACT, "aws.ec2"),
                new FieldPredicate("detail.state", PredicateType.EXACT, "running")),
            Optional.empty());

        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("source", "aws.ec2",
                   "detail", Map.of("state", "running")))).isTrue();
    }

    @Test
    void whereClause_crossFieldVitals() {
        var pattern = new StructuralPattern(
            List.of(
                new FieldPredicate("heartRate", PredicateType.EXPRESSION, "value > 120"),
                new FieldPredicate("systolic", PredicateType.EXPRESSION, "value > 180")),
            Optional.of(new WhereGuard("heartRate + systolic > 310")));

        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("heartRate", 130, "systolic", 190))).isTrue();
        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("heartRate", 125, "systolic", 182))).isFalse();
    }

    @Test
    void missingField_returnsFalse() {
        var pattern = new StructuralPattern(
            List.of(new FieldPredicate("source", PredicateType.EXACT, "aws.ec2")),
            Optional.empty());

        assertThat(StructuralPatternEvaluator.evaluate(pattern,
            Map.of("other", "value"))).isFalse();
    }

    @Test
    void nullValue_returnsFalse() {
        var pattern = new StructuralPattern(
            List.of(new FieldPredicate("source", PredicateType.EXACT, "aws.ec2")),
            Optional.empty());

        var event = new java.util.HashMap<String, Object>();
        event.put("source", null);

        assertThat(StructuralPatternEvaluator.evaluate(pattern, event)).isFalse();
    }
}
