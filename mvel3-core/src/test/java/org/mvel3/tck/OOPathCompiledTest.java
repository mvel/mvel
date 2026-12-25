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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.test.ExecutionMode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class OOPathCompiledTest {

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

    private static final Set<String> IMPORTS = Set.of(
            "org.mvel3.tck.OOPathCompiledTest.Hospital",
            "org.mvel3.tck.OOPathCompiledTest.Department",
            "org.mvel3.tck.OOPathCompiledTest.Team",
            "org.mvel3.tck.OOPathCompiledTest.Doctor"
    );

    @SuppressWarnings("unchecked")
    private <T> T evalCompiled(String expr, Map<String, Object> vars) {
        return (T) MVEL.executeExpression(Mode.COMPILED, expr, IMPORTS, new HashMap<>(vars));
    }

    // --- Basic OOPath in compiled mode ---

    @Test
    void basicOoPathSingleLevel() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<String> depts = evalCompiled("hospital./departments/name", vars);
        assertThat(depts).containsExactly("Cardiology", "Neurology");
    }

    @Test
    void basicOoPathWithPredicate() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<String> depts = evalCompiled("hospital./departments[budget > 400000]/name", vars);
        assertThat(depts).containsExactly("Cardiology");
    }

    // --- Graph pattern OOPath in compiled mode ---

    @Test
    void graphPatternRecursiveDescent() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<?> doctors = evalCompiled("hospital./..<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void graphPatternRecursiveDescentWithPredicate() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<?> doctors = evalCompiled("hospital./..<Doctor>[active]", vars);
        assertThat(doctors).hasSize(2);
    }

    @Test
    void graphPatternTypeWithQuantifier() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<?> doctors = evalCompiled("hospital./Department*/..<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void graphPatternThenPropertyContinuation() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<String> names = evalCompiled("hospital./..<Doctor>[active]/name", vars);
        assertThat(names).containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    void graphPatternAlternation() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<?> doctors = evalCompiled("hospital./(Department|Team)*/<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void graphPatternSequenceGroup() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<?> doctors = evalCompiled("hospital./(Department/Team)+/<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void graphPatternPredicateWithComparison() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<?> doctors = evalCompiled("hospital./..<Doctor>[salary > 130000]", vars);
        assertThat(doctors).hasSize(2);
        assertThat(doctors).extracting("name").containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    void graphPatternSequenceGroupWithPredicate() {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        List<?> doctors = evalCompiled("hospital./(Department[budget > 400000]/Team)+/<Doctor>", vars);
        assertThat(doctors).hasSize(2);
        assertThat(doctors).extracting("name").containsExactly("Dr. Smith", "Dr. Jones");
    }

    // --- Cross-path consistency: compiled must match interpreted ---

    @Test
    void crossPathRecursiveDescent() {
        assertCrossPath("hospital./..<Doctor>");
    }

    @Test
    void crossPathRecursiveDescentWithPredicate() {
        assertCrossPath("hospital./..<Doctor>[active]");
    }

    @Test
    void crossPathTypePattern() {
        assertCrossPath("hospital./Department*/..<Doctor>");
    }

    @Test
    void crossPathAlternation() {
        assertCrossPath("hospital./(Department|Team)*/<Doctor>");
    }

    @Test
    void crossPathPropertyContinuation() {
        assertCrossPath("hospital./..<Doctor>[active]/name");
    }

    @Test
    void crossPathSequenceGroup() {
        assertCrossPath("hospital./(Department/Team)+/<Doctor>");
    }

    // --- Wildcard steps in both modes: "./*" is not a block comment here ---

    @SuppressWarnings("unchecked")
    private <T> T eval(ExecutionMode mode, String expr, Map<String, Object> vars) {
        return (T) mode.eval(expr, IMPORTS, new HashMap<>(vars));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void wildcardAsLastStep(ExecutionMode mode) {
        Hospital hospital = sampleHospital();
        Map<String, Object> vars = Map.of("hospital", hospital);
        List<Object> children = eval(mode, "hospital./*", vars);
        assertThat(children).contains("General").containsAll(hospital.getDepartments());

        for (String expr : List.of(
                "(hospital./*).containsAll(hospital.departments)",
                "hospital./*.containsAll(hospital.departments)",
                "var all = hospital./*; return all.containsAll(hospital.departments);")) {
            Object result = eval(mode, expr, vars);
            assertThat(result).as(expr).isEqualTo(true);
        }

        List<?> twoPaths = eval(mode, "[hospital./*, hospital./*]", vars);
        assertThat(twoPaths).hasSize(2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void wildcardWithSpaceBeforeNextStep(ExecutionMode mode) {
        List<String> teams = eval(mode, "hospital./* /<Team>/name", Map.of("hospital", sampleHospital()));
        assertThat(teams).containsExactlyInAnyOrder("Alpha", "Beta");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void wildcardBeforeAnotherStep(ExecutionMode mode) {
        // the end of "Team*/" could close a comment
        for (String wildcard : List.of("*", "*+", "*?", "*{1,3}", "*[name != null]")) {
            List<?> doctors = eval(mode, "hospital./" + wildcard + "/Team*/<Doctor>", Map.of("hospital", sampleHospital()));
            assertThat(doctors).as(wildcard).extracting("name")
                    .containsExactlyInAnyOrder("Dr. Smith", "Dr. Jones", "Dr. Wilson");
        }
    }

    private void assertCrossPath(String expr) {
        Map<String, Object> vars = Map.of("hospital", sampleHospital());
        Object compiled = MVEL.executeExpression(Mode.COMPILED, expr, IMPORTS, new HashMap<>(vars));
        Object interpreted = MVEL.executeExpression(Mode.INTERPRETED, expr, IMPORTS, new HashMap<>(vars));
        assertThat(compiled).as("[%s] compiled vs interpreted", expr).isEqualTo(interpreted);
    }
}
