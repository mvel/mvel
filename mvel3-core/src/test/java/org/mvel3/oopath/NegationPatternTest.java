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

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NegationPatternTest {

    record Hospital(String name, List<Department> departments) {}
    record Department(String name, List<Object> staff) {}
    record Manager(String name, int salary) {}
    record Doctor(String name, int salary) {}
    record Nurse(String name, int salary) {}

    private Hospital sampleHospital() {
        return new Hospital("General", List.of(
                new Department("Cardiology", List.of(
                        new Manager("Dr. Boss", 200000),
                        new Doctor("Dr. Heart", 150000)
                )),
                new Department("Radiology", List.of(
                        new Doctor("Dr. Scan", 120000),
                        new Nurse("Nurse Ray", 80000)
                ))
        ));
    }

    @Test
    void negationBlocksPathWhenChildMatches() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Department.class),
                PatternStep.not(PatternStep.type(Manager.class)),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Scan");
    }

    @Test
    void negationPassesWhenNoChildMatches() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Department.class),
                PatternStep.not(PatternStep.type(Nurse.class)),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Heart");
    }

    @Test
    void negationWithPredicate() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Department.class),
                PatternStep.not(PatternStep.type(Doctor.class)
                        .where(o -> ((Doctor) o).salary() > 140000)),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Scan");
    }

    @Test
    void negationWithCorrelation() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Department.class).as("dept"),
                PatternStep.not(PatternStep.type(Doctor.class)
                        .where((PatternGuard) (input, ctx) -> {
                            Department dept = ctx.get(0);
                            Doctor doc = (Doctor) input;
                            return doc.name().startsWith(dept.name().substring(0, 1));
                        })),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Heart", "Dr. Scan");
    }

    @Test
    void negationStepRejectsQuantifiers() {
        var step = PatternStep.not(PatternStep.type(Manager.class));
        assertThatThrownBy(step::star)
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(step::plus)
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> step.times(2))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> step.range(1, 3))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void negationStepRejectsWhereAndAs() {
        var step = PatternStep.not(PatternStep.type(Manager.class));
        assertThatThrownBy(() -> step.where((PatternGuard) (input, ctx) -> true))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> step.where(o -> true))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> step.as("neg"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void negationStepFactoryAcceptsSingleStep() {
        var step = PatternStep.not(PatternStep.type(Manager.class));
        assertThat(step).isInstanceOf(PatternStep.NegationStep.class);
        assertThat(step.quantifier()).isEqualTo(Quantifier.ONCE);
    }

    @Test
    void multiStepNegationBlocksWhenSubPatternMatchesAcrossLevels() {
        // not(type(Department), type(Manager)) checks two levels deep from Hospital:
        // does any Department child contain a Manager?
        // General: Cardiology has Manager "Dr. Boss" → assertion matches → negation blocks
        // Clinic: Outpatient has only Doctors → assertion doesn't match → negation passes
        var clinic = new Hospital("Clinic", List.of(
                new Department("Outpatient", List.of(
                        new Doctor("Dr. Quick", 90000)
                                                    ))
                                                   ));

        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Hospital.class),
                PatternStep.not(
                        PatternStep.type(Department.class),
                        PatternStep.type(Manager.class)
                               ),
                PatternStep.select(Department.class)
                                            ));
        var engine  = new GraphPatternEngine<>(nfa, Department.class);
        var results = new ArrayList<Department>();
        engine.match(List.of(sampleHospital(), clinic)).forEachRemaining(results::add);

        // General blocked (Cardiology has Manager) — none of its departments selected
        // Clinic passes — Outpatient selected
        assertThat(results).extracting(Department::name)
                           .containsExactly("Outpatient");
    }

    @Test
    void multiStepNegationPassesWhenSubPatternDoesNotMatch() {
        // not(type(Department), type(Nurse)) — General has Nurse in Radiology
        // SurgeryCenter has no Nurse in any department
        var surgeryCenter = new Hospital("SurgeryCenter", List.of(
                new Department("Surgery", List.of(
                        new Doctor("Dr. Blade", 180000),
                        new Manager("Admin", 100000)
                                                 ))
                                                                 ));

        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Hospital.class),
                PatternStep.not(
                        PatternStep.type(Department.class),
                        PatternStep.type(Nurse.class)
                               ),
                PatternStep.select(Department.class)
                                            ));
        var engine  = new GraphPatternEngine<>(nfa, Department.class);
        var results = new ArrayList<Department>();
        engine.match(List.of(sampleHospital(), surgeryCenter)).forEachRemaining(results::add);

        // General blocked (Radiology has Nurse Ray)
        // SurgeryCenter passes — Surgery selected
        assertThat(results).extracting(Department::name)
                           .containsExactly("Surgery");
    }

    @Test
    void negationFactoryAcceptsVarargs() {
        var step = PatternStep.not(
                PatternStep.type(Department.class),
                PatternStep.type(Doctor.class)
                                  );
        assertThat(step).isInstanceOf(PatternStep.NegationStep.class);
        assertThat(step.quantifier()).isEqualTo(Quantifier.ONCE);
        assertThat(((PatternStep.NegationStep) step).negated()).hasSize(2);
    }
}
