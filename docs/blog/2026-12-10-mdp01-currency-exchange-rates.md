---
layout: post
title: "Currency Is Not a Unit"
date: 2026-12-10
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, units, currency, type-system, design]
---

# Currency Is Not a Unit

I went into #608 thinking currency was just another dimension — like length or time, but with dynamic conversion factors. That assumption lasted about two hours.

The unit framework we built for #577 has a clean contract: `siFactor()` returns a constant, `Quantity.add()` normalises both operands to SI, and same-dimension arithmetic is always correct. This works because physical unit conversion is an identity transform. 1 foot IS 0.3048 metres. The quantities are literally the same thing expressed differently.

Currency breaks every part of that contract. 1 EUR is not 1.08 USD — it's the *price* of EUR in USD at a specific moment. There's no SI base currency. The rate is time-varying, context-dependent, and not even unique (bid/ask spread). Treating exchange rates as `siFactor()` values would make `UnitType` stateful and `Quantity.add()` silently wrong.

## What the research said

I searched for how established financial libraries handle this. JSR-354 (javax.money), Martin Fowler's Money Pattern, Kent Beck's TDD Money — all three treat cross-currency addition as an error. JSR-354 throws `MonetaryException`. Fowler asserts same-currency. Beck builds an expression tree that defers evaluation until a rate provider is available. Not one of them does implicit conversion.

The initial design had a `using` keyword for naming the exchange rate provider per-expression. First-principles analysis killed it. An exchange rate is a property of the evaluation context, not of individual expressions. Having two exchange rate providers in the same scope is like having two clocks on the wall showing different times. The answer is "pick one."

## The design that survived

Currency IS a Dimension — that's non-negotiable, because `100usd / 5hr` producing a typed CurrencyPerTime quantity is exactly the kind of thing MVEL3's type system should enable. But currency conversion is NOT unit conversion. The transpiler knows the difference and generates different code for each.

![Physical units vs currency — two conversion paths](images/608-conversion-vs-exchange.svg)

The `#` operator handles both. `50ft#m` generates constant-factor multiplication. `50eur#usd` generates `CurrencyOps.convert(eur("50"), USD.INSTANCE, fx)` using the exchange rate provider discovered from context variables. Same syntax, different mechanism under the hood.

Cross-currency `+` is a compile error. You convert explicitly: `100usd + 50eur#usd`. Same-currency addition just works — no provider needed. The runtime validation hooks on `UnitType` (`validateAdd`, `validateConvert`) catch any misuse that slips past the transpiler for direct Java API callers.

## Rate modifiers — the unexpected win

The most satisfying part was rate modifiers. `50usd#ph` reads as "50 USD per hour" and produces a `Quantity` with CurrencyPerTime dimension. The `#ph` modifier is just an imported static method that divides by one hour — works with any dimension, not just currency. `50kg#ph` is mass per hour. `9.81m#ps#ps` is metres per second squared. It's general-purpose infrastructure that makes currency rates the natural use case.

For a rules language, `50usd#ph` is significantly more readable than what you'd write in Python, R, or Wolfram. The combination of bare suffixes for quantities, `#` as a universal qualifier, and rate modifiers creates notation that reads almost like natural language while being fully type-checked at compile time.

## Unit preservation through algebra

One subtlety: when you write `rate * 160hr` where `rate` is a CurrencyPerTime quantity, the dimension algebra collapses CurrencyPerTime × Time back to Currency. The result needs to retain the original currency (USD), not lose it to `unit = null`. The fix checks whether either operand's unit is a component of the result dimension — if the result maps back to a base dimension that one operand contributed, it inherits that unit. This means `ph(usd("75")).multiplyBy(hours("8"))` produces a Quantity with the USD unit preserved.

## What's left

Three follow-up issues filed: #615 (OverloadRewriter return type resolution for CurrencyOps.convert), #616 (hash-tag disambiguation precedence enforcement), and #617 (compile-time cross-currency `+` error detection in the OverloadRewriter). The runtime guards cover all these cases — they're about moving the error from runtime to compile time.
