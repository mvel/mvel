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

import java.util.List;

public class PatternNFA {

    private final NFAState startState;
    private final int      arity;

    private PatternNFA(NFAState startState, int arity) {
        this.startState = startState;
        this.arity      = arity;
    }

    public NFAState startState() {
        return startState;
    }

    public int arity() {
        return arity;
    }

    private static class SlotCounter {
        private int next = 0;

        int assign()              {return next++;}

        int snapshot()            {return next;}

        void reset(int snapshot)  {next = snapshot;}

        void advanceTo(int value) {if (value > next) {next = value;}}

        int total()               {return next;}
    }

    public static PatternNFA compile(List<PatternStep> steps) {
        if (steps.isEmpty()) {
            NFAState accept = new NFAState();
            accept.setAccept(true);
            return new PatternNFA(accept, 0);
        }

        SlotCounter slots    = new SlotCounter();
        Fragment    combined = null;
        for (PatternStep step : steps) {
            Fragment fragment = buildFragment(step, slots);
            fragment = applyQuantifier(fragment, step.quantifier());
            if (combined == null) {
                combined = fragment;
            } else {
                combined = concatenate(combined, fragment);
            }
        }
        combined.accept().setAccept(true);
        return new PatternNFA(combined.start(), slots.total());
    }

    public static PatternNFA compile(List<PatternStep> steps,
                                     MetaModel metaModel,
                                     DataAccessor accessor) {
        if (steps.isEmpty()) {
            NFAState accept = new NFAState();
            accept.setAccept(true);
            return new PatternNFA(accept, 0);
        }

        SlotCounter slots    = new SlotCounter();
        Fragment    combined = null;
        for (PatternStep step : steps) {
            Fragment fragment = buildFragment(step, metaModel, accessor, slots);
            fragment = applyQuantifier(fragment, step.quantifier());
            if (combined == null) {
                combined = fragment;
            } else {
                combined = concatenate(combined, fragment);
            }
        }
        combined.accept().setAccept(true);
        return new PatternNFA(combined.start(), slots.total());
    }


    private record Fragment(NFAState start, NFAState accept) {}

    private static Fragment buildFragment(PatternStep step, SlotCounter slots) {
        if (step instanceof PatternStep.TypeStep ts) {
            return buildTypeFragment(ts, slots);
        } else if (step instanceof PatternStep.SelectionStep ss) {
            return buildSelectionFragment(ss, slots);
        } else if (step instanceof PatternStep.WildcardStep ws) {
            return buildWildcardFragment(ws, slots);
        } else if (step instanceof PatternStep.PropertyStep ps) {
            return buildPropertyFragment(ps, slots);
        } else if (step instanceof PatternStep.GroupStep gs) {
            return buildGroupFragment(gs, slots);
        } else if (step instanceof PatternStep.NegationStep ns) {
            return buildNegationFragment(ns, slots);
        } else {
            throw new IllegalArgumentException("Unknown PatternStep type: " + step.getClass());
        }
    }

    private static Fragment buildFragment(PatternStep step,
                                          MetaModel metaModel,
                                          DataAccessor accessor,
                                          SlotCounter slots) {
        if (step instanceof PatternStep.TypeStep ts) {
            return buildTypeFragment(ts, metaModel, accessor, slots);
        } else if (step instanceof PatternStep.SelectionStep ss) {
            return buildSelectionFragment(ss, metaModel, accessor, slots);
        } else if (step instanceof PatternStep.WildcardStep ws) {
            return buildWildcardFragment(ws, slots);
        } else if (step instanceof PatternStep.PropertyStep ps) {
            return buildPropertyFragment(ps, slots);
        } else if (step instanceof PatternStep.GroupStep gs) {
            return buildGroupFragment(gs, metaModel, accessor, slots);
        } else if (step instanceof PatternStep.NegationStep ns) {
            return buildNegationFragment(ns, metaModel, accessor, slots);
        } else {
            throw new IllegalArgumentException("Unknown PatternStep type: " + step.getClass());
        }
    }


    private static Fragment buildTypeFragment(PatternStep.TypeStep step, SlotCounter slots) {
        NFAState     start     = new NFAState();
        NFAState     accept    = new NFAState();
        int          slotIndex = step.bindingName() != null ? slots.assign() : -1;
        PatternGuard guard;
        if (step.type() != null) {
            guard = (input, ctx) -> step.type().isInstance(input) && step.guard().test(input, ctx);
        } else {
            guard = step.guard();
        }
        start.addTransition(guard, slotIndex, accept);
        return new Fragment(start, accept);
    }

    private static Fragment buildTypeFragment(PatternStep.TypeStep step,
                                              MetaModel metaModel,
                                              DataAccessor accessor,
                                              SlotCounter slots) {
        NFAState     start     = new NFAState();
        NFAState     accept    = new NFAState();
        int          slotIndex = step.bindingName() != null ? slots.assign() : -1;
        PatternGuard guard;
        if (step.type() != null) {
            guard = (input, ctx) -> step.type().isInstance(input) && step.guard().test(input, ctx);
        } else if (metaModel != null && accessor != null) {
            String expectedType = step.typeName();
            guard = (input, ctx) -> {
                String label = accessor.getTypeName(input);
                return label != null
                       && metaModel.isSubtype(label, expectedType)
                       && step.guard().test(input, ctx);
            };
        } else {
            guard = step.guard();
        }
        start.addTransition(guard, slotIndex, accept);
        return new Fragment(start, accept);
    }


    private static Fragment buildSelectionFragment(PatternStep.SelectionStep step, SlotCounter slots) {
        NFAState     start     = new NFAState();
        NFAState     accept    = new NFAState();
        int          slotIndex = step.bindingName() != null ? slots.assign() : -1;
        PatternGuard guard;
        if (step.targetType() != null) {
            guard = (input, ctx) -> step.targetType().isInstance(input) && step.guard().test(input, ctx);
        } else {
            guard = step.guard();
        }
        start.addTransition(guard, slotIndex, accept);
        accept.setSelectionType(step.targetType());
        accept.setSelectionGuard(step.guard());
        return new Fragment(start, accept);
    }

    private static Fragment buildSelectionFragment(PatternStep.SelectionStep step,
                                                   MetaModel metaModel,
                                                   DataAccessor accessor,
                                                   SlotCounter slots) {
        NFAState     start     = new NFAState();
        NFAState     accept    = new NFAState();
        int          slotIndex = step.bindingName() != null ? slots.assign() : -1;
        PatternGuard guard;
        if (step.targetType() != null) {
            guard = (input, ctx) -> step.targetType().isInstance(input) && step.guard().test(input, ctx);
        } else if (metaModel != null && accessor != null) {
            String expectedType = step.typeName();
            guard = (input, ctx) -> {
                String label = accessor.getTypeName(input);
                return label != null
                       && metaModel.isSubtype(label, expectedType)
                       && step.guard().test(input, ctx);
            };
        } else {
            guard = step.guard();
        }
        start.addTransition(guard, slotIndex, accept);
        accept.setSelectionType(step.targetType());
        accept.setSelectionGuard(step.guard());
        return new Fragment(start, accept);
    }


    private static Fragment buildWildcardFragment(PatternStep.WildcardStep step, SlotCounter slots) {
        NFAState start     = new NFAState();
        NFAState accept    = new NFAState();
        int      slotIndex = step.bindingName() != null ? slots.assign() : -1;
        start.addTransition(step.guard(), slotIndex, accept);
        return new Fragment(start, accept);
    }

    private static Fragment buildPropertyFragment(PatternStep.PropertyStep step, SlotCounter slots) {
        NFAState start     = new NFAState();
        NFAState accept    = new NFAState();
        int      slotIndex = step.bindingName() != null ? slots.assign() : -1;
        start.addTransition(step.guard(), slotIndex, accept);
        return new Fragment(start, accept);
    }

    private static Fragment buildGroupFragment(PatternStep.GroupStep step, SlotCounter slots) {
        NFAState start      = new NFAState();
        NFAState accept     = new NFAState();
        int      baseline   = slots.snapshot();
        int      maxReached = baseline;
        for (List<PatternStep> alternative : step.alternatives()) {
            slots.reset(baseline);
            Fragment altFragment = null;
            for (PatternStep altStep : alternative) {
                Fragment f = buildFragment(altStep, slots);
                f = applyQuantifier(f, altStep.quantifier());
                if (altFragment == null) {
                    altFragment = f;
                } else {
                    altFragment = concatenate(altFragment, f);
                }
            }
            if (altFragment != null) {
                start.addEpsilon(altFragment.start());
                altFragment.accept().addEpsilon(accept);
            }
            if (slots.snapshot() > maxReached) {
                maxReached = slots.snapshot();
            }
        }
        slots.reset(maxReached);
        return new Fragment(start, accept);
    }

    private static Fragment buildGroupFragment(PatternStep.GroupStep step,
                                               MetaModel metaModel,
                                               DataAccessor accessor,
                                               SlotCounter slots) {
        NFAState start      = new NFAState();
        NFAState accept     = new NFAState();
        int      baseline   = slots.snapshot();
        int      maxReached = baseline;
        for (List<PatternStep> alternative : step.alternatives()) {
            slots.reset(baseline);
            Fragment altFragment = null;
            for (PatternStep altStep : alternative) {
                Fragment f = buildFragment(altStep, metaModel, accessor, slots);
                f = applyQuantifier(f, altStep.quantifier());
                if (altFragment == null) {
                    altFragment = f;
                } else {
                    altFragment = concatenate(altFragment, f);
                }
            }
            if (altFragment != null) {
                start.addEpsilon(altFragment.start());
                altFragment.accept().addEpsilon(accept);
            }
            if (slots.snapshot() > maxReached) {
                maxReached = slots.snapshot();
            }
        }
        slots.reset(maxReached);
        return new Fragment(start, accept);
    }


    private static Fragment buildNegationFragment(PatternStep.NegationStep step, SlotCounter slots) {
        PatternNFA subNfa = PatternNFA.compile(step.negated());
        NFAState   start  = new NFAState();
        NFAState   accept = new NFAState();
        start.addAssertion(subNfa, true, accept);
        return new Fragment(start, accept);
    }

    private static Fragment buildNegationFragment(PatternStep.NegationStep step,
                                                  MetaModel metaModel,
                                                  DataAccessor accessor,
                                                  SlotCounter slots) {
        PatternNFA subNfa = PatternNFA.compile(step.negated(), metaModel, accessor);
        NFAState   start  = new NFAState();
        NFAState   accept = new NFAState();
        start.addAssertion(subNfa, true, accept);
        return new Fragment(start, accept);
    }

    private static Fragment applyQuantifier(Fragment fragment, Quantifier quantifier) {
        if (quantifier instanceof Quantifier.Once) {
            return fragment;
        } else if (quantifier instanceof Quantifier.ZeroOrMore) {
            return applyZeroOrMore(fragment);
        } else if (quantifier instanceof Quantifier.OneOrMore) {
            return applyOneOrMore(fragment);
        } else if (quantifier instanceof Quantifier.Optional) {
            return applyOptional(fragment);
        } else if (quantifier instanceof Quantifier.Exact e) {
            return applyExact(fragment, e.n());
        } else if (quantifier instanceof Quantifier.Range r) {
            return applyRange(fragment, r.min(), r.max());
        } else {
            throw new IllegalArgumentException("Unknown Quantifier type: " + quantifier.getClass());
        }
    }

    private static Fragment applyZeroOrMore(Fragment fragment) {
        NFAState start  = new NFAState();
        NFAState accept = new NFAState();
        start.addEpsilon(fragment.start());
        start.addEpsilon(accept);
        fragment.accept().addEpsilon(fragment.start());
        fragment.accept().addEpsilon(accept);
        return new Fragment(start, accept);
    }

    private static Fragment applyOneOrMore(Fragment fragment) {
        NFAState start  = new NFAState();
        NFAState accept = new NFAState();
        start.addEpsilon(fragment.start());
        fragment.accept().addEpsilon(fragment.start());
        fragment.accept().addEpsilon(accept);
        return new Fragment(start, accept);
    }

    private static Fragment applyOptional(Fragment fragment) {
        NFAState start  = new NFAState();
        NFAState accept = new NFAState();
        start.addEpsilon(fragment.start());
        start.addEpsilon(accept);
        fragment.accept().addEpsilon(accept);
        return new Fragment(start, accept);
    }

    private static Fragment applyExact(Fragment template, int n) {
        if (n <= 0) {
            NFAState s = new NFAState();
            return new Fragment(s, s);
        }
        Fragment combined = copyFragment(template);
        for (int i = 1; i < n; i++) {
            combined = concatenate(combined, copyFragment(template));
        }
        return combined;
    }

    private static Fragment applyRange(Fragment template, int min, int max) {
        Fragment combined = null;
        for (int i = 0; i < min; i++) {
            Fragment copy = copyFragment(template);
            combined = combined == null ? copy : concatenate(combined, copy);
        }
        for (int i = min; i < max; i++) {
            Fragment opt = applyOptional(copyFragment(template));
            combined = combined == null ? opt : concatenate(combined, opt);
        }
        if (combined == null) {
            NFAState s = new NFAState();
            return new Fragment(s, s);
        }
        return combined;
    }

    private static Fragment concatenate(Fragment first, Fragment second) {
        first.accept().addEpsilon(second.start());
        return new Fragment(first.start(), second.accept());
    }

    private static Fragment copyFragment(Fragment original) {
        java.util.Map<NFAState, NFAState> stateMap = new java.util.IdentityHashMap<>();
        deepCopyState(original.start(), stateMap);
        return new Fragment(stateMap.get(original.start()), stateMap.get(original.accept()));
    }

    private static NFAState deepCopyState(NFAState original, java.util.Map<NFAState, NFAState> stateMap) {
        NFAState existing = stateMap.get(original);
        if (existing != null) {return existing;}
        NFAState copy = new NFAState();
        stateMap.put(original, copy);
        copy.setAccept(original.isAccept());
        copy.setSelectionType(original.selectionType());
        copy.setSelectionGuard(original.selectionGuard());
        for (NFAState.Transition t : original.transitions()) {
            NFAState targetCopy = deepCopyState(t.target(), stateMap);
            copy.addTransition(t.guard(), t.slotIndex(), targetCopy);
        }
        for (NFAState eps : original.epsilonTransitions()) {
            NFAState epsCopy = deepCopyState(eps, stateMap);
            copy.addEpsilon(epsCopy);
        }
        for (NFAState.AssertionTransition a : original.assertions()) {
            NFAState onPassCopy = deepCopyState(a.onPass(), stateMap);
            copy.addAssertion(a.subNfa(), a.negated(), onPassCopy);
        }
        return copy;
    }

}
