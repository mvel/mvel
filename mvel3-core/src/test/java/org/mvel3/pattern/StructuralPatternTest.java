package org.mvel3.pattern;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class StructuralPatternTest {

    @Test
    void singleExactFieldPredicate() {
        var pred = new FieldPredicate("source", PredicateType.EXACT, "aws.ec2");
        var pattern = new StructuralPattern(List.of(pred), Optional.empty());

        assertThat(pattern.fieldPredicates()).hasSize(1);
        assertThat(pattern.fieldPredicates().get(0).fieldPath()).isEqualTo("source");
        assertThat(pattern.fieldPredicates().get(0).type()).isEqualTo(PredicateType.EXACT);
        assertThat(pattern.fieldPredicates().get(0).value()).isEqualTo("aws.ec2");
        assertThat(pattern.whereGuard()).isEmpty();
    }

    @Test
    void multipleFieldsAndTogether() {
        var pattern = new StructuralPattern(List.of(
            new FieldPredicate("source", PredicateType.EXACT, "aws.ec2"),
            new FieldPredicate("detail.state", PredicateType.EXACT, "running")
        ), Optional.empty());

        assertThat(pattern.fieldPredicates()).hasSize(2);
        assertThat(pattern.fieldPredicates().get(1).fieldPath()).isEqualTo("detail.state");
    }

    @Test
    void patternWithWhereGuard() {
        var guard = new WhereGuard("detail.cpuUtilization > detail.memoryUtilization");
        var pattern = new StructuralPattern(
            List.of(new FieldPredicate("detail.cpuUtilization", PredicateType.EXPRESSION, "value > 90.0")),
            Optional.of(guard)
        );

        assertThat(pattern.whereGuard()).isPresent();
        assertThat(pattern.whereGuard().get().expression())
            .isEqualTo("detail.cpuUtilization > detail.memoryUtilization");
    }

    @Test
    void nestedFieldPathDottedNotation() {
        var pred = new FieldPredicate("detail.instance.state", PredicateType.EXACT, "running");
        assertThat(pred.fieldPath()).isEqualTo("detail.instance.state");
    }

    @Test
    void exactOrPredicate() {
        var pred = new FieldPredicate("detail.state", PredicateType.EXACT_OR,
            List.of("running", "initializing"));
        assertThat(pred.type()).isEqualTo(PredicateType.EXACT_OR);
        assertThat(pred.value()).isEqualTo(List.of("running", "initializing"));
    }
}
