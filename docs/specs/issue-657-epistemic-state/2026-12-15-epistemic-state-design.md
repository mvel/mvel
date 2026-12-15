# Multi-Valued Epistemic Types — EpistemicState

**Issue:** mvel/mvel#657
**Parent:** mvel/mvel#611 (imperfect reasoning operators)
**Epic:** mvel/mvel#648 (fuzzy and imperfect reasoning)
**Depends on:** #660 (imperfect algebra types — convention resolver, operator registry)
**Branch:** issue-657-epistemic-state
**Date:** 2026-12-15
**Decisions:** `decisions.md` (D1–D11)

## Overview

EpistemicState classifies the **knowledge status** of a property on a domain object.
Unlike the other imperfect types (which classify degrees of truth, belief, or
possibility), EpistemicState classifies **how well we know** — and drives system
behavior based on that classification.

It is a Jøsang multinomial opinion over the frame {ESTABLISHED, AMBIGUOUS, UNKNOWABLE}
with `notKnown` as the uncertainty parameter. This unifies two overlapping disciplines:

- **Expert systems (behavioral):** known→use, notKnown→seek, unknowable→accept, ambiguous→resolve
- **Subjective logic (mathematical):** belief masses + uncertainty with algebraic combination (CBF)

`notKnown` simultaneously IS uncertainty (the mathematical reservoir consumed by
evidence) and the goal-seeking signal (the behavioral trigger for Drools to seek
information). `known` is the marginalized result — what you get when uncertainty is
consumed by evidence.

## Type Design

### EpistemicState Record

```java
package org.mvel3.imperfect;

import org.mvel3.shadow.ShadowDimension;

@ShadowDimension("ep")
public record EpistemicState(double known, double ambiguous,
                              double notKnown, double unknowable)
        implements Comparable<EpistemicState> {

    public EpistemicState {
        if (!(known >= 0.0 && known <= 1.0)) {
            throw new IllegalArgumentException(
                "Known must be in [0.0, 1.0], got: " + known);
        }
        if (!(ambiguous >= 0.0 && ambiguous <= 1.0)) {
            throw new IllegalArgumentException(
                "Ambiguous must be in [0.0, 1.0], got: " + ambiguous);
        }
        if (!(notKnown >= 0.0 && notKnown <= 1.0)) {
            throw new IllegalArgumentException(
                "NotKnown must be in [0.0, 1.0], got: " + notKnown);
        }
        if (!(unknowable >= 0.0 && unknowable <= 1.0)) {
            throw new IllegalArgumentException(
                "Unknowable must be in [0.0, 1.0], got: " + unknowable);
        }
        if (Math.abs(known + ambiguous + notKnown + unknowable - 1.0) > 1e-10) {
            throw new IllegalArgumentException(
                "Components must sum to 1.0, got: " +
                (known + ambiguous + notKnown + unknowable));
        }
    }

    // --- Full factory ---

    public static EpistemicState of(double known, double ambiguous,
                                     double notKnown, double unknowable) {
        return new EpistemicState(known, ambiguous, notKnown, unknowable);
    }

    // --- Convenience factories (remainder to notKnown) ---

    public static EpistemicState known(double degree) {
        return new EpistemicState(degree, 0.0, 1.0 - degree, 0.0);
    }

    public static EpistemicState ambiguous(double degree) {
        return new EpistemicState(0.0, degree, 1.0 - degree, 0.0);
    }

    public static EpistemicState unknowable(double degree) {
        return new EpistemicState(0.0, 0.0, 1.0 - degree, degree);
    }

    public static EpistemicState vacuous() {
        return new EpistemicState(0.0, 0.0, 1.0, 0.0);
    }

    // --- Combination: Cumulative Belief Fusion (D4) ---

    public static EpistemicState combine(EpistemicState a, EpistemicState b) {
        double uA = a.notKnown;
        double uB = b.notKnown;

        // Case II: both dogmatic (notKnown = 0) — weighted average
        if (uA < 1e-10 && uB < 1e-10) {
            return new EpistemicState(
                (a.known + b.known) / 2.0,
                (a.ambiguous + b.ambiguous) / 2.0,
                0.0,
                (a.unknowable + b.unknowable) / 2.0);
        }

        // Case I: at least one non-dogmatic — CBF
        double d = uA + uB - uA * uB;
        return new EpistemicState(
            (a.known * uB + b.known * uA) / d,
            (a.ambiguous * uB + b.ambiguous * uA) / d,
            (uA * uB) / d,
            (a.unknowable * uB + b.unknowable * uA) / d);
    }

    // --- Discount: source reliability weighting (D5) ---

    public static EpistemicState discount(EpistemicState es, double reliability) {
        if (!(reliability >= 0.0 && reliability <= 1.0)) {
            throw new IllegalArgumentException(
                "Reliability must be in [0.0, 1.0], got: " + reliability);
        }
        double rKnown = reliability * es.known;
        double rAmbiguous = reliability * es.ambiguous;
        double rUnknowable = reliability * es.unknowable;
        return new EpistemicState(
            rKnown, rAmbiguous,
            1.0 - rKnown - rAmbiguous - rUnknowable,
            rUnknowable);
    }

    // --- Marginalization contract (D7) ---

    public double toCrisp() {
        return known;
    }

    // --- Prose and JSON (consistent with other imperfect types) ---

    public String toProseString() {
        if (known > 0.8) return String.format("known=%.0f%% (established)", known * 100);
        if (notKnown > 0.8) return String.format("notKnown=%.0f%% (seek)", notKnown * 100);
        if (unknowable > 0.5) return String.format("unknowable=%.0f%% (accept)", unknowable * 100);
        if (ambiguous > 0.5) return String.format("ambiguous=%.0f%% (resolve)", ambiguous * 100);
        return String.format("known=%.0f%%, amb=%.0f%%, notKnown=%.0f%%, unkn=%.0f%%",
            known * 100, ambiguous * 100, notKnown * 100, unknowable * 100);
    }

    public String toJsonString() {
        return "{\"known\":" + known + ",\"ambiguous\":" + ambiguous
            + ",\"notKnown\":" + notKnown + ",\"unknowable\":" + unknowable + "}";
    }

    @Override
    public int compareTo(EpistemicState other) {
        return Double.compare(this.known, other.known);
    }
}
```

### Component Semantics

| Component | Subjective Logic role | Behavioral meaning | Range |
|-----------|----------------------|-------------------|-------|
| `known` | belief mass b(ESTABLISHED) | Use the value | [0, 1] |
| `ambiguous` | belief mass b(AMBIGUOUS) | Resolve the contradiction | [0, 1] |
| `notKnown` | uncertainty u | **Seek more evidence** (Drools goal seeking) | [0, 1] |
| `unknowable` | belief mass b(UNKNOWABLE) | Accept absence — no goal | [0, 1] |

Constraint: `known + ambiguous + notKnown + unknowable = 1.0`

`known` is the marginalized result of `notKnown` — as evidence accumulates (via
`combine`), uncertainty flows into belief masses.

## Operator Wiring

### `combine` infix operator

```java
@InfixOperator(value = "combine", imperfect = true)
public class EpistemicStateCombine {
    public static EpistemicState evaluate(@Left EpistemicState a,
                                          @Right EpistemicState b) {
        return EpistemicState.combine(a, b);
    }
}
```

Registered via the type-polymorphic operator registry (#660 D12). `combine` is
shared across CertaintyFactor, LogOdds, Belief, and now EpistemicState — the
registry dispatches by left operand type at transpile time.

### `discount` infix operator

Uses the existing merged `ImperfectDiscount` handler pattern. Add an
`instanceof EpistemicState` branch:

```java
@InfixOperator(value = "discount", imperfect = true)
public class ImperfectDiscount {
    public static Object evaluate(@Left Object value, @Right double reliability) {
        // ... existing branches for Belief, SubjectiveOpinion, MassFunction ...
        if (value instanceof EpistemicState es) {
            return EpistemicState.discount(es, reliability);
        }
        throw new IllegalArgumentException("discount not supported for " + value.getClass());
    }
}
```

### No convention operators

EpistemicState has `toCrisp()` but no `and`/`or`/`not` methods. The
OverloadRewriter sentinel check (from #660 D2) detects `toCrisp()` presence
without matching binary convention methods and produces a compile diagnostic:

```
Type EpistemicState does not support operator && — use 'combine' for evidence aggregation
```

## Shadow Integration

```java
@ShadowDimension("ep")
public record EpistemicState(...) { ... }
```

Domain classes register the dimension:

```java
@Imperfect(dimensions = {EpistemicState.class})
public record Diagnosis(String name, String severity) {}
```

Access in MVEL/DRL:

```mvel
diagnosis.name#ep              // → EpistemicState for the name property
diagnosis.name#ep.known        // → 0.7 (the known component)
diagnosis.name#ep.notKnown     // → 0.2 (the goal-seeking signal)
```

## Combination Algebra

### CBF — Non-Dogmatic (at least one source has notKnown > 0)

```
D = u_A + u_B − u_A · u_B

known_fused      = (known_A · u_B + known_B · u_A) / D
ambiguous_fused  = (ambiguous_A · u_B + ambiguous_B · u_A) / D
unknowable_fused = (unknowable_A · u_B + unknowable_B · u_A) / D
notKnown_fused   = (u_A · u_B) / D
```

Where `u_A = a.notKnown`, `u_B = b.notKnown`.

**Properties:**
- Commutative: `combine(a, b) = combine(b, a)`
- Associative: `combine(combine(a, b), c) = combine(a, combine(b, c))`
- Identity: `combine(a, vacuous()) = a`
- Sum preserved: fused components sum to 1.0
- Uncertainty decreases: `notKnown_fused < min(u_A, u_B)`

### CBF — Dogmatic (both notKnown = 0)

Weighted average with equal weights:

```
known_fused      = (known_A + known_B) / 2
ambiguous_fused  = (ambiguous_A + ambiguous_B) / 2
unknowable_fused = (unknowable_A + unknowable_B) / 2
notKnown_fused   = 0
```

### Discount

```
discount(es, reliability):
    known      = reliability · es.known
    ambiguous  = reliability · es.ambiguous
    unknowable = reliability · es.unknowable
    notKnown   = 1 − reliability · (es.known + es.ambiguous + es.unknowable)
```

At reliability=0: vacuous `(0, 0, 1, 0)`. At reliability=1: original preserved.

### Worked Examples

**Two diagnostic sources combine:**

Source A (lab test, 70% reliable): `EpistemicState.known(0.8) discount 0.7`
→ `(0.56, 0.0, 0.44, 0.0)`

Source B (symptom check, 50% reliable): `EpistemicState.of(0.5, 0.3, 0.2, 0.0) discount 0.5`
→ `(0.25, 0.15, 0.6, 0.0)`

Combined: `discountedA combine discountedB`
```
D = 0.44 + 0.6 − 0.44 · 0.6 = 0.776
known      = (0.56 · 0.6 + 0.25 · 0.44) / 0.776 = 0.574
ambiguous  = (0.0 · 0.6 + 0.15 · 0.44) / 0.776  = 0.085
unknowable = (0.0 · 0.6 + 0.0 · 0.44) / 0.776   = 0.0
notKnown   = (0.44 · 0.6) / 0.776                = 0.340
```

Result: `(0.574, 0.085, 0.340, 0.0)` — lab test dominates (more certain), but
significant notKnown remains → goal seeking still active.

**Privacy regulation marks a field unknowable:**

`EpistemicState.unknowable(1.0)` = `(0.0, 0.0, 0.0, 1.0)` — dogmatic.

Combining with any evidence source (also dogmatic): weighted average.
Combining with any evidence source (non-dogmatic): unknowable component preserved
proportional to the evidence source's uncertainty.

## MVEL Syntax

### Construction

```mvel
var ep1 = EpistemicState.of(0.7, 0.1, 0.15, 0.05);
var ep2 = EpistemicState.known(0.8);
var ep3 = EpistemicState.vacuous();
```

No `#epistemic` hash-tag syntax — needs 4 values, doesn't fit single-value `#tag` pattern.

### Combination

```mvel
var combined = ep1 combine ep2;
var discounted = ep1 discount 0.7;
var chain = (ep1 discount 0.7) combine (ep2 discount 0.5);
```

### Component Access

```mvel
ep1.known       // → 0.7
ep1.notKnown    // → 0.15
ep1 > 0.5       // → true (toCrisp() = known = 0.7 > 0.5)
```

### Drools Integration — Goal Seeking

```drl
rule "Seek unknown diagnosis"
when
    $d : Diagnosis(name#ep.notKnown > 0.5)
then
    insert(new Goal("find_diagnosis", $d, "name"));
end

rule "Accept unknowable SSN"
when
    $p : Patient(ssn#ep.unknowable > 0.8)
then
    // No goal — the value cannot be obtained
    modify($p) { ssnStatus = "redacted" }
end

rule "Resolve ambiguous reading"
when
    $r : SensorReading(value#ep.ambiguous > 0.4)
then
    insert(new ResolutionRequest($r, "value"));
end

rule "Update epistemic state from lab result"
when
    $d : Diagnosis(name#ep.notKnown > 0.3)
    $lab : LabResult(type == "blood_test", result != null)
then
    modify($d) {
        name#ep = name#ep combine (EpistemicState.known(0.8) discount 0.7)
    }
end

rule "Combine multiple evidence sources"
when
    $d : Diagnosis(name#ep.notKnown > 0.1)
    $e1 : Evidence(target == $d, source == "imaging")
    $e2 : Evidence(target == $d, source == "biopsy")
then
    modify($d) {
        name#ep = name#ep combine ($e1.assessment discount $e1.reliability)
                                combine ($e2.assessment discount $e2.reliability)
    }
end
```

**Behavioral patterns:**

| Condition | Action | Purpose |
|-----------|--------|---------|
| `prop#ep.notKnown > threshold` | Insert Goal | Seek missing information |
| `prop#ep.unknowable > threshold` | Accept/redact | Stop seeking |
| `prop#ep.ambiguous > threshold` | Insert ResolutionRequest | Resolve contradiction |
| `prop#ep.known > threshold` | Use the value | Proceed with confidence |

## Package Structure

All in `org.mvel3.imperfect`:

```
org.mvel3.imperfect/
├── (new from #657)
│   ├── EpistemicState.java           (record + combine + discount)
│   └── EpistemicStateCombine.java    (@InfixOperator("combine"))
│
├── ImperfectDiscount.java            (modified: add EpistemicState branch)
```

## Registration

`EpistemicStateCombine` is pre-registered as built-in. The type-polymorphic operator
registry (#660 D12) dispatches `combine` by left operand type at transpile time.

`ImperfectDiscount` already handles `discount` for Belief, SubjectiveOpinion, and
MassFunction. Add `instanceof EpistemicState` branch.

## Conversion Graph

**Absent by design.** EpistemicState classifies knowledge quality (how well we know),
not truth value (how true/probable). Different conceptual axis from all other imperfect
types. No clean conversions exist without lossy mappings that create false equivalences.

Same reasoning as LogOdds↔Belief "absent by design" in #660 D7.

## Testing Strategy

### Unit Tests — `EpistemicStateTest`

**Construction validation:**
- Valid: `of(0.7, 0.1, 0.15, 0.05)` — all in range, sum=1
- Boundary: `of(1.0, 0.0, 0.0, 0.0)`, `of(0.0, 0.0, 0.0, 1.0)`
- Convenience: `known(0.8)` → `(0.8, 0.0, 0.2, 0.0)`, `vacuous()` → `(0, 0, 1, 0)`
- Invalid: component outside [0,1] throws
- Invalid: sum ≠ 1.0 throws
- Invalid: NaN throws

**CBF combination — non-dogmatic:**
- Identity: `combine(x, vacuous()) = x` for all non-dogmatic x
- Commutativity: `combine(a, b) = combine(b, a)`
- Associativity: `combine(combine(a, b), c) = combine(a, combine(b, c))`
- Uncertainty decreases: `combined.notKnown < min(a.notKnown, b.notKnown)`
- Sum preserved: all components sum to 1.0 after combination
- Agreement reinforcement: two sources both saying known=0.6 → combined known > 0.6
- Hand-computed worked example (from §Worked Examples above)

**CBF combination — dogmatic:**
- Both dogmatic: `combine(known(1.0), unknowable(1.0))` → weighted average `(0.5, 0, 0, 0.5)`
- Mixed: one dogmatic, one non-dogmatic → CBF applies (dogmatic source dominates)

**Discount:**
- `discount(x, 1.0) = x`
- `discount(x, 0.0) = vacuous()`
- `discount(known(0.8), 0.5)` → `(0.4, 0.0, 0.6, 0.0)` — half the belief, rest to notKnown
- Reliability out of range throws

**Comparison:**
- `compareTo` orders by `known`
- `toCrisp()` returns `known`

**Serialization:**
- `toProseString()` renders behavioral label (established/seek/accept/resolve)
- `toJsonString()` round-trips all 4 components

### TCK Tests — Goal Seeking Integration

Themed around **medical diagnostic triage** — a scenario where goal seeking is natural:
a system needs to find information about patients, accept what can't be found, and
resolve contradictions.

**Scenario: Patient intake triage**

```java
// Initial state: nothing is known
// name#ep = vacuous (seek everything)
// diagnosis#ep = vacuous (seek everything)
// ssn#ep = unknowable(1.0) (privacy — don't seek)

// Lab result arrives: partially establishes diagnosis
// diagnosis#ep = vacuous combine (known(0.7) discount 0.6)
// → notKnown decreases, known increases → reduced goal seeking

// Second opinion contradicts: ambiguity rises
// diagnosis#ep = previous combine of(0.2, 0.5, 0.3, 0.0)
// → ambiguous component grows → trigger resolution

// Resolution: third source confirms
// diagnosis#ep = previous combine known(0.9)
// → known dominates → goal seeking stops
```

**Goal seeking lifecycle tests (TCK):**

1. **Seek-then-establish:** Start with vacuous, combine evidence, verify notKnown
   drops below threshold → goal seeking stops
2. **Accept unknowable:** Start with unknowable(1.0), verify no goal seeking triggers,
   verify discount(unknowable, 0.0) → vacuous → goal seeking activates
3. **Resolve ambiguity:** Combine contradictory sources, verify ambiguous rises,
   then combine strong evidence, verify ambiguous drops
4. **Multi-source convergence:** Three sources with different reliability levels,
   combined via discount+combine chain, verify final state matches hand-computed CBF
5. **Discount chain:** Source reliability changes over time, verify discount correctly
   shifts toward/away from vacuous

**Goal seeking threshold tests (TCK):**

6. **Threshold crossing:** Start at notKnown=0.6, combine evidence that drops it to
   0.4, verify the transition — the same expression that was "above threshold" now
   reads "below threshold"
7. **Component access in conditions:** Verify `ep.notKnown`, `ep.known`, `ep.ambiguous`,
   `ep.unknowable` are all accessible and produce correct doubles

**Cross-type safety tests (TCK):**

8. **Type isolation:** `epistemicState combine probability` → compile error
9. **Convention diagnostic:** `ep1 && ep2` → compile error with actionable message

### Transpiler Tests

- `EpistemicState.of(0.7, 0.1, 0.15, 0.05)` → verify generated constructor call
- `ep1 combine ep2` → verify generated `EpistemicState.combine(ep1, ep2)`
- `ep1 discount 0.7` → verify generated via ImperfectDiscount
- `ep1 > 0.5` → verify generated `ep1.toCrisp() > 0.5`
- `ep1 && ep2` → verify compile diagnostic

### Shadow Integration Tests

- `@ShadowDimension("ep")` resolves correctly on EpistemicState
- `@Imperfect(dimensions = {EpistemicState.class})` → schema has "ep" dimension
- Shadow get/set for "ep" dimension stores and retrieves EpistemicState values
- `diagnosis.name#ep.notKnown` accessor chain works in compiled and interpreted modes

## Decisions

| ID | Decision | Key point |
|----|----------|-----------|
| D1 | Framework | Jøsang multinomial opinion, notKnown = uncertainty u |
| D2 | Operators | Named only (combine, discount), no and/or/not |
| D3 | Goal seeking | notKnown is Drools integration point for goal-directed reasoning |
| D4 | Combination | CBF (commutative, associative, vacuous identity) |
| D5 | Discount | Linear shift toward vacuous (0,0,1,0) |
| D6 | Vacuous | (0, 0, 1.0, 0) — entirely notKnown |
| D7 | toCrisp | Returns known |
| D8 | Conversions | Absent by design — different axis |
| D9 | Shadow | @ShadowDimension("ep") |
| D10 | Construction | Convenience factories: known(), ambiguous(), unknowable(), vacuous() |
| D11 | 2..N candidates | Orthogonal — separate follow-up issue |

## Future Work

- **2..N candidate values with probabilities** — file a separate issue. Candidate
  distributions describe knowledge CONTENT (what we know), orthogonal to
  EpistemicState's knowledge STATUS (how well we know). Could be a companion shadow
  dimension using MassFunction<T> or a new type.

- **Base rate extension** — a wrapper like SubjectiveOpinion wraps Belief, adding
  base rates to EpistemicState for more nuanced toCrisp() marginalization:
  `toCrisp() = known + a_known · notKnown`.

- **Goal seeking framework** — Drools-side infrastructure for goal-directed
  reasoning triggered by EpistemicState thresholds. The Goal/ResolutionRequest
  pattern shown in the DRL examples is application-level; a framework could
  standardize this.

## References

- mvel/mvel#657 — this issue
- mvel/mvel#611 — parent: imperfect reasoning operators
- mvel/mvel#660 — imperfect algebra types (convention resolver, registry redesign)
- mvel/mvel#648 — parent epic
- docs/specs/issue-611-imperfect-reasoning/2026-12-13-imperfect-reasoning-operators-design.md — #611 spec
- docs/specs/issue-660-imperfect-algebra-types/2026-12-14-imperfect-algebra-types-design.md — #660 spec
- Jøsang (2016) — Subjective Logic, Springer, §12 (multinomial opinions, CBF)
- explorations/D0-epistemic-frameworks.md — framework survey and unification analysis
- decisions.md — D1–D11 decision records
- org.mvel3.imperfect.Belief — existing multi-component imperfect type (pattern reference)
- org.mvel3.imperfect.ImperfectDiscount — merged discount handler
- org.mvel3.shadow.ShadowDimension — shadow dimension annotation
- org.mvel3.shadow.ShadowSchema — shadow schema infrastructure
