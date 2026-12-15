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
