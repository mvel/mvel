---
layout: post
title: "Convention Kills the Handler"
date: 2026-12-13
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [imperfect-reasoning, operator-overloading, convention-over-configuration, refactoring]
series: issue-611-imperfect-reasoning
---

# Convention Kills the Handler

Continues from [The Wrong Problem, the Right Answer](2026-12-13-mdp01-wrong-problem-right-answer.md), which covered the design. This entry covers shipping it.

## 220 Lines Deleted, Zero Regressions

The OverloadRewriter had five registration blocks — `quantityOverload()`, `pointOverload()`, `uncertainQuantityOverload()`, `fuzzyValueOverload()`, and `bigDecimalOverload()`. Each one the same shape: check the operator, construct a `MethodCallExpr`, return it. The convention resolver replaces four of them with a single method that discovers operator-eligible methods from type signatures at transpile time.

The convention table maps operators to candidate method names:

```java
Map.entry(PLUS,     List.of("add", "shift")),
Map.entry(MINUS,    List.of("subtract", "unshift", "distance")),
Map.entry(MULTIPLY, List.of("multiply", "multiplyBy")),
Map.entry(AND,      List.of("and")),
```

For each candidate, the resolver checks the left type's declared methods — first for a static two-arg match (`Type.and(Type, Type)`), then for an instance one-arg match (`left.add(right)`). First match wins. The types already had these methods; the resolver just finds them.

Net diff: 160 lines added, 222 removed. The convention resolver is shorter than any two of the handlers it replaced.

![Convention-based operator dispatch flow](images/611-convention-dispatch-flow.svg)

## The `java.lang.*` Guard

The first test run after wiring the convention fallback into `overload()` surfaced a problem I hadn't anticipated. `String` implements `Comparable<String>`. So `name == "John"` — previously handled by `Objects.equals()` upstream — was matching `String.compareTo("John") == 0` via the convention resolver.

Same for `Integer`, `Long`, and all boxed primitives. Anything in `java.lang` that implements `Comparable` or happens to have a method named `add` would get caught.

The fix is a type guard at the top of `conventionResolve()`: if the left type starts with `java.lang.`, return null immediately. No MVEL custom type lives in that package. BigDecimal and BigInteger live in `java.math` and are caught by the map lookup before the convention resolver runs.

## Cross-Currency: Compile-Time to Runtime

The old `quantityOverload()` had a currency-specific check: if both operands are `Quantity<Currency>` with different currency aliases, throw a transpilation-time error with guidance like "Cannot add USD and EUR. Use # for explicit conversion."

The convention resolver doesn't reproduce this. It sees `Quantity.add(Quantity)` and generates the call. The runtime `Quantity.add()` still catches the mismatch — it throws `CurrencyMismatchException` with the same guidance text. The user gets the error; they just get it at runtime instead of compile time.

I accepted this in the spec as an explicit trade-off. The compile-time check required AST-level currency type analysis that only worked for literal currency expressions. Variable-to-variable currency mismatches were always runtime errors anyway. Uniform runtime checking is simpler and covers every case.

## Generics and `matchesType`

The second surprise: `Quantity.add(Quantity<D>)` has a type parameter `D` in its method signature. When the resolver checked whether the method parameter matched the right operand `Quantity<Temperature>`, it was comparing `Quantity<D>` against `Quantity<Temperature>` — no match. The raw name `Quantity` matches, but the resolver was checking the full generic signature.

The fix: strip generics from the parameter type and compare raw names. If `Quantity<D>` is the parameter and `Quantity<Temperature>` is the operand, compare `Quantity` to `Quantity`. JavaParser's type solver reports the declared signature, not the resolved one, so the convention resolver has to handle the erasure.

## The Interpreter Mirror

The transpiler rewrites AST nodes at compile time. The interpreter evaluates at runtime. Both needed the same convention dispatch, in different forms.

The transpiler version uses JavaParser's `ResolvedReferenceType.getAllMethods()` and generates `MethodCallExpr` nodes. The interpreter version uses `java.lang.reflect.Method` lookups cached in `MethodHandle`s via `ConcurrentHashMap`.

The cache key matters. A two-way key `(leftClass, methodName)` would cache the first overload seen — `Quantity.add(Quantity)` — and then fail with `ClassCastException` when `Quantity.add(UncertainQuantity)` is needed. The three-way key `(leftClass, methodName, rightClass)` resolves the correct overload per call site.

A sentinel `MethodHandle` distinguishes "looked up and not found" from "not yet looked up" — without it, `computeIfAbsent` would re-probe reflectively on every miss.

## Two New Types

`Probability` and `CertaintyFactor` are records following `FuzzyValue`'s pattern. Each has static `and`/`or`/`not` methods, a `toCrisp()` marginalization method, and `Comparable` implementation. The `#` syntax — `0.8#probability`, `0.7#certainty` — works without any changes to `MVELToJavaRewriter` because the existing hash tag dispatch already resolves static imports.

`CertaintyFactor` also gets a `combine` method for MYCIN-style evidence aggregation, registered through the `@InfixOperator` SPI as `cf1 combine cf2`. The three-branch formula (both positive, both negative, mixed sign) is the textbook MYCIN combination rule, with an explicit `IllegalArgumentException` when opposite-sign CFs both have absolute value 1.0 — the denominator hits zero.

The existing `FuzzyValue` gained `toCrisp()` and `Point` and `UncertainQuantity` gained `Comparable` implementations. `Quantity` got cross-type methods for `UncertainQuantity` interop — `q + uq` promotes the `Quantity` to `UncertainQuantity.exact(q)` and delegates. The bidirectional dependency within `org.mvel3.units` is intentional: these types are complementary representations of the same physical concept.

## 3322 Tests, Both Modes

The `ImperfectReasoningTest` runs every Probability and CertaintyFactor operation — `&&`, `||`, `!`, `*`, comparisons — through both compiled and interpreted modes via the `DualModeTest` harness. The convention resolver produces identical generated code to the old hard-coded handlers. The interpreter's `MethodHandle` cache produces identical runtime results.

The convention-based `!` in the transpiler works through `ResolvedMethodDeclaration`: if the operand type has `static T not(T)`, rewrite to `Type.not(operand)`. The old code checked for `org.mvel3.imperfect.FuzzyValue` by name. The new code works for any type with a convention `not`.

The full suite — 3322 tests — passes with zero regressions.

## What This Opens

Any Java record or class that follows the naming convention gets operator support in MVEL3 for free. No annotation, no registration, no marker interface. Write `static MyType and(MyType a, MyType b)` and `&&` works. Write `MyType add(MyType other)` and `+` works.

Layer 2 — the shadow companion, `@Imperfect` annotation, `±` comparisons — has its design foundations in place. Every imperfect type already defines `toCrisp()`. When the shadow syncs a POJO's crisp value from a changed distribution, that contract is what it calls.
