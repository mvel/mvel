# Defuzzification Methods — Design Spec

**Issue:** mvel/mvel#801
**Date:** 2026-12-30
**Scale:** M | **Complexity:** Med

## Problem

MVEL3's fuzzy inference pipeline is broken in half. Fuzzification and reasoning work beautifully in expressions (`temperature#hot && humidity#humid`), but defuzzification — converting fuzzy output back to crisp values — requires dropping to Java. The four existing defuzzification methods (`Defuzzifier.centroid()`, `.bisector()`, `.meanOfMaximum()`, `.weightedAverage()`) are Java-only API with no MVEL expression integration. Additionally, the standard method set is incomplete (missing Smallest of Maximum and Largest of Maximum).

## Design

### 1. Complete the Standard Method Set

Add two defuzzifiers to complete the six standard methods:

**SmallestOfMaximumDefuzzifier** — returns the smallest x where the aggregated membership function reaches its maximum value. Useful when a conservative (lower) crisp output is preferred.

**LargestOfMaximumDefuzzifier** — returns the largest x where the aggregated membership function reaches its maximum value. Useful when an aggressive (higher) crisp output is preferred.

Both are variants of `MeanOfMaximumDefuzzifier` — same domain scan, different reduction (track first-max vs last-max instead of averaging all maxima).

Add factory methods on the `Defuzzifier` interface:
```java
static Defuzzifier smallestOfMaximum() { return SmallestOfMaximumDefuzzifier.INSTANCE; }
static Defuzzifier largestOfMaximum()  { return LargestOfMaximumDefuzzifier.INSTANCE; }
```

### 2. MVEL Expression Integration via TCK Tests

The existing Java API (`FuzzyProfile.of()`, `Defuzzifier.centroid()`, etc.) already supports the full pipeline. The integration gap is that no TCK tests demonstrate calling these from MVEL expressions.

Add TCK tests to `FuzzyTest` (Theme 6: Defuzzification) that express the complete pipeline in MVEL:

```java
// MVEL expression — no Java escape needed:
"FuzzyProfile.of(temperature, fanSpeedProvider).defuzzify(Defuzzifier.centroid())"
```

This requires adding imports to the test's import set:
- `org.mvel3.imperfect.FuzzyProfile`
- `org.mvel3.imperfect.Defuzzifier`

No grammar changes, no transpiler changes. MVEL already supports static method calls on imported classes.

**TCK test coverage:**
- Each of the six defuzzification methods via MVEL expression
- Multi-set profile (overlapping output activations shift the result)
- Edge cases: single activation, near-zero activations filtered by FuzzyProfile
- End-to-end: fuzzify temperature input → defuzzify to fan speed output
- Error handling: missing source membership function, empty activations

### 3. API Surface for #802 Compatibility

The existing decomposition is clean and needs no changes:

```
AggregationStrategy.aggregate(List<FuzzyValue>)  →  single FuzzyValue per output set
FuzzyProfile(List<FuzzyValue>)                   →  holds all output set activations
FuzzyProfile.defuzzify(Defuzzifier)              →  crisp double
```

Aggregation (#802) combines multiple rule activations for the same output set. Defuzzification (#801) converts across output sets to a crisp value. `FuzzyProfile` bridges both — its constructor takes `List<FuzzyValue>`, and `defuzzify()` delegates to the chosen method.

## Files Changed

### New files (mvel3-imperfect)
- `src/main/java/org/mvel3/imperfect/SmallestOfMaximumDefuzzifier.java`
- `src/main/java/org/mvel3/imperfect/LargestOfMaximumDefuzzifier.java`

### Modified files
- `src/main/java/org/mvel3/imperfect/Defuzzifier.java` — add `smallestOfMaximum()` and `largestOfMaximum()` factory methods
- `src/test/java/org/mvel3/imperfect/DefuzzificationTest.java` — unit tests for SOM and LOM
- `src/test/java/org/mvel3/tck/FuzzyTest.java` — TCK tests for expression-level defuzzification (all six methods)

## Out of Scope

- Grammar changes or new syntax — method-call style only
- Higher-level fuzzy inference system (FIS) construct — that's #802
- New membership function shapes — orthogonal concern
- Syntactic sugar for defuzzification — can be added later if usage patterns warrant it

## References

- Defuzzifier.java — existing interface with four factory methods
- FuzzyProfile.java — profile class with `of()` and `defuzzify()` methods
- FuzzyTest.java — existing TCK with Theme 6 (defuzzification) using Java escape
- DefuzzificationTest.java — existing unit tests for the four methods
- MeanOfMaximumDefuzzifier.java — template for SOM/LOM implementation
- NumericalIntegration.java — shared utility for domain scanning
- Issue #649 (closed) — original defuzzification implementation
- Issue #802 — fuzzy rule aggregation (downstream consumer of this API)
