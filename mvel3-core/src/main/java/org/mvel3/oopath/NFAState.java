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

import java.util.ArrayList;
import java.util.List;

public class NFAState {

    private final List<Transition> transitions = new ArrayList<>();
    private final List<NFAState> epsilonTransitions = new ArrayList<>();
    private final List<AssertionTransition> assertions = new ArrayList<>();
    private boolean accept;
    private Class<?> selectionType;
    private PatternGuard selectionGuard;

    public record Transition(PatternGuard guard, String bindingName, NFAState target) {}

    public record AssertionTransition(PatternNFA subNfa, boolean negated, NFAState onPass) {}

    public void addTransition(PatternGuard guard, NFAState target) {
        transitions.add(new Transition(guard, null, target));
    }

    public void addTransition(PatternGuard guard, String bindingName, NFAState target) {
        transitions.add(new Transition(guard, bindingName, target));
    }

    public void addAssertion(PatternNFA subNfa, boolean negated, NFAState onPass) {
        assertions.add(new AssertionTransition(subNfa, negated, onPass));
    }

    public void addEpsilon(NFAState target) {
        epsilonTransitions.add(target);
    }

    public void setAccept(boolean accept) {
        this.accept = accept;
    }

    public void setSelectionType(Class<?> type) {
        this.selectionType = type;
    }

    public void setSelectionGuard(PatternGuard guard) {
        this.selectionGuard = guard;
    }

    public boolean isAccept() {
        return accept;
    }

    public Class<?> selectionType() {
        return selectionType;
    }

    public PatternGuard selectionGuard() {
        return selectionGuard;
    }

    public List<AssertionTransition> assertions() {
        return assertions;
    }

    public List<Transition> transitions() {
        return transitions;
    }

    public List<NFAState> epsilonTransitions() {
        return epsilonTransitions;
    }
}
