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

class BindingPatternTest {

    record Company(String name, List<Department> departments) {}
    record Department(String name, int budget, List<Employee> staff) {}
    record Employee(String name, int salary, String dept) {}

    private Company sampleCompany() {
        return new Company("Acme", List.of(
                new Department("Engineering", 500000, List.of(
                        new Employee("Alice", 90000, "Engineering"),
                        new Employee("Bob", 60000, "Engineering")
                )),
                new Department("Sales", 200000, List.of(
                        new Employee("Carol", 70000, "Sales"),
                        new Employee("Dave", 50000, "Sales")
                ))
        ));
    }

    @Test
    void bindDepartmentCorrelateInEmployeeGuard() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Department.class).as("dept"),
                PatternStep.select(Employee.class).where((PatternGuard) (input, ctx) -> {
                    Department dept = ctx.get("dept", Department.class);
                    Employee emp = (Employee) input;
                    return emp.dept().equals(dept.name()) && emp.salary() > 65000;
                })
        ));
        var engine = new GraphPatternEngine<>(nfa, Employee.class);
        var results = new ArrayList<Employee>();
        engine.match(sampleCompany()).forEachRemaining(results::add);

        assertThat(results).extracting(Employee::name)
                .containsExactly("Alice", "Carol");
    }

    @Test
    void bindingNotAvailableBeforeStep() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select(Employee.class).where((PatternGuard) (input, ctx) -> {
                    return ctx.get("dept") == null;
                })
        ));
        var engine = new GraphPatternEngine<>(nfa, Employee.class);
        var results = new ArrayList<Employee>();
        engine.match(sampleCompany()).forEachRemaining(results::add);

        assertThat(results).hasSize(4);
    }

    @Test
    void multipleBindingsAccumulate() {
        record Office(String name, String regionName) {}
        record Region(String name, List<Office> offices) {}
        record Org(String name, List<Region> regions) {}

        var org = new Org("Global", List.of(
                new Region("East", List.of(
                        new Office("NYC", "East"),
                        new Office("Boston", "East")
                )),
                new Region("West", List.of(
                        new Office("LA", "West")
                ))
        ));

        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type(Region.class).as("r"),
                PatternStep.select(Office.class).where((PatternGuard) (input, ctx) -> {
                    Region r = ctx.get("r", Region.class);
                    Office o = (Office) input;
                    return o.regionName().equals(r.name());
                })
        ));
        var engine = new GraphPatternEngine<>(nfa, Office.class);
        var results = new ArrayList<Office>();
        engine.match(org).forEachRemaining(results::add);

        assertThat(results).extracting(Office::name)
                .containsExactly("NYC", "Boston", "LA");
    }
}
