/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.mvel3.oopath;

import org.junit.jupiter.api.Test;
import org.mvel3.units.BaseTuple;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PatternStepTest {

    record Department(String name) {}
    record Employee(String name, int salary) {}
    record Division(String name) {}

    @Test
    void typeStepDefaultsToOnce() {
        var step = PatternStep.type(Department.class);
        assertThat(step).isInstanceOf(PatternStep.TypeStep.class);
        assertThat(step.quantifier()).isEqualTo(Quantifier.ONCE);
    }

    @Test
    void typeStepWithStar() {
        var step = PatternStep.type(Department.class).star();
        assertThat(step.quantifier()).isEqualTo(Quantifier.ZERO_OR_MORE);
        assertThat(step).isInstanceOf(PatternStep.TypeStep.class);
        assertThat(((PatternStep.TypeStep) step).type()).isEqualTo(Department.class);
    }

    @Test
    void typeStepWithPlus() {
        var step = PatternStep.type(Department.class).plus();
        assertThat(step.quantifier()).isEqualTo(Quantifier.ONE_OR_MORE);
    }

    @Test
    void typeStepWithOptional() {
        var step = PatternStep.type(Department.class).optional();
        assertThat(step.quantifier()).isEqualTo(Quantifier.OPTIONAL);
    }

    @Test
    void selectionStep() {
        var step = PatternStep.select(Employee.class);
        assertThat(step).isInstanceOf(PatternStep.SelectionStep.class);
        assertThat(((PatternStep.SelectionStep) step).targetType()).isEqualTo(Employee.class);
        assertThat(step.quantifier()).isEqualTo(Quantifier.ONCE);
    }

    @Test
    void wildcardStep() {
        var step = PatternStep.wildcard().star();
        assertThat(step).isInstanceOf(PatternStep.WildcardStep.class);
        assertThat(step.quantifier()).isEqualTo(Quantifier.ZERO_OR_MORE);
    }

    @Test
    void propertyStep() {
        var step = PatternStep.property("employees");
        assertThat(step).isInstanceOf(PatternStep.PropertyStep.class);
        assertThat(((PatternStep.PropertyStep) step).propertyName()).isEqualTo("employees");
    }

    @Test
    void groupWithAlternation() {
        var group = PatternStep.group(
                List.of(PatternStep.type(Department.class)),
                List.of(PatternStep.type(Division.class))
        ).plus();
        assertThat(group).isInstanceOf(PatternStep.GroupStep.class);
        assertThat(group.quantifier()).isEqualTo(Quantifier.ONE_OR_MORE);
        assertThat(((PatternStep.GroupStep) group).alternatives()).hasSize(2);
    }

    @Test
    void quantifierExact() {
        var step = PatternStep.type(Department.class).times(3);
        assertThat(step.quantifier()).isEqualTo(Quantifier.exact(3));
        assertThat(((Quantifier.Exact) step.quantifier()).n()).isEqualTo(3);
    }

    @Test
    void quantifierRange() {
        var step = PatternStep.type(Department.class).range(1, 3);
        assertThat(step.quantifier()).isEqualTo(Quantifier.range(1, 3));
        Quantifier.Range range = (Quantifier.Range) step.quantifier();
        assertThat(range.min()).isEqualTo(1);
        assertThat(range.max()).isEqualTo(3);
    }

    @Test
    void predicateOnStep() {
        var step = PatternStep.select(Employee.class)
                .where(o -> ((Employee) o).salary() > 50000);
        assertThat(step).isInstanceOf(PatternStep.SelectionStep.class);
        assertThat(step.guard().test(new Employee("Alice", 80000), new BaseTuple.Tuple0())).isTrue();
        assertThat(step.guard().test(new Employee("Bob", 30000), new BaseTuple.Tuple0())).isFalse();
    }

    @Test
    void bindingNameSetByAs() {
        var step = PatternStep.type(Department.class).as("dept");
        assertThat(step.bindingName()).isEqualTo("dept");
    }

    @Test
    void bindingNamePreservedByQuantifier() {
        var step = PatternStep.type(Department.class).as("dept").star();
        assertThat(step.bindingName()).isEqualTo("dept");
    }

    @Test
    void bindingNameNullByDefault() {
        var step = PatternStep.type(Department.class);
        assertThat(step.bindingName()).isNull();
    }

    @Test
    void whereWithPatternGuard() {
        var step = PatternStep.select(Employee.class)
                .where((PatternGuard) (input, ctx) -> ((Employee) input).salary() > 50000);
        assertThat(step.guard().test(new Employee("Alice", 80000), new BaseTuple.Tuple0())).isTrue();
        assertThat(step.guard().test(new Employee("Bob", 30000), new BaseTuple.Tuple0())).isFalse();
    }
}
