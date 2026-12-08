# Points vs Quantities Type System Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-603-points-vs-quantities-type-system/2026-12-08-points-vs-quantities-design.md`
**Focal issue:** #603 — points-vs-quantities-type-system
**Issue group:** #603

**Goal:** Add compile-time type safety for the affine/vector space
distinction — `Point<D>` for positions, `Quantity<D>` for displacements —
with transpiler-enforced arithmetic rules and `#delta`/`#point` modifiers.

**Architecture:** New `Point<D>` record parallel to `Quantity<D>`. Fix
`Quantity.of()` to not apply offset (displacement conversion). Add `Spaces`
class with `delta()`/`point()` modifier methods. Register Point overload
function in `OverloadRewriter` for affine arithmetic rules. The existing
hash-tag rewriter already passes non-literal expressions through, so
`20celsius#delta` → `delta(celsius("20"))` works without rewriter changes.

**Tech Stack:** Java 17+, JUnit 5 + AssertJ, IntelliJ MCP for refactoring

## Global Constraints

- Pre-release: no backward compatibility. All call sites update freely.
- `javaparser-mvel` fork (`3.25.5-mvel3-1`) must be built locally first.
- All tests use JUnit 5 + AssertJ.
- Build: `mvn clean install`. Test: `mvn test -Dtest=<TestClass>`.
- Use IntelliJ MCP tools for all code navigation and refactoring.

---

## Batch 1: Point Record and Quantity Fix

New `Point<D>` type and the conversion fix. Independently testable with
no transpiler changes.

### Task 1: Point record and Quantity.of() fix

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/Point.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — remove siOffset from `of()` and `in()`
- Modify: `mvel3-core/src/test/java/org/mvel3/units/QuantityTest.java` — fix temperature tests for new Quantity semantics, add Point tests
- Modify: `mvel3-core/src/main/java/org/mvel3/units/temporal/TemporalUnits.java` — update `fromDuration` if needed

**Interfaces:**
- Consumes: `Dimension`, `UnitType<D>`, `DimensionVector`, `DimensionMismatchException`
- Produces: `Point<D>` record with `of()`, `distance()`, `shift()`, `unshift()`, `in()`. Fixed `Quantity.of()` and `Quantity.in()`.

- [ ] **Step 1: Write failing tests for Point**

Add a new test class `PointTest.java`:

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.units.temperature.Temperature;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PointTest {

    static class Kelvin implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Celsius implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public BigDecimal siOffset() { return new BigDecimal("273.15"); }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Fahrenheit implements UnitType<Temperature> {
        private static final BigDecimal FACTOR = new BigDecimal("5").divide(new BigDecimal("9"), java.math.MathContext.DECIMAL128);
        private static final BigDecimal OFFSET = new BigDecimal("2298.35").divide(new BigDecimal("9"), java.math.MathContext.DECIMAL128);
        @Override public BigDecimal siFactor() { return FACTOR; }
        @Override public BigDecimal siOffset() { return OFFSET; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Length.class); }
    }

    // --- Point.of() tests ---

    @Test
    void of_kelvin_noOffset() {
        Point<Temperature> p = Point.of("100", new Kelvin());
        assertThat(p.siValue()).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void of_celsius_appliesOffset() {
        Point<Temperature> boiling = Point.of("100", new Celsius());
        assertThat(boiling.siValue()).isEqualByComparingTo(new BigDecimal("373.15"));
    }

    @Test
    void of_celsius_freezing() {
        Point<Temperature> freezing = Point.of("0", new Celsius());
        assertThat(freezing.siValue()).isEqualByComparingTo(new BigDecimal("273.15"));
    }

    @Test
    void of_fahrenheit_boiling() {
        Point<Temperature> boiling = Point.of("212", new Fahrenheit());
        assertThat(boiling.siValue().doubleValue()).isCloseTo(373.15, org.assertj.core.data.Offset.offset(0.01));
    }

    // --- distance() tests ---

    @Test
    void distance_sameDimension() {
        Point<Temperature> boiling = Point.of("100", new Celsius());
        Point<Temperature> freezing = Point.of("0", new Celsius());
        Quantity<Temperature> diff = boiling.distance(freezing);
        assertThat(diff.siValue()).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void distance_symmetry() {
        Point<Temperature> a = Point.of("100", new Celsius());
        Point<Temperature> b = Point.of("0", new Celsius());
        assertThat(a.distance(b).siValue().negate())
                .isEqualByComparingTo(b.distance(a).siValue());
    }

    // --- shift() / unshift() tests ---

    @Test
    void shift_pointPlusQuantity() {
        Point<Temperature> freezing = Point.of("0", new Celsius());
        Quantity<Temperature> delta = Quantity.of("10", new Celsius());
        Point<Temperature> result = freezing.shift(delta);
        assertThat(result.siValue()).isEqualByComparingTo(new BigDecimal("283.15"));
    }

    @Test
    void unshift_pointMinusQuantity() {
        Point<Temperature> boiling = Point.of("100", new Celsius());
        Quantity<Temperature> delta = Quantity.of("50", new Celsius());
        Point<Temperature> result = boiling.unshift(delta);
        assertThat(result.siValue()).isEqualByComparingTo(new BigDecimal("323.15"));
    }

    // --- in() tests ---

    @Test
    void in_extractsRawValue() {
        Point<Temperature> boiling = Point.of("100", new Celsius());
        BigDecimal inCelsius = boiling.in(new Celsius());
        assertThat(inCelsius).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void in_crossUnit() {
        Point<Temperature> body = Point.of("37", new Celsius());
        BigDecimal inF = body.in(new Fahrenheit());
        assertThat(inF.doubleValue()).isCloseTo(98.6, org.assertj.core.data.Offset.offset(0.01));
    }

    // --- dimension mismatch ---

    @SuppressWarnings("unchecked")
    @Test
    void distance_dimensionMismatch_throws() {
        Point<Temperature> temp = Point.of("20", new Celsius());
        Point<Length> length = Point.of("5", new Metres());
        assertThatThrownBy(() -> temp.distance((Point) length))
                .isInstanceOf(DimensionMismatchException.class);
    }

    // --- dims populated ---

    @Test
    void dims_populatedFromUnit() {
        Point<Temperature> p = Point.of("20", new Celsius());
        assertThat(p.dims()).isEqualTo(DimensionVector.of(Temperature.class));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=PointTest -DfailIfNoTests=false`
Expected: FAIL — `Point` does not exist

- [ ] **Step 3: Implement Point record**

Create `Point.java` following the spec exactly (§Point Record):

```java
package org.mvel3.units;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Objects;

public record Point<D extends Dimension>(BigDecimal siValue, UnitType<D> unit, DimensionVector dims) {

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

    public Quantity<D> distance(Point<D> other) {
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new Quantity<>(siValue.subtract(other.siValue), unit, dims);
    }

    public Point<D> shift(Quantity<D> displacement) {
        if (!dims.equals(displacement.dims())) {
            throw new DimensionMismatchException(dims, displacement.dims());
        }
        return new Point<>(siValue.add(displacement.siValue()), unit, dims);
    }

    public Point<D> unshift(Quantity<D> displacement) {
        if (!dims.equals(displacement.dims())) {
            throw new DimensionMismatchException(dims, displacement.dims());
        }
        return new Point<>(siValue.subtract(displacement.siValue()), unit, dims);
    }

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

- [ ] **Step 4: Fix Quantity.of() — remove siOffset**

Use `ide_replace_member` on `Quantity.of(String, UnitType)`:
```java
BigDecimal raw = new BigDecimal(value);
BigDecimal si = raw.multiply(unit.siFactor());
return new Quantity<>(si, unit, unit.dimensionVector());
```

Use `ide_replace_member` on `Quantity.of(BigDecimal, UnitType)`:
```java
BigDecimal si = value.multiply(unit.siFactor());
return new Quantity<>(si, unit, unit.dimensionVector());
```

- [ ] **Step 5: Fix Quantity.in() — remove siOffset**

Use `ide_replace_member` on `Quantity.in()`:
```java
return siValue.divide(targetUnit.siFactor(), MathContext.DECIMAL128);
```

- [ ] **Step 6: Update temperature tests in QuantityTest**

The existing temperature tests used `Quantity.of()` with offset units.
After the fix, `Quantity.of("100", celsius)` → siValue = 100 (not 373.15).
These tests now test displacement/difference semantics. Update assertions:

Use `ide_replace_member` on each test method:

`celsiusToKelvin_boilingPoint`:
```java
Quantity<Temperature> delta = Quantity.of("100", new Celsius());
assertThat(delta.siValue()).isEqualByComparingTo(new BigDecimal("100"));
```

`celsiusToKelvin_freezingPoint`:
```java
Quantity<Temperature> zero = Quantity.of("0", new Celsius());
assertThat(zero.siValue()).isEqualByComparingTo(BigDecimal.ZERO);
```

`kelvinDisplayInCelsius`:
```java
Quantity<Temperature> delta = Quantity.of("100", new Kelvin());
BigDecimal inCelsius = delta.in(new Celsius());
assertThat(inCelsius).isEqualByComparingTo(new BigDecimal("100"));
```

`fahrenheitToKelvin_boilingPoint`:
```java
Quantity<Temperature> delta = Quantity.of("180", new Fahrenheit());
assertThat(delta.siValue().doubleValue()).isCloseTo(100.0, org.assertj.core.data.Offset.offset(0.01));
```

`fahrenheitToKelvin_freezingPoint`:
```java
Quantity<Temperature> zero = Quantity.of("0", new Fahrenheit());
assertThat(zero.siValue()).isEqualByComparingTo(BigDecimal.ZERO);
```

`celsiusToFahrenheit_roundTrip`:
```java
Quantity<Temperature> delta = Quantity.of("100", new Celsius());
BigDecimal inF = delta.in(new Fahrenheit());
assertThat(inF.doubleValue()).isCloseTo(180.0, org.assertj.core.data.Offset.offset(0.01));
```

- [ ] **Step 7: Run all tests**

Run: `mvn test -pl mvel3-core -Dtest=PointTest,QuantityTest`
Expected: PASS — all Point tests and updated Quantity tests green

- [ ] **Step 8: Run full test suite**

Run: `mvn clean install`
Expected: PASS — no regressions

- [ ] **Step 9: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/Point.java \
       mvel3-core/src/main/java/org/mvel3/units/Quantity.java \
       mvel3-core/src/test/java/org/mvel3/units/PointTest.java \
       mvel3-core/src/test/java/org/mvel3/units/QuantityTest.java
git commit -m "feat: add Point<D> record and fix Quantity.of() displacement conversion Refs #603"
```

---

## Batch 2: Space Modifiers and Temperature Alias Update

Add `Spaces.delta()`/`Spaces.point()` and update `TemperatureUnits` to
return `Point<Temperature>`.

### Task 2: Spaces class with delta() and point() modifiers

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/Spaces.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/SpacesTest.java`

**Interfaces:**
- Consumes: `Point<D>`, `Quantity<D>`, `UnitType.siOffset()` from Task 1
- Produces: `Spaces.delta(Point<D>) → Quantity<D>`, `Spaces.point(Quantity<D>) → Point<D>`

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.units.temperature.Temperature;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class SpacesTest {

    static class Kelvin implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Celsius implements UnitType<Temperature> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public BigDecimal siOffset() { return new BigDecimal("273.15"); }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Temperature.class); }
    }

    static class Seconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Time.class); }
    }

    @Test
    void delta_celsiusPoint_producesQuantity() {
        Point<Temperature> p = Point.of("20", new Celsius());
        Quantity<Temperature> q = Spaces.delta(p);
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("20"));
    }

    @Test
    void point_celsiusQuantity_producesPoint() {
        Quantity<Temperature> q = Quantity.of("20", new Celsius());
        Point<Temperature> p = Spaces.point(q);
        assertThat(p.siValue()).isEqualByComparingTo(new BigDecimal("293.15"));
    }

    @Test
    void delta_kelvin_identity() {
        Point<Temperature> p = Point.of("100", new Kelvin());
        Quantity<Temperature> q = Spaces.delta(p);
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void point_seconds_identity() {
        Quantity<Time> q = Quantity.of("5", new Seconds());
        Point<Time> p = Spaces.point(q);
        assertThat(p.siValue()).isEqualByComparingTo(new BigDecimal("5"));
    }

    @Test
    void delta_then_point_roundTrip() {
        Point<Temperature> original = Point.of("20", new Celsius());
        Quantity<Temperature> q = Spaces.delta(original);
        Point<Temperature> restored = Spaces.point(q);
        assertThat(restored.siValue()).isEqualByComparingTo(original.siValue());
    }

    @Test
    void point_then_delta_roundTrip() {
        Quantity<Temperature> original = Quantity.of("20", new Celsius());
        Point<Temperature> p = Spaces.point(original);
        Quantity<Temperature> restored = Spaces.delta(p);
        assertThat(restored.siValue()).isEqualByComparingTo(original.siValue());
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=SpacesTest -DfailIfNoTests=false`
Expected: FAIL — `Spaces` does not exist

- [ ] **Step 3: Implement Spaces**

```java
package org.mvel3.units;

import java.math.BigDecimal;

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

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=SpacesTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/Spaces.java \
       mvel3-core/src/test/java/org/mvel3/units/SpacesTest.java
git commit -m "feat: add Spaces with delta() and point() modifiers Refs #603"
```

### Task 3: Update TemperatureUnits aliases to return Point

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/units/temperature/TemperatureUnits.java` — change return types from `Quantity<Temperature>` to `Point<Temperature>`
- Test: existing `QuantityTest` temperature tests still pass (they use local test units, not TemperatureUnits)

**Interfaces:**
- Consumes: `Point.of()` from Task 1
- Produces: `TemperatureUnits.celsius()` → `Point<Temperature>`, etc.

- [ ] **Step 1: Update TemperatureUnits**

Use `ide_edit_member` to replace the entire `TemperatureUnits` class:

```java
public class TemperatureUnits {

    @AliasFor(Kelvin.class)
    public static Point<Temperature> K(String v) { return Point.of(v, new Kelvin()); }

    @AliasFor(Kelvin.class)
    public static Point<Temperature> kelvin(String v) { return K(v); }

    @AliasFor(Celsius.class)
    public static Point<Temperature> C(String v) { return Point.of(v, new Celsius()); }

    @AliasFor(Celsius.class)
    public static Point<Temperature> celsius(String v) { return C(v); }

    @AliasFor(Fahrenheit.class)
    public static Point<Temperature> F(String v) { return Point.of(v, new Fahrenheit()); }

    @AliasFor(Fahrenheit.class)
    public static Point<Temperature> fahrenheit(String v) { return F(v); }
}
```

Add `import org.mvel3.units.Point;` to the imports.

- [ ] **Step 2: Build to verify compilation**

Run: `mvn clean install -DskipTests`
Expected: PASS — check for any callers of TemperatureUnits that expected Quantity

- [ ] **Step 3: Run full test suite**

Run: `mvn clean install`
Expected: PASS — TemperatureUnits is not used in existing tests (tests use local unit classes)

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/temperature/TemperatureUnits.java
git commit -m "feat: update TemperatureUnits aliases to return Point<Temperature> Refs #603"
```

---

## Batch 3: Transpiler Integration

Wire Point arithmetic rules into the OverloadRewriter so MVEL expressions
get compile-time enforcement of affine space rules.

### Task 4: OverloadRewriter Point overload and comparison operators

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java` — add `pointOverload()`, `isPointType()`, comparison handling
- Test: `mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java` — add Point operator transpilation tests

**Interfaces:**
- Consumes: `Point<D>` type resolution, existing OverloadRewriter infrastructure (Holder, erasure fallback, `isQuantityType()`)
- Produces: Point operator lowering: `Point - Point` → `distance()`, `Point + Quantity` → `shift()`, `Point - Quantity` → `unshift()`, Point comparisons → `compareTo()`

- [ ] **Step 1: Write failing transpilation tests**

Add to `UnitTranspilerTest.java`:

```java
// --- Point operator lowering ---

@Test
void point_subtraction_transpilesToDistance() {
    test(ctx -> {
             ctx.addStaticImport(TemperatureUnits.class.getCanonicalName() + ".*");
         },
         "var x = 20celsius - 10celsius;",
         "var x = celsius(\"20\").distance(celsius(\"10\"));");
}

@Test
void point_plusQuantity_transpilesToShift() {
    test(ctx -> {
             ctx.addStaticImport(TemperatureUnits.class.getCanonicalName() + ".*");
             ctx.addStaticImport(org.mvel3.units.Spaces.class.getCanonicalName() + ".*");
         },
         "var x = 20celsius + 5celsius#delta;",
         "var x = celsius(\"20\").shift(delta(celsius(\"5\")));");
}

@Test
void point_minusQuantity_transpilesToUnshift() {
    test(ctx -> {
             ctx.addStaticImport(TemperatureUnits.class.getCanonicalName() + ".*");
             ctx.addStaticImport(org.mvel3.units.Spaces.class.getCanonicalName() + ".*");
         },
         "var x = 20celsius - 5celsius#delta;",
         "var x = celsius(\"20\").unshift(delta(celsius(\"5\")));");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest`
Expected: FAIL — Point operators not yet rewritten

- [ ] **Step 3: Add pointOverload() and isPointType() to OverloadRewriter**

Use `ide_insert_member` after `quantityOverload()`:

```java
private static final String POINT_NAME = org.mvel3.units.Point.class.getCanonicalName();

private void pointOverload() {
    Function<Holder, Expression> overloadPoint = e -> {
        boolean rightIsPoint = isPointType(e.getRightType());
        boolean rightIsQuantity = isQuantityType(e.getRightType());

        if (rightIsPoint) {
            switch (e.getOperator()) {
                case MINUS:
                    return rewriteMethodCall(e.getLeft(), "distance", e.getRight());
                case EQUALS:
                case NOT_EQUALS:
                case GREATER:
                case GREATER_EQUALS:
                case LESS:
                case LESS_EQUALS:
                    return rewriteCompareTo(e.getLeft(), e.getRight(), e.getOperator());
                default:
                    throw new RuntimeException("Cannot " + e.getOperator()
                        + " two Points — did you mean to use #delta?");
            }
        } else if (rightIsQuantity) {
            switch (e.getOperator()) {
                case PLUS:
                    return rewriteMethodCall(e.getLeft(), "shift", e.getRight());
                case MINUS:
                    return rewriteMethodCall(e.getLeft(), "unshift", e.getRight());
                default:
                    throw new RuntimeException("Cannot " + e.getOperator()
                        + " Point and Quantity");
            }
        }
        throw new RuntimeException("Cannot use " + e.getOperator()
            + " on Point with " + (e.getRightType() != null ? e.getRightType().describe() : "unknown"));
    };

    overloads.put(POINT_NAME, overloadPoint);
}

private boolean isPointType(ResolvedType type) {
    if (type == null) return false;
    String desc = type.describe();
    return desc.equals(POINT_NAME) || desc.startsWith(POINT_NAME + "<");
}

private Expression rewriteMethodCall(Expression scope, String method, Expression arg) {
    List<Expression> children = getArgumentsWithUnwrap(arg.clone());
    MethodCallExpr methodCallExpr = new MethodCallExpr(method, children.toArray(new Expression[0]));
    methodCallExpr.setScope(scope.clone());
    return methodCallExpr;
}

private Expression rewriteCompareTo(Expression left, Expression right, BinaryExpr.Operator op) {
    MethodCallExpr leftSiValue = new MethodCallExpr("siValue");
    leftSiValue.setScope(left.clone());
    MethodCallExpr rightSiValue = new MethodCallExpr("siValue");
    rightSiValue.setScope(right.clone());
    MethodCallExpr compareTo = new MethodCallExpr("compareTo", rightSiValue);
    compareTo.setScope(leftSiValue);
    return new BinaryExpr(compareTo, new IntegerLiteralExpr("0"), op);
}
```

Add `pointOverload();` call in the constructor after `quantityOverload();`.

- [ ] **Step 4: Run transpilation tests**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest`
Expected: PASS — Point operator tests green

- [ ] **Step 5: Run full test suite**

Run: `mvn clean install`
Expected: PASS — no regressions

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java \
       mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java
git commit -m "feat: add Point operator lowering in OverloadRewriter Refs #603"
```

---

## References

- `docs/specs/issue-603-points-vs-quantities-type-system/2026-12-08-points-vs-quantities-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — current Quantity record
- `mvel3-core/src/main/java/org/mvel3/units/UnitType.java` — UnitType interface
- `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:30-384` — overload dispatch
- `mvel3-core/src/main/java/org/mvel3/units/temperature/TemperatureUnits.java` — temperature aliases (will change to Point)
- `mvel3-core/src/main/java/org/mvel3/units/temperature/Celsius.java` — affine unit with siOffset
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:2236-2244` — extractHashTagArg (already passes non-literals through)
- `mvel3-core/src/test/java/org/mvel3/units/QuantityTest.java` — existing Quantity tests
- `mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java` — transpilation tests
- GitHub #603 — focal issue
