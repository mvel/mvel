---
layout: post
title: "The Wrong Problem, the Right Answer"
date: 2026-12-13
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [imperfect-reasoning, operator-overloading, design, architecture]
series: issue-611-imperfect-reasoning
---

# The Wrong Problem, the Right Answer

I started this session thinking I was designing an imperfect reasoning framework for MVEL3 — probability, certainty factors, belief functions alongside the fuzzy logic we already have. The question was: how should these value types interact with operators? Should there be an `ImperfectAlgebra` interface? An `@ImperfectReasoning` annotation? A marker interface?

We explored six architectural approaches, ran a multi-agent debate with three advocates arguing for different designs, and the answer turned out to be: none of the above. The question was wrong.

## The OverloadRewriter Was Already an Operator Overloading Engine

Look at what the OverloadRewriter does today. Five hard-coded handlers — BigDecimal, Quantity, Point, UncertainQuantity, FuzzyValue — each doing the same thing: check the type, check the operator, generate a method call. The pattern is identical. The only differences are type names and method names.

Building an imperfect-reasoning-specific framework on top of this would have been the sixth hard-coded block. The right fix is making the OverloadRewriter itself convention-based: if a type has `static T and(T, T)`, then `&&` works. If it has `T add(T)`, then `+` works. The types that already exist — Quantity, FuzzyValue, BigDecimal — already have these methods. The convention just discovers what's already there.

![Before and after: 5 hard-coded handlers become 1 special case + convention resolver](images/611-convention-resolver.svg)

This is Kotlin's approach to operator overloading, minus the `operator` keyword that MVEL3 can't add. We went with Java-style method names (`add`, `subtract`, `multiply`) instead of Kotlin's (`plus`, `minus`, `times`) because every existing MVEL3 type already uses Java naming. Kotlin picked `times` for readability but then needs bridge extensions to call BigDecimal's `multiply`. We skip that tension entirely.

## The Shadow Companion

The imperfect value types — `Probability`, `CertaintyFactor` — are records with static combination methods, following FuzzyValue's existing pattern. But records floating free as expression results don't answer the harder question: where does the degree live?

When a Drools rule concludes `diagnosis.name = "flu"` with certainty 0.7, that 0.7 needs to be associated with the `name` property. Not as a separate `CertaintyFactor confidence` field on the domain object — as metadata *on the value itself*. The POJO keeps its crisp `String name = "flu"`. A generated shadow companion holds the degree per property.

```java
@Imperfect(certainty = true)
class Diagnosis {
    String name;        // crisp: "flu"
    // shadow holds: name_cf = CertaintyFactor(0.7)
}
```

This solves a problem Java still can't: `null` means "never set" and "explicitly empty" and "unknown" and "unknowable" — with no way to tell which. The shadow can distinguish all four, per property. Each property can be mapped to marginalised outputs from a Bayesian junction tree — the shadow holds the full distribution, the POJO holds the MAP.

## Drools Becomes Formalism-Agnostic

The architectural consequence I didn't see coming: Drools doesn't need to know about imperfect reasoning at all. Classic expert systems (MYCIN) bake certainty factor propagation into the inference engine. The engine tracks CFs per fact, combines on conflict, propagates through the rete network.

With imperfect values as MVEL3 types, Drools's decision points — should a join propagate? should a rule fire? — are just expression evaluation slots. The expression can return a `CertaintyFactor` or `Probability` or `FuzzyValue` instead of `boolean`. The threshold is itself an MVEL expression. The engine evaluates the expression and acts on the result. It doesn't need to understand the formalism.

Swap fuzzy for probabilistic by changing expressions, not the engine. That's a clean separation.

![Three-layer architecture: MVEL3 value types, shadow companion, formalism-agnostic Drools](images/611-three-layers.svg)

## `±` Is Needed — but Not Where I Expected

I'd been exploring `±` as a prefix for imperfect logical operators — `±&&` for uncertain AND. After tracing through every operator, it became clear that for logical operators (`&&`, `||`, `!`), the operand type always disambiguates. `Probability && Probability` can only mean `and()` because Probability isn't boolean. No prefix needed. Same for arithmetic — `+` on two Quantities can only mean `add()`.

But comparison operators are different. `diagnosis1.name == diagnosis2.name` has the same operand types (String) whether you're comparing crisp values or imperfect degrees. Both interpretations are valid:

- `==` → boolean: are the strings the same?
- `±==` → degree: how certain are we they match, factoring in both operands' uncertainty?

The `±` prefix changes the return type, not the input types. It's needed precisely where the shadow creates ambiguity with the crisp value — comparisons on shadowed properties. That's the principled rule.

## What Ships and What Waits

Layer 1 (#611) delivers the convention-based OverloadRewriter, `Probability` and `CertaintyFactor` as the first two imperfect value types, and `#` syntax for type construction (`0.8#probability`, `0.7#certainty`). The spec is written and reviewed.

Layer 2 — the shadow companion, `@Imperfect` annotation, `±` comparisons, and the multi-valued types (BeliefMass, EpistemicState) — gets its own epic. The shadow attachment mechanism alone is non-trivial: Java banned `_` as a field name in Java 9, generated shadow fields need a naming convention that doesn't collide, and the whole thing needs to work via APT for compiled mode and bytecode enhancement for interpreted mode.

The value types are designed knowing the shadow is coming. Each type has a `toCrisp()` marginalization method. When the shadow's distribution changes — a junction tree recalculates — the POJO's crisp value syncs to the new MAP. The contract is in place; the infrastructure follows.
