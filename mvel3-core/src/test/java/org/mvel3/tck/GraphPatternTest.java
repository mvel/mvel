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
package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.mvel3.interpreter.InterpretedEvaluator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GraphPatternTest {

    // Medical hierarchy: Hospital → departments → Department → teams → Team → members → Doctor
    public static class Hospital {
        private final String name;
        private final List<Department> departments;
        public Hospital(String name, List<Department> departments) { this.name = name; this.departments = departments; }
        public String getName() { return name; }
        public List<Department> getDepartments() { return departments; }
    }

    public static class Department {
        private final String name;
        private final int budget;
        private final List<Team> teams;
        public Department(String name, int budget, List<Team> teams) { this.name = name; this.budget = budget; this.teams = teams; }
        public String getName() { return name; }
        public int getBudget() { return budget; }
        public List<Team> getTeams() { return teams; }
    }

    public static class Team {
        private final String name;
        private final List<Doctor> members;
        public Team(String name, List<Doctor> members) { this.name = name; this.members = members; }
        public String getName() { return name; }
        public List<Doctor> getMembers() { return members; }
    }

    public static class Doctor {
        private final String name;
        private final int salary;
        private final boolean active;
        public Doctor(String name, int salary, boolean active) { this.name = name; this.salary = salary; this.active = active; }
        public String getName() { return name; }
        public int getSalary() { return salary; }
        public boolean isActive() { return active; }
    }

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

    private static final java.util.Set<String> IMPORTS = java.util.Set.of(
            "org.mvel3.tck.GraphPatternTest.Hospital",
            "org.mvel3.tck.GraphPatternTest.Department",
            "org.mvel3.tck.GraphPatternTest.Team",
            "org.mvel3.tck.GraphPatternTest.Doctor"
    );

    @SuppressWarnings("unchecked")
    private <T> T eval(String expr, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expr, IMPORTS).eval(vars);
    }

    @Test
    void simpleRecursiveDescent() {
        var vars = Map.of("hospital", (Object) sampleHospital());
        List<?> doctors = eval("hospital./..<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void recursiveDescentWithPredicate() {
        var vars = Map.of("hospital", (Object) sampleHospital());
        List<?> doctors = eval("hospital./..<Doctor>[active]", vars);
        assertThat(doctors).hasSize(2);
    }

    @Test
    void typePatternWithQuantifier() {
        var vars = Map.of("hospital", (Object) sampleHospital());
        List<?> doctors = eval("hospital./Department*/<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void patternThenPropertyContinuation() {
        var vars = Map.of("hospital", (Object) sampleHospital());
        List<String> names = eval("hospital./..<Doctor>[active]/name", vars);
        assertThat(names).containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    void selectionWithoutRecursion() {
        var vars = Map.of("hospital", (Object) sampleHospital());
        List<?> depts = eval("hospital./<Department>", vars);
        assertThat(depts).hasSize(2);
    }

    @Test
    void cycleDoesNotHang() {
        var node = new java.util.HashMap<String, Object>();
        node.put("name", "A");
        node.put("child", node);
        var vars = Map.of("root", (Object) node);
        List<?> result = eval("root./..<String>", vars);
        assertThat(result).isNotNull();
    }
}
