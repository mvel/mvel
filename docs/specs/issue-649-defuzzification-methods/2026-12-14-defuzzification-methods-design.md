# Defuzzification Methods Design

**Issue:** mvel/mvel#649
**Epic:** mvel/mvel#648 (fuzzy and imperfect reasoning)
**Depends on:** #610 (fuzzy membership values foundation)
**Date:** 2026-12-14

## Overview

Defuzzification converts fuzzy output (membership degrees) back to crisp values.
This design adds four standard methods — centroid, bisector, mean-of-maximum, and
weighted average — to the existing fuzzy foundation in `org.mvel3.imperfect`.

The core insight: `FuzzyValue` currently carries `(degree, setName)` but drops
the reference to the `MembershipFunction` that produced it. Defuzzification needs
the shape. The reconnection is a single optional field on `FuzzyValue` — the
function is already in scope at evaluation time and just needs to be threaded
through.

## Changes to Existing Types

### FuzzyValue — optional source field

Add `MembershipFunction source` as a third record component, nullable:

```java
public record FuzzyValue(double degree, String setName, MembershipFunction source)
        implements Comparable<FuzzyValue> {

    public FuzzyValue(double degree, String setName) {
        this(degree, setName, null);
    }
    // ... existing methods unchanged
}
```

- `FuzzyOps.evaluate()` threads the resolved function: `new FuzzyValue(degree, setName, fn)`
- `FuzzyValue.and()`, `.or()`, `.not()` pass null — derived values have no single source
- Serialization methods (`toJsonString`, `toProseString`, `toAnnotatedString`) ignore source
- Equality now includes source — semantically correct (same degree from different shapes
  represents different physical realities)

### MembershipFunction — domain and peak

Two new default methods on the interface:

```java
public interface MembershipFunction {
    double evaluate(BigDecimal crispValue);
    String name();
    default UnitType<?> unit() { return null; }

    default double[] domain() {
        throw new UnsupportedOperationException(
            "MembershipFunction '" + name() + "' must implement domain()");
    }

    default double peak() {
        throw new UnsupportedOperationException(
            "MembershipFunction '" + name() + "' must implement peak()");
    }
}
```

Implementations in existing subclasses:

| Class | domain() | peak() |
|-------|----------|--------|
| TriangularMembership | `[left, right]` | `center` |
| TrapezoidalMembership | `[left, right]` | `(leftPlateau + rightPlateau) / 2` |
| GaussianMembership | `[mean - 4σ, mean + 4σ]` | `mean` |
| SigmoidMembership | `[center - 4/slope, center + 4/slope]` | `center` |

### FuzzyProfile — defuzzify convenience

```java
public record FuzzyProfile(List<FuzzyValue> values, FuzzySetProvider provider) {

    public FuzzyProfile(List<FuzzyValue> values) {
        this(values, null);
    }

    public double defuzzify(Defuzzifier method) {
        List<FuzzyValue> nonZero = values.stream()
                .filter(v -> v.degree() > 0.0)
                .toList();
        return method.defuzzify(nonZero);
    }
    // ... existing methods unchanged
}
```

The `of()` factory method threads the provider reference:
`return new FuzzyProfile(evaluated, provider)`.

## New Types

### Defuzzifier — strategy interface

```java
package org.mvel3.imperfect;

import java.util.List;

public interface Defuzzifier {

    double defuzzify(List<FuzzyValue> activations);

    static Defuzzifier centroid()        { return CentroidDefuzzifier.INSTANCE; }
    static Defuzzifier bisector()        { return BisectorDefuzzifier.INSTANCE; }
    static Defuzzifier meanOfMaximum()   { return MeanOfMaximumDefuzzifier.INSTANCE; }
    static Defuzzifier weightedAverage() { return WeightedAverageDefuzzifier.INSTANCE; }
}
```

### Defuzzification Methods

All implementations are package-private, exposed only through the static
factories on `Defuzzifier`.

**Shared infrastructure:**

- **Clipping:** For each FuzzyValue, the clipped output is
  `min(degree, source.evaluate(x))` at any point x
- **Aggregation:** Multiple clipped sets are combined with max:
  `μ_agg(x) = max(clip_1(x), clip_2(x), ..., clip_n(x))`
- **Integration domain:** Union of all `source.domain()` ranges —
  `[min(all lefts), max(all rights)]`
- **Numerical integration:** Simpson's rule with 200 sample points across
  the domain. Piecewise-linear functions (triangular, trapezoidal) converge
  with far fewer points; 200 handles gaussian/sigmoid smoothly.

**CentroidDefuzzifier:**

Computes `x* = ∫ x·μ_agg(x) dx / ∫ μ_agg(x) dx` using Simpson's rule.

**BisectorDefuzzifier:**

Binary search for `x_b` where the cumulative area from domain start equals
half the total area. Uses the same numerical integration for area computation.

**MeanOfMaximumDefuzzifier:**

Samples `μ_agg(x)` at 200 points across the domain. Finds the maximum value.
Collects all sample points achieving the maximum (within floating-point
tolerance). Returns their mean.

**WeightedAverageDefuzzifier:**

Pure arithmetic — no integration: `x* = Σ(degree_i × peak_i) / Σ(degree_i)`.
Uses `source.peak()` for each activation. The simplest and fastest method.

### Error Handling

| Condition | Behaviour |
|-----------|-----------|
| Empty activation list | `IllegalArgumentException` |
| FuzzyValue with null source | `IllegalStateException` with message naming the setName |
| Zero total area (centroid/bisector) | Return midpoint of integration domain |
| All degrees zero (weighted average) | `IllegalArgumentException` |

## Package Structure

All new types in `org.mvel3.imperfect`:

```
org.mvel3.imperfect/
├── Defuzzifier.java              (public interface + static factories)
├── CentroidDefuzzifier.java      (package-private)
├── BisectorDefuzzifier.java      (package-private)
├── MeanOfMaximumDefuzzifier.java (package-private)
├── WeightedAverageDefuzzifier.java (package-private)
└── NumericalIntegration.java     (package-private utility — Simpson's rule)
```

## Testing

TCK tests in `FuzzyTest` or a new `DefuzzificationTest` using the climate
control theme. Each test evaluates membership functions against known inputs,
then defuzzifies and asserts the crisp output.

**Test scenarios:**

- Single triangular set at full activation → centroid equals center
- Single trapezoidal set at full activation → centroid equals plateau midpoint
- Two overlapping sets (hot + warm) with different activations → verify centroid
  shifts toward the more strongly activated set
- Symmetric activations → centroid equals midpoint between peaks
- Single set → bisector equals centroid (symmetric case)
- Plateau at maximum → MOM returns plateau midpoint
- Single set → weighted average equals peak
- Multiple sets → weighted average is the degree-weighted mean of peaks
- Zero-degree values filtered before defuzzification
- Null source throws with clear message

**Mathematical verification:** For triangular and trapezoidal sets, closed-form
centroid formulas exist. Tests compare numerical results against analytical
values with tolerance (1e-6).

## References

- FuzzyValue.java:1-56 — current record, degree + setName only
- FuzzyOps.java:10-32 — evaluate(), `fn` variable is the reconnection point (line 30)
- MembershipFunction.java:1-11 — current interface
- AbstractMembershipFunction.java:1-32 — base class with evaluate() template
- FuzzyProfile.java:1-32 — current profile, no provider reference
- TrapezoidalMembership.java, TriangularMembership.java — domain/peak derivable from constructor params
- mvel/mvel#610 — fuzzy foundation issue
- mvel/mvel#649 — this issue
