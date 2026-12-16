---
layout: post
title: "When the System Knows It Doesn't Know"
date: 2026-12-16
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [imperfect-reasoning, epistemic-state, goal-seeking, subjective-logic]
series: issue-657-epistemic-state
---

# When the System Knows It Doesn't Know

The imperfect reasoning types so far — Probability, CertaintyFactor, Belief, SubjectiveOpinion, all of them — answer the same kind of question: how confident am I that this proposition is true? They disagree about the formalism, but they all sit on the truth-value axis. EpistemicState sits on a different axis entirely. It doesn't ask "how true is this?" It asks "how well do I know this?"

That distinction matters because it drives behaviour. A Drools rule engine that knows a diagnosis has Probability(0.3) can still use the value — it just factors in the confidence. But a rule engine that knows a diagnosis has `notKnown=0.8` should do something fundamentally different: it should go find the answer. Goal seeking. That's the integration point that makes EpistemicState more than another imperfect type.

## Two Disciplines, One Type

The interesting design problem was that two different communities have thought about this, and they don't talk to each other.

Expert systems classify knowledge states to drive behaviour: known means use it, unknown means seek it, unknowable means accept it, ambiguous means resolve the contradiction. This is the MYCIN heritage, the Drools heritage. The classification is operational — it determines what the system *does*.

Subjective logic and Dempster-Shafer theory model uncertainty as a mathematical structure with algebraic combination rules. Jøsang's multinomial opinions have belief masses for each hypothesis and an uncertainty parameter that decreases as evidence accumulates.

![Framework unification](images/epistemic-state-framework-unification.svg)

The unification came from noticing that `notKnown` in the expert systems view and uncertainty `u` in Jøsang's framework are the same thing seen from two angles. Mathematically, it's the reservoir that gets consumed as evidence arrives. Behaviourally, it's the signal that triggers goal seeking. When a lab result comes in and the CBF formula runs, uncertainty decreases — which is exactly when you'd stop seeking.

So EpistemicState is a Jøsang multinomial opinion over three hypotheses — ESTABLISHED, AMBIGUOUS, UNKNOWABLE — with `notKnown` as the uncertainty parameter. Four doubles summing to 1.0. One type, not two.

## The CBF Formula

Cumulative Belief Fusion gives us combination for free. Two sources independently assess a property's epistemic status:

```java
// Source A: lab test says diagnosis is 80% known, discounted to 70% reliability
var labResult = EpistemicState.discount(EpistemicState.known(0.8), 0.7);

// Source B: symptom check, 50% reliable, mixed assessment
var symptoms = EpistemicState.discount(
    EpistemicState.of(0.5, 0.3, 0.2, 0.0), 0.5);

// Combined: each source weighted by the other's uncertainty
var combined = EpistemicState.combine(labResult, symptoms);
```

The properties fall out of the mathematics: commutative (order doesn't matter), associative (grouping doesn't matter), and the vacuous state `(0, 0, 1.0, 0)` — entirely not known — is the identity element. Combining with "I know nothing" preserves the other assessment exactly.

The dogmatic fallback matters too. When both sources have zero notKnown (fully committed assessments), CBF degenerates, so we fall back to equal-weight averaging. Two doctors who are both certain but disagree get averaged — neither dominates.

## Goal Seeking in Practice

The TCK tests tell the story through an emergency department triage scenario. A patient arrives — everything is vacuous, `notKnown=1.0`, the system seeks everything. Lab results arrive via `~combine`, uncertainty drops. A second opinion contradicts — ambiguity rises, the system should resolve the conflict. Imaging confirms — `notKnown` falls below threshold, goal seeking stops.

```mvel
// In Drools rules — the threshold triggers behaviour
diagnosis.notKnown() > 0.3    // → generate a goal to find the diagnosis
ssn.unknowable() > 0.5        // → accept absence, no goal
value.ambiguous() > 0.4       // → trigger resolution request
```

The SSN case is the other half of the design. Unknowable isn't uncertainty — it's a belief mass, evidence that the value *cannot* be obtained. A privacy regulation marking a field unknowable doesn't generate a goal to find it. That's the expert systems interpretation doing real work: the system knows it doesn't know, and it knows whether to do anything about it.

## What Comes Next

The "2..N candidate values with probabilities" question came up during brainstorming and turned out to be orthogonal. EpistemicState classifies how well we know (metadata about knowledge status). Candidate distributions describe what we know (the content of knowledge). Those are different axes — candidates are served by existing types like MassFunction or a future companion shadow dimension, not by EpistemicState.

The transpiler test infrastructure for imperfect types doesn't exist yet — no imperfect type has transpiler output verification tests. That's a broader gap to close, not specific to EpistemicState.
