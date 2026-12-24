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

class GraphPatternEngineTest {

    record Hospital(String name, List<Department> departments) {}
    record Department(String name, int budget, List<Team> teams) {}
    record Team(String name, List<Doctor> members) {}
    record Doctor(String name, int salary, boolean active) {}

    private Hospital sampleHospital() {
        return new Hospital("General", List.of(
                new Department("Cardiology", 500000, List.of(
                        new Team("Alpha", List.of(
                                new Doctor("Dr. Smith", 150000, true),
                                new Doctor("Dr. Jones", 120000, false)
                        ))
                )),
                new Department("Neurology", 300000, List.of(
                        new Team("Beta", List.of(
                                new Doctor("Dr. Wilson", 180000, true)
                        ))
                ))
        ));
    }

    @Test
    void findAllDoctorsAnywhere() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Jones", "Dr. Wilson");
    }

    @Test
    void findDoctorsViaSpecificTypeChain() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Department.class).star(),
                PatternStep.type(Team.class),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Jones", "Dr. Wilson");
    }

    @Test
    void findActiveDoctorsWithPredicate() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select(Doctor.class).where(o -> ((Doctor) o).active())
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    void cycleDetectionPreventsInfiniteLoop() {
        record Node(String name, List<Node> children) {}
        var children = new ArrayList<Node>();
        var a = new Node("A", children);
        var b = new Node("B", new ArrayList<>(List.of(a)));
        children.add(b);

        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select(Node.class).where(o -> ((Node) o).name().equals("Z"))
        ));
        var engine = new GraphPatternEngine<>(nfa, Node.class);
        var results = new ArrayList<Node>();
        engine.match(a).forEachRemaining(results::add);

        assertThat(results).isEmpty();
    }

    @Test
    void findTeamsAtDepthOne() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Department.class),
                PatternStep.select(Team.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Team.class);
        var results = new ArrayList<Team>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Team::name)
                .containsExactly("Alpha", "Beta");
    }


    @Test
    void guardAccessesBoundValuesViaTuple() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Department.class).as("dept"),
                PatternStep.type(Team.class),
                PatternStep.select(Doctor.class)
                           .where((PatternGuard) (input, ctx) -> {
                               Department dept = ctx.get(0);
                               return dept.budget() > 400000;
                           })
                                            ));
        var engine  = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Doctor::name)
                           .containsExactly("Dr. Smith", "Dr. Jones");
    }

    @Test
    void findHighBudgetDepartments() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select(Department.class).where(o -> ((Department) o).budget() > 400000)
        ));
        var engine = new GraphPatternEngine<>(nfa, Department.class);
        var results = new ArrayList<Department>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        assertThat(results).extracting(Department::name)
                .containsExactly("Cardiology");
    }
}
