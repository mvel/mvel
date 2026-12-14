# Dempster-Shafer BeliefMass Value Type

**Issue:** mvel/mvel#655
**Parent:** mvel/mvel#611 (imperfect reasoning operators)
**Status:** Design

## Overview

Multi-hypothesis Dempster-Shafer belief function type for MVEL3. Where the existing
`Belief` type models binary propositions (belief/disbelief/uncertainty about one
hypothesis), `MassFunction<T>` models evidence distributed across subsets of a
typed frame of discernment — the core data structure for sensor fusion, diagnostic
reasoning, and conflicting evidence scenarios.

## Type Design

### MassFunction\<T extends Enum\<T\>\>

A mass function assigns mass (a double in [0,1]) to subsets of a frame of discernment,
where the frame is represented by an enum type. Subsets are `EnumSet<T>`.

```java
public class MassFunction<T extends Enum<T>> implements Comparable<MassFunction<T>> {
    private final Class<T> frameType;
    private final EnumSet<T> frame;
    private final Map<EnumSet<T>, Double> masses;
}
```

**Fields:**
- `frameType` — the enum class, needed for reflective operations and vacuous construction
- `frame` — `EnumSet.allOf(frameType)`, the universal set (Ω)
- `masses` — focal elements mapped to their mass values; only non-zero entries stored

### Validation Rules

- All masses must be non-negative
- Sum of masses ≤ 1.0 — remainder auto-assigned to the frame (total ignorance)
- Sum > 1.0 → `IllegalArgumentException`
- Empty set (∅) forbidden as a focal element
- Overlapping subsets are allowed (fundamental to DS theory)

### Factory Methods

```java
public static <T extends Enum<T>> MassFunction<T> evidence(Map<EnumSet<T>, Double> masses)
public static <T extends Enum<T>> MassFunction<T> vacuous(Class<T> frameType)
```

`evidence()` infers the frame type from the enum constants in the keys.
`vacuous()` returns total ignorance — all mass on Ω — the identity element for combination.

### Query Methods

```java
double belief(T hypothesis)
double belief(EnumSet<T> subset)
double plausibility(T hypothesis)
double plausibility(EnumSet<T> subset)
double uncertainty(T hypothesis)
double toCrisp()
T toHypothesis()
Map<T, Double> toBeliefMap()
```

- `belief(A)` = Σ m(B) for all B ⊆ A — total evidence that *specifically supports* A
- `plausibility(A)` = Σ m(B) for all B ∩ A ≠ ∅ — total evidence *not contradicting* A
- `uncertainty(A)` = plausibility(A) - belief(A) — the gap between support and non-contradiction
- `toCrisp()` returns the maximum singleton belief value (consistent with other imperfect types returning double)
- `toHypothesis()` returns the hypothesis with the highest belief
- `toBeliefMap()` returns all singleton belief values as a map

### Combination

Dempster's rule of combination with conflict normalization:

```java
public static <T extends Enum<T>> MassFunction<T> combine(MassFunction<T> a, MassFunction<T> b)
public static <T extends Enum<T>> MassFunction<T> discount(MassFunction<T> m, double reliability)
```

`combine()` applies Dempster's rule: for each pair of focal elements (A from `a`, B from `b`),
mass is redistributed to A ∩ B. Mass assigned to ∅ (conflict) is normalized away. Throws
`IllegalArgumentException` on total conflict (k=1), consistent with `Belief.combine()`.

`discount()` adjusts mass toward vacuousness based on source reliability, following the same
pattern as `Belief.discount()`.

### Conversion Bridges

```java
public static <T extends Enum<T>> MassFunction<T> fromBelief(Belief b, Class<T> frameType)
public Belief toBelief()  // only valid on binary frames
```

`fromBelief()` converts a binary Belief triple to a two-hypothesis MassFunction.
`toBelief()` extracts the binary Belief triple from a two-hypothesis MassFunction;
throws on frames with more than two hypotheses.

## MVEL Syntax

### Construction

```mvel
import static com.acme.Disease.*;

var sensor1 = evidence([FLU: 0.6, COLD|ALLERGY: 0.3]);
var sensor2 = evidence([FLU: 0.4, COLD: 0.4]);
```

The map literal `[key: value, ...]` syntax already exists in the MVEL grammar.
The rewriter handles two lowerings:
1. Bare enum constant as key → `EnumSet.of(constant)`
2. `A|B` between enum values → `EnumSet.of(A, B)`

Uncommitted mass (sum < 1.0) is auto-assigned to the frame.

Transpiles to:
```java
MassFunction<Disease> sensor1 = MassFunction.evidence(Map.of(
    EnumSet.of(Disease.FLU), 0.6,
    EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
```

### Combination

```mvel
var combined = sensor1 + sensor2;
```

`+` on `MassFunction` dispatches to `MassFunction.combine()` via OverloadRewriter,
same pattern as `Quantity + Quantity → add()`.

### Discounting

```mvel
var discounted = sensor1 discount 0.7;
```

`discount` infix operator, same pattern as `BeliefDiscount`.

### Queries

```mvel
combined#belief(FLU)
combined#plausibility(FLU)
combined#belief(FLU|COLD)
```

Hash-tag modifier pattern for queries. `#belief` and `#plausibility` are imported
static methods, no grammar changes. The `|` inside hash-tag arguments
(`#belief(FLU|COLD)`) uses the same enum-to-EnumSet lowering as map literal keys.

### In Drools

```drl
rule "High flu confidence"
when
    $e1 : SensorReading(source == "blood_test")
    $e2 : SensorReading(source == "symptoms")
    eval(($e1.evidence + $e2.evidence)#belief(FLU) > 0.7)
then
    insert(new Diagnosis(FLU, ($e1.evidence + $e2.evidence)#belief(FLU)));
end
```

## Operator Wiring

Two operator classes following the existing pattern:

```java
@InfixOperator(value = "+", imperfect = true)
public class MassFunctionCombine {
    public static <T extends Enum<T>> MassFunction<T> evaluate(
        @Left MassFunction<T> a, @Right MassFunction<T> b) {
        return MassFunction.combine(a, b);
    }
}

@InfixOperator(value = "discount", imperfect = true)
public class MassFunctionDiscount {
    public static <T extends Enum<T>> MassFunction<T> evaluate(
        @Left MassFunction<T> m, @Right double reliability) {
        return MassFunction.discount(m, reliability);
    }
}
```

## Shadow Integration

`MassFunction` integrates via the Shadow dimension system:

```java
@ShadowDimension("ds")
public class MassFunction<T extends Enum<T>> implements Comparable<MassFunction<T>> {
    // ...
}
```

This enables:
```java
@Imperfect(dimensions = {MassFunction.class})
public record SensorReading(String source, double weight) {}
```

Lookup uses the Shadow interface/annotation, not standalone conversion methods.

## Relationship to Existing Types

| Type | Scope | Relationship |
|------|-------|-------------|
| `Belief` | Binary (b/d/u triple) | Bridge: `fromBelief()`/`toBelief()` for binary frames |
| `SubjectiveOpinion` | Binary + base rate | No direct bridge — go through Belief |
| `Probability` | Scalar [0,1] | `Probability.pignistic(Belief)` works on converted binary MassFunction |
| `IntervalProbability` | Pair [lower, upper] | `IntervalProbability.beliefInterval()` works on per-hypothesis belief/plausibility |
| `CertaintyFactor` | Scalar [-1,1] | No relationship — different formalism |

## Implementation Breakdown

1. `MassFunction` class — type, validation, queries, combination, discount, conversion bridges
2. `MassFunctionCombine` operator class
3. `MassFunctionDiscount` operator class
4. OverloadRewriter: register `+` and `discount` for `MassFunction` operands
5. OverloadRewriter: lower `EnumConstant | EnumConstant` → `EnumSet.of(a, b)`
6. OverloadRewriter: lower bare enum key in map literal → `EnumSet.of(key)` wrapping
7. Unit tests for `MassFunction` (construction, validation, queries, combination, discount, bridges)
8. TCK tests for end-to-end MVEL expressions (evidence construction, combination, queries)

## Limitations

- Hypotheses must be declared as Java enums — no dynamic hypothesis creation at runtime
- Generic type parameter `T` may interact with lambda extractor limitations (known: #611)
- `+` operator overload means users must understand DS combination is not arithmetic addition

## References

- mvel/mvel#611 — Parent issue: imperfect reasoning operators
- mvel/mvel#611 comment — Dempster-Shafer syntax design sketch
- `org.mvel3.imperfect.Belief` — Existing binary belief type
- `org.mvel3.imperfect.BeliefCombine` — Existing combine operator pattern
- `org.mvel3.imperfect.BeliefDiscount` — Existing discount operator pattern
- `org.mvel3.shadow.ShadowDimension` — Shadow dimension annotation
- `org.mvel3.shadow.ShadowSchemaTest` lines 171-188 — BeliefMass placeholder test
- `Mvel3Parser.g4` mapEntry rule — Map literal grammar
- `JavaParser.g4` bitwise-OR rule — Enum `|` grammar
