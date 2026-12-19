# Imperfect Reasoning Operators — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-611-imperfect-reasoning/2026-12-13-imperfect-reasoning-operators-design.md`
**Focal issue:** #611 — imperfect reasoning operators
**Issue group:** #611

**Goal:** Refactor the OverloadRewriter from five hard-coded per-type handlers into a single convention-based resolver, and ship two new imperfect reasoning value types (Probability, CertaintyFactor).

**Architecture:** The OverloadRewriter currently uses a `Map<String, Function<Holder, Expression>>` with five per-type registration calls. This plan replaces four of them (Quantity, Point, UncertainQuantity, FuzzyValue) with a `conventionResolve()` method that discovers operator methods from type signatures at transpile time. The same convention pattern is applied to the interpreter via MethodHandle caching. BigDecimal retains its handler due to MathContext injection.

**Tech Stack:** Java 17 records, JavaParser type resolution (`ResolvedReferenceType.getAllMethods()`), `java.lang.invoke.MethodHandles` for interpreter caching, existing InfixOperator SPI for `combine`.

## Global Constraints

- JDK 17+ required (records, pattern matching for instanceof)
- Maven 3.8.7+ with `javaparser-mvel` fork installed locally
- All new types go in `org.mvel3.imperfect` package
- All tests use JUnit 5 + AssertJ
- Dual-mode tests use `@ParameterizedTest @EnumSource(ExecutionMode.class)` via `DualModeTest` interface
- No changes to `#` syntax dispatch — existing `MVELToJavaRewriter` hash tag pipeline handles new factory methods automatically
- BigDecimal handler (`bigDecimalOverload()`) is NOT touched

---

## Batch 1: Value Types + Type Migrations

After this batch: `Probability`, `CertaintyFactor`, and `CertaintyFactorCombine` exist with unit tests. `FuzzyValue` gains `toCrisp()`. `Point` and `UncertainQuantity` implement `Comparable`. `Quantity` gains cross-type methods for `UncertainQuantity` interop. All existing tests still pass — the hard-coded handlers remain active.

### Task 1: Probability Value Type

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/Probability.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/ProbabilityTest.java`

**Interfaces:**
- Consumes: nothing
- Produces: `Probability(double value)` record with static `and(Probability, Probability)`, `or(Probability, Probability)`, `not(Probability)`, `multiply(Probability, Probability)`, factory methods `probability(String)` and `probability(double)`, `toCrisp()`, `compareTo(Probability)`

- [ ] **Step 1: Write ProbabilityTest**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class ProbabilityTest {

    @Test
    void validConstruction() {
        assertThat(new Probability(0.0).value()).isEqualTo(0.0);
        assertThat(new Probability(1.0).value()).isEqualTo(1.0);
        assertThat(new Probability(0.5).value()).isEqualTo(0.5);
    }

    @Test
    void invalidConstruction() {
        assertThatThrownBy(() -> new Probability(-0.1))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Probability(1.1))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nanRejected() {
        assertThatThrownBy(() -> new Probability(Double.NaN))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void andIsProduct() {
        var result = Probability.and(new Probability(0.8), new Probability(0.9));
        assertThat(result.value()).isCloseTo(0.72, within(1e-10));
    }

    @Test
    void orIsUnion() {
        var result = Probability.or(new Probability(0.8), new Probability(0.9));
        assertThat(result.value()).isCloseTo(0.98, within(1e-10));
    }

    @Test
    void notIsComplement() {
        var result = Probability.not(new Probability(0.8));
        assertThat(result.value()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void multiplyIsSynonymForAnd() {
        var a = new Probability(0.8);
        var b = new Probability(0.9);
        assertThat(Probability.multiply(a, b)).isEqualTo(Probability.and(a, b));
    }

    @Test
    void toCrispReturnsValue() {
        assertThat(new Probability(0.7).toCrisp()).isEqualTo(0.7);
    }

    @Test
    void compareToOrdering() {
        var low = new Probability(0.3);
        var high = new Probability(0.8);
        assertThat(low.compareTo(high)).isLessThan(0);
        assertThat(high.compareTo(low)).isGreaterThan(0);
        assertThat(low.compareTo(new Probability(0.3))).isEqualTo(0);
    }

    @Test
    void factoryFromString() {
        assertThat(Probability.probability("0.5")).isEqualTo(new Probability(0.5));
    }

    @Test
    void factoryFromDouble() {
        assertThat(Probability.probability(0.5)).isEqualTo(new Probability(0.5));
    }

    @Test
    void boundaryValues() {
        assertThat(Probability.and(new Probability(0.0), new Probability(1.0)).value()).isEqualTo(0.0);
        assertThat(Probability.or(new Probability(0.0), new Probability(1.0)).value()).isEqualTo(1.0);
        assertThat(Probability.not(new Probability(0.0)).value()).isEqualTo(1.0);
        assertThat(Probability.not(new Probability(1.0)).value()).isEqualTo(0.0);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=ProbabilityTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: compilation failure — `Probability` class does not exist

- [ ] **Step 3: Implement Probability record**

```java
package org.mvel3.imperfect;

public record Probability(double value) implements Comparable<Probability> {

    public Probability {
        if (!(value >= 0.0 && value <= 1.0)) {
            throw new IllegalArgumentException(
                "Probability must be in [0.0, 1.0], got: " + value);
        }
    }

    public static Probability probability(String v) {
        return new Probability(Double.parseDouble(v));
    }

    public static Probability probability(double v) {
        return new Probability(v);
    }

    public static Probability and(Probability a, Probability b) {
        return new Probability(a.value * b.value);
    }

    public static Probability or(Probability a, Probability b) {
        return new Probability(a.value + b.value - a.value * b.value);
    }

    public static Probability not(Probability v) {
        return new Probability(1.0 - v.value);
    }

    public static Probability multiply(Probability a, Probability b) {
        return and(a, b);
    }

    public double toCrisp() {
        return value;
    }

    @Override
    public int compareTo(Probability other) {
        return Double.compare(this.value, other.value);
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=ProbabilityTest`
Expected: all 12 tests PASS

- [ ] **Step 5: Commit**

```
git add mvel3-core/src/main/java/org/mvel3/imperfect/Probability.java mvel3-core/src/test/java/org/mvel3/imperfect/ProbabilityTest.java
git commit -m "wip: Probability value type with unit tests Refs #611"
```

---

### Task 2: CertaintyFactor Value Type + InfixOperator

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/CertaintyFactor.java`
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/CertaintyFactorCombine.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/CertaintyFactorTest.java`

**Interfaces:**
- Consumes: `@InfixOperator` annotation from `org.mvel3.operator`, `@Left`/`@Right` parameter annotations
- Produces: `CertaintyFactor(double cf)` record with static `and`, `or`, `not`, `combine`; factory methods `certainty(String)` and `certainty(double)`; `toCrisp()`; `compareTo`; `CertaintyFactorCombine` InfixOperator class

- [ ] **Step 1: Write CertaintyFactorTest**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class CertaintyFactorTest {

    @Test
    void validConstruction() {
        assertThat(new CertaintyFactor(-1.0).cf()).isEqualTo(-1.0);
        assertThat(new CertaintyFactor(0.0).cf()).isEqualTo(0.0);
        assertThat(new CertaintyFactor(1.0).cf()).isEqualTo(1.0);
    }

    @Test
    void invalidConstruction() {
        assertThatThrownBy(() -> new CertaintyFactor(-1.1))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CertaintyFactor(1.1))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nanRejected() {
        assertThatThrownBy(() -> new CertaintyFactor(Double.NaN))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void andIsMin() {
        var result = CertaintyFactor.and(new CertaintyFactor(0.7), new CertaintyFactor(0.5));
        assertThat(result.cf()).isEqualTo(0.5);
    }

    @Test
    void orIsMax() {
        var result = CertaintyFactor.or(new CertaintyFactor(0.7), new CertaintyFactor(0.5));
        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    void notIsNegation() {
        assertThat(CertaintyFactor.not(new CertaintyFactor(0.7)).cf()).isCloseTo(-0.7, within(1e-10));
    }

    @Test
    void combineBothPositive() {
        var result = CertaintyFactor.combine(new CertaintyFactor(0.7), new CertaintyFactor(0.5));
        // x + y*(1-x) = 0.7 + 0.5*0.3 = 0.85
        assertThat(result.cf()).isCloseTo(0.85, within(1e-10));
    }

    @Test
    void combineBothNegative() {
        var result = CertaintyFactor.combine(new CertaintyFactor(-0.4), new CertaintyFactor(-0.3));
        // x + y*(1+x) = -0.4 + (-0.3)*(0.6) = -0.4 - 0.18 = -0.58
        assertThat(result.cf()).isCloseTo(-0.58, within(1e-10));
    }

    @Test
    void combineMixedSign() {
        var result = CertaintyFactor.combine(new CertaintyFactor(0.6), new CertaintyFactor(-0.3));
        // (x + y) / (1 - min(|x|, |y|)) = (0.6 - 0.3) / (1 - 0.3) = 0.3/0.7
        assertThat(result.cf()).isCloseTo(0.3 / 0.7, within(1e-10));
    }

    @Test
    void combineUndefinedThrows() {
        assertThatThrownBy(() ->
            CertaintyFactor.combine(new CertaintyFactor(1.0), new CertaintyFactor(-1.0)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("undefined");
    }

    @Test
    void toCrispReturnsCf() {
        assertThat(new CertaintyFactor(0.7).toCrisp()).isEqualTo(0.7);
    }

    @Test
    void compareToOrdering() {
        var neg = new CertaintyFactor(-0.5);
        var pos = new CertaintyFactor(0.5);
        assertThat(neg.compareTo(pos)).isLessThan(0);
        assertThat(pos.compareTo(neg)).isGreaterThan(0);
    }

    @Test
    void factoryFromString() {
        assertThat(CertaintyFactor.certainty("0.7")).isEqualTo(new CertaintyFactor(0.7));
    }

    @Test
    void factoryFromDouble() {
        assertThat(CertaintyFactor.certainty(0.7)).isEqualTo(new CertaintyFactor(0.7));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=CertaintyFactorTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: compilation failure — `CertaintyFactor` class does not exist

- [ ] **Step 3: Implement CertaintyFactor record**

```java
package org.mvel3.imperfect;

public record CertaintyFactor(double cf) implements Comparable<CertaintyFactor> {

    public CertaintyFactor {
        if (!(cf >= -1.0 && cf <= 1.0)) {
            throw new IllegalArgumentException(
                "Certainty factor must be in [-1.0, 1.0], got: " + cf);
        }
    }

    public static CertaintyFactor certainty(String v) {
        return new CertaintyFactor(Double.parseDouble(v));
    }

    public static CertaintyFactor certainty(double v) {
        return new CertaintyFactor(v);
    }

    public static CertaintyFactor and(CertaintyFactor a, CertaintyFactor b) {
        return new CertaintyFactor(Math.min(a.cf, b.cf));
    }

    public static CertaintyFactor or(CertaintyFactor a, CertaintyFactor b) {
        return new CertaintyFactor(Math.max(a.cf, b.cf));
    }

    public static CertaintyFactor not(CertaintyFactor v) {
        return new CertaintyFactor(-v.cf);
    }

    public static CertaintyFactor combine(CertaintyFactor a, CertaintyFactor b) {
        double x = a.cf, y = b.cf;
        if (x >= 0 && y >= 0) {
            return new CertaintyFactor(x + y * (1 - x));
        }
        if (x <= 0 && y <= 0) {
            return new CertaintyFactor(x + y * (1 + x));
        }
        double minAbs = Math.min(Math.abs(x), Math.abs(y));
        if (minAbs >= 1.0) {
            throw new IllegalArgumentException(
                "combine is undefined when opposite-sign certainty factors both have |CF| = 1.0 — "
                + "the denominator (1 - min(|CF_a|, |CF_b|)) would be zero or negative");
        }
        return new CertaintyFactor((x + y) / (1 - minAbs));
    }

    public double toCrisp() {
        return cf;
    }

    @Override
    public int compareTo(CertaintyFactor other) {
        return Double.compare(this.cf, other.cf);
    }
}
```

- [ ] **Step 4: Implement CertaintyFactorCombine InfixOperator**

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

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=CertaintyFactorTest`
Expected: all 13 tests PASS

- [ ] **Step 6: Commit**

```
git add mvel3-core/src/main/java/org/mvel3/imperfect/CertaintyFactor.java mvel3-core/src/main/java/org/mvel3/imperfect/CertaintyFactorCombine.java mvel3-core/src/test/java/org/mvel3/imperfect/CertaintyFactorTest.java
git commit -m "wip: CertaintyFactor value type with combine operator Refs #611"
```

---

### Task 3: Type Migrations

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/imperfect/FuzzyValue.java` — add `toCrisp()`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/Point.java` — implement `Comparable<Point<D>>`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/UncertainQuantity.java` — implement `Comparable<UncertainQuantity<D>>`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — add cross-type UncertainQuantity methods
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/FuzzyValueTest.java` — add `toCrisp` test
- Test: `mvel3-core/src/test/java/org/mvel3/units/TypeMigrationTest.java` — new test for Point compareTo, UQ compareTo, Quantity cross-type

**Interfaces:**
- Consumes: existing `Point`, `UncertainQuantity`, `Quantity`, `FuzzyValue` records
- Produces: `FuzzyValue.toCrisp()` returning `double`; `Point<D> implements Comparable<Point<D>>` with `compareTo(Point<D>)`; `UncertainQuantity<D> implements Comparable<UncertainQuantity<D>>` with `compareTo(UncertainQuantity<D>)`; `Quantity.add(UncertainQuantity<D>)`, `Quantity.subtract(UncertainQuantity<D>)`, `Quantity.multiplyBy(UncertainQuantity<?>)`, `Quantity.divideBy(UncertainQuantity<?>)` cross-type methods

- [ ] **Step 1: Write tests for type migrations**

Add to `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/FuzzyValueTest.java`:

```java
@Test
void toCrispReturnsDegree() {
    assertThat(new FuzzyValue(0.7, "hot").toCrisp()).isEqualTo(0.7);
}
```

Create `mvel3-core/src/test/java/org/mvel3/units/TypeMigrationTest.java`:

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.units.temperature.Celsius;
import org.mvel3.units.temperature.Fahrenheit;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.*;

class TypeMigrationTest {

    private static final Celsius CELSIUS = new Celsius();
    private static final Fahrenheit FAHRENHEIT = new Fahrenheit();

    // --- Point compareTo ---

    @Test
    void pointCompareToGreater() {
        var p1 = Point.of("100", CELSIUS);
        var p2 = Point.of("50", CELSIUS);
        assertThat(p1.compareTo(p2)).isGreaterThan(0);
    }

    @Test
    void pointCompareToLess() {
        var p1 = Point.of("20", CELSIUS);
        var p2 = Point.of("50", CELSIUS);
        assertThat(p1.compareTo(p2)).isLessThan(0);
    }

    @Test
    void pointCompareToEqual() {
        var p1 = Point.of("100", CELSIUS);
        var p2 = Point.of("100", CELSIUS);
        assertThat(p1.compareTo(p2)).isEqualTo(0);
    }

    @Test
    void pointCompareToAcrossUnits() {
        // 100°C = 373.15K, 212°F = 373.15K — equal in SI
        var celsius = Point.of("100", CELSIUS);
        var fahrenheit = Point.of("212", FAHRENHEIT);
        assertThat(celsius.compareTo(fahrenheit)).isEqualTo(0);
    }

    // --- UncertainQuantity compareTo ---

    @Test
    void uncertainQuantityCompareToByValue() {
        var uq1 = UncertainQuantity.of(Quantity.of("100", CELSIUS), Quantity.of("5", CELSIUS));
        var uq2 = UncertainQuantity.of(Quantity.of("200", CELSIUS), Quantity.of("10", CELSIUS));
        assertThat(uq1.compareTo(uq2)).isLessThan(0);
    }

    @Test
    void uncertainQuantityCompareToIgnoresUncertainty() {
        var uq1 = UncertainQuantity.of(Quantity.of("100", CELSIUS), Quantity.of("5", CELSIUS));
        var uq2 = UncertainQuantity.of(Quantity.of("100", CELSIUS), Quantity.of("50", CELSIUS));
        assertThat(uq1.compareTo(uq2)).isEqualTo(0);
    }

    // --- Quantity cross-type with UncertainQuantity ---

    @Test
    void quantityAddUncertainQuantity() {
        var q = Quantity.of("100", CELSIUS);
        var uq = UncertainQuantity.of(Quantity.of("50", CELSIUS), Quantity.of("5", CELSIUS));
        UncertainQuantity<?> result = q.add(uq);
        assertThat(result.siValue()).isEqualByComparingTo(q.siValue().add(uq.siValue()));
    }

    @Test
    void quantitySubtractUncertainQuantity() {
        var q = Quantity.of("100", CELSIUS);
        var uq = UncertainQuantity.of(Quantity.of("50", CELSIUS), Quantity.of("5", CELSIUS));
        UncertainQuantity<?> result = q.subtract(uq);
        assertThat(result.siValue()).isEqualByComparingTo(q.siValue().subtract(uq.siValue()));
    }

    @Test
    void quantityMultiplyByUncertainQuantity() {
        var q = Quantity.of("10", CELSIUS);
        var uq = UncertainQuantity.of(Quantity.of("5", CELSIUS), Quantity.of("1", CELSIUS));
        UncertainQuantity<?> result = q.multiplyBy(uq);
        assertThat(result).isNotNull();
    }

    @Test
    void quantityDivideByUncertainQuantity() {
        var q = Quantity.of("100", CELSIUS);
        var uq = UncertainQuantity.of(Quantity.of("5", CELSIUS), Quantity.of("1", CELSIUS));
        UncertainQuantity<?> result = q.divideBy(uq);
        assertThat(result).isNotNull();
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest="FuzzyValueTest#toCrispReturnsDegree+TypeMigrationTest" -Dsurefire.failIfNoSpecifiedTests=false`
Expected: compilation failures — `toCrisp()` does not exist on FuzzyValue, `Point` does not implement Comparable, etc.

- [ ] **Step 3: Add toCrisp() to FuzzyValue**

Add to `FuzzyValue.java` before `compareTo`:

```java
public double toCrisp() {
    return degree;
}
```

- [ ] **Step 4: Make Point implement Comparable**

Change the record declaration in `Point.java`:

From:
```java
public record Point<D extends Dimension>(BigDecimal siValue, UnitType<D> unit, DimensionVector dims) {
```

To:
```java
public record Point<D extends Dimension>(BigDecimal siValue, UnitType<D> unit, DimensionVector dims)
        implements Comparable<Point<D>> {
```

Add before the `in` method:

```java
@Override
public int compareTo(Point<D> other) {
    return siValue.compareTo(other.siValue);
}
```

- [ ] **Step 5: Make UncertainQuantity implement Comparable**

Change the record declaration in `UncertainQuantity.java`:

From:
```java
public record UncertainQuantity<D extends Dimension>(
        BigDecimal siValue, double siUncertainty,
        UnitType<D> unit, DimensionVector dims) {
```

To:
```java
public record UncertainQuantity<D extends Dimension>(
        BigDecimal siValue, double siUncertainty,
        UnitType<D> unit, DimensionVector dims)
        implements Comparable<UncertainQuantity<D>> {
```

Add before `toString`:

```java
@Override
public int compareTo(UncertainQuantity<D> other) {
    return siValue.compareTo(other.siValue);
}
```

- [ ] **Step 6: Add cross-type methods to Quantity**

Add to `Quantity.java` after the existing `divideBy(Quantity<?>)` method:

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

- [ ] **Step 7: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest="FuzzyValueTest+TypeMigrationTest"`
Expected: all tests PASS

- [ ] **Step 8: Run full test suite to verify no regressions**

Run: `mvn test -pl mvel3-core`
Expected: all tests PASS (existing handlers still active, new methods are additive)

- [ ] **Step 9: Commit**

```
git add mvel3-core/src/main/java/org/mvel3/imperfect/FuzzyValue.java mvel3-core/src/main/java/org/mvel3/units/Point.java mvel3-core/src/main/java/org/mvel3/units/UncertainQuantity.java mvel3-core/src/main/java/org/mvel3/units/Quantity.java mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyValueTest.java mvel3-core/src/test/java/org/mvel3/units/TypeMigrationTest.java
git commit -m "wip: type migrations — toCrisp, Comparable, cross-type methods Refs #611"
```

---

## Batch 2: Convention Resolver

After this batch: the OverloadRewriter uses convention-based method discovery for all types except BigDecimal. The four hard-coded handlers are deleted. The UnaryExpr handling in MVELToJavaRewriter is convention-based. All existing transpiler and compiler tests still pass.

### Task 4: Convention-Based OverloadRewriter + UnaryExpr

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java` — add `conventionResolve()`, delete four handlers and their helpers
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:627-642` — convention-based unary `!`

**Interfaces:**
- Consumes: `ResolvedType.isReferenceType()`, `ResolvedType.asReferenceType().getAllMethods()` from JavaParser type solver; convention method signatures on Quantity, Point, UncertainQuantity, FuzzyValue, Probability, CertaintyFactor
- Produces: `conventionResolve(ResolvedType, Expression, Expression, Operator, ResolvedType)` returning `Expression` or `null`; convention-aware unary `!` in MVELToJavaRewriter

- [ ] **Step 1: Verify existing tests pass before refactoring**

Run: `mvn test -pl mvel3-core`
Expected: all tests PASS — baseline before refactoring

- [ ] **Step 2: Add conventionResolve() method to OverloadRewriter**

Add the following after the existing `overload()` method (after line 427) and before the `Holder` class:

```java
private static final Map<BinaryExpr.Operator, List<String>> CONVENTION_TABLE = Map.ofEntries(
    Map.entry(BinaryExpr.Operator.PLUS,           List.of("add", "shift")),
    Map.entry(BinaryExpr.Operator.MINUS,           List.of("subtract", "unshift", "distance")),
    Map.entry(BinaryExpr.Operator.MULTIPLY,        List.of("multiply", "multiplyBy")),
    Map.entry(BinaryExpr.Operator.DIVIDE,          List.of("divideBy", "divide")),
    Map.entry(BinaryExpr.Operator.AND,             List.of("and")),
    Map.entry(BinaryExpr.Operator.OR,              List.of("or")),
    Map.entry(BinaryExpr.Operator.EQUALS,          List.of("compareTo")),
    Map.entry(BinaryExpr.Operator.NOT_EQUALS,      List.of("compareTo")),
    Map.entry(BinaryExpr.Operator.LESS,            List.of("compareTo")),
    Map.entry(BinaryExpr.Operator.LESS_EQUALS,     List.of("compareTo")),
    Map.entry(BinaryExpr.Operator.GREATER,         List.of("compareTo")),
    Map.entry(BinaryExpr.Operator.GREATER_EQUALS,  List.of("compareTo"))
);

private static final Set<BinaryExpr.Operator> COMPARISON_OPS = Set.of(
    BinaryExpr.Operator.EQUALS, BinaryExpr.Operator.NOT_EQUALS,
    BinaryExpr.Operator.LESS, BinaryExpr.Operator.LESS_EQUALS,
    BinaryExpr.Operator.GREATER, BinaryExpr.Operator.GREATER_EQUALS
);

private Expression conventionResolve(ResolvedType subject, Expression left, Expression right,
                                      BinaryExpr.Operator op, ResolvedType rightType) {
    if (!subject.isReferenceType()) {
        return null;
    }

    List<String> candidates = CONVENTION_TABLE.get(op);
    if (candidates == null) {
        return null;
    }

    List<ResolvedMethodDeclaration> allMethods = subject.asReferenceType().getAllMethods();
    String leftTypeName = subject.describe();
    int genIdx = leftTypeName.indexOf('<');
    String leftRawName = genIdx > 0 ? leftTypeName.substring(0, genIdx) : leftTypeName;
    String leftSimpleName = leftRawName.substring(leftRawName.lastIndexOf('.') + 1);

    String rightDesc = rightType != null ? rightType.describe() : null;
    int rightGenIdx = rightDesc != null ? rightDesc.indexOf('<') : -1;
    String rightRawDesc = rightGenIdx > 0 ? rightDesc.substring(0, rightGenIdx) : rightDesc;

    for (String candidateName : candidates) {
        // Static method search: candidate(LeftType, RightType)
        for (ResolvedMethodDeclaration m : allMethods) {
            if (!m.getName().equals(candidateName) || !m.isStatic() || m.getNumberOfParams() != 2) {
                continue;
            }
            String param0 = m.getParam(0).describeType();
            String param1 = m.getParam(1).describeType();
            if (matchesType(param0, leftTypeName, leftRawName)
                && (rightDesc == null || matchesType(param1, rightDesc, rightRawDesc))) {
                context.getUnit().addImport(leftRawName);
                MethodCallExpr call = new MethodCallExpr(candidateName, left.clone(), right.clone());
                call.setScope(new NameExpr(leftSimpleName));
                return wrapComparison(call, op);
            }
        }

        // Instance method search: left.candidate(RightType)
        for (ResolvedMethodDeclaration m : allMethods) {
            if (!m.getName().equals(candidateName) || m.isStatic() || m.getNumberOfParams() != 1) {
                continue;
            }
            String param0 = m.getParam(0).describeType();
            if (rightDesc == null || matchesType(param0, rightDesc, rightRawDesc)) {
                List<Expression> args = getArgumentsWithUnwrap(right.clone());
                MethodCallExpr call = new MethodCallExpr(candidateName, args.toArray(new Expression[0]));
                call.setScope(left.clone());
                return wrapComparison(call, op);
            }
        }
    }

    // Numeric comparison fallback: toCrisp() for imperfect types compared to numeric
    if (COMPARISON_OPS.contains(op) && rightType != null && isNumericType(rightType)) {
        for (ResolvedMethodDeclaration m : allMethods) {
            if (m.getName().equals("toCrisp") && !m.isStatic() && m.getNumberOfParams() == 0) {
                MethodCallExpr crispCall = new MethodCallExpr("toCrisp");
                crispCall.setScope(left.clone());
                return new BinaryExpr(crispCall, right.clone(), op);
            }
        }
    }

    // Convention-aware error: type has convention methods but not for this operator
    if (!COMPARISON_OPS.contains(op)) {
        List<String> supported = new java.util.ArrayList<>();
        for (var entry : CONVENTION_TABLE.entrySet()) {
            if (COMPARISON_OPS.contains(entry.getKey())) continue;
            for (String name : entry.getValue()) {
                for (ResolvedMethodDeclaration m : allMethods) {
                    if (m.getName().equals(name) && !m.declaringType().getQualifiedName().equals("java.lang.Object")) {
                        supported.add(entry.getKey().asString() + " (" + name + ")");
                        break;
                    }
                }
            }
        }
        if (!supported.isEmpty()) {
            throw new RuntimeException("Type " + leftSimpleName + " does not support operator "
                + op.asString() + " — supported operators: " + String.join(", ", supported));
        }
    }

    return null;
}

private static boolean matchesType(String paramType, String fullType, String rawType) {
    return paramType.equals(fullType) || paramType.equals(rawType)
        || (fullType.startsWith(paramType + "<"));
}

private static boolean isNumericType(ResolvedType type) {
    if (type.isPrimitive()) {
        String name = type.describe();
        return name.equals("double") || name.equals("float") || name.equals("int")
            || name.equals("long") || name.equals("short") || name.equals("byte");
    }
    if (!type.isReferenceType()) return false;
    String desc = type.describe();
    return desc.equals("java.lang.Double") || desc.equals("java.lang.Float")
        || desc.equals("java.lang.Integer") || desc.equals("java.lang.Long")
        || desc.equals("java.math.BigDecimal") || desc.equals("java.math.BigInteger");
}

private Expression wrapComparison(MethodCallExpr call, BinaryExpr.Operator op) {
    if (!COMPARISON_OPS.contains(op)) {
        return call;
    }
    // compareTo wrapping: call.compareTo(right) → (call) [op] 0
    return new BinaryExpr(call, new IntegerLiteralExpr("0"), op);
}
```

Add these imports at the top of `OverloadRewriter.java`:

```java
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import java.util.Set;
```

- [ ] **Step 3: Modify overload() to call conventionResolve as fallback**

Change the `overload(ResolvedType, Expression, Expression, Operator, ResolvedType)` method (lines 410-427):

From:
```java
    public Expression overload(ResolvedType subject, Expression left, Expression right, BinaryExpr.Operator op, ResolvedType rightType) {
        String                       key      = describe(subject);
        Function<Holder, Expression> overload = overloads.get(key);

        if (overload == null) {
            int idx = key.indexOf('<');
            if (idx > 0) {
                overload = overloads.get(key.substring(0, idx));
            }
        }

        if (overload != null) {
            boolean needsCast = rightType != null && !subject.equals(rightType);
            return overload.apply(new Holder(left, right, op, needsCast, subject, rightType));
        }

        return null;
    }
```

To:
```java
    public Expression overload(ResolvedType subject, Expression left, Expression right, BinaryExpr.Operator op, ResolvedType rightType) {
        String                       key      = describe(subject);
        Function<Holder, Expression> overload = overloads.get(key);

        if (overload == null) {
            int idx = key.indexOf('<');
            if (idx > 0) {
                overload = overloads.get(key.substring(0, idx));
            }
        }

        if (overload != null) {
            boolean needsCast = rightType != null && !subject.equals(rightType);
            return overload.apply(new Holder(left, right, op, needsCast, subject, rightType));
        }

        return conventionResolve(subject, left, right, op, rightType);
    }
```

- [ ] **Step 4: Remove four handler methods and their helpers from OverloadRewriter**

Delete these methods and fields from `OverloadRewriter.java`:

- `quantityOverload()` (lines 86-144)
- `pointOverload()` (lines 177-213)
- `isPointType()` (lines 215-219)
- `POINT_NAME` (line 175)
- `uncertainQuantityOverload()` (lines 223-263)
- `isUncertainQuantityType()` (lines 265-269)
- `UNCERTAIN_QUANTITY_NAME` (line 221)
- `fuzzyValueOverload()` (lines 273-300)
- `FUZZY_VALUE_NAME` (line 271)
- `rewritePointMethodCall()` (lines 302-307)
- `rewriteCompareTo()` (lines 309-317)

Remove the four registration calls from the constructor:

From:
```java
    public OverloadRewriter(TranspilerContext context) {
        this.context = context;

        Solver solver = context.getFacade().getSymbolSolver();

        bigDecimalType = solver.classToResolvedType(BigDecimal.class);
        bigIntegerType = solver.classToResolvedType(BigInteger.class);
        mathContext    = handleParserResult(context.getParser().parseExpression("MathContext.DECIMAL128"));

        bigDecimalOverload();
        quantityOverload();
        pointOverload();
        uncertainQuantityOverload();
        fuzzyValueOverload();
    }
```

To:
```java
    public OverloadRewriter(TranspilerContext context) {
        this.context = context;

        Solver solver = context.getFacade().getSymbolSolver();

        bigDecimalType = solver.classToResolvedType(BigDecimal.class);
        bigIntegerType = solver.classToResolvedType(BigInteger.class);
        mathContext    = handleParserResult(context.getParser().parseExpression("MathContext.DECIMAL128"));

        bigDecimalOverload();
    }
```

- [ ] **Step 5: Make UnaryExpr handling convention-based in MVELToJavaRewriter**

In `MVELToJavaRewriter.java`, change lines 627-642:

From:
```java
            case "UnaryExpr":
                UnaryExpr unaryExpr = (UnaryExpr) node;
                if (unaryExpr.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
                    rewriteNode(unaryExpr.getExpression());
                    try {
                        ResolvedType operandType = unaryExpr.getExpression().calculateResolvedType();
                        if (operandType.describe().equals("org.mvel3.imperfect.FuzzyValue")) {
                            context.getUnit().addImport("org.mvel3.imperfect.FuzzyValue");
                            MethodCallExpr notCall = new MethodCallExpr("not", unaryExpr.getExpression().clone());
                            notCall.setScope(new NameExpr("FuzzyValue"));
                            unaryExpr.replace(notCall);
                            break;
                        }
                    } catch (Exception e) {
                        // Type resolution failed — leave !expr for Java boolean handling
                    }
```

To:
```java
            case "UnaryExpr":
                UnaryExpr unaryExpr = (UnaryExpr) node;
                if (unaryExpr.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
                    rewriteNode(unaryExpr.getExpression());
                    try {
                        ResolvedType operandType = unaryExpr.getExpression().calculateResolvedType();
                        if (operandType.isReferenceType()) {
                            String typeName = operandType.describe();
                            int genIdx = typeName.indexOf('<');
                            String rawName = genIdx > 0 ? typeName.substring(0, genIdx) : typeName;
                            String simpleName = rawName.substring(rawName.lastIndexOf('.') + 1);
                            for (ResolvedMethodDeclaration m : operandType.asReferenceType().getAllMethods()) {
                                if (m.getName().equals("not") && m.isStatic() && m.getNumberOfParams() == 1) {
                                    context.getUnit().addImport(rawName);
                                    MethodCallExpr notCall = new MethodCallExpr("not", unaryExpr.getExpression().clone());
                                    notCall.setScope(new NameExpr(simpleName));
                                    unaryExpr.replace(notCall);
                                    break;
                                }
                            }
                        }
                    } catch (Exception e) {
                        // Type resolution failed — leave !expr for Java boolean handling
                    }
```

Add this import to `MVELToJavaRewriter.java` if not present:

```java
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
```

- [ ] **Step 6: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: all existing tests PASS — convention resolver produces identical generated code

- [ ] **Step 7: Commit**

```
git add mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java
git commit -m "wip: convention-based OverloadRewriter, remove four hard-coded handlers Refs #611"
```

---

## Batch 3: Interpreted Mode + End-to-End Tests

After this batch: the interpreter uses convention-based MethodHandle caching for all operators. TCK-style dual-mode tests verify Probability and CertaintyFactor work end-to-end in both compiled and interpreted modes.

### Task 5: Interpreter Convention Dispatch

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — replace hard-coded instanceof checks with convention caching

**Interfaces:**
- Consumes: `java.lang.invoke.MethodHandles`, `java.lang.invoke.MethodHandle`, `java.util.concurrent.ConcurrentHashMap`; convention method signatures on value types (static `and`/`or`/`not`, instance `add`/`subtract`, etc.)
- Produces: `ConventionCacheKey(Class, String, Class)` for binary operators, `UnaryConventionKey(Class, String)` for unary; `resolveHandle(Class, String, Class)` and `resolveStaticHandle(Class, String)` returning `MethodHandle` or `null`

- [ ] **Step 1: Add cache infrastructure to Mvel3InterpreterVisitor**

Add these fields and inner records after the `evalContext` field (line 20):

```java
record ConventionCacheKey(Class<?> leftType, String methodName, Class<?> rightType) {}
record UnaryConventionKey(Class<?> operandType, String methodName) {}

private static final ConcurrentHashMap<ConventionCacheKey, MethodHandle> operatorMethodCache =
    new ConcurrentHashMap<>();
private static final ConcurrentHashMap<UnaryConventionKey, MethodHandle> unaryMethodCache =
    new ConcurrentHashMap<>();

private static final MethodHandle SENTINEL;
static {
    try {
        SENTINEL = MethodHandles.lookup().findStatic(Mvel3InterpreterVisitor.class, "sentinel", MethodType.methodType(Object.class));
    } catch (Exception e) {
        throw new ExceptionInInitializerError(e);
    }
}

@SuppressWarnings("unused")
private static Object sentinel() { return null; }

private static MethodHandle resolveHandle(Class<?> leftType, String methodName, Class<?> rightType) {
    // Static: Type.method(LeftType, RightType)
    try {
        return MethodHandles.publicLookup().findStatic(leftType, methodName,
            MethodType.methodType(leftType, leftType, rightType));
    } catch (NoSuchMethodException | IllegalAccessException ignored) {}

    // Static with broader return type: search declared methods
    for (java.lang.reflect.Method m : leftType.getDeclaredMethods()) {
        if (m.getName().equals(methodName) && java.lang.reflect.Modifier.isStatic(m.getModifiers())
            && m.getParameterCount() == 2
            && m.getParameterTypes()[0].isAssignableFrom(leftType)
            && m.getParameterTypes()[1].isAssignableFrom(rightType)) {
            try {
                return MethodHandles.publicLookup().unreflect(m);
            } catch (IllegalAccessException ignored) {}
        }
    }

    // Instance: left.method(RightType)
    for (java.lang.reflect.Method m : leftType.getMethods()) {
        if (m.getName().equals(methodName) && !java.lang.reflect.Modifier.isStatic(m.getModifiers())
            && m.getParameterCount() == 1
            && m.getParameterTypes()[0].isAssignableFrom(rightType)) {
            try {
                return MethodHandles.publicLookup().unreflect(m);
            } catch (IllegalAccessException ignored) {}
        }
    }

    return null;
}

private static MethodHandle resolveStaticHandle(Class<?> type, String methodName) {
    for (java.lang.reflect.Method m : type.getDeclaredMethods()) {
        if (m.getName().equals(methodName) && java.lang.reflect.Modifier.isStatic(m.getModifiers())
            && m.getParameterCount() == 1) {
            try {
                return MethodHandles.publicLookup().unreflect(m);
            } catch (IllegalAccessException ignored) {}
        }
    }
    return null;
}

private static MethodHandle lookupBinaryConvention(Class<?> leftType, String methodName, Class<?> rightType) {
    ConventionCacheKey key = new ConventionCacheKey(leftType, methodName, rightType);
    MethodHandle cached = operatorMethodCache.get(key);
    if (cached != null) {
        return cached == SENTINEL ? null : cached;
    }
    MethodHandle resolved = resolveHandle(leftType, methodName, rightType);
    operatorMethodCache.put(key, resolved != null ? resolved : SENTINEL);
    return resolved;
}

private static MethodHandle lookupUnaryConvention(Class<?> type, String methodName) {
    UnaryConventionKey key = new UnaryConventionKey(type, methodName);
    MethodHandle cached = unaryMethodCache.get(key);
    if (cached != null) {
        return cached == SENTINEL ? null : cached;
    }
    MethodHandle resolved = resolveStaticHandle(type, methodName);
    unaryMethodCache.put(key, resolved != null ? resolved : SENTINEL);
    return resolved;
}
```

Add these imports at the top of `Mvel3InterpreterVisitor.java`:

```java
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.concurrent.ConcurrentHashMap;
```

- [ ] **Step 2: Replace hard-coded && and || with convention dispatch**

In `visitBinaryOperatorExpression()`, replace lines 258-276:

From:
```java
            if ("&&".equals(op)) {
                if (left instanceof org.mvel3.imperfect.FuzzyValue fl) {
                    Object right = visit(ctx.expression(1));
                    if (!(right instanceof org.mvel3.imperfect.FuzzyValue)) {
                        throw createException("Cannot AND FuzzyValue with " + (right == null ? "null" : right.getClass().getSimpleName()), ctx);
                    }
                    return org.mvel3.imperfect.FuzzyValue.and(fl, (org.mvel3.imperfect.FuzzyValue) right);
                }
                return toBoolean(left) && toBoolean(visit(ctx.expression(1)));
            }
            if ("||".equals(op)) {
                if (left instanceof org.mvel3.imperfect.FuzzyValue fl) {
                    Object right = visit(ctx.expression(1));
                    if (!(right instanceof org.mvel3.imperfect.FuzzyValue)) {
                        throw createException("Cannot OR FuzzyValue with " + (right == null ? "null" : right.getClass().getSimpleName()), ctx);
                    }
                    return org.mvel3.imperfect.FuzzyValue.or(fl, (org.mvel3.imperfect.FuzzyValue) right);
                }
                return toBoolean(left) || toBoolean(visit(ctx.expression(1)));
            }
```

To:
```java
            if ("&&".equals(op)) {
                if (left != null && !(left instanceof Number) && !(left instanceof Boolean) && !(left instanceof String)) {
                    Object rightVal = visit(ctx.expression(1));
                    try {
                        MethodHandle andMethod = lookupBinaryConvention(left.getClass(), "and", rightVal.getClass());
                        if (andMethod != null) {
                            return andMethod.invoke(left, rightVal);
                        }
                    } catch (Throwable t) {
                        if (t instanceof RuntimeException re) throw re;
                        throw wrapException(new RuntimeException(t), ctx);
                    }
                }
                return toBoolean(left) && toBoolean(visit(ctx.expression(1)));
            }
            if ("||".equals(op)) {
                if (left != null && !(left instanceof Number) && !(left instanceof Boolean) && !(left instanceof String)) {
                    Object rightVal = visit(ctx.expression(1));
                    try {
                        MethodHandle orMethod = lookupBinaryConvention(left.getClass(), "or", rightVal.getClass());
                        if (orMethod != null) {
                            return orMethod.invoke(left, rightVal);
                        }
                    } catch (Throwable t) {
                        if (t instanceof RuntimeException re) throw re;
                        throw wrapException(new RuntimeException(t), ctx);
                    }
                }
                return toBoolean(left) || toBoolean(visit(ctx.expression(1)));
            }
```

- [ ] **Step 3: Add convention dispatch for arithmetic operators in visitBinaryOperatorExpression**

In the `switch (op)` block (lines 280-298), change the arithmetic cases:

From:
```java
            return switch (op) {
                case "+" -> ArithmeticOps.add(left, right);
                case "-" -> ArithmeticOps.subtract(left, right);
                case "*" -> ArithmeticOps.multiply(left, right);
                case "/" -> ArithmeticOps.divide(left, right);
```

To:
```java
            return switch (op) {
                case "+" -> {
                    if (left != null && !(left instanceof Number) && !(left instanceof String)) {
                        MethodHandle h = lookupBinaryConvention(left.getClass(), "add", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "shift", right.getClass());
                        if (h != null) { try { yield h.invoke(left, right); } catch (Throwable t) { throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx); } }
                    }
                    yield ArithmeticOps.add(left, right);
                }
                case "-" -> {
                    if (left != null && !(left instanceof Number)) {
                        MethodHandle h = lookupBinaryConvention(left.getClass(), "subtract", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "unshift", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "distance", right.getClass());
                        if (h != null) { try { yield h.invoke(left, right); } catch (Throwable t) { throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx); } }
                    }
                    yield ArithmeticOps.subtract(left, right);
                }
                case "*" -> {
                    if (left != null && !(left instanceof Number)) {
                        MethodHandle h = lookupBinaryConvention(left.getClass(), "multiply", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "multiplyBy", right.getClass());
                        if (h != null) { try { yield h.invoke(left, right); } catch (Throwable t) { throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx); } }
                    }
                    yield ArithmeticOps.multiply(left, right);
                }
                case "/" -> {
                    if (left != null && !(left instanceof Number)) {
                        MethodHandle h = lookupBinaryConvention(left.getClass(), "divideBy", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "divide", right.getClass());
                        if (h != null) { try { yield h.invoke(left, right); } catch (Throwable t) { throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx); } }
                    }
                    yield ArithmeticOps.divide(left, right);
                }
```

- [ ] **Step 4: Replace hard-coded ! with convention dispatch**

In `visitUnaryOperatorExpression()`, change line 512-514:

From:
```java
                case "!" -> value instanceof org.mvel3.imperfect.FuzzyValue fv
                            ? org.mvel3.imperfect.FuzzyValue.not(fv)
                            : !toBoolean(value);
```

To:
```java
                case "!" -> {
                    if (value != null && !(value instanceof Boolean) && !(value instanceof Number) && !(value instanceof String)) {
                        try {
                            MethodHandle notMethod = lookupUnaryConvention(value.getClass(), "not");
                            if (notMethod != null) {
                                yield notMethod.invoke(value);
                            }
                        } catch (Throwable t) {
                            if (t instanceof RuntimeException re) throw re;
                            throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx);
                        }
                    }
                    yield !toBoolean(value);
                }
```

- [ ] **Step 5: Add toCrisp() fallback for numeric comparisons in ArithmeticOps**

In `ArithmeticOps.java`, modify `intCompare()` to add a toCrisp fallback before the exception. Change lines 103-116:

From:
```java
    static int intCompare(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return Integer.compare(li, ri);}
        if (left instanceof Long ll && right instanceof Long rl) {return Long.compare(ll, rl);}
        if (left instanceof Number nl && right instanceof Number nr) {
            return Double.compare(nl.doubleValue(), nr.doubleValue());
        }
        if (left instanceof Comparable l && right instanceof Comparable r) {
            @SuppressWarnings("unchecked")
            int result = l.compareTo(r);
            return result;
        }
        throw new IllegalArgumentException(
                "Cannot compare " + typeName(left) + " and " + typeName(right));
    }
```

To:
```java
    static int intCompare(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return Integer.compare(li, ri);}
        if (left instanceof Long ll && right instanceof Long rl) {return Long.compare(ll, rl);}
        if (left instanceof Number nl && right instanceof Number nr) {
            return Double.compare(nl.doubleValue(), nr.doubleValue());
        }
        if (left instanceof Comparable l && right instanceof Comparable r) {
            try {
                @SuppressWarnings("unchecked")
                int result = l.compareTo(r);
                return result;
            } catch (ClassCastException ignored) {
                // Fall through to toCrisp
            }
        }
        // toCrisp() fallback: imperfect types vs numeric
        if (right instanceof Number nr) {
            try {
                java.lang.reflect.Method toCrisp = left.getClass().getMethod("toCrisp");
                Object crispValue = toCrisp.invoke(left);
                if (crispValue instanceof Number cn) {
                    return Double.compare(cn.doubleValue(), nr.doubleValue());
                }
            } catch (ReflectiveOperationException ignored) {}
        }
        if (left instanceof Number nl) {
            try {
                java.lang.reflect.Method toCrisp = right.getClass().getMethod("toCrisp");
                Object crispValue = toCrisp.invoke(right);
                if (crispValue instanceof Number cn) {
                    return Double.compare(nl.doubleValue(), cn.doubleValue());
                }
            } catch (ReflectiveOperationException ignored) {}
        }
        throw new IllegalArgumentException(
                "Cannot compare " + typeName(left) + " and " + typeName(right));
    }
```

- [ ] **Step 6: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: all existing tests PASS — convention dispatch produces same results as hard-coded handlers

- [ ] **Step 7: Commit**

```
git add mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java mvel3-core/src/main/java/org/mvel3/interpreter/ArithmeticOps.java
git commit -m "wip: interpreter convention dispatch with MethodHandle caching Refs #611"
```

---

### Task 6: End-to-End Imperfect Reasoning TCK Test

**Files:**
- Create: `../../mvel3-imperfect/src/test/java/org/mvel3/tck/ImperfectReasoningTest.java`

**Interfaces:**
- Consumes: `DualModeTest` interface, `ExecutionMode` enum, `Probability`, `CertaintyFactor`, `CertaintyFactorCombine`, `MVELBuilder.addOperator()`
- Produces: TCK-style dual-mode test covering Probability and CertaintyFactor end-to-end (compiled + interpreted)

- [ ] **Step 1: Write ImperfectReasoningTest**

```java
package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Type;
import org.mvel3.imperfect.CertaintyFactor;
import org.mvel3.imperfect.Probability;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * TCK for imperfect reasoning value types.
 *
 * Theme: a medical diagnosis system evaluates symptom probabilities
 * and expert certainty factors to recommend treatments.
 */
public class ImperfectReasoningTest implements DualModeTest {

    @Override
    public Set<String> getImports() {
        Set<String> imports = DualModeTest.super.getImports();
        imports.add("org.mvel3.imperfect.Probability");
        imports.add("org.mvel3.imperfect.CertaintyFactor");
        return imports;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> PROB_TYPES = Map.of(
        "pFault", Type.type(Probability.class),
        "pSymptom", Type.type(Probability.class)
    );

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> CF_TYPES = Map.of(
        "cf1", Type.type(CertaintyFactor.class),
        "cf2", Type.type(CertaintyFactor.class)
    );

    // ================================================================
    // Theme 1: Probability — symptom analysis for diagnosis
    // ================================================================

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityAnd_jointProbability(ExecutionMode mode) {
        // P(fault AND symptom) = P(fault) * P(symptom) = 0.8 * 0.9 = 0.72
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        vars.put("pSymptom", new Probability(0.9));
        Probability result = (Probability) eval(mode,
            "pFault && pSymptom", PROB_TYPES, vars);
        assertThat(result.value()).isCloseTo(0.72, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityOr_unionProbability(ExecutionMode mode) {
        // P(fault OR symptom) = 0.8 + 0.9 - 0.72 = 0.98
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        vars.put("pSymptom", new Probability(0.9));
        Probability result = (Probability) eval(mode,
            "pFault || pSymptom", PROB_TYPES, vars);
        assertThat(result.value()).isCloseTo(0.98, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityNot_complement(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        Probability result = (Probability) eval(mode,
            "!pFault", PROB_TYPES, vars);
        assertThat(result.value()).isCloseTo(0.2, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityMultiply_synonymForAnd(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        vars.put("pSymptom", new Probability(0.9));
        Probability result = (Probability) eval(mode,
            "pFault * pSymptom", PROB_TYPES, vars);
        assertThat(result.value()).isCloseTo(0.72, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityComparison(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        vars.put("pSymptom", new Probability(0.9));
        assertThat(eval(mode, "pFault < pSymptom", PROB_TYPES, vars)).isEqualTo(true);
        assertThat(eval(mode, "pFault > pSymptom", PROB_TYPES, vars)).isEqualTo(false);
    }

    // ================================================================
    // Theme 2: CertaintyFactor — expert confidence aggregation
    // ================================================================

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void certaintyFactorAnd_conjunction(ExecutionMode mode) {
        // CF(A AND B) = min(0.7, 0.5) = 0.5
        Map<String, Object> vars = new HashMap<>();
        vars.put("cf1", new CertaintyFactor(0.7));
        vars.put("cf2", new CertaintyFactor(0.5));
        CertaintyFactor result = (CertaintyFactor) eval(mode,
            "cf1 && cf2", CF_TYPES, vars);
        assertThat(result.cf()).isEqualTo(0.5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void certaintyFactorOr_disjunction(ExecutionMode mode) {
        // CF(A OR B) = max(0.7, 0.5) = 0.7
        Map<String, Object> vars = new HashMap<>();
        vars.put("cf1", new CertaintyFactor(0.7));
        vars.put("cf2", new CertaintyFactor(0.5));
        CertaintyFactor result = (CertaintyFactor) eval(mode,
            "cf1 || cf2", CF_TYPES, vars);
        assertThat(result.cf()).isEqualTo(0.7);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void certaintyFactorNot_negation(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("cf1", new CertaintyFactor(0.7));
        CertaintyFactor result = (CertaintyFactor) eval(mode,
            "!cf1", CF_TYPES, vars);
        assertThat(result.cf()).isCloseTo(-0.7, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void certaintyFactorComparison(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("cf1", new CertaintyFactor(0.7));
        vars.put("cf2", new CertaintyFactor(0.5));
        assertThat(eval(mode, "cf1 > cf2", CF_TYPES, vars)).isEqualTo(true);
    }
}
```

- [ ] **Step 2: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=ImperfectReasoningTest`
Expected: all tests PASS in both COMPILED and INTERPRETED modes

- [ ] **Step 3: Run full test suite to verify no regressions**

Run: `mvn test -pl mvel3-core`
Expected: all tests PASS

- [ ] **Step 4: Commit**

```
git add mvel3-core/src/test/java/org/mvel3/tck/ImperfectReasoningTest.java
git commit -m "wip: imperfect reasoning TCK tests — Probability and CertaintyFactor dual-mode Refs #611"
```

---

## References

- `docs/specs/issue-611-imperfect-reasoning/2026-12-13-imperfect-reasoning-operators-design.md` — design spec this plan implements
- `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java` — the class being refactored
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:627-642` — unary expr handling
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:236-307,493-527` — interpreter operator dispatch
- `mvel3-core/src/main/java/org/mvel3/interpreter/ArithmeticOps.java:103-116` — intCompare with Comparable fallback
- `mvel3-core/src/main/java/org/mvel3/imperfect/FuzzyValue.java` — existing convention-conforming type
- `mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — type migration target
- `mvel3-core/src/main/java/org/mvel3/units/Point.java` — type migration target
- `mvel3-core/src/main/java/org/mvel3/units/UncertainQuantity.java` — type migration target
- `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/FuzzyValueTest.java` — unit test template
- `../../mvel3-imperfect/src/test/java/org/mvel3/tck/FuzzyTest.java` — TCK test template (DualModeTest pattern)
- `specs/issue-611-imperfect-reasoning/decisions.md` — D1-D13 decision records
- GitHub #611 — imperfect reasoning operators
