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

import org.mvel3.trait.DataAccessor;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.ReflectiveDataAccessor;
import org.mvel3.units.BaseTuple;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;

public class GraphPatternEngine<T> {

    private final PatternNFA             nfa;
    private final Class<T>               selectType;
    private final TerminalTypes          terminalTypes;
    private final MetaModel              metaModel;
    private final ReflectiveDataAccessor reflectiveAccessor;

    record ActiveState(NFAState state, BaseTuple ctx) {
        @Override
        public boolean equals(Object o) {
            if (this == o) {return true;}
            if (!(o instanceof ActiveState as)) {return false;}
            return state == as.state && Objects.equals(ctx, as.ctx);
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(state) * 31 + Objects.hashCode(ctx);
        }
    }

    public GraphPatternEngine(PatternNFA nfa, Class<T> selectType) {
        this(nfa, selectType, null);
    }

    public GraphPatternEngine(PatternNFA nfa, Class<T> selectType, MetaModel metaModel) {
        this.nfa                = nfa;
        this.selectType         = selectType;
        this.terminalTypes      = new TerminalTypes();
        this.metaModel          = metaModel;
        this.reflectiveAccessor = new ReflectiveDataAccessor();
    }

    public Iterator<T> match(Object root) {
        return new MatchIterator(root);
    }

    private DataAccessor findAccessor(Object target) {
        if (metaModel != null) {
            DataAccessor accessor = metaModel.findAccessor(target);
            if (accessor != null) {return accessor;}
        }
        return reflectiveAccessor;
    }

    Set<ActiveState> epsilonClosure(Set<ActiveState> states) {
        Set<ActiveState>   closure = new HashSet<>(states);
        Queue<ActiveState> queue   = new LinkedList<>(states);
        while (!queue.isEmpty()) {
            ActiveState current = queue.poll();
            for (NFAState eps : current.state().epsilonTransitions()) {
                ActiveState next = new ActiveState(eps, current.ctx());
                if (closure.add(next)) {
                    queue.add(next);
                }
            }
        }
        return closure;
    }

    Set<ActiveState> advance(Set<ActiveState> states, Object input) {
        Set<ActiveState> next = new HashSet<>();
        for (ActiveState as : states) {
            for (NFAState.Transition t : as.state().transitions()) {
                if (t.guard().test(input, as.ctx())) {
                    BaseTuple newCtx;
                    if (t.slotIndex() >= 0) {
                        newCtx = copyTuple(as.ctx());
                        newCtx.set(t.slotIndex(), input);
                    } else {
                        newCtx = as.ctx();
                    }
                    next.add(new ActiveState(t.target(), newCtx));
                }
            }
            for (NFAState.AssertionTransition a : as.state().assertions()) {
                boolean subMatches = runSubNfa(a.subNfa(), input, as.ctx());
                if (a.negated() && !subMatches) {
                    next.add(new ActiveState(a.onPass(), as.ctx()));
                } else if (!a.negated() && subMatches) {
                    next.add(new ActiveState(a.onPass(), as.ctx()));
                }
            }
        }
        return epsilonClosureWithAssertions(next, input);
    }

    private Set<ActiveState> epsilonClosureWithAssertions(Set<ActiveState> states, Object input) {
        Set<ActiveState>   closure = new HashSet<>(states);
        Queue<ActiveState> queue   = new LinkedList<>(states);
        while (!queue.isEmpty()) {
            ActiveState current = queue.poll();
            for (NFAState eps : current.state().epsilonTransitions()) {
                ActiveState next = new ActiveState(eps, current.ctx());
                if (closure.add(next)) {
                    queue.add(next);
                }
            }
            for (NFAState.AssertionTransition a : current.state().assertions()) {
                boolean subMatches = runSubNfa(a.subNfa(), input, current.ctx());
                if ((a.negated() && !subMatches) || (!a.negated() && subMatches)) {
                    ActiveState next = new ActiveState(a.onPass(), current.ctx());
                    if (closure.add(next)) {
                        queue.add(next);
                    }
                }
            }
        }
        return closure;
    }

    private boolean runSubNfa(PatternNFA subNfa, Object parentNode, BaseTuple ctx) {
        Set<ActiveState> startStates = epsilonClosure(
                Set.of(new ActiveState(subNfa.startState(), ctx)));
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        return runSubNfaRecursive(startStates, parentNode, visited);
    }

    private boolean runSubNfaRecursive(Set<ActiveState> states, Object node, Set<Object> visited) {
        if (!visited.add(node)) {return false;}
        for (Object child : getChildren(node)) {
            Set<ActiveState> advanced = advance(states, child);
            if (advanced.stream().anyMatch(as -> as.state().isAccept())) {
                return true;
            }
            // Carry start states forward to find new matches at deeper levels,
            // plus in-progress (non-accept) states to continue partial matches
            Set<ActiveState> nextStates = new HashSet<>(states);
            for (ActiveState as : advanced) {
                if (!as.state().isAccept()) {
                    nextStates.add(as);
                }
            }
            if (runSubNfaRecursive(nextStates, child, visited)) {
                return true;
            }
        }
        return false;
    }


    List<Object> getChildren(Object node) {
        if (node == null || terminalTypes.isTerminal(node)) {
            return List.of();
        }
        if (node instanceof Iterable<?> iter) {
            List<Object> children = new ArrayList<>();
            for (Object item : iter) {
                if (item != null) {children.add(item);}
            }
            return children;
        }
        if (node.getClass().isArray()) {
            List<Object> children = new ArrayList<>();
            int          len      = java.lang.reflect.Array.getLength(node);
            for (int i = 0; i < len; i++) {
                Object item = java.lang.reflect.Array.get(node, i);
                if (item != null) {children.add(item);}
            }
            return children;
        }
        DataAccessor accessor = findAccessor(node);
        List<Object> children = new ArrayList<>();
        for (String prop : accessor.propertyNames(node)) {
            try {
                Object value = accessor.get(node, prop);
                if (value == null) {continue;}
                if (value instanceof Iterable<?> iter) {
                    for (Object item : iter) {
                        if (item != null) {children.add(item);}
                    }
                } else if (value.getClass().isArray()) {
                    int len = java.lang.reflect.Array.getLength(value);
                    for (int i = 0; i < len; i++) {
                        Object item = java.lang.reflect.Array.get(value, i);
                        if (item != null) {children.add(item);}
                    }
                } else {
                    children.add(value);
                }
            } catch (Exception e) {
                // skip inaccessible properties
            }
        }
        return children;
    }

    static BaseTuple createEmptyTuple(int size) {
        if (size == 0) {return new BaseTuple.Tuple0();}
        String className = BaseTuple.class.getName() + "$Tuple" + size;
        try {
            return (BaseTuple) Class.forName(className).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException(
                    "Arity " + size + " exceeds maximum supported tuple size", e);
        }
    }

    static BaseTuple copyTuple(BaseTuple source) {
        BaseTuple copy = createEmptyTuple(source.size());
        for (int i = 0; i < source.size(); i++) {
            copy.set(i, source.get(i));
        }
        return copy;
    }

    private record TraversalFrame(Object node, Set<ActiveState> activeStates, int depth) {}

    private class MatchIterator implements Iterator<T> {
        private final Deque<TraversalFrame> stack   = new ArrayDeque<>();
        private final Set<Object>           visited = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Deque<T>              buffer  = new ArrayDeque<>();

        MatchIterator(Object root) {
            Set<ActiveState> startStates = epsilonClosure(
                    Set.of(new ActiveState(nfa.startState(), createEmptyTuple(nfa.arity()))));
            enqueueNode(root, startStates, 0);
        }

        private void enqueueNode(Object node, Set<ActiveState> states, int depth) {
            if (node == null || states.isEmpty()) {return;}
            stack.push(new TraversalFrame(node, states, depth));
        }

        @Override
        public boolean hasNext() {
            while (buffer.isEmpty() && !stack.isEmpty()) {
                processNext();
            }
            return !buffer.isEmpty();
        }

        @Override
        public T next() {
            if (!hasNext()) {throw new NoSuchElementException();}
            return buffer.poll();
        }

        private void processNext() {
            TraversalFrame   frame        = stack.pop();
            Object           node         = frame.node();
            Set<ActiveState> activeStates = frame.activeStates();

            if (!visited.add(node)) {return;}

            Set<ActiveState> advanced = advance(activeStates, node);
            for (ActiveState as : advanced) {
                if (as.state().isAccept() && selectType.isInstance(node)) {
                    buffer.add(selectType.cast(node));
                    break;
                }
            }

            Set<ActiveState> childStates;
            if (frame.depth() == 0) {
                childStates = new HashSet<>(activeStates);
                childStates.addAll(advanced);
            } else {
                childStates = advanced;
            }
            if (childStates.isEmpty()) {return;}

            List<Object> children = getChildren(node);
            for (int i = children.size() - 1; i >= 0; i--) {
                Object child = children.get(i);
                if (!visited.contains(child)) {
                    enqueueNode(child, childStates, frame.depth() + 1);
                }
            }
        }
    }
}
