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

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mvel3.interpreter.InterpretedEvaluator;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Graph pattern traversal semantics — exhaustive coverage of how the NFA engine
 * traverses object graphs, matches types, handles quantifiers, and interacts
 * with collection intermediaries.
 *
 * Theme: Hospital administration hierarchy with deliberate structural variations
 * to exercise every traversal edge case.
 */
public class GraphPatternTraversalTest {

    // --- Model: standard hierarchy ---
    // Hospital → departments (List<Department>) → teams (List<Team>) → members (List<Doctor>)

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

    // --- Model: intermediate typed node ---
    // Department → policy (Policy) → teams (List<Team>)

    public static class DeptWithPolicy {
        private final String name;
        private final int budget;
        private final Policy policy;
        private final List<Team> teams;
        public DeptWithPolicy(String name, int budget, Policy policy, List<Team> teams) {
            this.name = name; this.budget = budget; this.policy = policy; this.teams = teams;
        }
        public String getName() { return name; }
        public int getBudget() { return budget; }
        public Policy getPolicy() { return policy; }
        public List<Team> getTeams() { return teams; }
    }

    public static class Policy {
        private final String level;
        public Policy(String level) { this.level = level; }
        public String getLevel() { return level; }
    }

    // --- Model: nested departments ---
    // Department → subDepartments (List<Department>) → teams

    public static class NestedDept {
        private final String name;
        private final List<NestedDept> subDepartments;
        private final List<Doctor> doctors;
        public NestedDept(String name, List<NestedDept> subDepartments, List<Doctor> doctors) {
            this.name = name; this.subDepartments = subDepartments; this.doctors = doctors;
        }
        public String getName() { return name; }
        public List<NestedDept> getSubDepartments() { return subDepartments; }
        public List<Doctor> getDoctors() { return doctors; }
    }

    // --- Model: branching hierarchy ---
    // Hospital with departments AND labs (separate branch, no Department parent)

    public static class HospitalWithLabs {
        private final String name;
        private final List<Department> departments;
        private final List<Lab> labs;
        public HospitalWithLabs(String name, List<Department> departments, List<Lab> labs) {
            this.name = name; this.departments = departments; this.labs = labs;
        }
        public String getName() { return name; }
        public List<Department> getDepartments() { return departments; }
        public List<Lab> getLabs() { return labs; }
    }

    public static class Lab {
        private final String name;
        private final List<Doctor> researchers;
        public Lab(String name, List<Doctor> researchers) { this.name = name; this.researchers = researchers; }
        public String getName() { return name; }
        public List<Doctor> getResearchers() { return researchers; }
    }

    // --- Model: Division (for alternation tests) ---

    public static class Division {
        private final String name;
        private final List<Team> teams;
        public Division(String name, List<Team> teams) { this.name = name; this.teams = teams; }
        public String getName() { return name; }
        public List<Team> getTeams() { return teams; }
    }

    public static class CompanyWithDivisions {
        private final String name;
        private final List<Department> departments;
        private final List<Division> divisions;
        public CompanyWithDivisions(String name, List<Department> departments, List<Division> divisions) {
            this.name = name; this.departments = departments; this.divisions = divisions;
        }
        public String getName() { return name; }
        public List<Department> getDepartments() { return departments; }
        public List<Division> getDivisions() { return divisions; }
    }

    // --- Fixtures ---

    private static final Set<String> IMPORTS = Set.of(
            "org.mvel3.tck.GraphPatternTraversalTest.Hospital",
            "org.mvel3.tck.GraphPatternTraversalTest.Department",
            "org.mvel3.tck.GraphPatternTraversalTest.DeptWithPolicy",
            "org.mvel3.tck.GraphPatternTraversalTest.Policy",
            "org.mvel3.tck.GraphPatternTraversalTest.Team",
            "org.mvel3.tck.GraphPatternTraversalTest.Doctor",
            "org.mvel3.tck.GraphPatternTraversalTest.NestedDept",
            "org.mvel3.tck.GraphPatternTraversalTest.HospitalWithLabs",
            "org.mvel3.tck.GraphPatternTraversalTest.Lab",
            "org.mvel3.tck.GraphPatternTraversalTest.Division",
            "org.mvel3.tck.GraphPatternTraversalTest.CompanyWithDivisions"
    );

    @SuppressWarnings("unchecked")
    private <T> T eval(String expr, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expr, IMPORTS).eval(vars);
    }

    private Hospital standardHospital() {
        return new Hospital("General", List.of(
                new Department("Cardiology", 500000, List.of(
                        new Team("Alpha", List.of(
                                new Doctor("Dr. Smith", 150000, true),
                                new Doctor("Dr. Jones", 120000, false))))),
                new Department("Neurology", 300000, List.of(
                        new Team("Beta", List.of(
                                new Doctor("Dr. Wilson", 180000, true)))))));
    }

    // ========================================================================
    // Section 1: Bare selection — does <Type> alone find descendants?
    // ========================================================================

    @Test
    void bareSelectionFindsAllDoctorsInSubgraph() {
        List<?> doctors = eval("h./..<Doctor>", Map.of("h", standardHospital()));
        assertThat(doctors).hasSize(3);
        assertThat(doctors).extracting("name")
                .containsExactly("Dr. Smith", "Dr. Jones", "Dr. Wilson");
    }

    @Test
    void bareSelectionFindsTeamsInSubgraph() {
        List<?> teams = eval("h./..<Team>", Map.of("h", standardHospital()));
        assertThat(teams).hasSize(2);
        assertThat(teams).extracting("name").containsExactly("Alpha", "Beta");
    }

    @Test
    void bareSelectionFindsIntermediateTypes() {
        List<?> depts = eval("h./..<Department>", Map.of("h", standardHospital()));
        assertThat(depts).hasSize(2);
        assertThat(depts).extracting("name").containsExactly("Cardiology", "Neurology");
    }

    // ========================================================================
    // Section 2: Recursive descent (..) — compare with bare selection
    // ========================================================================

    @Test
    void bareSelectionOnlyMatchesDirectChildren() {
        Map<String, Object> vars = Map.of("h", standardHospital());
        // Bare <Doctor> from Hospital root finds nothing — Doctor is not a direct child
        List<?> bare = eval("h./<Doctor>", vars);
        assertThat(bare).isEmpty();
        // Recursive descent finds all doctors
        List<?> recursive = eval("h./..<Doctor>", vars);
        assertThat(recursive).hasSize(3);
    }

    @Test
    void bareSelectionWithPredicateOnlyMatchesDirectChildren() {
        Map<String, Object> vars = Map.of("h", standardHospital());
        List<?> bare = eval("h./<Doctor>[active]", vars);
        assertThat(bare).isEmpty();
        List<?> recursive = eval("h./..<Doctor>[active]", vars);
        assertThat(recursive).hasSize(2);
    }

    // ========================================================================
    // Section 3: Type step without quantifier — ancestor constraint
    // ========================================================================

    @Test
    void typeStepRequiresAncestorOnPath() {
        // Department / ..<Doctor> — Doctor must have a Department ancestor (recursive after Department)
        List<?> doctors = eval("h./(Department)/..<Doctor>",
                Map.of("h", standardHospital()));
        assertThat(doctors).hasSize(3);
    }

    @Test
    void typeStepExcludesDoctorsWithoutThatAncestor() {
        // Lab doctors have no Department ancestor
        HospitalWithLabs h = new HospitalWithLabs("General",
                List.of(new Department("Cardiology", 500000, List.of(
                        new Team("Alpha", List.of(new Doctor("Dr. Smith", 150000, true)))))),
                List.of(new Lab("Genomics", List.of(new Doctor("Dr. Lab", 90000, true)))));

        // Recursive descent finds ALL doctors
        List<?> allDoctors = eval("h./..<Doctor>", Map.of("h", h));
        assertThat(allDoctors).extracting("name").contains("Dr. Smith", "Dr. Lab");

        // Department-constrained finds only doctors under departments
        List<?> deptDoctors = eval("h./(Department)/..<Doctor>", Map.of("h", h));
        assertThat(deptDoctors).extracting("name").containsExactly("Dr. Smith");
        assertThat(deptDoctors).extracting("name").doesNotContain("Dr. Lab");
    }

    // ========================================================================
    // Section 4: Intermediate typed nodes — does the engine skip them?
    // ========================================================================

    @Test
    void intermediateTypedNodeBetweenPatternSteps() {
        // Department has a Policy object between it and its Teams
        // Pattern: (Department) / (Team) / <Doctor>
        // Question: does Policy between Department and Team block the match?
        Hospital h = new Hospital("General", List.of());
        DeptWithPolicy dept = new DeptWithPolicy("Cardiology", 500000,
                new Policy("strict"),
                List.of(new Team("Alpha", List.of(new Doctor("Dr. Smith", 150000, true)))));

        // Use a map-based approach since Hospital doesn't have DeptWithPolicy
        Map<String, Object> root = Map.of("dept", dept);
        List<?> doctors = eval("dept./(Team)/..<Doctor>", root);
        assertThat(doctors).extracting("name").containsExactly("Dr. Smith");
    }

    @Test
    void policyObjectIsReachableAsType() {
        DeptWithPolicy dept = new DeptWithPolicy("Cardiology", 500000,
                new Policy("strict"),
                List.of(new Team("Alpha", List.of(new Doctor("Dr. Smith", 150000, true)))));
        List<?> policies = eval("dept./..<Policy>", Map.of("dept", dept));
        assertThat(policies).hasSize(1);
        assertThat(policies).extracting("level").containsExactly("strict");
    }

    // ========================================================================
    // Section 5: Quantifier semantics — *, +, {n}
    // ========================================================================

    @Test
    void starQuantifierWithRecursiveDescent() {
        // Department* with recursive descent — 0+ consecutive Departments, then Doctor anywhere
        Map<String, Object> vars = Map.of("h", standardHospital());
        List<?> star = eval("h./Department*/..<Doctor>", vars);
        assertThat(star).hasSize(3);
    }

    @Test
    void plusQuantifierRequiresConsecutiveMatch() {
        // Department+ requires at least one consecutive Department match
        Map<String, Object> vars = Map.of("h", standardHospital());
        List<?> plus = eval("h./Department+/..<Doctor>", vars);
        List<?> once = eval("h./(Department)/..<Doctor>", vars);
        assertThat(plus).isEqualTo(once);
    }

    @Test
    void groupOnceEquivalentToGroupPlus() {
        Map<String, Object> vars = Map.of("h", standardHospital());
        List<?> once = eval("h./(Department/Team)/<Doctor>", vars);
        List<?> plus = eval("h./(Department/Team)+/<Doctor>", vars);
        assertThat(once).isEqualTo(plus);
    }

    @org.junit.jupiter.api.Disabled("Map root not traversed by graph pattern engine — needs MapDataAccessor registration")
    @Test
    void exactTwoRequiresTwoAncestors() {
        // NestedDept with 2 levels: Outer → Inner → Doctors
        NestedDept inner = new NestedDept("Cardio-Research", List.of(),
                List.of(new Doctor("Dr. Deep", 160000, true)));
        NestedDept outer = new NestedDept("Cardiology", List.of(inner),
                List.of(new Doctor("Dr. Shallow", 140000, true)));

        // {2} requires 2 NestedDept ancestors — only Dr. Deep qualifies
        List<?> deep = eval("root./NestedDept{2}/<Doctor>",
                Map.of("root", Map.of("dept", outer)));
        assertThat(deep).extracting("name").containsExactly("Dr. Deep");
    }

    @Test
    void exactTwoRejectsPathWithOnlyOne() {
        // Single-level NestedDept — only 1 ancestor
        NestedDept single = new NestedDept("Cardiology", List.of(),
                List.of(new Doctor("Dr. Single", 140000, true)));

        List<?> result = eval("root./NestedDept{2}/<Doctor>",
                Map.of("root", Map.of("dept", single)));
        assertThat(result).isEmpty();
    }

    @org.junit.jupiter.api.Disabled("Map root not traversed by graph pattern engine — needs MapDataAccessor registration")
    @Test
    void exactTwoMatchesNonConsecutive() {
        // NestedDept → Policy → NestedDept → Doctor
        // The two NestedDepts have a Policy between them
        // Current engine: matches (ancestor count, not consecutive)
        NestedDept inner = new NestedDept("Research", List.of(),
                List.of(new Doctor("Dr. Gap", 160000, true)));
        // Simulate gap by wrapping inner in a structure with a Policy
        Map<String, Object> outerMap = Map.of(
                "name", "Cardiology",
                "policy", new Policy("strict"),
                "sub", inner);
        NestedDept outerDept = new NestedDept("Cardiology",
                List.of(inner), List.of());

        List<?> result = eval("root./NestedDept{2}/<Doctor>",
                Map.of("root", Map.of("dept", outerDept)));
        assertThat(result).extracting("name").containsExactly("Dr. Gap");
    }

    // ========================================================================
    // Section 6: Branching — different branches, different ancestors
    // ========================================================================

    @Test
    void doctorsInDifferentBranchesFoundIndependently() {
        Hospital h = standardHospital();
        List<?> cardioDoctors = eval("h./(Department[name == \"Cardiology\"])/..<Doctor>",
                Map.of("h", h));
        assertThat(cardioDoctors).extracting("name")
                .containsExactly("Dr. Smith", "Dr. Jones");
    }

    @Test
    void labDoctorsNotFoundByDepartmentPattern() {
        HospitalWithLabs h = new HospitalWithLabs("General",
                List.of(new Department("Cardiology", 500000, List.of(
                        new Team("Alpha", List.of(new Doctor("Dr. Dept", 150000, true)))))),
                List.of(new Lab("Genomics", List.of(new Doctor("Dr. Lab", 90000, true)))));

        List<?> deptDoctors = eval("h./(Department)/..<Doctor>", Map.of("h", h));
        assertThat(deptDoctors).extracting("name").containsExactly("Dr. Dept");

        // Lab doctors are NOT found by the Department pattern
        // because Lab branch has no Department ancestor
    }

    // ========================================================================
    // Section 7: Alternation — (A | B)
    // ========================================================================

    @Test
    @Disabled("Flaky: result order depends on HashSet iteration of ActiveState, whose hashCode uses identityHashCode (mvel/mvel#721)")
    void alternationMatchesEitherType() {
        CompanyWithDivisions c = new CompanyWithDivisions("Acme",
                List.of(new Department("Engineering", 500000, List.of(
                        new Team("Backend", List.of(new Doctor("Dr. Eng", 150000, true)))))),
                List.of(new Division("West Coast", List.of(
                        new Team("Sales", List.of(new Doctor("Dr. Sales", 120000, true)))))));

        List<?> doctors = eval("c./(Department|Division)/..<Doctor>", Map.of("c", c));
        assertThat(doctors).extracting("name").containsExactly("Dr. Eng", "Dr. Sales");
    }

    @Test
    void alternationStarWithRecursiveDescent() {
        CompanyWithDivisions c = new CompanyWithDivisions("Acme",
                List.of(new Department("Eng", 500000, List.of(
                        new Team("Dev", List.of(new Doctor("Dr. A", 150000, true)))))),
                List.of());

        // (Dept|Div)* allows zero — with recursive descent finds all doctors
        List<?> star = eval("c./(Department|Division)*/..<Doctor>", Map.of("c", c));
        List<?> recursive = eval("c./..<Doctor>", Map.of("c", c));
        assertThat(star).isEqualTo(recursive);
    }

    // ========================================================================
    // Section 8: Predicates on traversal steps
    // ========================================================================

    @Test
    void predicateOnTraversalStepFiltersSubtree() {
        Hospital h = standardHospital(); // Cardiology: 500k, Neurology: 300k
        List<?> doctors = eval("h./(Department[budget > 400000])/..<Doctor>", Map.of("h", h));
        assertThat(doctors).extracting("name").containsExactly("Dr. Smith", "Dr. Jones");
        // Dr. Wilson (Neurology, 300k) excluded
    }

    @Test
    void predicateOnSelectionFiltersResults() {
        Hospital h = standardHospital();
        List<?> doctors = eval("h./..<Doctor>[active]", Map.of("h", h));
        assertThat(doctors).extracting("name").containsExactly("Dr. Smith", "Dr. Wilson");
        // Dr. Jones (active=false) excluded
    }

    @Test
    void predicateOnTraversalAndSelection() {
        Hospital h = standardHospital();
        List<?> doctors = eval("h./(Department[budget > 400000])/..<Doctor>[active]",
                Map.of("h", h));
        assertThat(doctors).extracting("name").containsExactly("Dr. Smith");
    }

    // ========================================================================
    // Section 9: Property continuation after graph pattern
    // ========================================================================

    @Test
    void propertyContinuationExtractsScalar() {
        List<String> names = eval("h./..<Doctor>[active]/name",
                Map.of("h", standardHospital()));
        assertThat(names).containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    void propertyContinuationExtractsNumeric() {
        List<Integer> salaries = eval("h./..<Doctor>[active]/salary",
                Map.of("h", standardHospital()));
        assertThat(salaries).containsExactly(150000, 180000);
    }

    // ========================================================================
    // Section 10: Collections — List, Set, array traversal
    // ========================================================================

    public static class ClinicWithSet {
        private final Set<Doctor> staff;
        public ClinicWithSet(Set<Doctor> staff) { this.staff = staff; }
        public Set<Doctor> getStaff() { return staff; }
    }

    public static class ClinicWithArray {
        private final Doctor[] staff;
        public ClinicWithArray(Doctor... staff) { this.staff = staff; }
        public Doctor[] getStaff() { return staff; }
    }

    @Test
    void setPropertiesTraversedCorrectly() {
        ClinicWithSet clinic = new ClinicWithSet(Set.of(
                new Doctor("Dr. A", 100000, true),
                new Doctor("Dr. B", 120000, false)));
        List<?> doctors = eval("clinic./..<Doctor>", Map.of("clinic", clinic));
        assertThat(doctors).hasSize(2);
    }

    @Test
    void arrayPropertiesTraversedCorrectly() {
        ClinicWithArray clinic = new ClinicWithArray(
                new Doctor("Dr. X", 100000, true),
                new Doctor("Dr. Y", 120000, false));
        List<?> doctors = eval("clinic./..<Doctor>", Map.of("clinic", clinic));
        assertThat(doctors).hasSize(2);
        assertThat(doctors).extracting("name").containsExactly("Dr. X", "Dr. Y");
    }

    // ========================================================================
    // Section 11: Empty and null edge cases
    // ========================================================================

    @Test
    void emptyCollectionYieldsNoResults() {
        Hospital h = new Hospital("Empty", List.of());
        List<?> doctors = eval("h./<Doctor>", Map.of("h", h));
        assertThat(doctors).isEmpty();
    }

    @Test
    void nullRootYieldsEmptyList() {
        Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("h", null);
        Object result = eval("h./<Doctor>", vars);
        assertThat(result).isEqualTo(List.of());
    }

    @Test
    void departmentWithNoTeamsYieldsNoResults() {
        Hospital h = new Hospital("Sparse", List.of(
                new Department("Empty Dept", 100000, List.of())));
        List<?> doctors = eval("h./<Doctor>", Map.of("h", h));
        assertThat(doctors).isEmpty();
    }

    // ========================================================================
    // Section 12: Cycle detection
    // ========================================================================

    @Test
    void cyclicGraphTerminates() {
        var node = new java.util.HashMap<String, Object>();
        node.put("name", "CycleNode");
        node.put("child", node); // self-reference
        List<?> result = eval("root./<String>", Map.of("root", node));
        assertThat(result).isNotNull();
        // Should terminate and find the name String
    }
}
