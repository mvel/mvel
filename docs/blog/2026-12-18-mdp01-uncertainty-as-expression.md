---
layout: post
title: "Uncertainty as a First-Class Expression"
date: 2026-12-18
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [bayesian-inference, imperfect-reasoning, shadow-architecture, design]
series: issue-668-bayesian-inference-algos
---

# Uncertainty as a First-Class Expression

I've been thinking about how Bayesian inference should work in MVEL3, and
the design that emerged today is — I think — something genuinely new.

The starting point was a practical extraction problem. CaseHub has a
Junction Tree inference engine — roughly 107 source files, 7,500 lines —
that does full Bayesian network inference: clique graph construction,
message passing, causal do-calculus, parameter learning, structure
learning. It has zero dependencies on CaseHub itself. The math is
completely standalone. The question was: should this move into MVEL3?

The answer turned out to be more interesting than the question.

## The shadow insight

MVEL3 already has a shadow architecture. Every domain property has a
visible crisp value and an underlying imperfect landscape:

```mvel
patient.disease         // → "flu"             (crisp)
patient.disease#prob    // → Probability(0.85)  (shadow)
patient.disease#cf      // → CertaintyFactor(0.7)
patient.disease#ep      // → EpistemicState(known=0.9, ...)
```

The types already know how to work together. `Probability` has `bayes()`,
`MassFunction` has `combine()` and `discount()`, `Belief` converts to and
from `MassFunction`, `SubjectiveOpinion` converts to `Probability`. There
are infix operators: `prior bayes 10.0`, `sensor1 + sensor2` (Dempster
combination), `evidence discount 0.7`.

The BJT doesn't need new syntax. It materializes into the same shadow
properties that the existing algebra already consumes.

## Dual materialization

When BJT inference runs, each marginalized variable produces two outputs:

1. The **crisp property** — the winning hypothesis via `toHypothesis()`
2. The **shadow probability** — the `Probability` behind that decision

![Dual Materialization — BJT ↔ Shadow Architecture](images/bjt-dual-materialization.svg)

Normal code reads `patient.disease` and gets `"flu"`. Imperfect-aware
code reads `patient.disease#prob` and gets the probability landscape.
The BJT is infrastructure — a stateful engine that populates shadows.
MVEL expressions consume those shadows using operators that already
exist.

```mvel
// BJT posterior on shadow → algebraic update with new evidence
var updated = patient.disease#prob bayes 10.0;

// DS evidence combination → feed to BJT
var combined = sensor1.reading#ds + sensor2.reading#ds;

// Rule condition
patient.disease#prob > 0.5#probability
```

Nothing here is new syntax. Every operator, every hash-tag modifier,
every comparison already works. The BJT just produces the values they
consume.

## The integration map

Working through every imperfect type systematically revealed that the BJT
sits at the center of the type system — not alongside it, but through it.

Evidence flows **in** through bridges: `MassFunction` from sensor fusion,
`CertaintyFactor` from expert judgment, `SubjectiveOpinion` from fused
opinions, `FuzzyValue` from defuzzified observations. Each converts to a
form the BJT can accept as evidence.

Posteriors flow **out** as `Probability` values, landing on shadow
properties. From there, `IntervalProbability` from sensitivity analysis,
`Belief` from binary variables, `EpistemicState` from entropy-based
knowledge quality assessment — all derived from the same posterior.

The existing operators then compose these values algebraically. `bayes`
updates a posterior. `discount` weights by source reliability. `combine`
fuses Dempster-Shafer evidence. `+` on `MassFunction` does Dempster
combination. The whole system forms a closed algebra where values flow
between formalisms through built-in bridges.

## Why this matters

No other language does this. The closest comparisons are probabilistic
programming languages — Stan, Pyro, Turing.jl — but those are modeling
languages for statisticians. They don't have dual materialization, they
don't cross formalisms, and they don't integrate with rule engines.

The practical value: an application developer can write `patient.disease`
in normal code and get `"flu"`. The same developer can write
`patient.disease#prob bayes 10.0` to reason about uncertainty — without
learning Bayesian inference theory, without understanding junction trees,
without knowing what a conditional probability table is. The shadow hides
the complexity; the operator algebra makes the reasoning readable.

The ultimate audience for this is LLMs. If a library like this is
available and easy to use, an LLM can compose uncertainty models from
the expression syntax alone — `patient.disease#prob bayes 10.0` is close
enough to natural language that an LLM can read the TCK tests and learn
the algebra. No existing uncertainty library is designed for machine
reasoning at the expression level.

## What got built

The design session produced a spec, 12 decisions, and a 6-batch
implementation plan. The concrete code change was small — a new
`mvel3-imperfect` Maven module and a coupling fix that removes hardcoded
type references from `@Imperfect` annotations. The larger extraction
(107 BJT source files, 67 test files, Naive Bayes classifier, CaseHub
consumer update) starts in the next session.

One design decision surfaced from a challenge during the brainstorm. I
initially assumed the multi-agent BN composition code should stay in
CaseHub because MVEL3 has no agent framework. Claude pushed back: the
composition math has zero agent-framework dependencies. It's just linking
variables across networks and propagating evidence through links. "Agent"
is a label for "owner of a network." The code moved.

The module split creates a clean boundary: `mvel3-core` owns the
expression engine, shadow infrastructure, and operator framework.
`mvel3-imperfect` owns all the value types and inference engines. The
only coupling was five files in core that referenced `FuzzySetProvider`
and two hardcoded dimension mappings in `ShadowSchema` — both fixed.
