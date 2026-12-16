---
layout: post
title: "Filling an Error Slot: How | Between Enums Became EnumSet"
date: 2026-12-16
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, transpiler, enum, dempster-shafer, type-system]
series: 667-enum-to-enumset-rewriter
---

# Filling an Error Slot: How | Between Enums Became EnumSet

MassFunction was already useful — Dempster's rule of combination via `+`, discounting via `~discount`, belief queries via `#belief`. But constructing one inside an MVEL expression required the full Java ceremony:

```java
MassFunction.evidence(Map.of(
    EnumSet.of(Disease.FLU), 0.6,
    EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3))
```

The question that started this was simple: can we get to `evidence([FLU: 0.6, COLD|ALLERGY: 0.3])`?

The answer turned out to be three orthogonal capabilities that compose.

## The First-Principles Discovery

The key insight came from checking what Java actually does with `Disease.FLU | Disease.COLD`. The answer: nothing. It's a compile error. The `|` operator is defined only for integral types, and enum constants don't auto-unbox to integers. Java uses `int` constants for bit flags and `EnumSet` for sets of enum values — `|` between enums sits in an error slot with no defined meaning.

MVEL can fill that slot. When both operands of `|` are enum constants of the same type, the result is `EnumSet.of(A, B)`. No target type needed, no position awareness — it's purely operand-type-driven and works everywhere. `mf.belief(FLU|COLD)` reads naturally as "the belief in flu or cold" and resolves to the `belief(EnumSet<T>)` overload.

## Three Capabilities That Compose

![Rewrite pipeline showing how the three capabilities transform MVEL input to generated Java](images/enum-to-enumset-pipeline.svg)

**Capability 1** handles `COLD|ALLERGY` → `EnumSet.of(COLD, ALLERGY)`. It fires before bottom-up processing in the transpiler — walking the full `|` chain to collect all leaf enum constants and produce a single `EnumSet.of()` call. The interpreter handles it at eval time with type checks on both operands.

**Capability 3** (target-type-aware map literals) is the composition layer. When a map literal is an argument to a method expecting `Map<EnumSet<T>, V>`, sibling inference detects that some keys are already `EnumSet.of(...)` (from the `|` rewrite) and wraps the remaining bare enum keys to match.

**Capability 2** is the actual wrapping — `FLU` → `EnumSet.of(FLU)`. It's narrow by design, triggered only through the type context that Capability 3 provides.

Each capability is independently testable. `var symptoms = FLU|COLD` works without map context. `evidence([FLU: 0.8])` works without any `|` to trigger sibling inference (the method parameter type provides the context instead). Together, they produce the full syntax.

## The Type Solver Wrinkle

We hit a JavaParser type solver bug: `Map.of()` with multiple `EnumSet<Disease>` keys throws `IllegalStateException: Equivalent types` during type parameter inference. The generated Java is correct — javac compiles it fine — but the type solver chokes when further analysis needs the return type.

This means inline construction works for standalone expressions and queries (`evidence([FLU: 0.6])#belief(FLU)` is fine), but chaining inline construction with operator dispatch (`evidence([...]) + evidence([...])`) requires intermediate variables with explicit types. The practical pattern — construct into typed variables, then operate on them — works without issue. The limitation is specifically inline chaining in a single expression.

The fix catches the specific "Equivalent types" `IllegalStateException` and lets the expression pass through unrewritten. It's not a great solution — we're working around a type solver limitation in a third-party library. But the alternative was generating different code patterns (`Map.ofEntries`, explicit casts) to avoid the inference path, and that felt like the wrong trade-off for a bug that only surfaces in an edge case.

## What This Opens Up

Any type that takes `Map<EnumSet<T>, V>` benefits from this — not just MassFunction. The enum-to-EnumSet lowering is general infrastructure.

The `|` → EnumSet semantic is interesting beyond map keys too. Any method accepting `EnumSet<T>` can now receive `A|B|C` directly. For Dempster-Shafer, `mf.belief(FLU|COLD)` is the compound hypothesis query that was previously only accessible through the instance method with explicit `EnumSet.of()` construction.
