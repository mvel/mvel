---
layout: post
title: "Beyond Fuzzy: The Algebra Type System"
date: 2026-12-14
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [imperfect-reasoning, type-system, algebra, possibility, belief, log-odds]
series: issue-648-fuzzy-epic
---

# Beyond Fuzzy: The Algebra Type System

The fuzzy foundation gave MVEL3 membership degrees, and the earlier session today gave it defuzzification and weighted operators. But fuzzy is one formalism among many. A medical diagnosis system needs Bayesian evidence combination. A trust system needs to distinguish "unlikely" from "unknown." A multi-criteria decision system needs to track both membership and non-membership independently. Raw doubles serve none of these — they collapse the semantics into a number that can't be combined correctly.

This session adds seven new types to `org.mvel3.imperfect`, completing Layer 1 of the imperfect reasoning type system. Each is a Java record that plugs into the existing convention-based operator overloading — the OverloadRewriter discovers `and`/`or`/`not` methods by signature and wires up `&&`/`||`/`!` automatically.

<img src="images/2026-12-14-mdp02-imperfect-type-system.svg" alt="MVEL3 imperfect reasoning type system showing all types, their algebras, and the conversion graph" />

## The Types That Earned Their Place

Not every formalism deserves a type. The design criterion: genuinely different algebra, real practical use, can't be represented by existing types. Five of the seven survived first-principles analysis without question. Two required deeper work.

**LogOdds** was the first interesting design decision. The issue originally had `and` = sum, `or` = sum-of-complements. I ran the numbers: for P(A)=0.8 and P(B)=0.7, summing log-odds gives σ(2.24) = 0.90, but actual P(A∧B) = 0.56. Evidence combination and conjunction are fundamentally different operations — `&&` on LogOdds would silently do the wrong thing. So LogOdds gets `combine` as a named infix operator (like CertaintyFactor) and no `&&`/`||` at all. The convention resolver generates a diagnostic error if you try.

**Possibility** was more contentious. The original proposal — `Possibility(double value)` — had identical algebra to FuzzyValue: same `and`=min, `or`=max, `not`=1-x. A type with no operational differences is just a rename. But possibility theory's real value is the necessity dual: N(A) = 1 - Π(¬A). A single scalar can't compute that — you need the complement's possibility value, which requires a full distribution. So we replaced the hollow scalar with two types: `PossibilityDistribution<T>` as the provider (a normalised map from propositions to degrees) and `PossibilityMeasure(possibility, necessity)` as the value type. The measure has genuinely different algebra — `not` swaps and complements the pair, and the gap between possibility and necessity IS the uncertainty.

**Belief** and **SubjectiveOpinion** are structurally coupled. A `Belief(b, d, u)` triple where b+d+u=1 is Jøsang's binary opinion without a base rate — it distinguishes "unlikely" from "unknown" through the uncertainty component, which single-scalar types can't express. SubjectiveOpinion wraps Belief and adds a base rate, making probability projection self-contained: `toCrisp()` = b + a·u. The combine operation delegates to Dempster's rule on the belief components and uses uncertainty-weighted averaging for the base rate — a detail the code review caught when the initial implementation used a simple average.

**IntuitionisticFuzzy** tracks both membership and non-membership independently, with hesitancy = 1 - μ - ν as the implicit third dimension. Its `not` swaps the two components — semantically different from every other type's complement.

**IntervalProbability** bounds a probability without pinning it. Wilson confidence intervals produce these naturally. The `or` formula needed particular care — the design review specified same-corner products (lower·lower, upper·upper) rather than cross-corner, and the code review caught the implementation using the wrong formula. De Morgan's law holds as the correctness test.

## Conversion Discipline

The conversion graph has an intentional asymmetry. Lossless conversions (Probability ↔ LogOdds, Belief → SubjectiveOpinion) are instance methods on the source: `probability.toLogOdds()`. Lossy conversions are named static factories on the target: `Belief.dogmatic(probability)`, `PossibilityMeasure.fromFuzzy(fuzzyValue)`. The name encodes the assumption. A developer reading `dogmatic` knows this is a specific interpretation — zero uncertainty, full commitment — not a neutral conversion. The API shape itself prevents confusing lossy with lossless.

## What's Next

Layer 1 is a data carrier — it holds and combines imperfect reasoning results. Layer 2, when it comes, adds inference: `BeliefMass` for full Dempster-Shafer over power sets, `EpistemicState` for multi-valued epistemic classification, and the shadow companion architecture for property-level imperfect metadata on domain objects. The types from this session will be the output types of that inference layer — values that flow back into MVEL expressions with correct algebra already wired up.
