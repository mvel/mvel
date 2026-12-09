# Uncertainty Propagation ± Operator — Design Spec

**Issue:** mvel/mvel#605
**Branch:** issue-605-uncertainty-propagation
**Date:** 2026-12-09
**Depends on:** #577 (unit-aware quantities), #602 (dimension vectors), #603 (points vs quantities)

## Overview

Add uncertainty propagation to MVEL3's unit-aware quantity system. A new `±` binary operator creates `UncertainQuantity<D>` values from two `Quantity<D>` operands. Arithmetic on uncertain quantities propagates measurement error using standard quadrature formulas. `#value` and `#uncertainty` modifiers extract components.

```mvel
var a = 5.2m ± 0.1m;          // UncertainQuantity<Length>
var b = 3.0m ± 0.2m;
var sum = a + b;               // 8.2m ± 0.224m (quadrature)
var product = a * b;           // 15.6m² ± 1.14m² (relative quadrature)

sum#value                      // → Quantity<Length>(8.2m)
sum#uncertainty                // → Quantity<Length>(0.224m)
```

## 1. Type: `UncertainQuantity<D>`

New record in `org.mvel3.units`, parallel to `Point<D>`:

```java
public record UncertainQuantity<D>(
    BigDecimal siValue,
    double siUncertainty,
    UnitType<D> unit,
    DimensionVector dims
)
```

**Mixed precision:** Value uses BigDecimal (exact arithmetic for financial/engineering use). Uncertainty uses double (inherently approximate — 1-2 sig figs meaningful; propagation involves sqrt which is floating-point regardless). Same coercion strategy as BigDecimal/BigInteger elsewhere in MVEL — use the right numeric type for the job.

### Factory methods

```java
public static <D> UncertainQuantity<D> of(Quantity<D> value, Quantity<D> uncertainty)
```

Validates same dimensions. Extracts `siValue` from both; `uncertainty.siValue()` becomes `siUncertainty` (converted to double).

```java
public static <D> UncertainQuantity<D> exact(Quantity<D> value)
```

Wraps a plain Quantity with σ=0. Used by OverloadRewriter for implicit promotion when UncertainQuantity meets plain Quantity in arithmetic.

### Arithmetic methods

**Same-type (UncertainQuantity operand):**

| Method | Propagation rule |
|--------|-----------------|
| `add(UncertainQuantity<D>)` | σ = √(σ₁² + σ₂²) |
| `subtract(UncertainQuantity<D>)` | σ = √(σ₁² + σ₂²) |
| `multiplyBy(UncertainQuantity<?>)` | σ = \|result\| × √((σ₁/v₁)² + (σ₂/v₂)²) |
| `divideBy(UncertainQuantity<?>)` | σ = \|result\| × √((σ₁/v₁)² + (σ₂/v₂)²) |

**Plain Quantity operand (promoted to σ=0 internally):**

| Method | Propagation rule |
|--------|-----------------|
| `add(Quantity<D>)` | σ = σ₁ (no contribution from exact operand) |
| `subtract(Quantity<D>)` | σ = σ₁ |
| `multiplyBy(Quantity<?>)` | σ = \|result\| × (σ₁/v₁) |
| `divideBy(Quantity<?>)` | σ = \|result\| × (σ₁/v₁) |

**Scalar operand:**

| Method | Propagation rule |
|--------|-----------------|
| `multiply(BigDecimal)` | σ = \|scalar\| × σ |
| `divide(BigDecimal)` | σ = σ / \|scalar\| |

### Comparison

Comparisons (`<`, `>`, `<=`, `>=`, `==`, `!=`) operate on `siValue` only, ignoring `siUncertainty`. Drools requires deterministic booleans — uncertainty is metadata about confidence, not a range constraint. Range/interval semantics belong to #606.

## 2. `±` Operator

### Lexer token

In `Mvel3Lexer.g4`:

```antlr
PLUS_MINUS : '±';
```

Single Unicode codepoint U+00B1. No ASCII fallback — `+-` is ambiguous with `a + -b`, `+/-` requires three tokens. IDE support handles keyboard input (macOS: Option+Shift+=).

### Grammar rule

New alternative in the expression rule, between additive and shift precedence:

```antlr
| expression PLUS_MINUS expression    # PlusMinusExpression
```

Lower precedence than `+`/`-` so `a + b ± c` → `(a + b) ± c`.
Higher precedence than relational so `x ± 0.1m > y` → `(x ± 0.1m) > y`.

### Visitor lowering

`Mvel3ToJavaParserVisitor.visitPlusMinusExpression` converts to:

```java
UncertainQuantity.of(left, right)
```

Emits a `MethodCallExpr` with the two visited sub-expressions as arguments.

## 3. OverloadRewriter Integration

Register a new overload function keyed on `org.mvel3.units.UncertainQuantity`:

```java
overloads.put("org.mvel3.units.UncertainQuantity", this::uncertainQuantityOverload);
```

The overload function dispatches based on operator and right operand type:

| Left | Op | Right | Emits |
|------|-----|-------|-------|
| UQ | `+` | UQ | `left.add(right)` |
| UQ | `-` | UQ | `left.subtract(right)` |
| UQ | `*` | UQ | `left.multiplyBy(right)` |
| UQ | `/` | UQ | `left.divideBy(right)` |
| UQ | `+` | Q | `left.add(right)` |
| UQ | `-` | Q | `left.subtract(right)` |
| UQ | `*` | Q | `left.multiplyBy(right)` |
| UQ | `/` | Q | `left.divideBy(right)` |
| UQ | `*` | scalar | `left.multiply(right)` |
| UQ | `/` | scalar | `left.divide(right)` |
| UQ | `<`/`>`/etc. | UQ or Q | `left.siValue().compareTo(right.siValue())` |

When left is Quantity and right is UncertainQuantity, the Quantity overload function detects the right type and emits `UncertainQuantity.exact(left).add(right)` (promotion then dispatch).

## 4. `#` Modifiers

New `Uncertainties` utility class in `org.mvel3.units` (parallel to `Spaces`):

```java
public final class Uncertainties {
    public static <D> Quantity<D> value(UncertainQuantity<D> uq) {
        return new Quantity<>(uq.siValue(), uq.unit(), uq.dims());
    }
    public static <D> Quantity<D> uncertainty(UncertainQuantity<D> uq) {
        return new Quantity<>(BigDecimal.valueOf(uq.siUncertainty()), uq.unit(), uq.dims());
    }
}
```

Auto-imported via the same mechanism as `Spaces` (static import added by the transpiler when UncertainQuantity is detected in scope).

`sum#value` → `Uncertainties.value(sum)` → `Quantity<Length>`.
`sum#uncertainty` → `Uncertainties.uncertainty(sum)` → `Quantity<Length>`.

## 5. Cross-Dimension Algebra

Cross-dimension operations produce `UncertainQuantity<?>` with computed DimensionVector:

```mvel
var v = (5.2m ± 0.1m) / (2.0s ± 0.05s);  // UncertainQuantity<?>
// dims = Length¹·Time⁻¹ → resolves to Velocity if registered
```

`multiplyBy`/`divideBy` compute the result DimensionVector using `DimensionVector.multiply()`/`divide()`, same as Quantity. DimensionRegistry resolves the vector to a named dimension class when one exists.

## 6. Scope Boundaries

### In scope
- `UncertainQuantity<D>` record with arithmetic methods
- `±` lexer token and grammar rule
- Visitor lowering to `UncertainQuantity.of()`
- OverloadRewriter function for UncertainQuantity
- `Uncertainties` utility class with `#value`/`#uncertainty` modifiers
- Cross-dimension algebra with uncertainty propagation
- Implicit Quantity→UncertainQuantity promotion (σ=0)
- Comparison on central value

### Out of scope
- `UncertainPoint<D>` (deferred — doubles type matrix, niche use case)
- ASCII fallback syntax for ±
- Statistical significance comparisons (belongs to #606 range/interval)
- Correlated uncertainty propagation (requires covariance tracking — research-grade, not needed for Drools)
- Display formatting / toString with ± rendering

## References

- `org/mvel3/units/Quantity.java` — record pattern, arithmetic methods
- `org/mvel3/units/Point.java` — parallel type precedent
- `org/mvel3/units/Spaces.java` — `#` modifier static method pattern
- `org/mvel3/units/DimensionVector.java` — cross-dimension algebra
- `org/mvel3/transpiler/OverloadRewriter.java` — operator dispatch
- `org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — visitor lowering
- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4` — custom token pattern
- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — expression precedence
- docs/specs/issue-603-points-vs-quantities-type-system/ — Point/Quantity design
- docs/specs/issue-602-derived-dimension-algebra/ — DimensionVector design
- docs/specs/issue-580-importable-operators/ — importable operator design
- docs/specs/issue-505-pluggable-infix-operators/ — pluggable operator SPI (not used for ±)
- mvel/mvel#605 — issue specification
