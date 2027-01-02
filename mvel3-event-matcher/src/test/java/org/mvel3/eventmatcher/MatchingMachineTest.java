package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;
import org.mvel3.pattern.FieldPredicate;
import org.mvel3.pattern.PatternParser;
import org.mvel3.pattern.PredicateType;
import org.mvel3.pattern.StructuralPattern;

import java.util.List;
import java.util.Map;
import java.util.Optional;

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

    @Test
    void fieldLevelCounting_sameFieldDifferentSubsystems_matchesOnFieldNotPredicateCount() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("exact-and-expr", new StructuralPattern(
                List.of(
                        new FieldPredicate("source", PredicateType.EXACT, "aws.ec2"),
                        new FieldPredicate("source", PredicateType.EXPRESSION, "value.length() > 3")
                       ),
                Optional.empty()
        ));

        // Both predicates satisfied — should match via field-level counting
        assertThat(machine.match(Map.of("source", "aws.ec2")))
                .containsExactly("exact-and-expr");
    }

    @Test
    void fieldLevelCounting_prefixAndExactSameField_trieDedupDoesNotCauseUndercounting() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("prefix-and-exact", new StructuralPattern(
                List.of(
                        new FieldPredicate("source", PredicateType.PREFIX, "aws."),
                        new FieldPredicate("source", PredicateType.EXACT, "aws.ec2")
                       ),
                Optional.empty()
        ));

        // Both prefix "aws." and exact "aws.ec2" match — trie returns Set{rule}
        // With predicate counting: count=1 < ruleFieldCount=2 → false negative
        // With field-level counting: field "source" matched → correct positive
        assertThat(machine.match(Map.of("source", "aws.ec2")))
                .containsExactly("prefix-and-exact");
    }

    @Test
    void fieldLevelCounting_exactOrMultiField_correctCounting() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("multi-field-or", PatternParser.parse(
                "{ tier: \"gold\" | \"silver\", status: \"active\" }"));

        assertThat(machine.match(Map.of("tier", "gold", "status", "active")))
                .containsExactly("multi-field-or");
        assertThat(machine.match(Map.of("tier", "silver", "status", "active")))
                .containsExactly("multi-field-or");
        assertThat(machine.match(Map.of("tier", "gold", "status", "inactive")))
                .isEmpty();
        assertThat(machine.match(Map.of("tier", "bronze", "status", "active")))
                .isEmpty();
    }


    @Test
    void dynamicReordering_skewedSelectivity_mostSelectiveFieldFirst() {
        var machine = new MatchingMachine<String>();
        // Field A: 10 rules, all matching different values
        for (int i = 0; i < 10; i++) {
            machine.addPattern("a-rule-" + i, PatternParser.parse(
                    "{ fieldA: \"a-" + i + "\", fieldB: \"b-" + i + "\", fieldC: \"c-" + i + "\" }"));
        }
        // Field B: 100 rules — static ordering puts this last
        for (int i = 10; i < 110; i++) {
            machine.addPattern("b-rule-" + i, PatternParser.parse(
                    "{ fieldB: \"b-" + i + "\" }"));
        }

        // Event where fieldB matches 0 rules (eliminates everything immediately)
        // Dynamic reordering should detect this and evaluate fieldB first
        assertThat(machine.match(Map.of("fieldA", "a-5", "fieldB", "no-match", "fieldC", "c-5")))
                .isEmpty();

        // Event that does match — dynamic reordering shouldn't break correctness
        assertThat(machine.match(Map.of("fieldA", "a-5", "fieldB", "b-5", "fieldC", "c-5")))
                .containsExactly("a-rule-5");
    }

    @Test
    void twoFieldEvent_noReorderingOverhead() {
        var machine = new MatchingMachine<String>();
        machine.addPattern("rule-1", PatternParser.parse("{ source: \"aws.ec2\", detail.state: \"running\" }"));
        machine.addPattern("rule-2", PatternParser.parse("{ source: \"aws.s3\", detail.state: \"active\" }"));

        assertThat(machine.match(Map.of("source", "aws.ec2", "detail.state", "running")))
                .containsExactly("rule-1");
        assertThat(machine.match(Map.of("source", "aws.s3", "detail.state", "stopped")))
                .isEmpty();
    }
}
