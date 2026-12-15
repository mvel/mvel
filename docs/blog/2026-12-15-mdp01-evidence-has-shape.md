---
layout: post
title: "Evidence Has Shape"
date: 2026-12-15
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [imperfect-reasoning, dempster-shafer, type-system, mvel3]
---

# Evidence Has Shape

The imperfect reasoning types I built earlier — `Probability`, `CertaintyFactor`, `Belief` — all share a property: they're scalars. A probability is a number. A certainty factor is a number. Even a Subjective Logic `Belief` triple is three numbers about one proposition.

Dempster-Shafer belief functions break that pattern. When a blood test returns evidence about a diagnosis, it doesn't say "80% flu." It says "60% flu, 30% cold-or-allergy, and I have no opinion about the remaining 10%." The evidence has *shape* — it's distributed across subsets of a hypothesis space, and those subsets can overlap.

That's what `MassFunction<T extends Enum<T>>` captures. The frame of discernment is the enum. Focal elements are `EnumSet<T>` subsets. Masses are doubles. Construction looks like this:

```java
var sensor1 = MassFunction.evidence(Map.of(
    EnumSet.of(Disease.FLU), 0.6,
    EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
```

The 0.1 remainder auto-assigns to the frame — total ignorance, the DS way of saying "I genuinely don't know."

## Why not extend Belief?

The existing `Belief` type is a Subjective Logic opinion: belief, disbelief, uncertainty about a single proposition. A binary Dempster-Shafer mass function degenerates to exactly that — `m({H}) = belief`, `m({¬H}) = disbelief`, `m({H,¬H}) = uncertainty`. We could have made `MassFunction` subsume `Belief`.

I kept them separate. `Belief` is overwhelmingly what Drools rules use. Three named fields beat generic enum machinery for the common case. And `Belief` is already wired into `SubjectiveOpinion`, the shadow infrastructure, and two operator classes. The bridge between them is `toBelief()` / `fromBelief()` — available when you need it, invisible when you don't.

## Dempster's rule fits the convention table

The OverloadRewriter convention table maps `+` to `add()`. So `MassFunction` just needs a static `add(MassFunction<T>, MassFunction<T>)` method that delegates to `combine()`, and `sensor1 + sensor2` works via the same mechanism as `Quantity + Quantity`. No annotation wiring, no explicit registration.

The decision review caught that I'd originally proposed `@InfixOperator(value = "+")` — which would have been dead code. Symbol operators route through `BinaryExpr`, not `InfixOperatorExpression`. The InfixOperator registry handles named operators like `~contains` and `~discount`, not symbols. Good catch.

## Hash-tag arguments are new infrastructure

The `#` modifier pattern (`temperature#celsius` → `celsius(temperature)`) is 1-argument: the receiver is the only argument. For MassFunction queries, `mf#belief(Disease.FLU)` needs 2-argument dispatch — the receiver plus the enum hypothesis.

Both the transpiler and interpreter had the same gap. The transpiler was building `NodeList.nodeList(argExpr)` without checking `hashTag.getArguments()`. The interpreter was matching `m.getParameterCount() == 1` without counting hash-tag arguments. Both fixes are small — a few lines each — but they enable a pattern that any future type can use: parameterised hash-tag queries.

![MVEL3 imperfect reasoning type family](images/imperfect-type-family.svg)

## Consolidating the duplicates

A separate audit had identified four pure-math functions duplicated across nine CaseHub modules: Jaccard similarity, cosine similarity (two signatures), and Wilson confidence lower bound. All return values in [0,1] — natural fits for `FuzzyValue` and `Probability`.

I added `SimilarityOps` as a canonical home. Jaccard returns `FuzzyValue` (degree of set overlap), cosine returns `FuzzyValue` (degree of vector alignment), Wilson returns `Probability` (statistical confidence bound). Each CaseHub repo that carries a duplicate now has an issue to refactor to the MVEL3 version after the next alpha.

## What this opens up

MassFunction is the first imperfect type whose internal representation is a *map* — variable-sized, keyed by subsets. The scalar types (`Probability`, `CertaintyFactor`, `FuzzyValue`) are single numbers. The tuple types (`Belief`, `SubjectiveOpinion`, `IntervalProbability`) are fixed-arity. `EpistemicState` (#657) will be another tuple. But MassFunction's size depends on how many focal elements the evidence assigns mass to — it has shape that varies per instance. Extending the hash-tag dispatch to support parameterised queries (`#belief(H)`) means the infrastructure can now handle this kind of type.

The enum-to-EnumSet rewriter for MVEL construction syntax (`evidence([FLU: 0.6, COLD|ALLERGY: 0.3])`) is deferred — it needs context-sensitive rewriting that's substantial enough to be its own issue. For now, users construct `MassFunction` in Java and pass it into MVEL expressions. The operators and queries work; the construction sugar comes later.
