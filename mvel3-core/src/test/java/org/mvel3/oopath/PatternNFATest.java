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

import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PatternNFATest {

    record Department(String name) {}
    record Division(String name) {}
    record Employee(String name, int salary) {}

    private Set<NFAState> epsilonClosure(Set<NFAState> states) {
        Set<NFAState> closure = new HashSet<>(states);
        Queue<NFAState> queue = new LinkedList<>(states);
        while (!queue.isEmpty()) {
            NFAState current = queue.poll();
            for (NFAState eps : current.epsilonTransitions()) {
                if (closure.add(eps)) {
                    queue.add(eps);
                }
            }
        }
        return closure;
    }

    private Set<NFAState> advance(Set<NFAState> states, Object input) {
        Set<NFAState> next = new HashSet<>();
        for (NFAState state : states) {
            for (NFAState.Transition t : state.transitions()) {
                if (t.guard().test(input)) {
                    next.add(t.target());
                }
            }
        }
        return epsilonClosure(next);
    }

    private boolean anyAccept(Set<NFAState> states) {
        return states.stream().anyMatch(NFAState::isAccept);
    }

    @Test
    void simpleTypeSelection() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.select(Employee.class)
        ));
        assertThat(nfa.startState()).isNotNull();

        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        assertThat(anyAccept(current)).isFalse();

        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).isTrue();
    }

    @Test
    void typeStarThenSelection() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Department.class).star(),
                PatternStep.select(Employee.class)
        ));
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));

        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).isTrue();

        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Engineering"));
        assertThat(anyAccept(current)).isFalse();
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).isTrue();

        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Engineering"));
        current = advance(current, new Department("Sub-dept"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).isTrue();
    }

    @Test
    void alternationPattern() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(PatternStep.type(Department.class)),
                        List.of(PatternStep.type(Division.class))
                ).star(),
                PatternStep.select(Employee.class)
        ));
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));

        current = advance(current, new Department("Engineering"));
        current = advance(current, new Division("West"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).isTrue();

        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).isTrue();
    }

    @Test
    void groupWithExactCardinality() {
        // Pattern: (Department | Division){2} / <Employee>
        // Must match exactly 2 of either type, then Employee
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(PatternStep.type(Department.class)),
                        List.of(PatternStep.type(Division.class))
                                 ).times(2),
                PatternStep.select(Employee.class)
                                            ));

        // 1 group match — not enough
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("1 group match — below exact count").isFalse();

        // 2 group matches — exactly right
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Division("West"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("2 group matches (mixed types)").isTrue();

        // 2 of same type
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Department("B"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("2 departments").isTrue();
    }

    @Test
    void groupWithRangeCardinality() {
        // Pattern: (Department | Division){1,2} / <Employee>
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(PatternStep.type(Department.class)),
                        List.of(PatternStep.type(Division.class))
                                 ).range(1, 2),
                PatternStep.select(Employee.class)
                                            ));

        // 0 matches — below minimum
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("0 group matches — below min").isFalse();

        // 1 match — within range
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("1 group match — within range").isTrue();

        // 2 matches — at max
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Division("West"));
        current = advance(current, new Department("A"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("2 group matches — at max").isTrue();
    }


    @Test
    void exactCardinality() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Department.class).times(2),
                PatternStep.select(Employee.class)
        ));
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));

        current = advance(current, new Department("A"));
        assertThat(anyAccept(current)).isFalse();
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).isFalse();

        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Department("B"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).isTrue();
    }

    @Test
    void rangeCardinality() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Department.class).range(1, 3),
                PatternStep.select(Employee.class)
        ));
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));

        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("0 departments — below minimum").isFalse();

        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("1 department — within range").isTrue();

        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Department("B"));
        current = advance(current, new Department("C"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("3 departments — at max").isTrue();
    }

    @Test
    void wildcardMatchesAnyType() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select(Employee.class)
        ));
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));

        current = advance(current, new Department("Eng"));
        current = advance(current, new Division("West"));
        current = advance(current, "some string");
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).isTrue();
    }

    @Test
    void emptyPatternProducesAcceptState() {
        var nfa = PatternNFA.compile(List.of());
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        assertThat(anyAccept(current)).isTrue();
    }

    @Test
    void selectionStateCarriesTypeInfo() {
        var nfa = PatternNFA.compile(List.of(
                PatternStep.select(Employee.class)
        ));
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Employee("Alice", 80000));

        NFAState acceptState = current.stream().filter(NFAState::isAccept).findFirst().orElseThrow();
        assertThat(acceptState.selectionType()).isEqualTo(Employee.class);
    }
}
