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

import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PatternNFATest {

    record Department(String name) {}
    record Division(String name) {}
    record Team(String name) {}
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
                if (t.guard().test(input, new BaseTuple.Tuple0())) {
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

    // --- Sub-sequence tests: groups containing sequences, not just alternation ---

    @Test
    void sequenceGroupBasic() {
        // Pattern: (Department / Team) / <Employee>
        // Department then Team as a mandatory sequence, then Employee
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(PatternStep.type(Department.class), PatternStep.type(Team.class))
                                 ),
                PatternStep.select(Employee.class)
                                            ));

        // Department then Team then Employee — matches
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Dept→Team→Employee").isTrue();

        // Wrong order: Team then Department — does not match
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Team→Dept (wrong order)").isFalse();

        // Missing Team: Department then Employee — does not match
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Dept→Employee (missing Team)").isFalse();
    }

    @Test
    void sequenceGroupWithOneOrMore() {
        // Pattern: (Department / Team)+ / <Employee>
        // One or more (Department then Team) sub-sequences, terminated by Employee
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(PatternStep.type(Department.class), PatternStep.type(Team.class))
                                 ).plus(),
                PatternStep.select(Employee.class)
                                            ));

        // Single sub-sequence: Dept→Team→Employee
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("One Dept→Team pair").isTrue();

        // Double sub-sequence: Dept→Team→Dept→Team→Employee
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Department("Research"));
        current = advance(current, new Team("Beta"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Two Dept→Team pairs").isTrue();

        // Zero sub-sequences: just Employee — below minimum for +
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Zero pairs — below minimum for +").isFalse();

        // Incomplete sub-sequence: Dept without Team — does not match
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Incomplete pair — Dept without Team").isFalse();
    }

    @Test
    void sequenceGroupWithZeroOrMore() {
        // Pattern: (Department / Team)* / <Employee>
        // Zero or more (Department then Team) sub-sequences, terminated by Employee
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(PatternStep.type(Department.class), PatternStep.type(Team.class))
                                 ).star(),
                PatternStep.select(Employee.class)
                                            ));

        // Zero sub-sequences — allowed by *
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Zero pairs — allowed by *").isTrue();

        // One sub-sequence
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("One Dept→Team pair").isTrue();

        // Two sub-sequences
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Department("Research"));
        current = advance(current, new Team("Beta"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Two Dept→Team pairs").isTrue();
    }

    @Test
    void alternationOfSequences() {
        // Pattern: (Department / Team | Division)+ / <Employee>
        // One or more of EITHER (Department then Team) OR (Division), terminated by Employee
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(PatternStep.type(Department.class), PatternStep.type(Team.class)),
                        List.of(PatternStep.type(Division.class))
                                 ).plus(),
                PatternStep.select(Employee.class)
                                            ));

        // Sequence alternative: Dept→Team→Employee
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Dept→Team sequence path").isTrue();

        // Single-step alternative: Division→Employee
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Division("West"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Division alternative path").isTrue();

        // Mixed: Dept→Team then Division then Employee
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Division("West"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Mixed: sequence then single-step").isTrue();

        // Mixed reverse: Division then Dept→Team then Employee
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Division("West"));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Mixed: single-step then sequence").isTrue();
    }

    @Test
    void sequenceGroupWithExactCardinality() {
        // Pattern: (Department / Team){2} / <Employee>
        // Exactly 2 repetitions of the (Department then Team) sub-sequence
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(PatternStep.type(Department.class), PatternStep.type(Team.class))
                                 ).times(2),
                PatternStep.select(Employee.class)
                                            ));

        // One pair — not enough
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("1 pair — below exact count").isFalse();

        // Two pairs — exactly right
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Department("B"));
        current = advance(current, new Team("Beta"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("2 pairs — exact match").isTrue();
    }

    // --- Nested group tests: groups within groups to arbitrary depth ---

    @Test
    void nestedGroupAlternationInsideSequence() {
        // Pattern: ((Department | Division) / Team)+ / <Employee>
        // Inner group: (Department | Division) — alternation
        // Outer group: (inner / Team)+ — sequence with the inner alternation
        var innerGroup = PatternStep.group(
                List.of(PatternStep.type(Department.class)),
                List.of(PatternStep.type(Division.class))
                                          );
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(innerGroup, PatternStep.type(Team.class))
                                 ).plus(),
                PatternStep.select(Employee.class)
                                            ));

        // Department→Team→Employee
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Dept→Team→Employee").isTrue();

        // Division→Team→Employee (inner alternation picks Division)
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Division("West"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Division→Team→Employee").isTrue();

        // Two repetitions: Dept→Team→Division→Team→Employee
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Division("West"));
        current = advance(current, new Team("Beta"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Two nested pairs").isTrue();

        // Department without Team — inner group matches but sequence incomplete
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("Eng"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("Dept without Team — incomplete sequence").isFalse();
    }

    @Test
    void tripleNestedGroup() {
        // Pattern: (((Department | Division) / Team) / Employee){2}
        // Three levels of nesting with exact cardinality
        var innermost = PatternStep.group(
                List.of(PatternStep.type(Department.class)),
                List.of(PatternStep.type(Division.class))
                                         );
        var middle = PatternStep.group(
                List.of(innermost, PatternStep.type(Team.class))
                                      );
        var nfa = PatternNFA.compile(List.of(
                PatternStep.group(
                        List.of(middle, PatternStep.type(Employee.class))
                                 ).times(2)
                                            ));

        // One repetition: Dept→Team→Employee — not enough for {2}
        Set<NFAState> current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        assertThat(anyAccept(current)).as("One triple — below {2}").isFalse();

        // Two repetitions: Dept→Team→Employee→Division→Team→Employee
        current = epsilonClosure(Set.of(nfa.startState()));
        current = advance(current, new Department("A"));
        current = advance(current, new Team("Alpha"));
        current = advance(current, new Employee("Alice", 80000));
        current = advance(current, new Division("West"));
        current = advance(current, new Team("Beta"));
        current = advance(current, new Employee("Bob", 60000));
        assertThat(anyAccept(current)).as("Two triples — matches {2}").isTrue();
    }


}
