---
layout: post
title: "Algebra, Not Labels"
date: 2026-12-13
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [api-cleanup, imperfect-reasoning, type-system, casehub]
---

# Algebra, Not Labels

Five issues from the public API cleanup epic (#625) landed today, plus a conversation that reframed how I think about MVEL's imperfect reasoning types.

## The API cleanup

The first four issues were mechanical. `MVEL.java` had accumulated twenty-odd runtime helper methods — `postIncrementMap(Map, String, int)` sitting next to `eval()` — that exist only because generated evaluator code calls them. A new user opening the class sees transpiler plumbing alongside the actual API. We moved all of it to `MvelRuntime`, deleted three dead interfaces (`MapEvaluator`, `ArrayEvaluator`, `PojoEvaluator`) and a broken `content()` method, and updated the error messages from cryptic internal assertions to actionable guidance.

![Before and after: MVEL.java API surface](images/2026-12-13-mdp03-api-cleanup.svg)

The builder also got three convenience additions: `Type.of(Map.class, String.class, Integer.class)` instead of manually constructing generics strings, `.var("x", Integer.class)` for inline declarations instead of `Declaration.of(...)`, and default `java.util.*` / `java.lang.*` imports so every test doesn't need to build the same import set. Small things, but they compound — a "hello world" MVEL expression now takes four lines instead of twelve.

A comprehensive API test (#638) covers all three context types (Map, List, POJO), both compilation modes, the new convenience methods, ClassFilter, and error cases. Twenty-six tests that double as usage documentation.

## The CaseHub conversation

A briefing from CaseHub described their DecisionModel integration work. They have 160+ judgment-producing services across 16 repos — trust scoring, routing, oversight gates, convergence checks — all returning raw `double` for scores, probabilities, and confidence values. They're about to plumb these values through every boundary in the platform and wanted to know what types MVEL defines, so their placeholder types match our shape.

The first question was straightforward: MVEL ships `Probability`, `FuzzyValue`, and `CertaintyFactor`. Each is a record with a compact constructor, validation, convention methods for operator dispatch, and `toCrisp()` for bridge to plain double. CaseHub's placeholder types should match the shape of whichever algebra they actually use.

The second question was whether the common type should be called `Probability` or `Degree`. I argued for `Probability` — `Degree` without algebra is just boxed double. It doesn't tell you how two values combine. The type must commit to an algebra, or it protects against nothing that raw double didn't already fail at.

Then: "What other algebra types will we likely add?"

I listed four. LogOdds for additive evidence combination. Belief for Dempster-Shafer. SubjectiveOpinion for Jøsang. IntervalProbability for bounded ranges.

"Dempster-Shafer?"

I'd underplaced it. For a single proposition, D-S gives you something none of the scalar types can express: the difference between "unlikely" and "unknown." `Probability(0.3)` is ambiguous — it could mean high evidence and low trust, or almost no evidence and a default prior. CaseHub's trust system absolutely needs that distinction.

So five types, not four. Then: "Is this likely to grow?"

That was the question that reframed everything. I went from three to four to five in three messages. And the literature keeps producing formalisms. Possibility theory has different semantics from fuzzy. Subjective logic extends D-S with base rates. Rating systems (Elo, Glicko, TrueSkill) each have their own update algebra. The set is open.

Which means the design question isn't "which N types does MVEL ship." It's "how easy is it to define a new one."

And MVEL already answered that. Convention-based operator overloading (#611) means any record that defines `and(A, A)`, `or(A, A)`, `not(A)` gets `&&`, `||`, `!` dispatch automatically. No registration, no framework buy-in. MVEL ships common formalisms as batteries-included. Users define their own when their domain algebra doesn't match a shipped type. Both work identically.

<img src="images/2026-12-13-mdp03-algebra-types.svg" alt="Algebra type landscape: shipped, planned, and user-defined types all go through convention dispatch" />

The right vocabulary question for CaseHub resolves differently now. They don't need to map their terms onto MVEL's types. They define types whose algebra matches what their services actually compute, name them in their own vocabulary, and they work in MVEL expressions automatically. A `TrustBelief` with Dempster-Shafer combination algebra is as much a first-class type as `Probability`.

Issue #660 captures the full set of algebra types worth shipping. Each is a record — S/Low, cheap to implement. But the real value isn't the five or six we ship. It's that the architecture makes shipping them unnecessary for anyone whose algebra is their own.
