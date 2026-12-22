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

class FinderTest {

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

    private Finder<Doctor> createDoctorFinder(Object root) {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select(Doctor.class)
        ));
        return new Finder<>(root, nfa, Doctor.class);
    }

    @Test
    void toListMaterializesEagerly() {
        var finder = createDoctorFinder(sampleHospital());
        List<Doctor> doctors = finder.toList();
        assertThat(doctors).hasSize(3);
    }

    @Test
    void firstShortCircuits() {
        var finder = createDoctorFinder(sampleHospital());
        Doctor first = finder.first();
        assertThat(first).isNotNull();
        assertThat(first.name()).isEqualTo("Dr. Smith");
    }

    @Test
    void firstOnEmptyReturnsNull() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.select(Doctor.class).where(o -> false)
        ));
        var finder = new Finder<>(sampleHospital(), nfa, Doctor.class);
        assertThat(finder.first()).isNull();
    }

    @Test
    void countWithoutMaterializing() {
        var finder = createDoctorFinder(sampleHospital());
        assertThat(finder.count()).isEqualTo(3);
    }

    @Test
    void limitTakesFirstN() {
        var finder = createDoctorFinder(sampleHospital()).limit(2);
        assertThat(finder.toList()).hasSize(2);
    }

    @Test
    void limitZeroReturnsEmpty() {
        var finder = createDoctorFinder(sampleHospital()).limit(0);
        assertThat(finder.toList()).isEmpty();
    }

    @Test
    void dedupByIdentity() {
        var sharedDoctor = new Doctor("Dr. Shared", 100000, true);
        var team1 = new Team("Team1", List.of(sharedDoctor, new Doctor("Dr. A", 90000, true)));
        var team2 = new Team("Team2", List.of(sharedDoctor, new Doctor("Dr. B", 85000, true)));
        var dept = new Department("Dept", 400000, List.of(team1, team2));
        var hospital = new Hospital("H", List.of(dept));

        var withDupes = createDoctorFinder(hospital).toList();
        var withoutDupes = createDoctorFinder(hospital).dedup().toList();

        assertThat(withoutDupes.size()).isLessThanOrEqualTo(withDupes.size());
        long sharedCount = withoutDupes.stream().filter(d -> d.name().equals("Dr. Shared")).count();
        assertThat(sharedCount).isEqualTo(1);
    }

    @Test
    void finderIsImmutable() {
        var f1 = createDoctorFinder(sampleHospital());
        var f2 = f1.limit(1);
        assertThat(f1.toList()).hasSize(3);
        assertThat(f2.toList()).hasSize(1);
    }

    @Test
    void iterableForEach() {
        var finder = createDoctorFinder(sampleHospital());
        var names = new ArrayList<String>();
        for (Doctor d : finder) {
            names.add(d.name());
        }
        assertThat(names).containsExactly("Dr. Smith", "Dr. Jones", "Dr. Wilson");
    }
}
