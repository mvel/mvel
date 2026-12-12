---
layout: post
title: "Operators Are Operators"
date: 2026-12-12
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [fuzzy-logic, imperfect-reasoning, operator-dispatch, type-system]
series: issue-610-fuzzy-membership-values
---

# Operators Are Operators

I made a mistake in Drools that took years to regret. We offered `AND` alongside `&&`, `OR` alongside `||`. Two ways to do the same thing. The community split. Half used one, half used the other, and every example, tutorial, and StackOverflow answer had to show both. The cognitive overhead wasn't in learning either syntax — it was in never knowing which one you'd encounter next.

The lesson: an operator is an operator. `&&` means AND. What AND *does* depends on what you give it. Give it booleans, you get boolean conjunction. Give it fuzzy membership degrees, you get the minimum. The operator is the same. The semantics follow the type.

This is what MVEL3's fuzzy membership values do. `temperature#hot && humidity#humid` produces a `FuzzyValue` with degree `min(0.7, 1.0) = 0.7`. No special `FUZZY_AND` operator. No `~&&`. Just `&&`, dispatched by the OverloadRewriter when it sees `FuzzyValue` operands.

## What a FuzzyValue actually is

A `FuzzyValue` is a record with two fields: a `degree` in [0.0, 1.0] and a `setName` identifying which fuzzy set produced it. The degree is universal — a 0.7 from temperature-hot can AND with a 0.9 from humidity-humid. Cross-domain combination is the whole point of fuzzy reasoning. The set name is metadata for tracing, not for type safety.

The algebra is minimal:
- `&&` → `min(a.degree, b.degree)` — both conditions must hold
- `||` → `max(a.degree, b.degree)` — either condition suffices
- `!`  → `1.0 - degree` — complement

Computed values from operators get `null` as their set name. Two computed values with the same degree are equal. Two source values from different sets are not, even at the same degree — `FuzzyValue(0.7, "hot")` and `FuzzyValue(0.7, "warm")` represent membership in different sets.

## The `#` modifier is coercion — view through a lens

I initially described `temperature#hot` as "evaluate a function." That framing felt wrong — `#` is for casting and coercion, not function application. It took some circling to find the right framing: `#` means "view this value through this lens."

- `85#fahrenheit` — view 85 through the Fahrenheit lens → `Quantity<Temperature>`
- `50eur#usd` — view EUR through the USD lens → `Quantity<Currency>`
- `temperature#hot` — view temperature through the "hot" lens → `FuzzyValue`

All three are coercions. The temperature hasn't changed. You've extracted a different representation of it — its degree of membership in the "hot" set. The result type depends on the lens, not the operator.

![Fuzzy # modifier dispatch pipeline](images/fuzzy-dispatch-pipeline.svg)

The dispatch is type-driven: static method imports win first (`distance#km` stays a unit function call), currency conversion second, fuzzy coercion third. The ordering means existing code doesn't break when you add fuzzy reasoning.

Both syntaxes coexist: `temperature#hot` for concise rule constraints (provider discovered from scope), `climate.hot(temperature)` when you want explicit provenance in general code. Same runtime mechanics, different affordances.

## Membership functions as a provider

The `FuzzySetProvider` interface mirrors the `ExchangeRateProvider` pattern from currency. Both solve the same problem: the conversion factor is not a constant. For currency, exchange rates change with time. For fuzzy sets, the membership function maps a crisp value to a degree through a shape — triangular, trapezoidal, gaussian, sigmoid.

```java
FuzzySetProvider climateSets = name -> switch (name) {
    case "hot"  -> new TrapezoidalMembership("hot", 25, 30, 50, 50);
    case "cold" -> new TrapezoidalMembership("cold", -20, -20, 10, 18);
    default     -> null;
};
```

Static sets are Java classes. Dynamic sets can be learned from data, loaded from configuration, or adapted at runtime. The provider pattern supports both — you just return a different `MembershipFunction` implementation.

## The interpreter caught me being sloppy

I had the transpiler working first — the OverloadRewriter handles `&&`/`||`, the `MVELToJavaRewriter` handles `!`, and the `HashTagExpr` case dispatches to `FuzzyOps.evaluate()`. All clean, all type-checked at compile time.

Then I wrote the interpreter path and hit a problem I should have anticipated. The interpreter evaluates `&&` by calling `toBoolean()` on both operands. A `FuzzyValue` is not a boolean. The fix was straightforward — check for `FuzzyValue` before `toBoolean()` — but it also broke short-circuit evaluation. `x == null || x.toString() != null` relies on `||` not evaluating the right side when the left is true. The eager evaluation I added for fuzzy (you need both operands to compute `max`) was eating the boolean short-circuit.

The fix: check the left operand's type first. If it's a `FuzzyValue`, evaluate both sides eagerly (correct for fuzzy). If it's anything else, preserve short-circuit (correct for boolean). The type drives the semantics, not the operator.

## What this opens up

Fuzzy membership is the first imperfect reasoning formalism in MVEL3. The `org.mvel3.imperfect` package is deliberately named for the umbrella — probability, certainty factors, and belief functions follow in #611, each with its own type and algebra, all dispatched through the same operator mechanism.

The more interesting direction is serialization. An LLM reading "the water is hot" gets a binary signal. An LLM reading "the water is hot (0.72)" gets a calibrated degree it can reason about numerically. FuzzyValue carries that degree everywhere — the question is making sure it survives serialization into prose, JSON, and prompt contexts without collapsing back to a label.
