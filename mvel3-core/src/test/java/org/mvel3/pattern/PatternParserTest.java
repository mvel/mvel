package org.mvel3.pattern;

import org.junit.jupiter.api.Test;
import org.mvel3.MVELParseException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PatternParserTest {

    @Test
    void parseSingleExactMatch_cloudEventSource() {
        StructuralPattern pattern = PatternParser.parse("{ source: \"aws.ec2\" }");

        assertThat(pattern.fieldPredicates()).hasSize(1);
        assertThat(pattern.fieldPredicates().get(0))
            .extracting(FieldPredicate::fieldPath, FieldPredicate::type, FieldPredicate::value)
            .containsExactly("source", PredicateType.EXACT, "aws.ec2");
    }

    @Test
    void parseMultipleFields_ec2StateChange() {
        StructuralPattern pattern = PatternParser.parse("""
            { source: "aws.ec2",
              detail.state: "running" }
            """);

        assertThat(pattern.fieldPredicates()).hasSize(2);
        assertThat(pattern.fieldPredicates().get(0).fieldPath()).isEqualTo("source");
        assertThat(pattern.fieldPredicates().get(1).fieldPath()).isEqualTo("detail.state");
    }

    @Test
    void parseOrAlternatives_instanceStates() {
        StructuralPattern pattern = PatternParser.parse("""
            { state: "running" | "stopped" }
            """);

        assertThat(pattern.fieldPredicates().get(0).type()).isEqualTo(PredicateType.EXACT_OR);
        assertThat(pattern.fieldPredicates().get(0).value())
            .isEqualTo(List.of("running", "stopped"));
    }

    @Test
    void parseNumericExpression_inventoryCount() {
        StructuralPattern pattern = PatternParser.parse("""
            { detail.count: value > 0 && value <= 5 }
            """);

        assertThat(pattern.fieldPredicates().get(0).type()).isEqualTo(PredicateType.EXPRESSION);
        assertThat(pattern.fieldPredicates().get(0).value()).isEqualTo("value > 0 && value <= 5");
    }

    @Test
    void parsePrefixFunction_awsSourceFamily() {
        StructuralPattern pattern = PatternParser.parse("""
            { source: prefix("aws.") }
            """);

        assertThat(pattern.fieldPredicates().get(0).type()).isEqualTo(PredicateType.PREFIX);
        assertThat(pattern.fieldPredicates().get(0).value()).isEqualTo("aws.");
    }

    @Test
    void parseRegexFunction_emailPattern() {
        StructuralPattern pattern = PatternParser.parse("""
            { email: matches(".*@.*\\\\..*") }
            """);

        assertThat(pattern.fieldPredicates().get(0).type()).isEqualTo(PredicateType.REGEX);
    }

    @Test
    void parseWithWhereClause_crossFieldComparison() {
        StructuralPattern pattern = PatternParser.parse("""
            { source: "aws.ec2" } where detail.a > detail.b
            """);

        assertThat(pattern.whereGuard()).isPresent();
        assertThat(pattern.whereGuard().get().expression()).isEqualTo("detail.a > detail.b");
    }

    @Test
    void parseNestedStructure_ec2Detail() {
        StructuralPattern pattern = PatternParser.parse("""
            { detail: { state: "running", count: value > 0 } }
            """);

        assertThat(pattern.fieldPredicates()).hasSize(2);
        assertThat(pattern.fieldPredicates().get(0).fieldPath()).isEqualTo("detail.state");
        assertThat(pattern.fieldPredicates().get(1).fieldPath()).isEqualTo("detail.count");
    }

    @Test
    void parseDeeplyNested_threeLevels() {
        StructuralPattern pattern = PatternParser.parse("""
            { detail: { instance: { state: "running" } } }
            """);

        assertThat(pattern.fieldPredicates()).hasSize(1);
        assertThat(pattern.fieldPredicates().get(0).fieldPath()).isEqualTo("detail.instance.state");
        assertThat(pattern.fieldPredicates().get(0).value()).isEqualTo("running");
    }

    @Test
    void malformedPattern_throwsParseException() {
        assertThatThrownBy(() -> PatternParser.parse("not a pattern"))
            .isInstanceOf(MVELParseException.class);
    }

    @Test
    void emptyPattern_throwsParseException() {
        assertThatThrownBy(() -> PatternParser.parse("{}"))
            .isInstanceOf(MVELParseException.class);
    }
}
