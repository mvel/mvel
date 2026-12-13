# Imperfect Reasoning Operators — Design Spec

**Issue:** mvel/mvel#611
**Depends on:** #577 (units), #602 (derived dimensions), #610 (fuzzy)
**Decisions:** `specs/issue-611-imperfect-reasoning/decisions.md` (D1–D13)

## Summary

MVEL3 gains general convention-based operator overloading and two new imperfect reasoning value types: `Probability` and `CertaintyFactor`. The OverloadRewriter is refactored from five hard-coded per-type handlers into a single convention-based resolver that discovers operator methods from type signatures. Existing types (Quantity, Point, UncertainQuantity, FuzzyValue) conform to the naming convention and require only targeted additions to work with the convention resolver (see §2 Type Migration Changes). BigDecimal retains its own handler due to MathContext injection.

This is layer 1 of a two-layer architecture. Layer 2 (follow-up epic) adds a shadow companion for property-level imperfect metadata on domain objects, `@Imperfect` annotation, `±` prefix for comparison operators, and multi-valued types (BeliefMass, EpistemicState).

## Architectural Context

### Compilation Pipeline

```
MVEL expression
  → ANTLR4 Parser (Mvel3Parser.g4)
  → ANTLR4 AST
  → Mvel3ToJavaParserVisitor (ANTLR → JavaParser AST)
  → MVELToJavaRewriter (type coercion, # tag rewriting, operator rewriting)
      ├── OverloadRewriter (operator dispatch: +, -, *, /, &&, ||, ==, <, >)
      └── HashTagExpr handling (# modifier dispatch)
  → CompilationUnitGenerator → KieMemoryCompiler → bytecode
```

The OverloadRewriter intercepts `BinaryExpr` nodes during rewriting. When it recognises the left operand's type as operator-overloadable, it replaces the binary expression with a method call expression. The generated Java uses direct method calls — no virtual dispatch, no runtime reflection.

### Current OverloadRewriter (Before)

The constructor registers five hard-coded handlers:

```java
public OverloadRewriter(TranspilerContext context) {
    bigDecimalOverload();        // ~90 lines
    quantityOverload();          // ~55 lines
    pointOverload();             // ~30 lines
    uncertainQuantityOverload(); // ~40 lines
    fuzzyValueOverload();        // ~25 lines
}
```

Each handler: (1) registers a type-name key in the `overloads` map, (2) provides a `Function<Holder, Expression>` that switches on the operator, (3) generates a `MethodCallExpr`. The pattern is identical across all five — the differences are type names and method names.

The `overload()` method at line 410 looks up the left type's canonical name in the map:

```java
public Expression overload(ResolvedType subject, Expression left, Expression right,
                           BinaryExpr.Operator op, ResolvedType rightType) {
    String key = describe(subject);
    Function<Holder, Expression> overload = overloads.get(key);
    // strip generics fallback
    if (overload == null) {
        int idx = key.indexOf('<');
        if (idx > 0) overload = overloads.get(key.substring(0, idx));
    }
    if (overload != null) {
        return overload.apply(new Holder(left, right, op, needsCast, subject, rightType));
    }
    return null;
}
```

### Existing Imperfect Package

`org.mvel3.imperfect` contains:

| Class | Role |
|---|---|
| `FuzzyValue(double degree, String setName)` | Record with static `and`, `or`, `not` |
| `FuzzyOps` | Evaluates `Quantity#tag` → `FuzzyValue` via membership functions |
| `FuzzySetProvider` | Interface: `resolve(String setName) → MembershipFunction` |
| `MembershipFunction` | Interface: `evaluate(BigDecimal crispValue) → double` |
| `AbstractMembershipFunction` | Base: clamps to [0,1], delegates to `computeDegree(double)` |
| `TrapezoidalMembership` | 4-point trapezoidal membership function |
| `TriangularMembership` | 3-point triangular membership function |
| `GaussianMembership` | Gaussian curve membership function |
| `SigmoidMembership` | Sigmoid membership function |

FuzzyValue already follows the convention: static `and(FuzzyValue, FuzzyValue)`, `or(FuzzyValue, FuzzyValue)`, `not(FuzzyValue)`.

### InfixOperator SPI

Custom named operators (e.g., `combine`) use the existing `@InfixOperator` annotation:

```java
@InfixOperator(value = "combine", imperfect = true)
public class CertaintyFactorCombine {
    public static CertaintyFactor evaluate(@Left CertaintyFactor a, @Right CertaintyFactor b) {
        return CertaintyFactor.combine(a, b);
    }
}
```

This SPI handles operators that don't map to Java operator symbols. It is not changed by this spec.

## Design Decisions Summary

| # | Decision | Choice |
|---|----------|--------|
| D1 | Framework scope | General convention-based operator overloading |
| D2 | Naming convention | Java-style: `add`, `subtract`, `multiply`, `and`, `or`, `not` |
| D3 | Logical operators | `&&`/`||`/`!` dispatched by operand type, no prefix |
| D4 | Opt-in gate | Method signature only, no marker/annotation |
| D5 | Migration scope | All handlers except BigDecimal migrate to convention |
| D6 | Interpreted mode | Reflection + MethodHandle caching |
| D7 | Types shipped | Probability and CertaintyFactor |
| D8 | MVEL/Drools boundary | MVEL3 owns imperfect reasoning; Drools is formalism-agnostic |
| D9 | `#` syntax | Factory method: `probability(String)`, `certainty(String)` |
| D10 | `*` vs `&&` on Probability | Both valid, mathematically synonymous for independent events |
| D11 | Value model | Shadow companion architecture (layer 2, future) |
| D12 | Marginalization | Every imperfect type must define crisp reduction |
| D13 | `±` prefix | For comparison operators on shadowed properties (layer 2, future) |

## Layer 1 Deliverables

### 1. Convention-Based Operator Overloading

#### Convention Table

| Operator | Candidate Methods (tried in order) | Style | Existing Conformers |
|---|---|---|---|
| `+` | `add(T)`, `shift(T)` | instance | `Quantity.add`, `UncertainQuantity.add`, `Point.shift` |
| `-` | `subtract(T)`, `unshift(T)`, `distance(T)` | instance | `Quantity.subtract`, `Point.unshift`, `Point.distance` |
| `*` | `multiply(T, T)`, `multiplyBy(T)`, `multiply(T)` | static or instance | `Probability.multiply` (static), `Quantity.multiplyBy` (instance), `Quantity.multiply` (scalar) |
| `/` | `divideBy(T)`, `divide(T)` | instance | `Quantity.divideBy`, `Quantity.divide` |
| `&&` | `and(T, T)` | static | `FuzzyValue.and` |
| `\|\|` | `or(T, T)` | static | `FuzzyValue.or` |
| `!` (unary) | `not(T)` | static | `FuzzyValue.not` |
| `==`, `!=` | `compareTo(T)` | instance | `Comparable` |
| `<`, `>`, `<=`, `>=` | `compareTo(T)` | instance | `Comparable` |

The convention table lists candidate method **names** and their expected style (static/instance). `T` represents the method name pattern — the resolver discovers actual parameter type matches from method signatures at transpile time. For example, `multiply(T)` matches `Quantity.multiply(BigDecimal)` when the right operand is a `BigDecimal`, without encoding `BigDecimal` in the convention table.

The resolver supports both instance methods (`left.add(right)`) and static methods (`Type.and(left, right)`). Static is used for symmetric operations (logical AND/OR) where neither operand is privileged. Instance is used for asymmetric operations (arithmetic) where the left operand determines the result type. No return type constraint is imposed — the resolver matches on method name and parameter types only (e.g., `Point.distance(Point)` returns `Quantity`, not `Point`).

#### Method Resolution Algorithm

For each `BinaryExpr` where the left type is not primitive and not `String`:

1. **BigDecimal check** — if left type is `BigDecimal` or `BigInteger`, delegate to the retained BigDecimal handler.
2. **Convention lookup** — get the candidate method names for the operator from the convention table.
3. **Static method search** — for each candidate, check if the left type has a static method `candidate(LeftType, RightType)` or compatible overload. No return type constraint.
4. **Instance method search** — for each candidate, check if the left type has an instance method `candidate(RightType)` or compatible overload. No return type constraint.
5. **compareTo wrapping** — for comparison operators (`==`, `!=`, `<`, `>`, `<=`, `>=`), if a `compareTo()` call was generated in step 3/4, wrap with `... == 0`, `... != 0`, `... < 0`, `... > 0`, etc.
6. **Numeric comparison fallback** — for comparison operators where no match was found in steps 3/4 and the right operand is a numeric type: if the left type has a no-arg `toCrisp()` method returning a numeric type, generate `left.toCrisp() [op] right`. This is the marginalization contract (D12) applied to comparisons — imperfect types reduce to their crisp value for comparison with numeric thresholds.
7. **Error reporting** — if the left type declares convention methods for other operators (e.g., `add` for `+`) but none matched the requested operator, generate a diagnostic listing supported operators. Otherwise return null (expression passes through unrewritten).

Cross-type dispatch works through method overloading on the left type. The left type must declare methods for each supported right operand type — there is no implicit reverse dispatch. This avoids semantic traps where reversed operand order silently produces wrong results for non-commutative operations like subtraction and division.

Method resolution uses JavaParser's type solver (`ResolvedReferenceType.getDeclaredMethods()`) at transpile time. No runtime reflection, no annotation scanning.

#### Cross-Type Dispatch

The convention handles cross-type operators through method overloading on the left type:

| Expression | Left Type | Right Type | Resolved Method |
|---|---|---|---|
| `q1 + q2` | `Quantity<D>` | `Quantity<D>` | `Quantity.add(Quantity)` |
| `q + uq` | `Quantity<D>` | `UncertainQuantity<D>` | `Quantity.add(UncertainQuantity)` — promotes via `UncertainQuantity.exact(this)` internally |
| `q - uq` | `Quantity<D>` | `UncertainQuantity<D>` | `Quantity.subtract(UncertainQuantity)` — promotion preserves operand order |
| `uq + q` | `UncertainQuantity<D>` | `Quantity<D>` | `UncertainQuantity.add(Quantity)` — existing method |
| `p + q` | `Point<D>` | `Quantity<D>` | `Point.shift(Quantity)` via `+` → candidate `add`, `shift` |
| `p1 - p2` | `Point<D>` | `Point<D>` | `Point.distance(Point)` via `-` → candidate `subtract`, `distance` |
| `p1 > p2` | `Point<D>` | `Point<D>` | `Point.compareTo(Point)` → `... > 0` |
| `fv > 0.6` | `FuzzyValue` | `double` | `FuzzyValue.toCrisp()` → `fv.toCrisp() > 0.6` (numeric fallback) |
| `fv1 && fv2` | `FuzzyValue` | `FuzzyValue` | `FuzzyValue.and(FuzzyValue, FuzzyValue)` |
| `p1 && p2` | `Probability` | `Probability` | `Probability.and(Probability, Probability)` |

Cross-type dispatch requires the left type to declare the method. This is explicit and type-safe — no implicit reverse dispatch that could reverse operand order for non-commutative operations. For `Quantity`/`UncertainQuantity` interop, `Quantity` gains overloaded methods that promote to `UncertainQuantity` internally (see §Type Migration Changes below).

For `Point`, the convention table maps `-` to candidates `[subtract, unshift, distance]`. The resolver tries `subtract(Point)` first (no match), then `unshift(Point)` (no match), then `distance(Point)` (match). The method signatures on `Point` express the correct behavior without hard-coding.

#### Generated Code Examples

**Fuzzy AND (existing, migrated to convention):**

```mvel
temperature#hot && humidity#humid
```

Generated Java (unchanged from today):

```java
FuzzyValue.and(
    FuzzyOps.evaluate(temperature, climateProvider, "hot"),
    FuzzyOps.evaluate(humidity, climateProvider, "humid"))
```

**Quantity addition (existing, migrated to convention):**

```mvel
weight1 + weight2
```

Generated Java (unchanged):

```java
weight1.add(weight2)
```

**Probability multiplication (new):**

```mvel
var pFault = 0.8#probability;
var pSymptom = 0.9#probability;
var combined = pFault * pSymptom;
```

Generated Java:

```java
Probability pFault = probability("0.8");
Probability pSymptom = probability("0.9");
Probability combined = Probability.multiply(pFault, pSymptom);
```

**Certainty factor combination (new, via InfixOperator SPI):**

```mvel
var cf1 = 0.7#certainty;
var cf2 = 0.5#certainty;
var cfCombined = cf1 combine cf2;
```

Generated Java:

```java
CertaintyFactor cf1 = certainty("0.7");
CertaintyFactor cf2 = certainty("0.5");
CertaintyFactor cfCombined = CertaintyFactor.combine(cf1, cf2);
```

### 2. OverloadRewriter Refactoring

#### What Changes

The constructor drops four of five registration calls:

```java
public OverloadRewriter(TranspilerContext context) {
    // ...
    bigDecimalOverload();   // RETAINED — MathContext injection, null-safe comparisons
    // quantityOverload();          REMOVED — convention handles it
    // pointOverload();             REMOVED — convention handles it
    // uncertainQuantityOverload(); REMOVED — convention handles it
    // fuzzyValueOverload();        REMOVED — convention handles it
}
```

The `overload()` method gains a convention-based fallback after the map lookup fails:

```java
public Expression overload(ResolvedType subject, Expression left, Expression right,
                           BinaryExpr.Operator op, ResolvedType rightType) {
    // 1. Existing map lookup (BigDecimal/BigInteger only now)
    String key = describe(subject);
    Function<Holder, Expression> overload = overloads.get(key);
    if (overload == null) {
        int idx = key.indexOf('<');
        if (idx > 0) overload = overloads.get(key.substring(0, idx));
    }
    if (overload != null) {
        boolean needsCast = rightType != null && !subject.equals(rightType);
        return overload.apply(new Holder(left, right, op, needsCast, subject, rightType));
    }

    // 2. Convention-based resolution (NEW)
    return conventionResolve(subject, left, right, op, rightType);
}
```

The `conventionResolve()` method implements the algorithm from section 1.

#### What Stays

`bigDecimalOverload()` and `rewriteBigNumberOperator()` remain unchanged. BigDecimal has three quirks that convention can't express:

1. `MathContext.DECIMAL128` injection as extra argument to `multiply`/`divide`
2. Null-safe `compareTo` with ternary wrapping for relational operators
3. `BigDecimal × Quantity` special handling (access `siValue()` on the Quantity)

These are isolated in the BigDecimal handler and don't interact with the convention resolver.

#### Removed Code

| Method | Lines | Reason |
|---|---|---|
| `quantityOverload()` | 86–144 | Convention: `add`, `subtract`, `multiply`/`multiplyBy`, `divide`/`divideBy` |
| `pointOverload()` | 177–213 | Convention: `shift` (+), `unshift` (-Qty), `distance` (-Point) |
| `uncertainQuantityOverload()` | 223–263 | Convention: same methods as Quantity |
| `fuzzyValueOverload()` | 273–300 | Convention: `and`, `or`, `not` |
| `isPointType()` | 215–219 | No longer needed |
| `isUncertainQuantityType()` | 265–269 | No longer needed |
| `POINT_NAME`, `UNCERTAIN_QUANTITY_NAME`, `FUZZY_VALUE_NAME` | 175, 221, 271 | No longer needed |

**Retained (still needed by `bigDecimalOverload()`):**

| Method/Field | Lines | Reason |
|---|---|---|
| `isQuantityType()` | 146–150 | Called by `bigDecimalOverload()` for `BigDecimal × Quantity` special case |
| `QUANTITY_NAME` | 84 | Used by `isQuantityType()` |

Net: ~240 lines removed, ~80 lines added for `conventionResolve()`.

#### Currency Validation

The existing `quantityOverload()` includes compile-time validation for cross-currency arithmetic (e.g., `usd + eur` produces a transpile-time error with guidance to use `#` for explicit conversion). The convention resolver does not reproduce this AST-level analysis. Cross-currency arithmetic is still caught at runtime by `Quantity.add()` → `UnitType.validateAdd()` → `CurrencyMismatchException("Currency mismatch: USD and EUR — use CurrencyOps.convert()")`. The runtime message provides actionable guidance. The compile-time check was an ergonomic convenience — its loss is an accepted trade-off of the convention-based approach.

#### Convention-Aware Error Messages

When the convention resolver identifies that the left type declares convention methods for other operators but not the requested one, it generates a diagnostic rather than silently returning null. For example, `point1 * point2` produces:

```
Type Point does not support operator * — supported operators: + (shift), - (unshift/distance)
```

This is derived from the type's method signatures and the convention table — no domain-specific knowledge. If the left type has no convention methods at all, the resolver returns null and the expression passes through unrewritten (standard Java compilation applies).

#### Type Migration Changes

The following types gain methods or interfaces to work with the convention resolver:

**Quantity** — cross-type methods for `UncertainQuantity` interop:

```java
public UncertainQuantity<D> add(UncertainQuantity<D> other) {
    return UncertainQuantity.exact(this).add(other);
}
public UncertainQuantity<D> subtract(UncertainQuantity<D> other) {
    return UncertainQuantity.exact(this).subtract(other);
}
public UncertainQuantity<?> multiplyBy(UncertainQuantity<?> other) {
    return UncertainQuantity.exact(this).multiplyBy(other);
}
public UncertainQuantity<?> divideBy(UncertainQuantity<?> other) {
    return UncertainQuantity.exact(this).divideBy(other);
}
```

These methods promote the `Quantity` to an `UncertainQuantity` via the existing `exact()` factory, preserving operand order for non-commutative operations. The dependency from `Quantity` → `UncertainQuantity` creates a bidirectional dependency within the `org.mvel3.units` package:

- Pre-existing: `UncertainQuantity` → `Quantity` (constructors, `exact()`, `add(Quantity)`, etc.)
- New: `Quantity` → `UncertainQuantity` (the four cross-type methods above)

**Alternative considered — bridge class:** A `QuantityUncertaintyBridge` class could hold the cross-type methods, keeping `Quantity` and `UncertainQuantity` unidirectionally dependent. The convention resolver would need to discover methods on registered bridge types in addition to the left operand's own type. This is architecturally more complex with no concrete benefit for the current platform structure.

**Decision:** Direct methods on `Quantity`. Rationale: (1) both types are in the same package and will remain so — the platform has no current plans to separate `Quantity` and `UncertainQuantity` into different modules or packages; (2) the bridge class would require new convention resolver infrastructure (bridge type registry) for a speculative future concern; (3) the bidirectional dependency is semantically honest — Quantity and UncertainQuantity are complementary representations of the same physical concept and should be in the same compilation unit.

SETTLED: `Quantity` and `UncertainQuantity` remain in the same package (`org.mvel3.units`) and may depend on each other. (from R2-05)

**Point** — `Comparable` implementation:

```java
public record Point<D extends Dimension>(...) implements Comparable<Point<D>> {
    @Override
    public int compareTo(Point<D> other) {
        return siValue.compareTo(other.siValue);
    }
}
```

**UncertainQuantity** — `Comparable` implementation:

```java
public record UncertainQuantity<D extends Dimension>(...) implements Comparable<UncertainQuantity<D>> {
    @Override
    public int compareTo(UncertainQuantity<D> other) {
        return siValue.compareTo(other.siValue);
    }
}
```

Both delegate to `BigDecimal.compareTo()` on `siValue`, matching the existing `rewriteCompareTo()` semantics. For `UncertainQuantity`, this compares central values only (ignoring uncertainty), which is the existing behavior.

**Note — compareTo/equals inconsistency (intentional, documented):** These implementations are intentionally inconsistent with `equals()` in the same way as `java.math.BigDecimal` (where `1.0` and `1.00` are `compareTo == 0` but `equals == false`). Java records auto-generate `equals()` using all fields; `compareTo` here compares `siValue` only. Specifically:
- `UncertainQuantity(1.0, 0.1, kg)` and `UncertainQuantity(1.0, 0.5, kg)` have `compareTo == 0` but `equals == false`.
- `Point(100.0, km)` and `Point(100.0, m)` have `compareTo == 0` but `equals == false` (same SI value, different display units).

**Consequence:** Do NOT use these types as keys in `TreeMap`/`TreeSet` — the comparator treats physically equivalent values as the same key regardless of uncertainty or display unit. Use `HashMap`/`HashSet` (which use `equals`/`hashCode`) when distinct instances must be preserved. This restriction must be noted in the Javadoc for each `compareTo` implementation. The semantics match what `rewriteCompareTo()` already did — this is not a regression, it is making the existing behavior explicit on the type itself.

**FuzzyValue** — `toCrisp()` method (D12 marginalization contract):

```java
public double toCrisp() {
    return degree;
}
```

This enables the numeric comparison fallback: `fv > 0.6` generates `fv.toCrisp() > 0.6`, matching the existing `fuzzyValueOverload()` behavior that extracts `degree()` for comparison with numeric values.

#### UnaryExpr Handling

The `!` operator on FuzzyValue is currently handled in `MVELToJavaRewriter` at line 627–642 with a hard-coded check for `org.mvel3.imperfect.FuzzyValue`. This changes to a convention check: if the operand type has `static T not(T)`, generate `Type.not(operand)`.

### 3. Probability Value Type

```java
package org.mvel3.imperfect;

public record Probability(double value) implements Comparable<Probability> {

    public Probability {
        if (!(value >= 0.0 && value <= 1.0)) {
            throw new IllegalArgumentException(
                "Probability must be in [0.0, 1.0], got: " + value);
        }
    }

    // --- Factory methods for # syntax ---
    public static Probability probability(String v) {
        return new Probability(Double.parseDouble(v));
    }

    public static Probability probability(double v) {
        return new Probability(v);
    }

    // --- Convention methods for operator overloading ---

    // && — joint probability for independent events: P(A∧B) = P(A)·P(B)
    public static Probability and(Probability a, Probability b) {
        return new Probability(a.value * b.value);
    }

    // || — union for independent events: P(A∨B) = P(A) + P(B) - P(A)·P(B)
    public static Probability or(Probability a, Probability b) {
        return new Probability(a.value + b.value - a.value * b.value);
    }

    // ! — complement: P(¬A) = 1 - P(A)
    public static Probability not(Probability v) {
        return new Probability(1.0 - v.value);
    }

    // * — synonym for and() (D10: mathematically identical for independent events)
    public static Probability multiply(Probability a, Probability b) {
        return and(a, b);
    }

    // --- Marginalization contract (D12) ---
    public double toCrisp() {
        return value;
    }

    @Override
    public int compareTo(Probability other) {
        return Double.compare(this.value, other.value);
    }
}
```

### 4. CertaintyFactor Value Type

```java
package org.mvel3.imperfect;

public record CertaintyFactor(double cf) implements Comparable<CertaintyFactor> {

    public CertaintyFactor {
        if (!(cf >= -1.0 && cf <= 1.0)) {
            throw new IllegalArgumentException(
                "Certainty factor must be in [-1.0, 1.0], got: " + cf);
        }
    }

    // --- Factory methods for # syntax ---
    public static CertaintyFactor certainty(String v) {
        return new CertaintyFactor(Double.parseDouble(v));
    }

    public static CertaintyFactor certainty(double v) {
        return new CertaintyFactor(v);
    }

    // --- Convention methods for operator overloading ---

    // && — sequential conjunction: CF(A∧B) = min(CF_A, CF_B)
    public static CertaintyFactor and(CertaintyFactor a, CertaintyFactor b) {
        return new CertaintyFactor(Math.min(a.cf, b.cf));
    }

    // || — disjunction: CF(A∨B) = max(CF_A, CF_B)
    public static CertaintyFactor or(CertaintyFactor a, CertaintyFactor b) {
        return new CertaintyFactor(Math.max(a.cf, b.cf));
    }

    // ! — negation
    public static CertaintyFactor not(CertaintyFactor v) {
        return new CertaintyFactor(-v.cf);
    }

    // combine — MYCIN evidence aggregation (NOT AND/OR — aggregates independent rules)
    public static CertaintyFactor combine(CertaintyFactor a, CertaintyFactor b) {
        double x = a.cf, y = b.cf;
        if (x >= 0 && y >= 0) {
            return new CertaintyFactor(x + y * (1 - x));
        }
        if (x <= 0 && y <= 0) {
            return new CertaintyFactor(x + y * (1 + x));
        }
        // Mixed sign: undefined when min(|x|, |y|) == 1.0 (denominator = 0)
        double minAbs = Math.min(Math.abs(x), Math.abs(y));
        if (minAbs >= 1.0) {
            throw new IllegalArgumentException(
                "combine is undefined when opposite-sign certainty factors both have |CF| = 1.0 — "
                + "the denominator (1 - min(|CF_a|, |CF_b|)) would be zero or negative");
        }
        return new CertaintyFactor((x + y) / (1 - minAbs));
    }

    // --- Marginalization contract (D12) ---
    public double toCrisp() {
        return cf;
    }

    @Override
    public int compareTo(CertaintyFactor other) {
        return Double.compare(this.cf, other.cf);
    }
}
```

#### InfixOperator for `combine`

```java
package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "combine", imperfect = true)
public class CertaintyFactorCombine {
    public static CertaintyFactor evaluate(@Left CertaintyFactor a,
                                            @Right CertaintyFactor b) {
        return CertaintyFactor.combine(a, b);
    }
}
```

Registered via `MVELBuilder.addOperator(CertaintyFactorCombine.class)`.

### 5. `#` Syntax Resolution

The `#` dispatch pipeline in `MVELToJavaRewriter` (lines 232–346) already handles this case. For `0.8#probability`:

1. The expression `0.8` is a `DoubleLiteralExpr`.
2. The tag is `probability`.
3. Priority 1 (currency exchange): not applicable — inner type is not `Quantity<Currency>`.
4. Priority 2 (resolved static method): `probability` is in `resolvedStaticMethods` (from `import static org.mvel3.imperfect.Probability.*`).
5. `extractHashTagArg` converts the `DoubleLiteralExpr` to a `StringLiteralExpr("0.8")`.
6. Generated: `probability("0.8")` → `Probability.probability("0.8")`.

For variable usage (`pValue#probability` where `pValue` is a `double`):
- `extractHashTagArg` returns the variable expression as-is.
- The resolver needs `probability(double)` overload.
- Generated: `probability(pValue)`.

No changes to `MVELToJavaRewriter` are needed. The factory methods on `Probability` and `CertaintyFactor` conform to the existing dispatch pipeline.

### 6. Interpreted Mode

The interpreter (`Mvel3InterpreterVisitor`) currently has hard-coded `instanceof FuzzyValue` checks at lines 259–274 for `&&`/`||` and at line 512 for `!`. These are replaced with convention-based method discovery that covers **all** convention operators, not just logical ones.

#### Cache Key Design

The convention cache uses separate key types for binary and unary operators:

```java
// Binary: three-way key handles overloaded methods (e.g. Quantity.add(Quantity) vs Quantity.add(UncertainQuantity))
record ConventionCacheKey(Class<?> leftType, String methodName, Class<?> rightType) {}
private final ConcurrentHashMap<ConventionCacheKey, MethodHandle> operatorMethodCache =
    new ConcurrentHashMap<>();

// Unary: two-way key — no right operand
record UnaryConventionKey(Class<?> operandType, String methodName) {}
private final ConcurrentHashMap<UnaryConventionKey, MethodHandle> unaryMethodCache =
    new ConcurrentHashMap<>();
```

A two-way `(leftClass, name)` key for binary operators would cache only the first-matched overload and produce `ClassCastException` when the other overload is needed at runtime (e.g., caching `Quantity.add(Quantity)` on first access, then failing when `Quantity.add(UncertainQuantity)` is needed).

#### Binary Operators (`&&`, `||`, `+`, `-`, `*`, `/`)

```java
// Logical AND — same pattern for ||:
case "&&" -> {
    ConventionCacheKey key = new ConventionCacheKey(left.getClass(), "and", right.getClass());
    MethodHandle andMethod = operatorMethodCache.computeIfAbsent(key,
        k -> resolveHandle(k.leftType(), k.methodName(), k.rightType()));
    if (andMethod != null) yield andMethod.invoke(left, right);
    yield toBoolean(left) && toBoolean(visit(ctx.expression(1)));
}

// Arithmetic — same pattern for -, *, /:
case "+" -> {
    ConventionCacheKey key = new ConventionCacheKey(left.getClass(), "add", right.getClass());
    MethodHandle addMethod = operatorMethodCache.computeIfAbsent(key,
        k -> resolveHandle(k.leftType(), k.methodName(), k.rightType()));
    if (addMethod != null) yield addMethod.invoke(left, right);
    yield ArithmeticOps.add(left, right);
}
```

`resolveHandle()` probes the class's declared methods using `MethodHandles.lookup().findVirtual()` / `findStatic()` for the specific `(leftType, methodName, rightType)` combination. Returns `null` if no matching method exists, allowing the caller to fall through to the existing `ArithmeticOps` path.

#### Unary Operator (`!`)

The existing hard-coded `instanceof FuzzyValue` branch at line 512 is replaced with convention discovery:

```java
case "!" -> {
    UnaryConventionKey key = new UnaryConventionKey(value.getClass(), "not");
    MethodHandle notMethod = unaryMethodCache.computeIfAbsent(key,
        k -> resolveStaticHandle(k.operandType(), k.methodName()));
    if (notMethod != null) yield notMethod.invoke(value);
    yield !toBoolean(value);
}
```

`resolveStaticHandle()` looks up `static T not(T)` on the operand's class via `MethodHandles.lookup().findStatic()`. All convention unary operators are static (convention table: `not(T)` — static style). Types without a convention `not` method return `null`, falling through to `!toBoolean(value)`.

This handles all three current and new imperfect types:
- `!fuzzyValue` → `FuzzyValue.not(fv)` (existing, now via cache)
- `!prob` → `Probability.not(prob)` (new)
- `!cf` → `CertaintyFactor.not(cf)` (new)

Boolean expressions on non-convention types (`!someBoolean`) continue to work via the `!toBoolean(value)` fallback.

#### Comparison Operators

`ArithmeticOps.intCompare()` already has a `Comparable` fallback that handles types implementing `Comparable` (Probability, CertaintyFactor, FuzzyValue, and now Point and UncertainQuantity). No additional convention handling is needed for comparisons. For `toCrisp()` comparisons with numeric values, the convention cache checks for a `toCrisp` method and extracts the crisp value before comparing.

Builder registration can optionally pre-populate both caches for known types.

### 7. FuzzyValue Migration

`FuzzyValue` already has static `and(FuzzyValue, FuzzyValue)`, `or(FuzzyValue, FuzzyValue)`, `not(FuzzyValue)`. The convention resolver discovers these methods automatically when the hard-coded `fuzzyValueOverload()` is removed.

One change to `FuzzyValue` is required: add `toCrisp()` to satisfy the marginalization contract (D12) and enable the numeric comparison fallback (see §Type Migration Changes). Without this, `fv > 0.6` would fail — the existing handler extracts `degree()` for numeric comparison, and the convention resolver uses `toCrisp()` uniformly across all imperfect types.

FuzzyValue already implements `Comparable<FuzzyValue>` with a `compareTo(FuzzyValue)` method. The convention resolver discovers it via the `Comparable` interface — no changes needed for FuzzyValue-vs-FuzzyValue comparisons.

The `FuzzyValue` overload in `OverloadRewriter` (lines 271–300) is deleted. The convention resolver produces identical generated code: `FuzzyValue.and(left, right)` for logical operators, `fv.compareTo(other) > 0` for FuzzyValue-vs-FuzzyValue comparisons, and `fv.toCrisp() > 0.6` for numeric threshold comparisons.

## Syntax Examples

### Probability

```mvel
import static org.mvel3.imperfect.Probability.*;

var pFault = 0.8#probability;           // Probability(0.8)
var pSymptom = 0.9#probability;         // Probability(0.9)
var pBoth = pFault * pSymptom;          // Probability(0.72) — multiply
var pBoth2 = pFault && pSymptom;        // Probability(0.72) — and (synonym)
var pEither = pFault || pSymptom;       // Probability(0.98) — or
var pNotFault = !pFault;                // Probability(0.2)  — not
var isCertain = pBoth > 0.5#probability; // true — compareTo
```

**Independence assumption:** `&&` and `*` on `Probability` compute `P(A)·P(B)`, which is valid **only for independent events**. For conditional probability (P(A|B) ≠ P(A)·P(B)), use `bayes()` (layer 2). This is an inherent limitation of layer 1's scope — the operator names follow the convention table (`&&` → `and`, `*` → `multiply`), and the mathematical meaning is determined by the type's method implementation, not the operator symbol.

### CertaintyFactor

```mvel
import static org.mvel3.imperfect.CertaintyFactor.*;

var cf1 = 0.7#certainty;               // CertaintyFactor(0.7)
var cf2 = 0.5#certainty;               // CertaintyFactor(0.5)
var cfBoth = cf1 && cf2;               // CertaintyFactor(0.5) — min (conjunction)
var cfEither = cf1 || cf2;             // CertaintyFactor(0.7) — max (disjunction)
var cfCombined = cf1 combine cf2;      // CertaintyFactor(0.85) — MYCIN combination
var cfNeg = !cf1;                      // CertaintyFactor(-0.7) — negation
```

### Mixed with Fuzzy (existing)

```mvel
import static org.mvel3.imperfect.FuzzyValue.*;
import static org.mvel3.imperfect.Probability.*;

var hotness = temperature#hot;          // FuzzyValue — existing path
var pFault = 0.8#probability;           // Probability — new path

// Type safety: cannot mix formalisms
// hotness && pFault  → compile error: no and(FuzzyValue, Probability) method
```

### Drools Integration

```drl
rule "Diagnose with confidence"
when
    $s : Symptom(fever#hot > 0.6)                 // fuzzy threshold → boolean
    $e : Evidence(type == "cough")
then
    insert(new Diagnosis("flu", 0.7#certainty));   // fact carries CF as typed field
end

rule "Confirm with test result"
when
    $d : Diagnosis(name == "flu")
    $t : TestResult(positive == true)
then
    modify($d) { confidence = confidence combine 0.5#certainty }  // MYCIN combination
end
```

## Testing Strategy

### Unit Tests

Each value type gets a test class following `FuzzyValueTest` as the template:

**`ProbabilityTest`:**
- `and()` — verify P(A)·P(B) for independent events
- `or()` — verify P(A)+P(B)-P(A)·P(B)
- `not()` — verify 1-P(A)
- `multiply()` — verify synonym for `and()`
- Boundary values: 0.0, 1.0, edge cases
- Invalid construction: values outside [0,1] throw

**`CertaintyFactorTest`:**
- `and()` — verify min(CF_A, CF_B)
- `or()` — verify max(CF_A, CF_B)
- `not()` — verify negation
- `combine()` — MYCIN combination for all three branches (both positive, both negative, mixed)
- `combine()` degenerate — verify `combine(CF(1.0), CF(-1.0))` throws `IllegalArgumentException`
- Boundary values: -1.0, 0.0, 1.0
- Invalid construction: values outside [-1,1] throw
- NaN guard: `new CertaintyFactor(Double.NaN)` throws `IllegalArgumentException`

### Transpiler Tests

Extend `MVELTranspilerTest` (or add `ImperfectTranspilerTest` implementing `TranspilerTest`):

- `0.8#probability` → verify generated `probability("0.8")`
- `prob1 && prob2` → verify generated `Probability.and(prob1, prob2)`
- `prob1 * prob2` → verify generated `Probability.multiply(prob1, prob2)`
- `!prob` → verify generated `Probability.not(prob)`
- `prob1 > prob2` → verify generated compareTo chain
- `cf1 combine cf2` → verify generated `CertaintyFactor.combine(cf1, cf2)` via InfixOperator SPI
- `fv > 0.6` → verify generated `fv.toCrisp() > 0.6` (not `fv.degree() > 0.6` — exercises the numeric comparison fallback, not the degree() path)

### Compiler Tests (End-to-End)

Extend `MVELCompilerTest` or add `ImperfectCompilerTest`:

- Full compile-and-execute across MAP, LIST, POJO context types
- Probability arithmetic produces correct values
- CertaintyFactor combination matches MYCIN rules
- Type safety: mixing formalisms (`Probability && FuzzyValue`) is a compile error
- `#` syntax with literals and variables

### Convention Migration Tests

Verify that existing tests still pass after the OverloadRewriter refactoring:

- `FuzzyTest` — all existing fuzzy tests pass with convention resolver
- `QuantityTest` — all quantity arithmetic passes
- `UncertainQuantityTest` — uncertainty propagation passes
- `ArithmeticTest` — BigDecimal arithmetic unchanged
- `MVELCompilerTest` — full regression suite

### New Cross-Type and Comparison Tests

New behaviors introduced by this spec that require dedicated test coverage:

**Quantity/UncertainQuantity cross-type (`QuantityUncertaintyMixedTest` or extend `QuantityTest`):**
- `q + uq` → result equals `uq.add(UncertainQuantity.exact(q))` — verify operand order preserved
- `q - uq` → result equals `UncertainQuantity.exact(q).subtract(uq)` — verify sign is correct (not reversed)
- `q * uq` → result equals `uq.multiplyBy(UncertainQuantity.exact(q))`
- `q / uq` → result equals `UncertainQuantity.exact(q).divideBy(uq)`

**Comparison operators (extend `PointTest`, `UncertainQuantityTest`):**
- `point1 > point2` — via new `Comparable` implementation
- `point1 == point2` — via compareTo wrapping
- `uq1 < uq2` — central value comparison only
- `uq1 == uq2` — compareTo == 0 does NOT imply equals (verify with different uncertainties)

**Interpreted mode (extend interpreter tests):**
- `prob * prob2` in interpreted mode → verify convention cache dispatches to `Probability.multiply`
- `q + uq` in interpreted mode → verify three-way cache key selects correct overload
- `fv > 0.6` in interpreted mode → verify `toCrisp()` path

## Layer 2 — Future Work (Tracked)

The following are explicitly out of scope for #611 but inform layer 1 design.

**#611 scope decision:** Issue #611 covers the layer 1 deliverables defined in this spec (convention resolver, Probability, CertaintyFactor, type migrations). It will remain open until all layer 1 deliverables are merged to main. Before #611 is closed, the five layer 2 issues listed below **MUST** be created with references back to #611. This is a gate condition for closing #611.

**Layer 2 issues to file (before closing #611):**

- **Dempster-Shafer BeliefMass** — to be filed as a child of #611's layer 2 epic: `BeliefMass(double[] masses, String[] hypotheses)` value type for Dempster-Shafer belief functions
- **Conditional Bayesian updating** — to be filed: `bayes()` operator/function for P(A|B) ≠ P(A)·P(B); complements `&&`/`*` which handle independent events only
- **Multi-valued epistemic types** — to be filed: `EpistemicState(known, ambiguous, notKnown, unknowable)` for multi-valued classification; needs own design pass
- **Shadow companion architecture** — to be filed: `@Imperfect` annotation, generated shadow companion for per-property imperfect metadata on domain POJOs
- **`±` prefix operators** — to be filed: comparison operators on shadowed imperfect properties returning degrees instead of booleans

**Shadow companion architecture (D11).** Domain classes annotated with `@Imperfect(certainty = true)` get a generated shadow companion that holds imperfect degrees per property. The POJO holds crisp values; the shadow holds degrees. `diagnosis.name#cf → 0.7` accesses the shadow. This also disambiguates Java's null: "never set" vs "explicitly null" vs "unknown" vs "unknowable" — per property. Shadow fields can be mapped to marginalised outputs from Bayesian junction trees.

**`±` prefix for comparison operators (D13).** `diagnosis1.name ±== diagnosis2.name` returns an imperfect degree instead of boolean, factoring in both operands' uncertainty. Needed because comparison operators on shadowed properties have the same operand types (String) for both crisp and imperfect results — the type alone can't disambiguate.

**Marginalization (D12).** Every imperfect type defines `toCrisp()` (included in layer 1 types). The shadow uses this to sync the POJO's crisp value when the distribution changes. Probability distribution → MAP, BeliefMass → highest-belief hypothesis.

**Multi-valued types.** `BeliefMass(double[] masses, String[] hypotheses)` for Dempster-Shafer belief functions. `EpistemicState(double known, double ambiguous, double notKnown, double unknowable)` for multi-valued epistemic classification. These need their own design pass due to fundamentally different internal representations.

**`bayes()`.** Explicit Bayesian updating for conditional probability (P(A|B) ≠ P(A)·P(B)). Deferred as a follow-up — `*`/`&&` on Probability handles the independent case only.

**Ordered property literals.** For performance at Drools scale, shadow properties should use ordinal-based array lookups or switch dispatch rather than string-keyed maps.

## References

- [Issue #611](https://github.com/mvel/mvel/issues/611) — imperfect reasoning operators
- [Issue #577](https://github.com/mvel/mvel/issues/577) — unit-aware quantities (closed)
- [Issue #602](https://github.com/mvel/mvel/issues/602) — derived dimension algebra (closed)
- [Issue #610](https://github.com/mvel/mvel/issues/610) — fuzzy membership values (closed)
- [Issue #608](https://github.com/mvel/mvel/issues/608) — currency with exchange-rate awareness (closed)
- `decisions.md` — D1–D13 decision records with alternatives and rationale
- `explorations/D1-exploration.md` — first-principles analysis of 6 architectural approaches
- `explorations/D1-debate/` — advocate position papers for Approaches F, G, H
- `explorations/D3-prefix-analysis.md` — ±&& vs plain && adversarial analysis
- `explorations/operator-overloading-prior-art.md` — Kotlin, Ceylon, Groovy, Scala comparison
- `OverloadRewriter.java` — the class being refactored
- `FuzzyValue.java`, `FuzzyOps.java` — existing convention-conforming imperfect type
- `Quantity.java`, `Point.java`, `UncertainQuantity.java` — existing convention-conforming types
