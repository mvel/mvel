---
layout: post
title: "Closing the Fuzzy Loop"
date: 2026-12-14
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [fuzzy, defuzzification, operators, imperfect-reasoning]
series: issue-648-fuzzy-epic
---

# Closing the Fuzzy Loop

The fuzzy foundation (#610) gave MVEL3 the ability to fuzzify — `temperature#hot` takes a crisp 27.5°C and returns a FuzzyValue with degree 0.5. What it couldn't do was get back. A control system that knows the room is "0.5 hot" and "0.3 humid" still needs to decide: what percentage should the fan run at? That's defuzzification, and until today it wasn't wired up.

Three issues landed: defuzzification methods (#649), rule aggregation strategies (#650), and weighted fuzzy operators (#651). Together they close the full inference loop — crisp in, fuzzy reasoning, crisp out.

<img src="images/fuzzy-inference-pipeline.svg" alt="Fuzzy inference pipeline — from crisp input to crisp output" />

## The reconnection problem

The interesting design question was in defuzzification. Centroid defuzzification integrates over the *shape* of an output membership function clipped at the activation level. That means you need to know the shape — not just the degree.

`FuzzyValue` carried `(degree, setName)` but had dropped the reference to the `MembershipFunction` that produced it. The shape information existed at evaluation time — `FuzzyOps.evaluate()` resolved the function, called `evaluate()`, and then threw the function away when constructing the result.

The fix was one field. `FuzzyValue` became `(degree, setName, source)` where `source` is the `MembershipFunction` that produced the value. `FuzzyOps.evaluate()` already had the function in a local variable — it just needed to thread it through. Derived values from `and`/`or`/`not` pass null, since they're algebraic combinations without a single source shape. A two-arg convenience constructor preserves backward compatibility.

This is the kind of design question I find satisfying — the information was always there, sitting in a local variable one method call away from where it was needed. The reconnection was a single parameter.

## Four ways to get crisp

With the shape available, defuzzification becomes a strategy pattern:

- **Centroid** — weighted average of the clipped output shape. The workhorse. `∫x·μ(x)dx / ∫μ(x)dx` via Simpson's rule with 200 sample points.
- **Bisector** — the x-coordinate that splits the clipped area in half. Binary search on cumulative area.
- **Mean of Maximum** — average all x-values where the aggregated output reaches its peak. Good for plateau-shaped outputs.
- **Weighted Average** — pure arithmetic: `Σ(degree × peak) / Σ(degree)`. Fast, no integration needed.

The numerical approach was deliberate. Closed-form integrals would be faster for triangular and trapezoidal functions, but would force every custom `MembershipFunction` to implement its own integral. Simpson's rule works for any shape automatically — the only contract is `evaluate()` and `domain()`. If performance matters later, subclasses can override.

## Aggregation — when multiple rules fire

Separate from defuzzification but needed in the same pipeline: when two rules both activate the "high cooling" output set at different levels, how do you combine them? Four strategies, same pattern:

```java
AggregationStrategy.max()              // take the strongest
AggregationStrategy.probabilisticOr()  // 1 - ∏(1 - activation_i)
AggregationStrategy.boundedSum()       // min(1.0, sum)
AggregationStrategy.normalizedSum()    // sum / count
```

## Operators that already had a home

The weighted operators (#651) turned out to be the most satisfying to implement, because the infrastructure was already there. The ANTLR grammar has a named infix operator rule at Level 8.5:

```
expression '~'? infixIdentifier ('(' expressionList? ')')? expression
```

This, combined with the `@InfixOperator` annotation and `OperatorRegistry`, means `a blend(0.7) b` works with zero grammar changes. The rewriter already handles optional arguments via null-defaulting — if a method has five parameters but only one inline arg is provided, the unfilled positions get `null`. Optional importance weights as trailing `Double` parameters fall out naturally.

`blend(α)` is Yager's OWA for the binary case: `α·min(a,b) + (1-α)·max(a,b)`. At `α=1.0` it's pure AND. At `α=0.0` it's pure OR. Everything in between is a continuous blend. This subsumes the issue's "weighted AND" and "weighted OR" into one parameterised operator on a single spectrum.

`cand` is compensatory AND — geometric mean by default, Zimmermann-Zysno with a γ parameter. Less aggressive than min, it lets one strong value partially compensate for a weaker one.

Both accept optional importance weights: `a blend(0.7, 0.8, 0.2) b` means "70% conjunction, with temperature 80% important and humidity 20% important." The importance formula `w·d + (1-w)` has clean semantics — weight zero means the operand is always satisfied, weight one means its degree fully counts.

## What this opens up

The fuzzy epic (#648) is now halfway done. The foundation, operators, defuzzification, aggregation, and weighted operators are all in place. What remains is runtime adaptation (#652 — membership functions that learn from data), serialization (#653), and the qualified hash syntax (#654).

The more immediate consequence: Drools can wire this into rule evaluation. A rule's consequence can activate output fuzzy sets, aggregation combines them, and defuzzification produces the control signal. The full inference loop runs in MVEL3 expressions without Drools needing to understand the formalism — it just evaluates the expression and acts on the result.
