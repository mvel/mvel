# Design: Fuzzy Membership Values as First-Class Type

**Issue:** #610
**Branch:** issue-610-fuzzy-membership-values
**Date:** 2026-12-12

## Overview

Add fuzzy membership values to MVEL3 as the first imperfect reasoning formalism.
A fuzzy value represents a membership degree in [0.0, 1.0] produced by evaluating
a crisp input against a membership function. Standard fuzzy operators (AND=min,
OR=max, NOT=1-x) work through the existing operator dispatch, and the `#` modifier
provides the evaluation syntax.

## Package

`org.mvel3.imperfect` — encompasses all imperfect reasoning formalisms. Fuzzy is
the first; #611 adds probability, certainty factors, and belief functions to the
same package.

## Core Type

```java
package org.mvel3.imperfect;

public record FuzzyValue(double degree, String setName)
        implements Comparable<FuzzyValue> {

    public FuzzyValue {
        if (degree < 0.0 || degree > 1.0) {
            throw new IllegalArgumentException(
                "Fuzzy degree must be in [0.0, 1.0], got: " + degree);
        }
    }

    // --- Fuzzy algebra ---

    public static FuzzyValue and(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.min(a.degree, b.degree),
                              a.setName + "&&" + b.setName);
    }

    public static FuzzyValue or(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.max(a.degree, b.degree),
                              a.setName + "||" + b.setName);
    }

    public static FuzzyValue not(FuzzyValue v) {
        return new FuzzyValue(1.0 - v.degree, "!" + v.setName);
    }

    // --- Comparison ---

    @Override
    public int compareTo(FuzzyValue other) {
        return Double.compare(this.degree, other.degree);
    }

    // Compare degree against a threshold
    public int compareTo(double threshold) {
        return Double.compare(this.degree, threshold);
    }
}
```

Degrees are universal — a FuzzyValue from temperature-hot can AND with one from
humidity-high. The set name is metadata for debugging/tracing; operators act on
the degree.

## Membership Functions

### Interface

```java
package org.mvel3.imperfect;

public interface MembershipFunction {
    double evaluate(BigDecimal crispValue);
    String name();
}
```

### Built-in Base Classes

Standard membership function shapes, parameterised at construction:

| Class | Shape | Parameters |
|-------|-------|------------|
| `TriangularMembership` | Triangle | left, center, right |
| `TrapezoidalMembership` | Trapezoid | left, leftPlateau, rightPlateau, right |
| `GaussianMembership` | Bell curve | center, sigma |
| `SigmoidMembership` | S-curve | center, slope |

Each extends `AbstractMembershipFunction` which handles name, clamping to [0,1],
and edge cases (null, NaN).

### User-Defined Sets

Static sets — Java classes:
```java
public class HotSet extends TrapezoidalMembership {
    public HotSet() { super("hot", 25, 30, 100, 100); }
}
```

Dynamic sets — runtime-loaded via provider:
```java
public class LearnedMembership implements MembershipFunction {
    private final String name;
    private final double[] dataPoints;
    // interpolates from data
}
```

## FuzzySetProvider

```java
package org.mvel3.imperfect;

public interface FuzzySetProvider {
    MembershipFunction resolve(String setName);
}
```

Implementations can be:
- **StaticFuzzySetProvider** — backed by a `Map<String, MembershipFunction>` populated
  from Java classes (e.g., via static imports or manual registration)
- **DynamicFuzzySetProvider** — backed by runtime data, database, or ML model output
- **CompositeFuzzySetProvider** — chains multiple providers (static first, dynamic fallback)

The provider is supplied to the evaluator context, similar to `ExchangeRateProvider`
for currency.

## `#` Modifier — Type-Driven Dispatch

Refactor the transpiler's `HashTagExpr` handling from special-case if-branches into
a general typed dispatch mechanism.

### Dispatch Logic

The type of the left-hand expression determines `#` behaviour:

| Left-hand type | `#` tag | Behaviour |
|---------------|---------|-----------|
| `Quantity<Currency>` | currency code | Currency conversion via `CurrencyOps.convert()` |
| `Quantity<D>` (any dimension) | set name | Fuzzy evaluation via `FuzzyOps.evaluate()` |
| Any type | Type name | Inline cast (existing) |

### FuzzyOps

```java
package org.mvel3.imperfect;

public class FuzzyOps {
    public static FuzzyValue evaluate(Quantity<?> input, FuzzySetProvider provider,
                                       String setName) {
        MembershipFunction fn = provider.resolve(setName);
        if (fn == null) {
            throw new IllegalArgumentException("Unknown fuzzy set: " + setName);
        }
        double degree = fn.evaluate(input.value());
        return new FuzzyValue(degree, setName);
    }
}
```

### Transpiler Changes

`MVELToJavaRewriter` HashTagExpr handling:
1. Check if left-hand type is `Quantity<Currency>` → currency path (existing)
2. Check if left-hand type is any `Quantity<D>` and tag matches a known fuzzy set → emit `FuzzyOps.evaluate(expr, providerVar, "setName")`
3. Fall through to inline cast (existing)

### Interpreter Changes

Add `visitHashTagExpression` to `Mvel3InterpreterVisitor`:
1. Evaluate the left-hand expression
2. If result is a `Quantity`, resolve the tag via `FuzzySetProvider` from `EvalContext`
3. Call `FuzzyOps.evaluate()`
4. Otherwise, treat as property access (existing behaviour for other types)

## Operator Dispatch via OverloadRewriter

Register FuzzyValue overloads:

| Expression | Rewritten to |
|-----------|-------------|
| `fuzzyA && fuzzyB` | `FuzzyValue.and(fuzzyA, fuzzyB)` |
| `fuzzyA \|\| fuzzyB` | `FuzzyValue.or(fuzzyA, fuzzyB)` |
| `!fuzzyA` | `FuzzyValue.not(fuzzyA)` |
| `fuzzyA > 0.5` | `fuzzyA.compareTo(0.5) > 0` |
| `fuzzyA == fuzzyB` | `fuzzyA.compareTo(fuzzyB) == 0` |

The `±` prefix on operators provides explicit imperfect semantics for mixed
contexts. Pluggable operator SPI lets users import `AND`/`OR`/`NOT` as named
alternatives if preferred.

## Drools Integration

Fuzzy membership evaluation works in Drools constraint expressions:

```drl
rule "Cooling needed"
when
    $t : Temperature(value#hot > 0.7)
then
    activate("cooling")
end
```

`value#hot` evaluates the membership function inline, producing a `FuzzyValue`.
The `> 0.7` comparison checks the degree against the threshold.

The `FuzzySetProvider` is supplied via the KieBase configuration, making fuzzy
set definitions available to all rules in the session.

## EvalContext Extension

`EvalContext` gains a `FuzzySetProvider` field:

```java
public class EvalContext {
    private final FuzzySetProvider fuzzySetProvider;
    // ... existing fields ...
}
```

When no provider is configured, fuzzy `#` evaluation throws a clear error:
"No FuzzySetProvider configured. Register one to use fuzzy membership evaluation."

## Testing Strategy

1. **FuzzyValue unit tests** — degree clamping, and/or/not algebra, comparisons
2. **Membership function tests** — each shape (triangular, trapezoidal, gaussian,
   sigmoid) with known inputs and expected outputs
3. **Provider tests** — static, dynamic, composite resolution
4. **FuzzyOps integration tests** — `#` evaluation on quantities
5. **Interpreter tests** — `visitHashTagExpression` with fuzzy dispatch
6. **Transpiler tests** — compiled-mode fuzzy evaluation
7. **OverloadRewriter tests** — `&&`, `||`, `!`, comparison operators on FuzzyValue
8. **Cross-domain tests** — combining fuzzy values from different dimensions

## Out of Scope

- Other imperfect reasoning formalisms (probability, certainty factors, belief) → #611
- Defuzzification (converting fuzzy output back to crisp values) → future issue
- Fuzzy rule aggregation strategies (how multiple fuzzy rules combine) → future issue

## References

- #610 — issue description
- #611 — imperfect reasoning operators (depends on #610)
- #608 — currency with exchange rates (established the provider pattern)
- #602 — derived dimension algebra
- #577 — unit-aware quantities foundation
- `ExchangeRateProvider.java` — provider pattern precedent
- `CurrencyOps.java` — `#` modifier dispatch precedent
- `OverloadRewriter.java` — operator dispatch mechanism
- `MVELToJavaRewriter.java` — HashTagExpr handling
- `Mvel3InterpreterVisitor.java` — interpreter visitor (needs `visitHashTagExpression`)
