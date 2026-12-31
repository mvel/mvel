package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;
import org.mvel3.pattern.PatternParser;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MatchingMachineTest {

    @Test
    void singleExactRule_ec2Running() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("ec2-running", PatternParser.parse(
            "{ source: \"aws.ec2\", detail.state: \"running\" }"));

        assertThat(machine.match(Map.of("source", "aws.ec2", "detail.state", "running")))
            .containsExactly("ec2-running");
        assertThat(machine.match(Map.of("source", "aws.ec2", "detail.state", "stopped")))
            .isEmpty();
    }

    @Test
    void prefixRule_awsSourceFamily() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("aws-rule", PatternParser.parse(
            "{ source: prefix(\"aws.\") }"));

        assertThat(machine.match(Map.of("source", "aws.ec2"))).containsExactly("aws-rule");
        assertThat(machine.match(Map.of("source", "aws.s3"))).containsExactly("aws-rule");
        assertThat(machine.match(Map.of("source", "gcp.compute"))).isEmpty();
    }

    @Test
    void expressionRule_numericPredicate() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("high-temp", PatternParser.parse(
            "{ temperature: value > 100.0 }"));

        assertThat(machine.match(Map.of("temperature", 105.0))).containsExactly("high-temp");
        assertThat(machine.match(Map.of("temperature", 95.0))).isEmpty();
    }

    @Test
    void mixedRule_exactPlusExpressionPlusWhere() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("high-load", PatternParser.parse("""
            { source: "aws.ec2",
              detail.cpu: value > 90.0
            } where detail.cpu + detail.mem > 160
            """));

        Map<String, Object> flat1 = Map.of("source", "aws.ec2", "detail.cpu", 95.0, "detail.mem", 70.0);
        Map<String, Object> nested1 = Map.of("source", "aws.ec2", "detail", Map.of("cpu", 95.0, "mem", 70.0));
        assertThat(machine.match(flat1, nested1))
            .containsExactly("high-load");

        Map<String, Object> flat2 = Map.of("source", "aws.ec2", "detail.cpu", 95.0, "detail.mem", 60.0);
        Map<String, Object> nested2 = Map.of("source", "aws.ec2", "detail", Map.of("cpu", 95.0, "mem", 60.0));
        assertThat(machine.match(flat2, nested2))
            .as("cpu high but combined not enough")
            .isEmpty();

        Map<String, Object> flat3 = Map.of("source", "aws.s3", "detail.cpu", 95.0, "detail.mem", 70.0);
        Map<String, Object> nested3 = Map.of("source", "aws.s3", "detail", Map.of("cpu", 95.0, "mem", 70.0));
        assertThat(machine.match(flat3, nested3))
            .as("wrong source")
            .isEmpty();
    }

    @Test
    void multipleRules_correctRouting() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("ec2-rule", PatternParser.parse("{ source: \"aws.ec2\" }"));
        machine.addPattern("s3-rule", PatternParser.parse("{ source: \"aws.s3\" }"));

        assertThat(machine.match(Map.of("source", "aws.ec2"))).containsExactly("ec2-rule");
        assertThat(machine.match(Map.of("source", "aws.s3"))).containsExactly("s3-rule");
        assertThat(machine.match(Map.of("source", "aws.lambda"))).isEmpty();
    }

    @Test
    void orAlternatives_matchesAny() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("active-states", PatternParser.parse(
            "{ state: \"running\" | \"starting\" | \"pending\" }"));

        assertThat(machine.match(Map.of("state", "running"))).containsExactly("active-states");
        assertThat(machine.match(Map.of("state", "pending"))).containsExactly("active-states");
        assertThat(machine.match(Map.of("state", "stopped"))).isEmpty();
    }

    @Test
    void noRulesMatch_emptyResult() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("specific", PatternParser.parse("{ key: \"value\" }"));

        assertThat(machine.match(Map.of("other", "data"))).isEmpty();
    }

    @Test
    void multipleRulesMatchSameEvent() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("aws-any", PatternParser.parse("{ source: prefix(\"aws.\") }"));
        machine.addPattern("ec2-specific", PatternParser.parse("{ source: \"aws.ec2\" }"));

        assertThat(machine.match(Map.of("source", "aws.ec2")))
            .containsExactlyInAnyOrder("aws-any", "ec2-specific");
    }
}
