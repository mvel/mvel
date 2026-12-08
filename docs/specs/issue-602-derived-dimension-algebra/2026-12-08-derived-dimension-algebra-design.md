# Derived Dimension Algebra — Design Spec

**Issue:** mvel/mvel#602
**Date:** 2026-12-08
**Depends on:** #577 (unit-aware quantities)

## Summary

Enable cross-dimension arithmetic in MVEL3 expressions: `5m / 2s` produces
`Quantity<Velocity>`, `5m * 5m` produces `Quantity<Area>`. The transpiler
computes dimension exponent vectors at transpile time (F#-style) and resolves
them to named dimension types where registered (Manifold-style). Unregistered
combinations fall back to `Quantity<?>` with runtime dimension vectors.

## Design Principles

1. **Pre-release — no backward compat.** Existing call sites update freely.
   The best design wins, not the safest migration.
2. **Transpiler-primary safety.** The transpiler computes dimension vectors at
   compile time and resolves named types. Runtime checks are a secondary safety
   net for dynamic paths — they must fire unconditionally (no JVM flag dependency).
3. **Physical correctness.** The algebra must be consistent with physical
   dimensional analysis. Volume IS Length³, not an independent dimension.
4. **Named dimensions are opt-in.** `Velocity`, `Area`, `Force` are
   declared by host applications. Unknown combinations still work — they
   just lose the named type.
5. **Standard Java mechanisms.** Derived dimensions are interfaces with
   annotations. No custom registry API.

## Research: Prior Art

| System | Mechanism | Compile-time | Pre-registration |
|--------|-----------|-------------|-----------------|
| F# Units of Measure | Compiler-intrinsic abelian group | Yes (full algebra) | No |
| Manifold (Java) | Named types, `AbstractQuotientUnit<A,B,R,RU>` | Yes (named only) | Each op declared |
| JSR-385 javax.measure | `multiply(Quantity<?>) → Quantity<?>` | No (runtime) | No |
| Boost.Units (C++) | Template int vectors | Yes (full algebra) | No |
| Groovy/Kotlin | No built-in support | — | — |

**MVEL3's advantage:** as a transpiler, it can do F#-style algebra at transpile
time while generating Manifold-style named-type Java code. Best of both.

## DimensionVector

An immutable map of base dimension classes to integer exponents.

```java
public record DimensionVector(Map<Class<? extends Dimension>, Integer> exponents) {

    public static final DimensionVector DIMENSIONLESS = new DimensionVector(Map.of());

    public static DimensionVector of(Class<? extends Dimension> dim) {
        return new DimensionVector(Map.of(dim, 1));
    }

    public static DimensionVector of(Map<Class<? extends Dimension>, Integer> exponents) {
        return new DimensionVector(Map.copyOf(exponents));
    }

    /**
     * Compute the correct vector for any dimension class. For base dimensions,
     * returns the single-entry vector {dim: 1}. For derived dimensions annotated
     * with @DimensionDef, computes the vector from the annotation's numerator
     * and denominator.
     *
     * UnitType implementations for derived dimensions MUST use this method,
     * not of(). DimensionVector.of(Volume.class) produces {Volume: 1}, which
     * is WRONG — Volume's physical vector is {Length: 3}.
     */
    public static DimensionVector forDimension(Class<? extends Dimension> dim) {
        DimensionDef def = dim.getAnnotation(DimensionDef.class);
        if (def != null) {
            DimensionVector v = DIMENSIONLESS;
            for (Class<? extends Dimension> d : def.numerator()) {
                v = v.multiply(forDimension(d));
            }
            for (Class<? extends Dimension> d : def.denominator()) {
                v = v.divide(forDimension(d));
            }
            return v;
        }
        return of(dim);
    }

    public DimensionVector multiply(DimensionVector other) {
        Map<Class<? extends Dimension>, Integer> result = new HashMap<>(exponents);
        other.exponents.forEach((dim, exp) ->
            result.merge(dim, exp, Integer::sum));
        result.values().removeIf(v -> v == 0);
        return new DimensionVector(Map.copyOf(result));
    }

    public DimensionVector divide(DimensionVector other) {
        Map<Class<? extends Dimension>, Integer> result = new HashMap<>(exponents);
        other.exponents.forEach((dim, exp) ->
            result.merge(dim, -exp, Integer::sum));
        result.values().removeIf(v -> v == 0);
        return new DimensionVector(Map.copyOf(result));
    }

    public DimensionVector power(int n) {
        Map<Class<? extends Dimension>, Integer> result = new HashMap<>();
        exponents.forEach((dim, exp) -> result.put(dim, exp * n));
        result.values().removeIf(v -> v == 0);
        return new DimensionVector(Map.copyOf(result));
    }

    public boolean isDimensionless() {
        return exponents.isEmpty();
    }
}
```

**`of()` vs `forDimension()`:** `of(Class)` always creates `{dim: 1}` —
correct for base dimensions. `forDimension(Class)` reads `@DimensionDef` and
recursively computes the base-dimension vector — required for derived dimensions.
Both `DimensionRegistry.buildVector()` and `UnitType.dimensionVector()`
implementations for derived dimensions delegate to `forDimension()`.

## UnitType Changes

`UnitType<D>` gains a required `dimensionVector()` method. `siOffset()`
retains its `default` — only temperature units override it.

```java
public interface UnitType<D extends Dimension> {
    BigDecimal siFactor();
    default BigDecimal siOffset() { return BigDecimal.ZERO; }
    DimensionVector dimensionVector();
}
```

`dimensionVector()` is intentionally non-default: every unit implementation
must declare its dimension explicitly. The migration is mechanical and the
breakage is the point — it forces every unit to be explicit.

**Base dimension units** use `DimensionVector.of()`:

```java
public class Metres implements UnitType<Length> {
    @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
    @Override public DimensionVector dimensionVector() {
        return DimensionVector.of(Length.class);  // → {Length: 1}
    }
}
```

**Derived dimension units** MUST use `DimensionVector.forDimension()`:

```java
public class Pints implements UnitType<Volume> {
    private static final BigDecimal FACTOR = new BigDecimal("0.000473176");
    @Override public BigDecimal siFactor() { return FACTOR; }
    @Override public DimensionVector dimensionVector() {
        return DimensionVector.forDimension(Volume.class);  // → {Length: 3}
    }
}
```

Using `DimensionVector.of(Volume.class)` would produce `{Volume: 1}` — the
wrong vector. `forDimension()` reads Volume's `@DimensionDef` annotation and
computes `{Length: 3}`, matching the algebraic result of `m * m * m`.

## Quantity Changes

`Quantity<D>` carries a `DimensionVector` as a core field.

```java
public record Quantity<D extends Dimension>(
    BigDecimal siValue,
    UnitType<D> unit,
    DimensionVector dims
) {
    public Quantity {
        Objects.requireNonNull(dims, "dims must not be null");
    }

    public static <D extends Dimension> Quantity<D> of(String value, UnitType<D> unit) {
        BigDecimal raw = new BigDecimal(value);
        BigDecimal si = raw.multiply(unit.siFactor()).add(unit.siOffset());
        return new Quantity<>(si, unit, unit.dimensionVector());
    }

    public static <D extends Dimension> Quantity<D> of(BigDecimal value, UnitType<D> unit) {
        BigDecimal si = value.multiply(unit.siFactor()).add(unit.siOffset());
        return new Quantity<>(si, unit, unit.dimensionVector());
    }

    public Quantity<D> add(Quantity<D> other) {
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new Quantity<>(siValue.add(other.siValue), unit, dims);
    }

    public Quantity<D> subtract(Quantity<D> other) {
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new Quantity<>(siValue.subtract(other.siValue), unit, dims);
    }

    public Quantity<D> multiply(BigDecimal scalar) {
        return new Quantity<>(siValue.multiply(scalar), unit, dims);
    }

    public Quantity<D> divide(BigDecimal scalar) {
        return new Quantity<>(siValue.divide(scalar, MathContext.DECIMAL128), unit, dims);
    }

    public Quantity<?> multiplyBy(Quantity<?> other) {
        BigDecimal resultSi = siValue.multiply(other.siValue);
        DimensionVector resultDims = dims.multiply(other.dims);
        return new Quantity<>(resultSi, null, resultDims);
    }

    public Quantity<?> divideBy(Quantity<?> other) {
        BigDecimal resultSi = siValue.divide(other.siValue, MathContext.DECIMAL128);
        DimensionVector resultDims = dims.divide(other.dims);
        return new Quantity<>(resultSi, null, resultDims);
    }

    public BigDecimal in(UnitType<D> targetUnit) {
        return siValue.subtract(targetUnit.siOffset())
                      .divide(targetUnit.siFactor(), MathContext.DECIMAL128);
    }

    @Override
    public String toString() {
        if (unit != null) {
            return "Quantity[" + siValue + " " + unit.getClass().getSimpleName() + "]";
        }
        return "Quantity[" + siValue + " " + dims + "]";
    }
}
```

**Key design decisions:**

1. **Runtime dimension check uses unconditional `if` + exception, not `assert`.**
   Java assertions are disabled by default (`-ea` required). The runtime check is
   a safety net for dynamic paths where the transpiler cannot verify dimensions
   statically — it must fire unconditionally.

2. **`unit=null` for cross-dimension results is intentional.** There is no single
   "unit" for a derived quantity like velocity. The SI value IS the value in SI
   base units (m/s). Display conversion for derived quantities requires a future
   `DerivedUnitType` mechanism — tracked separately.

3. **Compact constructor validates `dims`.** `Objects.requireNonNull(dims)` catches
   construction errors early. `unit` may be null (for derived quantities) but
   `dims` must never be null.

4. **`Quantity.of(BigDecimal, UnitType)` factory.** Enables programmatic construction
   without manual `DimensionVector` assembly. Derives dims from the unit's
   `dimensionVector()` method — single source of truth.

5. **`divideBy` delegates to `BigDecimal.divide`.** Division by zero throws
   `ArithmeticException` — standard arithmetic, not a dimensional concern.

6. **Custom `toString()`.** Avoids displaying `unit=null` for derived quantities.
   Shows the DimensionVector instead.

## DimensionMismatchException

```java
public class DimensionMismatchException extends IllegalArgumentException {
    private final DimensionVector expected;
    private final DimensionVector actual;

    public DimensionMismatchException(DimensionVector expected, DimensionVector actual) {
        super("Dimension mismatch: expected " + expected + " but got " + actual);
        this.expected = expected;
        this.actual = actual;
    }

    public DimensionVector expected() { return expected; }
    public DimensionVector actual() { return actual; }
}
```

Extends `IllegalArgumentException` so callers who catch broadly still see it.
Carries both vectors for programmatic inspection by diagnostic tools and test
assertions.

## Named Derived Dimensions

Host applications declare derived dimensions with `@DimensionDef`:

```java
@DimensionDef(numerator = {Length.class}, denominator = {Time.class})
public interface Velocity extends DerivedDimension {}

@DimensionDef(numerator = {Length.class, Length.class})
public interface Area extends DerivedDimension {}

@DimensionDef(numerator = {Mass.class, Length.class}, denominator = {Time.class, Time.class})
public interface Force extends DerivedDimension {}
```

The `@DimensionDef` annotation declares the exponent vector in a readable way:
- `numerator` lists dimensions with positive exponents (repeated = higher power)
- `denominator` lists dimensions with negative exponents

```java
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DimensionDef {
    Class<? extends Dimension>[] numerator();
    Class<? extends Dimension>[] denominator() default {};
}
```

`DerivedDimension` is a marker interface:

```java
public interface DerivedDimension extends Dimension {}
```

## Built-in Derived Dimensions

**Volume** is reclassified from a base dimension to a derived dimension:

```java
@DimensionDef(numerator = {Length.class, Length.class, Length.class})
public interface Volume extends DerivedDimension {}
```

This ensures that `m * m * m` (algebraic `{Length: 3}`) and `5pints`
(declared `Volume` with `{Length: 3}` via `forDimension()`) have compatible
vectors. Without this reclassification, the algebra produces two incompatible
representations of volume (`{Length: 3}` vs `{Volume: 1}`) that cannot
interoperate.

**Velocity** is provided as a built-in derived dimension:

```java
@DimensionDef(numerator = {Length.class}, denominator = {Time.class})
public interface Velocity extends DerivedDimension {}
```

## DimensionRegistry

Maps exponent vectors to named dimension classes. Built from classpath
scanning of `@DimensionDef` annotations at transpiler init. Base dimensions
are registered at construction time so that algebraic operations collapsing
back to a base dimension (e.g. `(5m / 2s) * 3s` → `{Length: 1}`) resolve
to the correct named type.

```java
public class DimensionRegistry {
    private final Map<DimensionVector, Class<? extends Dimension>> registry;

    public DimensionRegistry(Set<Class<?>> scannedClasses) {
        Map<DimensionVector, Class<? extends Dimension>> building = new HashMap<>();

        registerBase(building, Length.class);
        registerBase(building, Time.class);
        registerBase(building, Mass.class);
        registerBase(building, Temperature.class);

        for (Class<?> cls : scannedClasses) {
            DimensionDef def = cls.getAnnotation(DimensionDef.class);
            if (def != null) {
                DimensionVector vector = DimensionVector.forDimension(
                        cls.asSubclass(Dimension.class));
                Class<? extends Dimension> existing = building.get(vector);
                if (existing != null) {
                    throw new IllegalStateException(
                        "Dimension vector collision: " + cls.getName()
                        + " and " + existing.getName()
                        + " both map to " + vector);
                }
                building.put(vector, cls.asSubclass(Dimension.class));
            }
        }

        this.registry = Map.copyOf(building);
    }

    private void registerBase(Map<DimensionVector, Class<? extends Dimension>> map,
                              Class<? extends Dimension> dim) {
        map.put(DimensionVector.of(dim), dim);
    }

    public Class<? extends Dimension> resolve(DimensionVector vector) {
        return registry.get(vector);
    }
}
```

**Key design decisions:**

1. **Base dimensions are registered.** `{Length: 1}` → `Length.class`,
   `{Time: 1}` → `Time.class`, etc. This ensures that algebraic operations
   collapsing back to a base dimension resolve to the correct named type.

2. **Fail-fast on vector collision.** If two `@DimensionDef` classes produce the
   same vector (e.g. Energy and Torque both mapping to `{M:1, L:2, T:-2}`),
   registry construction throws `IllegalStateException`. The user must resolve
   the ambiguity by defining only one, or by creating a common base dimension.
   Energy and Torque are dimensionally identical — the distinction is contextual
   (what produced the quantity), not dimensional.

3. **Immutable after construction.** `Map.copyOf()` produces an unmodifiable map
   that is safely publishable across threads without synchronization via the
   Java Memory Model's initialization safety guarantee.

4. **Shared vector computation.** The registry delegates to
   `DimensionVector.forDimension()` — the same method that `UnitType`
   implementations use — ensuring a single source of truth for vector computation.

## Transpiler Changes

### OverloadRewriter Integration

The `OverloadRewriter.Holder` class is extended with `rightType` to enable
Quantity-specific dispatch:

```java
static class Holder {
    Expression left;
    Expression right;
    BinaryExpr.Operator op;
    boolean needsCast;
    ResolvedType rightType;
}
```

The Quantity overload function uses `rightType` to distinguish:
- `Quantity * Quantity` → `multiplyBy()` (cross-dimension)
- `Quantity * BigDecimal` → `multiply()` (scalar)
- `Quantity / Quantity` → `divideBy()` (cross-dimension)
- `Quantity / BigDecimal` → `divide()` (scalar)
- `Quantity + Quantity` → `add()` (same-dimension)
- `Quantity - Quantity` → `subtract()` (same-dimension)

Existing BigDecimal/BigInteger overload functions are unaffected — they do
not inspect `rightType`.

### Rewriter: operator lowering

| Expression | Lowered to |
|-----------|-----------|
| `q1 * q2` (both Quantity) | `q1.multiplyBy(q2)` |
| `q1 / q2` (both Quantity) | `q1.divideBy(q2)` |
| `q * scalar` | `q.multiply(scalar)` (unchanged) |
| `q / scalar` | `q.divide(scalar)` (unchanged) |
| `q1 + q2` | `q1.add(q2)` (unchanged, same-dimension) |
| `q1 - q2` | `q1.subtract(q2)` (unchanged, same-dimension) |

### Type resolution

After lowering `q1.divideBy(q2)`, the transpiler:

1. Computes the result `DimensionVector` from the operand types
2. Looks up `DimensionRegistry.resolve(vector)`
3. If found (e.g., `Velocity`): cast the result →
   `(Quantity<Velocity>) q1.divideBy(q2)`. The cast is for compile-time type
   safety only — it is a no-op at runtime due to Java generics erasure.
   The runtime dimension check in `add()`/`subtract()` is the actual safety
   mechanism.
4. If not found: leave as `Quantity<?>` — runtime dimension vector is still
   correct

### Same-dimension arithmetic on derived quantities

When two `Quantity<?>` values with matching vectors need same-dimension
arithmetic (`add`/`subtract`), the transpiler generates one of:

1. If the registry resolves the vector to a named type → cast both operands
   to that type and call `add`/`subtract`.
2. If unresolved → use a raw `Quantity` cast. The runtime dimension check
   catches any mismatch.

### Dimensionless results

`5m / 5m` produces `Quantity<?>` with `DimensionVector.DIMENSIONLESS`.
Dimensionless results are NOT extracted to `BigDecimal` — they remain as
`Quantity<?>` and flow through the algebra uniformly.

**Rationale:** The `OverloadRewriter` dispatches on the left operand's type.
If a dimensionless result were extracted to `BigDecimal`, then
`(5m / 5m) * 3m` would produce `BigDecimal * Quantity` — the overloader
dispatches on `BigDecimal`, generating `bigDecimal.multiply(quantity)` which
is invalid Java. There is no commutativity logic in the OverloadRewriter.

Keeping dimensionless results as `Quantity<?>` avoids this entirely:
`Quantity<?>{DIMENSIONLESS}.multiplyBy(Quantity<Length>{L:1})` →
`Quantity<?>{L:1}` → resolves to `Length`. The DimensionVector operation
is cheap (small map merge) and the uniform path is correct.

If a user wants the raw scalar value, they call `.siValue()` explicitly.

## Error Handling

### Add/subtract dimension mismatch

```
error: dimension mismatch — cannot add Quantity<Length> to Quantity<Time>
  5m + 3s
     ^
```

Detected at transpile time by comparing dimension vectors. The runtime
`DimensionMismatchException` (thrown unconditionally, not via `assert`)
is the safety net for dynamic cases.

### Dimensionless with unit operations

If a cross-dimension result is dimensionless, further `.add()` or `.in()`
calls that require a specific dimension produce a transpile error:

```
error: cannot convert dimensionless quantity to Length
  (5m / 5m).in(new Feet())
                ^
```

## Resolved Design Decisions

1. **Transpiler-computed dimensions.** The transpiler tracks exponent vectors
   through expressions (F#-style) and resolves named types where registered
   (Manifold-style). Best of both: compile-time safety for known types,
   runtime correctness for unknown combinations.

2. **DimensionVector record.** Immutable map of base dimensions to integer
   exponents. Extensible (new dimensions add entries, don't require array
   expansion). Equatable for registry lookup.

3. **All arithmetic operations.** Multiply, divide, and power all supported
   from the start. No phased rollout.

4. **No backward compatibility.** Pre-release. All existing call sites update
   directly. `UnitType.dimensionVector()` is required, not defaulted.

5. **Volume is a derived dimension** with vector `{Length: 3}`, not a base
   dimension. This ensures algebraic volume (`m * m * m`) and declared volume
   (`5pints`) are compatible.

6. **Fail-fast on vector collision.** No multi-mapping or priority mechanism.
   Dimensionally identical quantities must share a single named type.

## Open Issues

- **DerivedUnitType:** Display conversion for derived quantities (e.g. showing
  velocity in km/h). Out of scope — to be tracked as a separate issue.
- **Affine derived dimensions:** Temperature in derived contexts (e.g. thermal
  conductivity W/(m·K)). Out of scope — depends on #601 completion.

## References

- `docs/specs/issue-577-unit-aware-quantities/2026-12-08-unit-aware-quantities-design.md` — parent design
- F# Units of Measure — compiler-intrinsic dimension algebra (gold standard)
- Manifold `manifold-science` — JVM named-type derived dimensions
- JSR-385 `javax.measure` — runtime-only cross-dimension arithmetic
- Boost.Units (C++) — compile-time integer exponent vectors
- `mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — current Quantity record
- `mvel3-core/src/main/java/org/mvel3/units/UnitType.java` — current UnitType interface
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — rewriter
