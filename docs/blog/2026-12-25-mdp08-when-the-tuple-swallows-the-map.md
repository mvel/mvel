---
layout: post
title: "When the Tuple Swallows the Map"
date: 2026-12-25
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [oopath, nfa, permuplate, tuple, pattern-matching]
series: issue-716-tuple-based-matchcontext
---

# When the Tuple Swallows the Map

The OOPath NFA engine had a `MatchContext` — a `Map<String, Object>` that
carried bindings through the traversal. Every `.as("dept")` call triggered
a hash-map copy. Every guard read paid a hash lookup and a `Class<T>` cast.
Both the slot positions and the types were known at NFA construction time.
The map was paying for flexibility it never used.

We replaced it with `BaseTuple` — the Permuplate-generated positional type
that already existed in the codebase from the type family work (#717).
The map is gone. `MatchContext.java` is deleted. The change propagated
through four files: `PatternGuard`, `NFAState`, `PatternNFA`, and
`GraphPatternEngine`.

## Three Tiers, One Backing Store

The interesting part isn't that tuples are faster than maps — that's
mechanical. It's that BaseTuple already offered three distinct access
patterns, and each maps to a different consumer:

![Three-tier tuple access replacing map-based MatchContext](images/tuple-swallows-map.svg)

**Indexed** — `tuple.get(0)`. The NFA engine uses this internally. It
doesn't know the types at compile time; it just fills slots positionally
as transitions fire. This is the engine's lingua franca.

**Typed positional** — `tuple.getA()`. Guards that know the pattern shape
cast to the right TupleN and read fields directly. No hash, no cast, no
string key.

**Record projection** — `tuple.<Match>as()`. The user defines a record
with meaningful field names, and `as()` projects the tuple's contents
into it via type witnessing. The varargs trick captures the reified type
at runtime — same mechanism Permuplate's drools example proved out for
OOPath filter expressions.

I didn't design these three tiers for this migration. They fell out of
BaseTuple's existing API. The design conversation was really about
recognising that the Permuplate drools example had already solved this
problem — `PathContext<T extends BaseTuple>` was the MatchContext
replacement, and `Variable<T>` was the name→index bridge. We ported the
pattern rather than reinventing it.

## Slot Assignment and the Group Bug

`PatternNFA.compile()` now assigns slot indices via a `SlotCounter` as it
walks the steps. Each `.as()` binding gets the next sequential index.
The compiled NFA carries an `arity` field — the total number of binding
slots — so the engine knows what size tuple to create.

The code review caught a real bug in this: group alternatives were sharing
the `SlotCounter` sequentially. If two alternatives both had `.as("match")`,
the first got slot 0 and the second got slot 1. But alternatives are
mutually exclusive paths — they should bind to the same index. The fix
was snapshot/reset/max: save the counter before each alternative, reset it
for siblings, take the maximum reached.

## Negation Goes Recursive

Alongside the tuple work, we fixed `runSubNfa` for multi-step negation
sub-patterns (#715). The old implementation checked one level of children
— fine for `not(type(Manager))`, but `not(type(Department), type(Manager))`
silently failed because the sub-NFA needed to traverse two levels deep.

The fix was recursive DFS with start-state propagation: the sub-NFA's
initial states are carried to every depth, so the sub-pattern can begin
matching anywhere in the subtree. A visited set prevents cycles. The
semantics match the main engine's traversal — consistent, not novel.

## PathBuilder: Permuplate Goes Forward

The third piece was `PathBuilder` (#720) — a fluent API for type-safe
OOPath navigation:

```java
List<Doctor> results = OOPath.<Hospital>query()
    .step(Hospital::departments)
    .step(Department::teams)
    .step(Team::members)
    .<Doctor>select()
    .where(d -> d.salary() > 130000)
    .toList(hospital);
```

Each `.step()` returns the next-arity builder with an additional type
parameter. `PathBuilder1<A>` is the Permuplate template; it generates
`PathBuilder2<A,B>` through `PathBuilder8<A,B,C,D,E,F,G,H>` as inline
inner classes. The `select()` method uses the same varargs type-witnessing
trick as `BaseTuple.as()` — `.<Doctor>select()` captures `Doctor.class`
at runtime.

Getting the template right required `inline = true`. The `@PermuteReturn`
and `@PermuteBody` annotations with `when` conditions only fire for inline
generation, not for separate-file generation. Once switched, the return
type variation (`PathBuilder${i+1}` for `i < 8`, self-referential throw
for `i == 8`) worked as expected.

The `OOPathQuery` execution is deliberately simple — iterate through steps,
flatten collections, apply filters. It doesn't use the NFA engine at all.
PathBuilder is a convenience layer for the common case of linear property
navigation. The NFA engine handles the complex case — quantifiers,
alternation, negation, graph traversal with cycle detection.

## What It Opens Up

The tuple-backed context is the foundation for bringing the Drools-style
typed rule builder into MVEL3's OOPath. The Permuplate drools example has
the full chain — `RuleOOPathBuilder` with `PathContext<BaseTuple>` feeding
typed predicates. Now that MVEL3's NFA engine speaks the same language
(BaseTuple in, BaseTuple out), the gap between the prototype and the real
engine is just wiring.
