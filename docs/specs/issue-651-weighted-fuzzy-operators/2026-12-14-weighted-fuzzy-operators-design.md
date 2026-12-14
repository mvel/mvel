# Weighted Fuzzy Operators Design

**Issue:** mvel/mvel#651
**Epic:** mvel/mvel#648 (fuzzy and imperfect reasoning)
**Depends on:** #610 (fuzzy membership values foundation)
**Date:** 2026-12-14

## Overview

Standard fuzzy AND/OR (min/max) treat all inputs equally and sit at the
extremes of the conjunction/disjunction spectrum. Weighted operators provide
a continuous range between these extremes, plus per-operand importance
scaling. This design adds two named infix operators (`blend`, `cand`) and
N-ary method calls (`FuzzyOps.owa`) using the existing operator infrastructure.

No changes to the grammar, parser, rewriter, or operator registry — the
existing `InfixOperatorExpr` + `@InfixOperator` annotation + `OperatorRegistry`
infrastructure handles everything.

## Operator Decomposition

The issue's four operators decompose into three independent concepts:

1. **`blend(α)`** — andness/orness spectrum. For the binary case this is
   Yager's OWA: `α * min(a,b) + (1-α) * max(a,b)`. `α=1.0` → pure AND,
   `α=0.0` → pure OR. Subsumes weighted AND and weighted OR.

2. **`cand` / `cand(γ)`** — compensatory AND. Without parameter: geometric
   mean `√(a·b)`. With γ: Zimmermann-Zysno formula
   `(a·b)^γ · (1-(1-a)(1-b))^(1-γ)`. Less aggressive conjunction than min.

3. **Importance weights** — per-operand scaling as optional trailing
   parameters on either operator. Applied as `w·d + (1-w)` before the
   main formula. When w=0 the operand is always satisfied; when w=1 the
   degree fully counts.

## Syntax

Uses the existing named infix operator grammar (Mvel3Parser.g4 line 136):

```
expression '~'? infixIdentifier ('(' expressionList? ')')? expression
```

### Examples

```mvel
// Andness/orness blend
temperature#hot blend(0.7) humidity#humid           // 70% conjunction

// Compensatory AND
temperature#hot cand humidity#humid                  // geometric mean
temperature#hot cand(0.5) humidity#humid             // Zimmermann-Zysno γ=0.5

// With importance weights
temperature#hot blend(0.7, 0.8, 0.2) humidity#humid // 70% conjunction, temp 80% important
temperature#hot cand(0.5, 0.9, 0.1) humidity#humid  // Z-Z with importance weights
```

## Operator Classes

### BlendOperator

```java
@InfixOperator("blend")
public class BlendOperator {
    public static FuzzyValue eval(
            @Left FuzzyValue a, @Right FuzzyValue b,
            @Arg double andness,
            @Arg Double weightA, @Arg Double weightB) {
        double wA = weightA != null ? weightA : 1.0;
        double wB = weightB != null ? weightB : 1.0;
        double dA = wA * a.degree() + (1.0 - wA);
        double dB = wB * b.degree() + (1.0 - wB);
        double min = Math.min(dA, dB);
        double max = Math.max(dA, dB);
        double degree = andness * min + (1.0 - andness) * max;
        return new FuzzyValue(degree, null);
    }
}
```

Transpilation: `a blend(0.7) b` → `BlendOperator.eval(a, b, 0.7, null, null)`

### CompensatoryAndOperator

```java
@InfixOperator("cand")
public class CompensatoryAndOperator {
    public static FuzzyValue eval(
            @Left FuzzyValue a, @Right FuzzyValue b,
            @Arg Double gamma,
            @Arg Double weightA, @Arg Double weightB) {
        double wA = weightA != null ? weightA : 1.0;
        double wB = weightB != null ? weightB : 1.0;
        double dA = wA * a.degree() + (1.0 - wA);
        double dB = wB * b.degree() + (1.0 - wB);

        if (gamma == null) {
            // Geometric mean
            return new FuzzyValue(Math.sqrt(dA * dB), null);
        }
        // Zimmermann-Zysno
        double product = dA * dB;
        double probOr = 1.0 - (1.0 - dA) * (1.0 - dB);
        double degree = Math.pow(product, gamma) * Math.pow(probOr, 1.0 - gamma);
        return new FuzzyValue(degree, null);
    }
}
```

Transpilation: `a cand b` → `CompensatoryAndOperator.eval(a, b, null, null, null)`

## Java API (Direct Calls)

Static methods on `FuzzyValue` for the binary case:

```java
public static FuzzyValue blend(FuzzyValue a, FuzzyValue b, double andness)
public static FuzzyValue blend(FuzzyValue a, FuzzyValue b, double andness,
                               double weightA, double weightB)
public static FuzzyValue cand(FuzzyValue a, FuzzyValue b)
public static FuzzyValue cand(FuzzyValue a, FuzzyValue b, double gamma)
public static FuzzyValue cand(FuzzyValue a, FuzzyValue b, double gamma,
                              double weightA, double weightB)
```

These delegate to the operator class logic. The `double` params (not `Double`)
in the direct API do not need null-defaulting — overloading handles it.

## N-ary OWA (Method Only)

N-ary OWA with arbitrary weight vectors doesn't fit infix syntax. Static
method on `FuzzyOps`:

```java
public static FuzzyValue owa(List<FuzzyValue> values, double[] weights) {
    // Sort degrees descending, apply positional weights
    // Σ(w_j * d_(j)) where d_(j) is the j-th largest degree
}
```

Validation: `weights.length == values.size()`, weights sum to 1.0 (within
tolerance).

## Registration

Operators are pre-registered as built-in. When `MVELBuilder` constructs
the `TranspilerContext`, the default operator classes include `BlendOperator`
and `CompensatoryAndOperator`. Users don't need to call `addOperator()` for
these.

Implementation: add the two classes to the default operator list in
`MVELCompiler` or `MVELBuilder`, similar to how existing built-in operators
like `contains` are registered.

## Interpreter Support

The interpreter (`Mvel3InterpreterVisitor.visitInfixOperatorExpression`)
needs to handle `blend` and `cand`. It should resolve the operator by name
and invoke the static method directly, passing inline arguments.

## Validation

| Condition | Behaviour |
|-----------|-----------|
| `andness` outside [0.0, 1.0] | `IllegalArgumentException` |
| `gamma` outside [0.0, 1.0] | `IllegalArgumentException` |
| Importance weight outside [0.0, 1.0] | `IllegalArgumentException` |
| OWA weights don't sum to 1.0 | `IllegalArgumentException` |
| OWA weights length ≠ values length | `IllegalArgumentException` |

## Testing

TCK tests in `FuzzyTest` using the climate control theme. Each test
evaluates fuzzy membership via MVEL expressions, then applies weighted
operators.

**Test scenarios:**
- `blend(1.0)` equals standard AND (min)
- `blend(0.0)` equals standard OR (max)
- `blend(0.5)` returns average of min and max
- `cand` returns geometric mean
- `cand(1.0)` returns product, `cand(0.0)` returns probabilistic OR
- Importance weight 0.0 makes operand always satisfied
- Importance weight 1.0 leaves degree unchanged
- OWA with weights [1,0] equals max, [0,1] equals min
- OWA with equal weights equals average
- All error cases throw with clear messages

## Package Structure

```
org.mvel3.imperfect/
├── BlendOperator.java           (public, @InfixOperator("blend"))
├── CompensatoryAndOperator.java (public, @InfixOperator("cand"))
└── FuzzyOps.java                (modified — add owa() method)

org.mvel3.imperfect/
└── FuzzyValue.java              (modified — add blend/cand static methods)
```

## References

- Mvel3Parser.g4:136 — named infix operator grammar rule
- InfixOperatorExpressionConverter.java — parses operator name + arguments
- InfixOperatorExpr.java — AST node with operator, arguments, left, right
- MVELToJavaRewriter.java:2963-2993 — infix operator dispatch
- MVELToJavaRewriter.java:3024-3046 — static infix rewrite (null-fills missing args)
- OperatorRegistry.java — annotation-driven registration
- OperatorDescriptor.java — method metadata with param indices
- FuzzyValue.java — target for direct API methods
- FuzzyOps.java — target for N-ary OWA
- mvel/mvel#651 — this issue
- mvel/mvel#648 — parent epic
