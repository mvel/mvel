## D1: Framework — Jøsang multinomial opinion

**Choice:** EpistemicState is a Jøsang multinomial opinion over the frame
{ESTABLISHED, AMBIGUOUS, UNKNOWABLE} with `notKnown` as the uncertainty parameter `u`.

**Alternatives:**
- Belnap's FOUR — discrete labels, no continuous degrees, no combination rule
- DS singletons on 4-element frame — treats categories as competing hypotheses,
  semantically wrong (multiplication of "unknowable" makes no sense)
- Dogmatic 4-class opinion (all components as belief masses, no uncertainty) —
  loses the natural vacuous identity and CBF associativity

**Rationale:** Unifies two overlapping disciplines:
- Expert systems (behavioral): known→use, notKnown→seek, unknowable→accept, ambiguous→resolve
- Subjective logic (mathematical): belief masses + uncertainty with algebraic combination

`notKnown` simultaneously IS uncertainty (mathematical) and goal-seeking signal (behavioral).
Same phenomenon, two angles.

**Trade-offs:** Requires CBF Case II (weighted average) for dogmatic opinions where
both sources have notKnown=0. Slightly more complex than simple averaging.

**Sources:** Jøsang (2016) Subjective Logic §12 (multinomial CBF), exploration D0.
**Exploration:** deep-analysis
**Status:** captured

## D2: Operators — named only, no convention and/or/not

**Choice:** EpistemicState supports `combine` and `discount` via `@InfixOperator`.
No `and`/`or`/`not` through the convention table. The `toCrisp()` sentinel check
produces a compile diagnostic for `&&`/`||` on EpistemicState.

**Alternatives:**
- Convention and/or/not (component-wise min/max) — epistemic classification
  combination is evidence aggregation, not conjunction/disjunction
- No operators at all — loses the ability to combine assessments in expressions

**Rationale:** Same pattern as Belief and LogOdds: combination is evidence aggregation,
not logical conjunction. `combine` aggregates independent assessments of the same
property's epistemic status. `discount` weights by source reliability.

**Trade-offs:** Users must use `combine` explicitly rather than `&&`.
**Sources:** #611 spec §D2 (LogOdds pattern), #660 spec §D2.
**Exploration:** quick
**Status:** captured

## D3: notKnown as Drools integration point for goal seeking

**Choice:** `notKnown` (the uncertainty parameter) serves as the integration point
for Drools goal-directed reasoning. High `notKnown` on a property signals that the
system should actively seek information to resolve the knowledge gap.

**Alternatives:**
- Goal seeking as a separate mechanism outside EpistemicState — separates concerns
  but loses the natural connection between uncertainty and goal generation
- All four components drive behavior equally — doesn't distinguish the special
  role of uncertainty as "absent but acquirable"

**Rationale:** `notKnown` uniquely represents "information absent but acquirable" —
the ONLY state where seeking makes sense. `known` has the answer, `unknowable` can't
get it, `ambiguous` has too much (contradictory) evidence. Only `notKnown` means
"go find it." This maps directly to Drools goal-directed reasoning:

```drl
rule "Seek unknown diagnosis"
when
    $d : Diagnosis(name#ep.notKnown > 0.5)
then
    insert(new Goal("find_diagnosis", $d));
end
```

**Trade-offs:** Ties EpistemicState semantics to a Drools-specific behavior pattern.
The type itself remains formalism-agnostic; the integration is in how Drools rules
USE the notKnown component.
**Sources:** Expert systems goal-seeking literature, exploration D0.
**Exploration:** deep-analysis
**Status:** captured

## D4: Combination rule — Cumulative Belief Fusion (CBF)

**Choice:** Jøsang CBF for non-dogmatic opinions. Weighted average fallback for
dogmatic (notKnown=0) opinions.

**Alternatives:**
- Normalized element-wise product (DS singletons) — semantically wrong (D1)
- Simple averaging — loses associativity and vacuous identity
- Min/max envelope — too conservative, discards evidence

**Rationale:** CBF is commutative, associative, has vacuous identity, and preserves
the sum-to-1 constraint. Each source contributes proportional to the other's
uncertainty. notKnown monotonically decreases as evidence accumulates.

**Trade-offs:** Dogmatic case (both notKnown=0) requires separate handling (weighted average).
**Sources:** Jøsang (2016) §12.3.
**Exploration:** quick (follows from D1)
**Status:** captured

## D5: Discount — linear shift toward vacuous

**Choice:** `discount(es, reliability)` shifts toward vacuous (0,0,1,0) by reducing
belief masses proportionally: `component = reliability · es.component`, with
`notKnown = 1 - reliability · (known + ambiguous + unknowable)`.

**Alternatives:**
- Shift toward uniform (0.25, 0.25, 0.25, 0.25) — uniform is not the natural
  "no information" state; 25% unknowable as a default is a strong claim
- No discount — loses source reliability weighting

**Rationale:** At reliability=0, everything becomes notKnown=1.0 (vacuous). At
reliability=1.0, the original is preserved. Consistent with Belief.discount() and
SubjectiveOpinion.discount() patterns.

**Trade-offs:** None significant.
**Sources:** Jøsang (2016) §12.5, Belief.discount() pattern.
**Exploration:** quick (follows from D1)
**Status:** captured

## D6: Vacuous state — (0, 0, 1.0, 0)

**Choice:** Vacuous (no information) state is `(0, 0, 1.0, 0)` — entirely notKnown.
Identity element for CBF combination.

**Alternatives:**
- Uniform (0.25, 0.25, 0.25, 0.25) — claims 25% unknowable without evidence
- Zero vector — violates sum-to-1 constraint

**Rationale:** "Entirely not known" is the natural state before any evidence arrives.
In the goal-seeking interpretation, vacuous = "seek everything." Combining vacuous
with any opinion X preserves X exactly (identity property verified).

**Trade-offs:** None.
**Sources:** Jøsang (2016) §12.1.
**Exploration:** quick
**Status:** captured

## D7: toCrisp — returns known

**Choice:** `toCrisp()` returns `known` — the degree to which the value is established.

**Alternatives:**
- Expected probability with base rate: `known + baseRate_known · notKnown` —
  EpistemicState has no base rate parameter (unlike SubjectiveOpinion)
- Max component — not meaningful for epistemic classification

**Rationale:** Consistent with Belief.toCrisp() returning `belief`. The "most
positive" component in the classification. Enables numeric comparison fallback:
`es > 0.5` → `es.toCrisp() > 0.5` (is it more than 50% known?).

**Trade-offs:** Ignores notKnown, ambiguous, unknowable in the marginalization.
**Sources:** Belief.toCrisp() pattern, #611 D12 marginalization contract.
**Exploration:** quick
**Status:** captured

## D8: Conversion graph — absent by design

**Choice:** No conversions to/from other imperfect types. EpistemicState classifies
knowledge quality (how well we know), not truth value (how true/probable). Different
conceptual axis.

**Alternatives:**
- Belief → EpistemicState mapping (b→known, u→notKnown) — loses disbelief;
  Belief is about truth/falsity, EpistemicState is about knowledge status
- IntuitionisticFuzzy → EpistemicState — same axis mismatch

**Rationale:** Clean absence is better than lossy mappings that create false
equivalences. Same reasoning as LogOdds↔Belief "absent by design" in #660.

**Trade-offs:** Users must construct EpistemicState directly, not convert from
existing types.
**Sources:** #660 conversion graph (D7), absent-by-design precedent.
**Exploration:** quick
**Status:** captured

## D9: Shadow integration — @ShadowDimension("ep")

**Choice:** `@ShadowDimension("ep")` on EpistemicState. Domain classes use
`@Imperfect(dimensions = {EpistemicState.class})`.

**Alternatives:**
- Longer tag like "epistemic" — inconsistent with existing short tags ("cf", "prob", "bm")
- Built-in flag on @Imperfect (like `certainty()`) — EpistemicState is not common
  enough to warrant a dedicated flag

**Rationale:** Follows BeliefMass pattern: custom `@ShadowDimension` tag, registered
via `@Imperfect(dimensions = {...})`. Short tag matches convention.

**Trade-offs:** None.
**Sources:** ShadowDimension.java, ShadowSchemaTest.java (BeliefMass pattern).
**Exploration:** quick
**Status:** captured

## D10: Construction API — convenience factories

**Choice:** Full constructor plus convenience factories for common single-dominant states:

```java
EpistemicState.of(known, ambiguous, notKnown, unknowable)  // full
EpistemicState.known(0.8)      // → (0.8, 0.0, 0.2, 0.0) — remainder to notKnown
EpistemicState.ambiguous(0.5)  // → (0.0, 0.5, 0.5, 0.0) — remainder to notKnown
EpistemicState.unknowable(1.0) // → (0.0, 0.0, 0.0, 1.0) — remainder to notKnown
EpistemicState.vacuous()       // → (0.0, 0.0, 1.0, 0.0) — entirely notKnown
```

No `#epistemic` hash-tag syntax — needs 4 values, doesn't fit single-value `#tag` pattern.

**Alternatives:**
- Full constructor only — verbose for common "mostly known" or "entirely unknowable" cases
- Hash-tag syntax with single value — which component does it set? Ambiguous.

**Rationale:** Convenience factories distribute remainder to `notKnown` (the uncertainty
reservoir). Most real-world usage sets one dominant component; the factories express
this clearly.

**Trade-offs:** 4 factory methods to maintain.
**Sources:** Belief.of(), Belief.vacuous() pattern.
**Exploration:** quick
**Status:** captured

## D11: 2..N candidates — orthogonal, separate follow-up

**Choice:** The concept of "2..N candidate values with probabilities" is orthogonal
to epistemic classification and is NOT part of EpistemicState. File a separate
follow-up issue.

**Alternatives:**
- Generic `EpistemicState<T>` carrying a `Map<T, Double>` of candidates — conflates
  knowledge status (metadata) with knowledge content (data), makes the type variable-sized

**Rationale:** EpistemicState describes HOW WELL we know (metadata). Candidate values
describe WHAT we know (content). These are orthogonal. Candidates are served by
existing types (MassFunction, Probability) or a separate shadow dimension.

**Trade-offs:** Users who want both epistemic classification AND candidate tracking
need two shadow dimensions.
**Sources:** MassFunction<T> pattern (#655).
**Exploration:** quick
**Status:** captured
