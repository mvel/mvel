---
layout: post
title: "Proving the Pattern Algebra"
date: 2026-12-23
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [oopath, nfa, pattern-matching, cep]
---

# Proving the Pattern Algebra

The OOPath pattern algebra has been sitting there looking clean on paper — `PatternStep`, `Quantifier`, `PatternNFA`, Thompson's construction, all the pieces. The question I couldn't answer from the code alone: is this algebra actually extensible? When CEP needs variable binding, correlation, and negation, will the existing types stretch, or will they need a rewrite?

The only honest way to find out was to build the extensions.

## What changed

Two things, and they're linked.

**Variable binding and correlation.** Guards in the pattern algebra were `Predicate<Object>` — the guard sees the current node and nothing else. That's fine for simple type matching, but CEP patterns need to reference earlier matches: "find a Department, bind it, then select Employees whose salary exceeds that department's budget." The guard for the Employee step needs to see what the Department step matched.

The fix is a `MatchContext` that travels with each NFA path. It's immutable and copy-on-write — when a transition fires on a step with `.as("dept")`, it creates a new MatchContext with the binding added. Different NFA paths carry different contexts, which is safe because the contexts can't interfere with each other. Guards become `PatternGuard` — a functional interface that receives both the input and the context:

```java
PatternStep.type(Department.class).as("dept"),
PatternStep.select(Employee.class).where((input, ctx) -> {
    Department dept = ctx.get("dept", Department.class);
    return ((Employee) input).salary() > dept.budget();
})
```

**Negation.** A `NegationStep` that works as a zero-width assertion — it checks the children of the current node against a sub-NFA without consuming input. If any child matches the negated pattern, the main NFA path dies. If none match, the path continues. This is "assert-not" in the graph traversal context — the spatial equivalent of CEP's "not followed by."

```java
// Find doctors in departments with no Manager on staff
PatternStep.not(PatternStep.type(Manager.class)),
PatternStep.select(Doctor.class)
```

The negation sub-NFA runs during epsilon closure, not during the main advance step. This matters — a negation reached via epsilon from a matching transition needs to evaluate against the same node that matched, not against the node's children on the next traversal tick.

![Pattern algebra before and after](images/pattern-algebra-before-after.svg)

## Consecutive matching

Building the binding and negation extensions surfaced a separate problem: the graph traversal engine was treating every `/` as `//`. States that didn't match any guard still propagated to children, so `Department / <Doctor>` found Doctors with a Department ancestor at any depth, not Doctors immediately inside a Department.

The fix is two lines in `processNext()`: children receive only the advanced states, not the original unmatched states. Collections (List, Set, array) become transparent — when a Department has a `List<Team>` property, the Teams appear as direct children of Department, not wrapped in a List node that consumes an NFA step.

After the fix, `/` means consecutive and `..` means recursive descent. `Department / <Doctor>` matches Doctor immediately inside Department. `Department / ..<Doctor>` matches Doctor at any depth below Department. The quantifier semantics fall out naturally — `Department{2}` means two consecutive Departments, not two Department ancestors anywhere on the path.

## What this proves

The algebra extended without breaking. `PatternStep` gained a `bindingName` field and a new `NegationStep` variant. `NFAState.Transition` gained a `bindingName` and a parallel `AssertionTransition` for negation. `PatternNFA`'s Thompson's construction added two new fragment builders. The existing types stretched; nothing needed a rewrite.

The temporal operators that CEP will eventually need — `within`, `after`, `coincides` — layer on top of this. `MatchContext.bind()` can carry timestamps alongside values. `AssertionTransition` can carry temporal predicates. The consecutive matching semantics give CEP's "followed by" a spatial foundation that temporal constraints can extend.

I had reservations about the MatchContext approach during the design phase — both the immutable copy-on-write and the binding model felt uncomfortable in the abstract. Seeing them work concretely in the correlation tests resolved that. The ActiveState record that pairs an NFAState with its MatchContext is clean enough that I stopped noticing it after the first few tests. Sometimes discomfort with an abstraction dissolves when you see it do real work.
