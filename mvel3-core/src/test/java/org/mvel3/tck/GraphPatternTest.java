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
        List<?> doctors = eval("hospital./Department*/..<Doctor>", vars);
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

    // --- Sub-sequence tests: (A / B)+ loop, alternation of sequences ---

    // Extended model for sub-sequence testing: Region → District → Region → District → Worker
    // A Region contains Districts, a District contains sub-Regions (recursive nesting)
    public static class Region {
        private final String         name;
        private final List<District> districts;

        public Region(String name, List<District> districts) {this.name      = name;
                                                              this.districts = districts;
                                                             }

        public String getName()                              {return name;}

        public List<District> getDistricts()                 {return districts;}
    }

    public static class District {
        private final String       name;
        private final List<Region> subRegions;
        private final List<Worker> workers;

        public District(String name, List<Region> subRegions, List<Worker> workers) {this.name       = name;
                                                                                     this.subRegions = subRegions;
                                                                                     this.workers    = workers;
                                                                                    }

        public String getName()                                                     {return name;}

        public List<Region> getSubRegions()                                         {return subRegions;}

        public List<Worker> getWorkers()                                            {return workers;}
    }

    public static class Worker {
        private final String  name;
        private final boolean active;

        public Worker(String name, boolean active) {this.name   = name;
                                                    this.active = active;
                                                   }

        public String getName()                    {return name;}

        public boolean isActive()                  {return active;}
    }

    private static final java.util.Set<String> REGION_IMPORTS = java.util.Set.of(
            "org.mvel3.tck.GraphPatternTest.Region",
            "org.mvel3.tck.GraphPatternTest.District",
            "org.mvel3.tck.GraphPatternTest.Worker"
                                                                                );

    @SuppressWarnings("unchecked")
    private <T> T evalRegion(String expr, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expr, REGION_IMPORTS).eval(vars);
    }

    private Region sampleRegionHierarchy() {
        // Region → District → Region → District → Workers (two levels of Region/District nesting)
        return new Region("North", List.of(
                new District("Alpha", List.of(
                        new Region("North-East", List.of(
                                new District("Beta", List.of(), List.of(
                                        new Worker("Alice", true),
                                        new Worker("Bob", false)
                                                                       ))
                                                        ))
                                             ), List.of(
                        new Worker("Charlie", true)
                                                       )),
                new District("Gamma", List.of(), List.of(
                        new Worker("Diana", true)
                                                        ))
                                          ));
    }

    @Test
    void alternationLoopTerminatesAtSelection() {
        // (Department | Team)* / <Doctor> — any mix of Department or Team, terminated by Doctor
        var     vars    = Map.of("hospital", (Object) sampleHospital());
        List<?> doctors = eval("hospital./(Department|Team)*/<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void alternationLoopWithPredicate() {
        // (Department | Team)* / <Doctor>[active] — loop terminated by active Doctor
        var     vars    = Map.of("hospital", (Object) sampleHospital());
        List<?> doctors = eval("hospital./(Department|Team)*/<Doctor>[active]", vars);
        assertThat(doctors).hasSize(2);
    }

    @Test
    void sequenceGroupSingleRepetition() {
        // (Department / Team) / <Doctor> — Department then Team, then Doctor
        var     vars    = Map.of("hospital", (Object) sampleHospital());
        List<?> doctors = eval("hospital./(Department/Team)/<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void sequenceGroupWithPlus() {
        // (Department / Team)+ / <Doctor> — one or more Department→Team sub-sequences, then Doctor
        var     vars    = Map.of("hospital", (Object) sampleHospital());
        List<?> doctors = eval("hospital./(Department/Team)+/<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void sequenceGroupMultipleRepetitions() {
        // (Region / District)+ / <Worker> — Region→District pairs repeating, terminated by Worker
        // The hierarchy has two levels: Region→District→Region→District→Worker
        var     vars    = Map.of("region", (Object) sampleRegionHierarchy());
        List<?> workers = evalRegion("region./(Region/District)+/<Worker>", vars);
        // Alice and Bob are at depth 2 (Region→District→Region→District), Charlie at depth 1 (Region→District)
        // Diana at depth 1 (Region→District)
        assertThat(workers).extracting("name").contains("Alice", "Bob", "Charlie", "Diana");
    }

    @Test
    void sequenceGroupWithStar() {
        // (Region / District)* / <Worker> — zero or more Region→District pairs
        var     vars    = Map.of("region", (Object) sampleRegionHierarchy());
        List<?> workers = evalRegion("region./(Region/District)*/<Worker>", vars);
        assertThat(workers).extracting("name").contains("Alice", "Bob", "Charlie", "Diana");
    }

    @Test
    void alternationOfSequencesEndToEnd() {
        // (Department / Team | Department)+ / <Doctor> — either (Dept→Team) or (Dept alone), then Doctor
        var     vars    = Map.of("hospital", (Object) sampleHospital());
        List<?> doctors = eval("hospital./(Department/Team|Department)+/<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    void sequenceGroupWithPredicateOnTraversalStep() {
        // (Department[budget > 400000] / Team)+ / <Doctor> — only high-budget departments
        var     vars    = Map.of("hospital", (Object) sampleHospital());
        List<?> doctors = eval("hospital./(Department[budget > 400000]/Team)+/<Doctor>", vars);
        // Only Cardiology (budget 500000) passes the predicate, Neurology (300000) filtered
        assertThat(doctors).hasSize(2);
        assertThat(doctors).extracting("name").containsExactly("Dr. Smith", "Dr. Jones");
    }

    @Test
    void sequenceGroupFollowedByPropertyContinuation() {
        // (Department / Team)+ / <Doctor>[active] / name — sub-sequence, selection, then property
        var          vars  = Map.of("hospital", (Object) sampleHospital());
        List<String> names = eval("hospital./(Department/Team)+/<Doctor>[active]/name", vars);
        assertThat(names).containsExactly("Dr. Smith", "Dr. Wilson");
    }

    // --- Nested group tests: sub-sub-sequences to verify arbitrary depth ---

    // Extended model: Company has both Departments and Divisions, each containing Teams
    public static class Division {
        private final String     name;
        private final List<Team> teams;

        public Division(String name, List<Team> teams) {this.name  = name;
                                                        this.teams = teams;
                                                       }

        public String getName()                        {return name;}

        public List<Team> getTeams()                   {return teams;}
    }

    public static class Company {
        private final String           name;
        private final List<Department> departments;
        private final List<Division>   divisions;

        public Company(String name, List<Department> departments, List<Division> divisions) {this.name        = name;
                                                                                             this.departments = departments;
                                                                                             this.divisions   = divisions;
                                                                                            }

        public String getName()                                                             {return name;}

        public List<Department> getDepartments()                                            {return departments;}

        public List<Division> getDivisions()                                                {return divisions;}
    }

    private static final java.util.Set<String> COMPANY_IMPORTS = java.util.Set.of(
            "org.mvel3.tck.GraphPatternTest.Company",
            "org.mvel3.tck.GraphPatternTest.Department",
            "org.mvel3.tck.GraphPatternTest.Division",
            "org.mvel3.tck.GraphPatternTest.Team",
            "org.mvel3.tck.GraphPatternTest.Doctor"
                                                                                 );

    @SuppressWarnings("unchecked")
    private <T> T evalCompany(String expr, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expr, COMPANY_IMPORTS).eval(vars);
    }

    private Company sampleCompany() {
        return new Company("Acme", List.of(
                new Department("Engineering", 500000, List.of(
                        new Team("Backend", List.of(
                                new Doctor("Dr. Smith", 150000, true)
                                                   ))
                                                             )),
                new Department("Research", 300000, List.of(
                        new Team("ML", List.of(
                                new Doctor("Dr. Jones", 120000, false)
                                              ))
                                                          ))
                                          ), List.of(
                new Division("West Coast", List.of(
                        new Team("Sales", List.of(
                                new Doctor("Dr. Wilson", 180000, true)
                                                 ))
                                                  ))
                                                    ));
    }

    @Test
    void nestedGroupAlternationInsideSequence() {
        // ((Department | Division) / Team)+ / <Doctor> — either type followed by Team, repeated
        var     vars    = Map.of("company", (Object) sampleCompany());
        List<?> doctors = evalCompany("company./((Department|Division)/Team)+/<Doctor>", vars);
        assertThat(doctors).hasSize(3);
    }

    @Test
    @Disabled("Flaky: result order depends on HashSet iteration of ActiveState, whose hashCode uses identityHashCode (mvel/mvel#721)")
    void nestedGroupWithPredicate() {
        // ((Department | Division) / Team)+ / <Doctor>[active]
        var     vars    = Map.of("company", (Object) sampleCompany());
        List<?> doctors = evalCompany("company./((Department|Division)/Team)+/<Doctor>[active]", vars);
        assertThat(doctors).hasSize(2);
        assertThat(doctors).extracting("name").containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    @Disabled("Flaky: result order depends on HashSet iteration of ActiveState, whose hashCode uses identityHashCode (mvel/mvel#721)")
    void nestedGroupWithPropertyContinuation() {
        // ((Department | Division) / Team)+ / <Doctor>[active] / name
        var          vars  = Map.of("company", (Object) sampleCompany());
        List<String> names = evalCompany("company./((Department|Division)/Team)+/<Doctor>[active]/name", vars);
        assertThat(names).containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    @Disabled("Flaky: result order depends on HashSet iteration of ActiveState, whose hashCode uses identityHashCode (mvel/mvel#721)")
    void nestedGroupPredicateOnInnerTraversalStep() {
        // ((Department[budget > 400000] | Division) / Team)+ / <Doctor>
        // Only Engineering (500k) passes, Research (300k) filtered, Division always passes
        var     vars    = Map.of("company", (Object) sampleCompany());
        List<?> doctors = evalCompany("company./((Department[budget > 400000]|Division)/Team)+/<Doctor>", vars);
        // Dr. Smith (Eng 500k) and Dr. Wilson (Division) pass; Dr. Jones (Research 300k) filtered
        assertThat(doctors).hasSize(2);
        assertThat(doctors).extracting("name").containsExactly("Dr. Smith", "Dr. Wilson");
    }


}
