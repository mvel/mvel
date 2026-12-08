# Points vs Quantities Type System — Design Spec

**Issue:** mvel/mvel#603
**Date:** 2026-12-08
**Depends on:** #577 (unit-aware quantities), #602 (derived dimension algebra)

## Summary

Add compile-time type safety for the affine/vector space distinction in
MVEL3's unit system. `Point<D>` represents a position on a measurement
scale (20°C, a timestamp, a coordinate). `Quantity<D>` represents a
displacement or amount (Δ5°C, a duration, a distance). The transpiler
enforces the arithmetic rules of affine spaces — `Point + Point` is a
compile error, `Point - Point` produces a `Quantity`.

No existing language enforces this at compile time with clean syntax.
Wolfram Language has the semantics but enforces at runtime. C++ mp-units
has compile-time safety but buries it in template syntax. MVEL3's
transpiler architecture enables both: clean expression syntax with
compile-time enforcement, generating correct typed Java code.

## Design Principles

1. **Two types, one mathematics.** Points and Quantities are the two
   objects of an affine space. Two Java types map directly to the
   mathematics. The type system IS the enforcement.
2. **Common case is clean.** Temperature readings (Points) and durations
   (Quantities) are the common cases. The bare alias returns the natural
   default. The uncommon case uses `#delta` or `#point`.
3. **Modifiers are aliases.** `delta()` and `point()` are imported static
   methods, not language keywords. Same mechanism as unit aliases, same
   import system, same type safety. Fully extensible by host applications.
4. **Standard Java mechanisms.** Everything resolves to Java types and
   method calls. No runtime reflection, no magic strings.
5. **Pre-release — no backward compat.** Existing call sites update freely.

## Prior Art

| System | Mechanism | Compile-time | Syntax |
|--------|-----------|-------------|--------|
| Wolfram Language | Unit strings: `DegreesCelsius` vs `DegreesCelsiusDifference` | No (runtime) | `Quantity[20, "DegreesCelsius"]` |
| C++ mp-units | Class templates: `quantity` vs `quantity_point` | Yes | `delta<deg_C>(3)` / `point<deg_C>(20)` |
| Python Pint | Unit names: `degC` vs `delta_degC` | No (runtime) | `Q_(20, 'degC')` |
| R units | No distinction | — | Warns: "convert to Kelvin" |
| **MVEL3** | **Record types: `Point<D>` vs `Quantity<D>`** | **Yes (transpiler)** | **`20celsius` / `20celsius#delta`** |

MVEL3's advantage: transpiler-time enforcement with expression-language
syntax. No template noise, no string-based unit names, no runtime-only
checks.

## The Affine Space

Every measurement dimension has two mathematical spaces:

- **Affine space** — the set of positions (Points). Has no natural zero.
  20°C is a position on the temperature scale. Monday is a position in
  the week.
- **Vector space** — the set of displacements (Quantities). Has a natural
  zero. Δ5°C is a temperature change. 2 days is a duration.

The arithmetic rules follow from the mathematics:

| Operation | Result | Example |
|-----------|--------|---------|
| `Point - Point` | `Quantity` | `Wednesday - Monday = 2 days` |
| `Point + Quantity` | `Point` | `Monday + 2 days = Wednesday` |
| `Point - Quantity` | `Point` | `Wednesday - 2 days = Monday` |
| `Quantity + Quantity` | `Quantity` | `2 days + 3 days = 5 days` |
| `Quantity - Quantity` | `Quantity` | `5 days - 2 days = 3 days` |
| `Quantity × Quantity` | `Quantity` | `5m × 2m = 10m²` |
| `Quantity × scalar` | `Quantity` | `5m × 3 = 15m` |
| `Quantity / Quantity` | `Quantity` | `10m / 2s = 5m/s` |
| `Quantity / scalar` | `Quantity` | `10m / 2 = 5m` |
| **`Point + Point`** | **compile error** | `Monday + Wednesday` = ??? |
| **`Point × anything`** | **compile error** | `20°C × 3` = ??? |
| **`Point / anything`** | **compile error** | `20°C / 2` = ??? |

## Conversion Semantics

The two types convert differently. This is the core reason two types exist.

**Point** (position on a scale): apply factor AND offset.
```
Point.siValue = raw × siFactor + siOffset
```

**Quantity** (displacement): apply factor ONLY.
```
Quantity.siValue = raw × siFactor
```

Examples:
```
Point.of("20", celsius)     →  20 × 1 + 273.15 = 293.15K   (the temperature 20°C)
Quantity.of("20", celsius)  →  20 × 1           = 20K       (a difference of 20°C)

Point.of("68", fahrenheit)  →  68 × 5/9 + 255.37 = 293.15K  (68°F = 20°C)
Quantity.of("36", fahrenheit) → 36 × 5/9          = 20K      (Δ36°F = Δ20°C)
```

For units with `siOffset = 0` (metres, seconds, kelvin), both formulas
produce the same result. The distinction is invisible for linear units,
which is physically correct — there is no difference between "the 5m mark"
and "a distance of 5m" when the origin is at zero.

### Bug fix: current Quantity.of()

The current `Quantity.of()` applies offset:
```java
BigDecimal si = raw.multiply(unit.siFactor()).add(unit.siOffset());
```

This is Point conversion, not Quantity conversion. It is a latent bug —
invisible for temporal units (siOffset = 0) but incorrect for temperature
units added in #601. The fix removes `siOffset` from `Quantity.of()`.

All existing callers use temporal units with zero offset, so the fix is
source-compatible.

## Point Record

New record type, parallel to `Quantity<D>`:

```java
public record Point<D extends Dimension>(
        BigDecimal siValue, UnitType<D> unit, DimensionVector dims) {

    public Point {
        Objects.requireNonNull(dims, "dims must not be null");
    }

    public static <D extends Dimension> Point<D> of(String value, UnitType<D> unit) {
        BigDecimal raw = new BigDecimal(value);
        BigDecimal si = raw.multiply(unit.siFactor()).add(unit.siOffset());
        return new Point<>(si, unit, unit.dimensionVector());
    }

    public static <D extends Dimension> Point<D> of(BigDecimal value, UnitType<D> unit) {
        BigDecimal si = value.multiply(unit.siFactor()).add(unit.siOffset());
        return new Point<>(si, unit, unit.dimensionVector());
    }

    // Point - Point = Quantity (displacement between two positions)
    public Quantity<D> distance(Point<D> other) {
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new Quantity<>(siValue.subtract(other.siValue), unit, dims);
    }

    // Point + Quantity = Point (shift position by displacement)
    public Point<D> shift(Quantity<D> displacement) {
        if (!dims.equals(displacement.dims())) {
            throw new DimensionMismatchException(dims, displacement.dims());
        }
        return new Point<>(siValue.add(displacement.siValue()), unit, dims);
    }

    // Point - Quantity = Point (shift position backwards)
    public Point<D> unshift(Quantity<D> displacement) {
        if (!dims.equals(displacement.dims())) {
            throw new DimensionMismatchException(dims, displacement.dims());
        }
        return new Point<>(siValue.subtract(displacement.siValue()), unit, dims);
    }

    // Extract the raw value in a target unit
    public BigDecimal in(UnitType<D> targetUnit) {
        return siValue.subtract(targetUnit.siOffset())
                .divide(targetUnit.siFactor(), MathContext.DECIMAL128);
    }

    @Override
    public String toString() {
        return "Point[" + siValue + " " + unit.getClass().getSimpleName() + "]";
    }
}
```

**Key design decisions:**

1. **Same record shape as Quantity.** Both carry `siValue`, `unit`, `dims`.
   The difference is in the factory method (offset application) and the
   available operations (no `add`, `multiply`, `multiplyBy`).

2. **`distance()` for Point - Point.** Named to reflect the geometric
   meaning: the distance (displacement) between two points.

3. **`shift()` / `unshift()` for Point ± Quantity.** Named to reflect
   the geometric meaning: shifting a position by a displacement.

4. **No arithmetic methods for Point + Point.** The method simply does not
   exist. Attempting `p1.add(p2)` is a compile error because `Point` has
   no `add(Point)` method. The transpiler's OverloadRewriter generates
   the correct method call — or emits a compile error if no valid
   operation exists.

## Comparison Operators

Points support comparison — "is 20°C hotter than 15°C?" is physically
meaningful. The OverloadRewriter handles these for both Point and Quantity:

| Expression | Lowered to | Return |
|-----------|-----------|--------|
| `Point == Point` | `p1.siValue().compareTo(p2.siValue()) == 0` | `boolean` |
| `Point != Point` | `p1.siValue().compareTo(p2.siValue()) != 0` | `boolean` |
| `Point > Point` | `p1.siValue().compareTo(p2.siValue()) > 0` | `boolean` |
| `Point >= Point` | `p1.siValue().compareTo(p2.siValue()) >= 0` | `boolean` |
| `Point < Point` | `p1.siValue().compareTo(p2.siValue()) < 0` | `boolean` |
| `Point <= Point` | `p1.siValue().compareTo(p2.siValue()) <= 0` | `boolean` |

Comparison between Point and Quantity is a compile error — comparing a
position to a displacement is meaningless.

Quantity comparisons follow the same pattern (already supported by the
existing BigDecimal-style `compareTo` lowering, extended to Quantity's
`siValue()`).

## Quantity Changes

### Remove siOffset from Quantity.of()

```java
// Before (incorrect — applies offset)
public static <D extends Dimension> Quantity<D> of(String value, UnitType<D> unit) {
    BigDecimal raw = new BigDecimal(value);
    BigDecimal si = raw.multiply(unit.siFactor()).add(unit.siOffset());
    return new Quantity<>(si, unit, unit.dimensionVector());
}

// After (correct — displacement, no offset)
public static <D extends Dimension> Quantity<D> of(String value, UnitType<D> unit) {
    BigDecimal raw = new BigDecimal(value);
    BigDecimal si = raw.multiply(unit.siFactor());
    return new Quantity<>(si, unit, unit.dimensionVector());
}
```

Same change for `Quantity.of(BigDecimal, UnitType)`.

### Fix Quantity.in()

The current `Quantity.in()` subtracts offset:
```java
return siValue.subtract(targetUnit.siOffset()).divide(targetUnit.siFactor(), ...);
```

After the `of()` fix, `Quantity.siValue` is a pure displacement (no offset
baked in). The `in()` method must also drop the offset subtraction:
```java
return siValue.divide(targetUnit.siFactor(), MathContext.DECIMAL128);
```

`Point.in()` retains the offset subtraction — it needs to reverse the
full affine conversion.

### Existing Quantity operations unchanged

`add()`, `subtract()`, `multiply()`, `divide()`, `multiplyBy()`,
`divideBy()` remain exactly as implemented in #602. Cross-dimension
algebra operates on Quantities only — this is physically correct
(you can multiply displacements but not positions).

## Space Modifiers

### delta() and point()

Located in `org.mvel3.units.Spaces`:

```java
public class Spaces {
    public static <D extends Dimension> Quantity<D> delta(Point<D> p) {
        BigDecimal quantitySiValue = p.siValue().subtract(p.unit().siOffset());
        return new Quantity<>(quantitySiValue, p.unit(), p.dims());
    }

    public static <D extends Dimension> Point<D> point(Quantity<D> q) {
        BigDecimal pointSiValue = q.siValue().add(q.unit().siOffset());
        return new Point<>(pointSiValue, q.unit(), q.dims());
    }
}
```

**Conversion logic:**
- `delta(Point)`: subtracts the offset → converts position to displacement.
  `delta(Point("20", celsius))` → `293.15 - 273.15 = 20K` → `Quantity(20K)`.
- `point(Quantity)`: adds the offset → converts displacement to position.
  `point(Quantity("20", celsius))` → `20 + 273.15 = 293.15K` → `Point(293.15K)`.

For linear units (siOffset = 0), both are identity operations.

### Type safety via method signatures

The method signatures enforce composition rules:

| Expression | Resolution | Result |
|-----------|-----------|--------|
| `20celsius#delta` | `delta(Point<Temp>)` → `Quantity<Temp>` | ✓ |
| `5s#point` | `point(Quantity<Time>)` → `Point<Time>` | ✓ |
| `20celsius#delta#delta` | `delta(Quantity<Temp>)` → no overload | compile error |
| `5s#delta` | `delta(Quantity<Time>)` → no overload | compile error |
| `5s#point#delta` | `delta(point(Quantity<Time>))` → `Quantity<Time>` | ✓ |

No special validation needed — the Java type system does the enforcement.

### Extensibility

Domains can define custom modifiers using the same pattern:

```java
public class TemperatureModifiers {
    public static Quantity<Temperature> abs(Point<Temperature> p) {
        BigDecimal distance = p.siValue().abs();
        return new Quantity<>(distance, p.unit(), p.dims());
    }
}
```

```mvel
import static com.acme.units.TemperatureModifiers.*;
20celsius#abs   // → abs(celsius("20")) → Quantity<Temperature>
```

## Alias Conventions

Each unit alias returns its dimension's natural default space. The return
type of the static method IS the declaration — no annotations needed.

### Temperature aliases (default = Point)

```java
public class TemperatureUnits {
    public static Point<Temperature> K(String v) { return Point.of(v, new Kelvin()); }
    public static Point<Temperature> celsius(String v) { return Point.of(v, new Celsius()); }
    public static Point<Temperature> fahrenheit(String v) { return Point.of(v, new Fahrenheit()); }
}
```

```mvel
import static org.mvel3.units.temperature.TemperatureUnits.*;
import static org.mvel3.units.Spaces.*;

20celsius              // → Point<Temperature>     "it's 20°C"
20celsius#delta        // → Quantity<Temperature>   "a change of 20°C"
68fahrenheit           // → Point<Temperature>     "it's 68°F"
68fahrenheit#delta     // → Quantity<Temperature>   "a change of 68°F"
```

### Temporal aliases (default = Quantity, unchanged)

```java
public class TemporalUnits {
    public static Quantity<Time> s(String v) { ... }   // unchanged
    public static Quantity<Time> ms(String v) { ... }  // unchanged
    public static Quantity<Time> h(String v) { ... }   // unchanged
}
```

```mvel
5s                     // → Quantity<Time>   "5 seconds of duration"
5s#point               // → Point<Time>     "5 seconds from epoch"
```

### Future dimensions

New dimensions follow the same pattern. The domain author decides the
natural default:

```java
// Length: default = Quantity (distances are the common case)
public class LengthUnits {
    public static Quantity<Length> m(String v) { ... }
    public static Quantity<Length> ft(String v) { ... }
}

// Altitude: default = Point (positions on the altitude scale)
public class AltitudeUnits {
    public static Point<Altitude> masl(String v) { ... }  // metres above sea level
}
```

## Transpiler Changes

### OverloadRewriter Integration

The OverloadRewriter already dispatches on the left operand's type via
`describe(subject)`. Point<D> and Quantity<D> produce different type
descriptions, so the overloader can distinguish them.

Register a Point overload function alongside the existing Quantity one:

```java
private void pointOverload() {
    Function<Holder, Expression> overloadPoint = e -> {
        boolean rightIsPoint = isPointType(e.getRightType());
        boolean rightIsQuantity = isQuantityType(e.getRightType());

        if (rightIsPoint) {
            switch (e.getOperator()) {
                case MINUS:
                    // Point - Point = Quantity (distance)
                    return methodCall(e.getLeft(), "distance", e.getRight());
                default:
                    throw new CompileError("Cannot " + e.getOperator()
                        + " two Points — did you mean to use #delta?");
            }
        } else if (rightIsQuantity) {
            switch (e.getOperator()) {
                case PLUS:
                    // Point + Quantity = Point (shift)
                    return methodCall(e.getLeft(), "shift", e.getRight());
                case MINUS:
                    // Point - Quantity = Point (unshift)
                    return methodCall(e.getLeft(), "unshift", e.getRight());
                default:
                    throw new CompileError("Cannot " + e.getOperator()
                        + " Point and Quantity");
            }
        }
        throw new CompileError("Cannot use " + e.getOperator()
            + " on Point with " + describe(e.getRightType()));
    };

    overloads.put(POINT_NAME, overloadPoint);
}
```

The existing Quantity overload function (from #602) handles Quantity ±
Quantity and Quantity × Quantity — unchanged.

Comparison operators (`==`, `!=`, `>`, `>=`, `<`, `<=`) must also be
handled in the Point overload function. The pattern matches the existing
BigDecimal `compareTo` lowering: generate `p1.siValue().compareTo(p2.siValue())`
and wrap with the appropriate comparison operator. Point-vs-Quantity
comparisons produce a compile error.

### Erasure fallback

The generic-type erasure fallback added in #602 (stripping `<...>` from
type descriptions for map lookup) works for both `Point<D>` and
`Quantity<D>`.

### Error messages

When the OverloadRewriter encounters an invalid operation, the error
message should suggest the fix:

| Invalid expression | Error message |
|-------------------|--------------|
| `20celsius + 30celsius` | "Cannot add two Points — did you mean `20celsius#delta + 30celsius#delta`?" |
| `20celsius * 3` | "Cannot multiply a Point — convert to Quantity with `#delta` first" |
| `20celsius / 2` | "Cannot divide a Point — convert to Quantity with `#delta` first" |

## Hash-Tag Rewriter Changes

The `#` operator currently handles two cases:
1. **Numeric/string literal + tag:** `5#s` → `s("5")` (convert to string arg)
2. **Expression + tag:** needs to pass the expression directly

For `20celsius#delta`, the processing order is:
1. BareSuffixExpr `20celsius` → `celsius("20")` (MethodCallExpr)
2. HashTagExpr `celsius("20")#delta` → `delta(celsius("20"))`

In step 2, the left side is a MethodCallExpr (not a literal). The
`extractHashTagArg` method must pass it through as-is, not convert to
string. This may already work if `extractHashTagArg` only converts
literals — verify during implementation.

## Interaction with #602 (Cross-Dimension Algebra)

Cross-dimension arithmetic (`multiplyBy`, `divideBy`) operates on
**Quantities only**. This is physically correct:

- `5m / 2s` → `Quantity<Length>.divideBy(Quantity<Time>)` → `Quantity<Velocity>` ✓
- `Point<Temperature> * Quantity<Time>` → compile error ✗

The DimensionVector algebra, DimensionRegistry, and named dimension
resolution are unaffected — they operate on Quantities, which remain
the only type that participates in cross-dimension operations.

## Testing Strategy

### Unit tests: Point record

- `Point.of()` with zero-offset units (Kelvin) — same as Quantity
- `Point.of()` with non-zero offset (Celsius, Fahrenheit) — applies offset
- `distance()` — Point - Point produces correct Quantity
- `shift()` / `unshift()` — Point ± Quantity produces correct Point
- `in()` — raw value extraction in target unit
- Dimension mismatch throws DimensionMismatchException

### Unit tests: Quantity.of() fix

- `Quantity.of("20", celsius)` → siValue = 20 (not 293.15)
- `Quantity.of("5", seconds)` → siValue = 5 (unchanged, siOffset = 0)
- All existing QuantityTest tests pass (temporal units unaffected)

### Unit tests: Spaces modifiers

- `delta(Point("20", celsius))` → Quantity with siValue = 20
- `point(Quantity("20", celsius))` → Point with siValue = 293.15
- `delta()` on linear unit (Kelvin) — identity
- `point()` on linear unit (seconds) — identity
- Type safety: `delta(Quantity)` does not compile

### Transpiler tests: operator lowering

- `20celsius + 5celsius#delta` → `celsius("20").shift(delta(celsius("5")))`
- `20celsius - 10celsius` → `celsius("20").distance(celsius("10"))`
- `20celsius + 10celsius` → compile error
- `20celsius * 3` → compile error
- `5s + 3s` → `s("5").add(s("3"))` (unchanged — both Quantity)

### Transpiler tests: comparison operators

- `20celsius > 10celsius` → `celsius("20").siValue().compareTo(celsius("10").siValue()) > 0`
- `20celsius == 20celsius` → `celsius("20").siValue().compareTo(celsius("20").siValue()) == 0`
- `20celsius > 5s` → compile error (Point<Temperature> vs Quantity<Time>)

### Transpiler tests: hash-tag chaining

- `20celsius#delta` → `delta(celsius("20"))`
- `5s#point` → `point(s("5"))`
- `20celsius#delta#delta` → compile error (no overload)

## Migration

### Quantity.of() callers

All existing callers use temporal units with `siOffset = 0`. The fix
(removing offset) is source-compatible and produces identical results:
`raw × siFactor + 0 = raw × siFactor`.

### TemperatureUnits aliases

Currently `TemperatureUnits` does not exist as a public unit container
(temperature units were added in #601 as test fixtures). The aliases
will be created as part of this work, returning `Point<Temperature>`.

### OverloadRewriter

The existing Quantity overload function is unchanged. A new Point
overload function is added alongside it. The erasure fallback handles
both generic types.

## References

- `/Users/mdproctor/dev/mvel/mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — current Quantity record
- `/Users/mdproctor/dev/mvel/mvel3-core/src/main/java/org/mvel3/units/UnitType.java` — UnitType interface
- `/Users/mdproctor/dev/mvel/mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java` — operator dispatch
- `/Users/mdproctor/dev/mvel/mvel3-core/src/main/java/org/mvel3/units/temperature/Celsius.java` — affine unit example
- `/Users/mdproctor/dev/mvel/docs/specs/issue-602-derived-dimension-algebra/2026-12-08-derived-dimension-algebra-design.md` — dimension algebra spec
- [mp-units Affine Space](https://mpusz.github.io/mp-units/HEAD/users_guide/framework_basics/the_affine_space/)
- [Wolfram Temperature Units](https://reference.wolfram.com/language/tutorial/TemperatureUnits.html)
- [Pint Temperature Conversion](https://pint.readthedocs.io/en/stable/user/nonmult.html)
- [mp-units Safety Features](https://mpusz.github.io/mp-units/HEAD/getting_started/safety_features/)
- GitHub #603 — focal issue
