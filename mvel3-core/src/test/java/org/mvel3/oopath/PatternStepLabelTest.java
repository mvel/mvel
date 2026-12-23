package org.mvel3.oopath;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PatternStepLabelTest {

    @Test
    void typeStepFromStringHasNullClass() {
        PatternStep.TypeStep step = PatternStep.type("Department");
        assertThat(step.typeName()).isEqualTo("Department");
        assertThat(step.type()).isNull();
        assertThat(step.quantifier()).isEqualTo(Quantifier.ONCE);
    }

    @Test
    void typeStepFromClassHasTypeName() {
        PatternStep.TypeStep step = PatternStep.type(String.class);
        assertThat(step.typeName()).isEqualTo("String");
        assertThat(step.type()).isEqualTo(String.class);
    }

    @Test
    void selectionStepFromStringHasNullClass() {
        PatternStep.SelectionStep step = PatternStep.select("Employee");
        assertThat(step.typeName()).isEqualTo("Employee");
        assertThat(step.targetType()).isNull();
        assertThat(step.quantifier()).isEqualTo(Quantifier.ONCE);
    }

    @Test
    void selectionStepFromClassHasTypeName() {
        PatternStep.SelectionStep step = PatternStep.select(String.class);
        assertThat(step.typeName()).isEqualTo("String");
        assertThat(step.targetType()).isEqualTo(String.class);
    }

    @Test
    void labelBasedTypeStepQuantifiers() {
        var step = PatternStep.type("Department");
        assertThat(((PatternStep.TypeStep) step.star()).typeName()).isEqualTo("Department");
        assertThat(((PatternStep.TypeStep) step.plus()).typeName()).isEqualTo("Department");
        assertThat(((PatternStep.TypeStep) step.optional()).typeName()).isEqualTo("Department");
        assertThat(((PatternStep.TypeStep) step.times(3)).typeName()).isEqualTo("Department");
        assertThat(((PatternStep.TypeStep) step.range(1, 5)).typeName()).isEqualTo("Department");
    }

    @Test
    void labelBasedSelectionStepQuantifiers() {
        var step = PatternStep.select("Employee");
        assertThat(((PatternStep.SelectionStep) step.star()).typeName()).isEqualTo("Employee");
        assertThat(((PatternStep.SelectionStep) step.where(o -> true)).typeName()).isEqualTo("Employee");
    }
}
