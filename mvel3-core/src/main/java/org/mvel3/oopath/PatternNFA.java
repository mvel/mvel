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

import java.util.List;
import java.util.function.Predicate;

public class PatternNFA {

    private final NFAState startState;

    private PatternNFA(NFAState startState) {
        this.startState = startState;
    }

    public NFAState startState() {
        return startState;
    }

    public static PatternNFA compile(List<PatternStep> steps) {
        if (steps.isEmpty()) {
            NFAState accept = new NFAState();
            accept.setAccept(true);
            return new PatternNFA(accept);
        }

        Fragment combined = null;
        for (PatternStep step : steps) {
            Fragment fragment = buildFragment(step);
            fragment = applyQuantifier(fragment, step.quantifier());
            if (combined == null) {
                combined = fragment;
            } else {
                combined = concatenate(combined, fragment);
            }
        }
        combined.accept().setAccept(true);
        return new PatternNFA(combined.start());
    }

    public static PatternNFA compile(List<PatternStep> steps,
                                     org.mvel3.trait.MetaModel metaModel,
                                     org.mvel3.trait.DataAccessor accessor) {
        if (steps.isEmpty()) {
            NFAState accept = new NFAState();
            accept.setAccept(true);
            return new PatternNFA(accept);
        }

        Fragment combined = null;
        for (PatternStep step : steps) {
            Fragment fragment = buildFragment(step, metaModel, accessor);
            fragment = applyQuantifier(fragment, step.quantifier());
            if (combined == null) {
                combined = fragment;
            } else {
                combined = concatenate(combined, fragment);
            }
        }
        combined.accept().setAccept(true);
        return new PatternNFA(combined.start());
    }


    private record Fragment(NFAState start, NFAState accept) {}

    private static Fragment buildFragment(PatternStep step) {
        if (step instanceof PatternStep.TypeStep ts) {
            return buildTypeFragment(ts);
        } else if (step instanceof PatternStep.SelectionStep ss) {
            return buildSelectionFragment(ss);
        } else if (step instanceof PatternStep.WildcardStep ws) {
            return buildWildcardFragment(ws);
        } else if (step instanceof PatternStep.PropertyStep ps) {
            return buildPropertyFragment(ps);
        } else if (step instanceof PatternStep.GroupStep gs) {
            return buildGroupFragment(gs);
        } else {
            throw new IllegalArgumentException("Unknown PatternStep type: " + step.getClass());
        }
    }

    private static Fragment buildFragment(PatternStep step,
                                          org.mvel3.trait.MetaModel metaModel,
                                          org.mvel3.trait.DataAccessor accessor) {
        if (step instanceof PatternStep.TypeStep ts) {
            return buildTypeFragment(ts, metaModel, accessor);
        } else if (step instanceof PatternStep.SelectionStep ss) {
            return buildSelectionFragment(ss, metaModel, accessor);
        } else if (step instanceof PatternStep.WildcardStep ws) {
            return buildWildcardFragment(ws);
        } else if (step instanceof PatternStep.PropertyStep ps) {
            return buildPropertyFragment(ps);
        } else if (step instanceof PatternStep.GroupStep gs) {
            return buildGroupFragment(gs, metaModel, accessor);
        } else {
            throw new IllegalArgumentException("Unknown PatternStep type: " + step.getClass());
        }
    }


    private static Fragment buildTypeFragment(PatternStep.TypeStep step) {
        NFAState          start  = new NFAState();
        NFAState          accept = new NFAState();
        Predicate<Object> guard;
        if (step.type() != null) {
            guard = o -> step.type().isInstance(o) && step.predicate().test(o);
        } else {
            guard = step.predicate();
        }
        start.addTransition(guard, accept);
        return new Fragment(start, accept);
    }

    private static Fragment buildTypeFragment(PatternStep.TypeStep step,
                                              org.mvel3.trait.MetaModel metaModel,
                                              org.mvel3.trait.DataAccessor accessor) {
        NFAState          start  = new NFAState();
        NFAState          accept = new NFAState();
        Predicate<Object> guard;
        if (step.type() != null) {
            guard = o -> step.type().isInstance(o) && step.predicate().test(o);
        } else if (metaModel != null && accessor != null) {
            String expectedType = step.typeName();
            guard = o -> {
                String label = accessor.getTypeName(o);
                return label != null
                       && metaModel.isSubtype(label, expectedType)
                       && step.predicate().test(o);
            };
        } else {
            guard = step.predicate();
        }
        start.addTransition(guard, accept);
        return new Fragment(start, accept);
    }


    private static Fragment buildSelectionFragment(PatternStep.SelectionStep step) {
        NFAState          start  = new NFAState();
        NFAState          accept = new NFAState();
        Predicate<Object> guard;
        if (step.targetType() != null) {
            guard = o -> step.targetType().isInstance(o) && step.predicate().test(o);
        } else {
            guard = step.predicate();
        }
        start.addTransition(guard, accept);
        accept.setSelectionType(step.targetType());
        accept.setSelectionPredicate(step.predicate());
        return new Fragment(start, accept);
    }

    private static Fragment buildSelectionFragment(PatternStep.SelectionStep step,
                                                   org.mvel3.trait.MetaModel metaModel,
                                                   org.mvel3.trait.DataAccessor accessor) {
        NFAState          start  = new NFAState();
        NFAState          accept = new NFAState();
        Predicate<Object> guard;
        if (step.targetType() != null) {
            guard = o -> step.targetType().isInstance(o) && step.predicate().test(o);
        } else if (metaModel != null && accessor != null) {
            String expectedType = step.typeName();
            guard = o -> {
                String label = accessor.getTypeName(o);
                return label != null
                       && metaModel.isSubtype(label, expectedType)
                       && step.predicate().test(o);
            };
        } else {
            guard = step.predicate();
        }
        start.addTransition(guard, accept);
        accept.setSelectionType(step.targetType());
        accept.setSelectionPredicate(step.predicate());
        return new Fragment(start, accept);
    }


    private static Fragment buildWildcardFragment(PatternStep.WildcardStep step) {
        NFAState start = new NFAState();
        NFAState accept = new NFAState();
        Predicate<Object> guard = step.predicate();
        start.addTransition(guard, accept);
        return new Fragment(start, accept);
    }

    private static Fragment buildPropertyFragment(PatternStep.PropertyStep step) {
        NFAState start = new NFAState();
        NFAState accept = new NFAState();
        Predicate<Object> guard = step.predicate();
        start.addTransition(guard, accept);
        return new Fragment(start, accept);
    }

    private static Fragment buildGroupFragment(PatternStep.GroupStep step) {
        NFAState start = new NFAState();
        NFAState accept = new NFAState();
        for (List<PatternStep> alternative : step.alternatives()) {
            Fragment altFragment = null;
            for (PatternStep altStep : alternative) {
                Fragment f = buildFragment(altStep);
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
        }
        return new Fragment(start, accept);
    }

    private static Fragment buildGroupFragment(PatternStep.GroupStep step,
                                               org.mvel3.trait.MetaModel metaModel,
                                               org.mvel3.trait.DataAccessor accessor) {
        NFAState start  = new NFAState();
        NFAState accept = new NFAState();
        for (List<PatternStep> alternative : step.alternatives()) {
            Fragment altFragment = null;
            for (PatternStep altStep : alternative) {
                Fragment f = buildFragment(altStep, metaModel, accessor);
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
        }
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
        NFAState start = new NFAState();
        NFAState accept = new NFAState();
        start.addEpsilon(fragment.start());
        start.addEpsilon(accept);
        fragment.accept().addEpsilon(fragment.start());
        fragment.accept().addEpsilon(accept);
        return new Fragment(start, accept);
    }

    private static Fragment applyOneOrMore(Fragment fragment) {
        NFAState start = new NFAState();
        NFAState accept = new NFAState();
        start.addEpsilon(fragment.start());
        fragment.accept().addEpsilon(fragment.start());
        fragment.accept().addEpsilon(accept);
        return new Fragment(start, accept);
    }

    private static Fragment applyOptional(Fragment fragment) {
        NFAState start = new NFAState();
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
        copy.setSelectionPredicate(original.selectionPredicate());
        for (NFAState.Transition t : original.transitions()) {
            NFAState targetCopy = deepCopyState(t.target(), stateMap);
            copy.addTransition(t.guard(), targetCopy);
        }
        for (NFAState eps : original.epsilonTransitions()) {
            NFAState epsCopy = deepCopyState(eps, stateMap);
            copy.addEpsilon(epsCopy);
        }
        return copy;
    }

}
