---
layout: post
title: "Two Tools, Same Theorem"
date: 2026-12-15
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [imperfect-reasoning, bayesian, probability, mvel3]
---

# Two Tools, Same Theorem

The imperfect reasoning types have `&&` and `*` on `Probability`, but those compute P(A)·P(B) — valid only when events are independent. Real diagnostic reasoning has correlated evidence. A blood test positive for flu changes what an X-ray result means. The existing operators can't express that.

`bayes()` fills the gap. It's Bayes' theorem as a chainable instance method on `Probability`:

```mvel
var pDisease = 0.01#probability;
var posterior = pDisease bayes 10.0 bayes 5.0 bayes 0.3;
```

Each `bayes` takes a likelihood ratio — P(E|H)/P(E|¬H) — and updates the posterior. Left-to-right, one piece of evidence at a time. The order doesn't matter: chaining three LRs gives the same result regardless of sequence, because multiplication of odds is commutative.

## Why not just use LogOdds?

`LogOdds.combine()` already does this math. In log-odds space, Bayesian updating is addition — `prior combine logLR1 combine logLR2`. Converting to probability afterwards gives the same number.

The difference is ergonomic. When your values are already `Probability` — coming off shadow properties, out of a BJT marginalization, stored as domain object fields — staying in probability space avoids round-tripping through `toLogOdds()` and `toProbability()`. Both tools exist. Use whichever fits the context.

![Bayesian updating in probability space vs. log-odds space](images/bayes-operator-pipeline.svg)

## Four evidence forms

The likelihood ratio infix is the chainable form, but not every situation hands you a pre-computed LR. Four overloads cover the common cases:

```java
prior.bayes(10.0)                              // LR directly
prior.bayes(pEgivenH, pEgivenNotH)             // conditional probs → LR internally
prior.bayes(logLR)                             // cross-type with LogOdds
Probability.bayes(prior, likelihood, evidence)  // full P(E|H)·P(H)/P(E)
```

The first three are instance methods — they return a new `Probability`, making them chainable. The last is a static factory for the textbook formula when you have all three terms.

## Dogmatic priors absorb

One edge case worth noting: `Probability(0.0)` and `Probability(1.0)` are absorbing states. No finite likelihood ratio changes them. This follows directly from the math — zero prior odds times anything is still zero. I considered throwing on dogmatic priors, but absorbing is the correct Bayesian behaviour. If you assigned zero probability to a hypothesis, no evidence can rescue it. That's a feature of the formalism, not a bug.

## Two tools, not one reimplemented

The brainstorming session surfaced an important distinction. The neocortex BJT is a graph-level multi-variable inference engine — it propagates evidence through junction trees, handles conditional dependencies between variables, and marginalises posteriors for each node. `bayes()` is expression-level single-variable updating. Same Bayes' theorem, completely different scale.

The BJT produces imperfect values. Those values land on shadow properties. `bayes()` is one of the algebraic operators that consumes them in MVEL expressions — alongside `&&`, `||`, `combine`, `fuse`, and the rest of the imperfect reasoning algebra. The two don't compete; they serve different layers.
