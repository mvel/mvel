# Derived Dimension Algebra Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-602-derived-dimension-algebra/2026-12-08-derived-dimension-algebra-design.md`
**Focal issue:** #602 — derived dimension algebra (velocity = length/time)
**Issue group:** #602

**Goal:** Enable cross-dimension arithmetic (`5m / 2s` → `Quantity<Velocity>`) with
transpiler-computed dimension vectors and named derived dimension resolution.

**Architecture:** Add `DimensionVector` record for dimension exponent tracking.
Make `UnitType.dimensionVector()` required. Extend `Quantity` with cross-dimension
`multiplyBy`/`divideBy` methods and runtime dimension checking. Register a Quantity
overload function in `OverloadRewriter` to lower `*`/`/` between quantities to the
correct method calls. `DimensionRegistry` maps exponent vectors to named dimension
types.

**Tech Stack:** Java 17+, JUnit 5 + AssertJ, IntelliJ MCP for refactoring

## Global Constraints

- Pre-release: no backward compatibility. All call sites update freely.
- `javaparser-mvel` fork (`3.25.5-mvel3-1`) must be built locally first.
- All tests use JUnit 5 + AssertJ.
- Build: `mvn clean install`. Test: `mvn test -Dtest=<TestClass>`.
- Use IntelliJ MCP tools for all code navigation and refactoring.

---

## Batch 1: Foundation — DimensionVector and Annotations

New types with no dependencies on existing code. Independently testable.

### Task 1: DimensionVector record and DimensionMismatchException

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/DimensionVector.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/DimensionMismatchException.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/DimensionVectorTest.java`

**Interfaces:**
- Produces: `DimensionVector` record with `of()`, `forDimension()`, `multiply()`, `divide()`, `power()`, `isDimensionless()`, `DIMENSIONLESS` constant. `DimensionMismatchException` with `expected()` and `actual()` accessors.

- [ ] **Step 1: Write failing tests for DimensionVector**

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class DimensionVectorTest {

    @Test
    void of_singleDimension() {
        DimensionVector v = DimensionVector.of(Length.class);
        assertThat(v.exponents()).containsEntry(Length.class, 1);
        assertThat(v.exponents()).hasSize(1);
    }

    @Test
    void dimensionless_isEmpty() {
        assertThat(DimensionVector.DIMENSIONLESS.exponents()).isEmpty();
        assertThat(DimensionVector.DIMENSIONLESS.isDimensionless()).isTrue();
    }

    @Test
    void multiply_addExponents() {
        DimensionVector length = DimensionVector.of(Length.class);
        DimensionVector time = DimensionVector.of(Time.class);
        DimensionVector result = length.multiply(time);
        assertThat(result.exponents()).containsEntry(Length.class, 1);
        assertThat(result.exponents()).containsEntry(Time.class, 1);
    }

    @Test
    void divide_subtractExponents() {
        DimensionVector length = DimensionVector.of(Length.class);
        DimensionVector time = DimensionVector.of(Time.class);
        DimensionVector velocity = length.divide(time);
        assertThat(velocity.exponents()).containsEntry(Length.class, 1);
        assertThat(velocity.exponents()).containsEntry(Time.class, -1);
    }

    @Test
    void divide_sameDimension_producesDimensionless() {
        DimensionVector length = DimensionVector.of(Length.class);
        DimensionVector ratio = length.divide(length);
        assertThat(ratio.isDimensionless()).isTrue();
    }

    @Test
    void power_multipliesExponents() {
        DimensionVector length = DimensionVector.of(Length.class);
        DimensionVector area = length.power(2);
        assertThat(area.exponents()).containsEntry(Length.class, 2);
    }

    @Test
    void power_zeroProducesDimensionless() {
        DimensionVector length = DimensionVector.of(Length.class);
        assertThat(length.power(0).isDimensionless()).isTrue();
    }

    @Test
    void multiply_sameDimension_addsExponents() {
        DimensionVector l1 = DimensionVector.of(Length.class);
        DimensionVector l2 = DimensionVector.of(Length.class);
        DimensionVector area = l1.multiply(l2);
        assertThat(area.exponents()).containsEntry(Length.class, 2);
    }

    @Test
    void equality_sameExponents() {
        DimensionVector v1 = DimensionVector.of(Length.class).divide(DimensionVector.of(Time.class));
        DimensionVector v2 = DimensionVector.of(Length.class).divide(DimensionVector.of(Time.class));
        assertThat(v1).isEqualTo(v2);
    }

    @Test
    void immutability_operationsReturnNewInstances() {
        DimensionVector original = DimensionVector.of(Length.class);
        DimensionVector multiplied = original.multiply(DimensionVector.of(Time.class));
        assertThat(original.exponents()).hasSize(1);
        assertThat(multiplied.exponents()).hasSize(2);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=DimensionVectorTest -DfailIfNoTests=false`
Expected: FAIL — `DimensionVector` does not exist

- [ ] **Step 3: Implement DimensionVector and DimensionMismatchException**

Create `DimensionVector.java` following the spec exactly (§DimensionVector).
Create `DimensionMismatchException.java` following the spec (§DimensionMismatchException).

Note: `forDimension()` depends on `@DimensionDef` which doesn't exist yet.
Implement `forDimension()` with the annotation lookup but it will only
exercise the base-dimension path (`of()`) until Task 2 adds `@DimensionDef`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=DimensionVectorTest`
Expected: PASS — all 10 tests green

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/DimensionVector.java \
       mvel3-core/src/main/java/org/mvel3/units/DimensionMismatchException.java \
       mvel3-core/src/test/java/org/mvel3/units/DimensionVectorTest.java
git commit -m "feat: add DimensionVector record and DimensionMismatchException Refs #602"
```

### Task 2: @DimensionDef annotation, DerivedDimension, and Volume reclassification

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/DimensionDef.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/DerivedDimension.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/Volume.java` — change to `extends DerivedDimension`, add `@DimensionDef`
- Test: `mvel3-core/src/test/java/org/mvel3/units/DimensionVectorTest.java` — add `forDimension()` tests

**Interfaces:**
- Consumes: `DimensionVector.forDimension()` from Task 1
- Produces: `@DimensionDef` annotation, `DerivedDimension` marker interface, `Volume` reclassified as `@DimensionDef(numerator={Length.class, Length.class, Length.class})`

- [ ] **Step 1: Write failing tests for forDimension with @DimensionDef**

Add to `DimensionVectorTest.java`:

```java
@DimensionDef(numerator = {Length.class, Length.class, Length.class})
interface TestVolume extends DerivedDimension {}

@DimensionDef(numerator = {Length.class}, denominator = {Time.class})
interface TestVelocity extends DerivedDimension {}

@Test
void forDimension_baseDimension_returnsSingleEntry() {
    DimensionVector v = DimensionVector.forDimension(Length.class);
    assertThat(v).isEqualTo(DimensionVector.of(Length.class));
}

@Test
void forDimension_derivedDimension_computesFromAnnotation() {
    DimensionVector v = DimensionVector.forDimension(TestVolume.class);
    assertThat(v.exponents()).containsEntry(Length.class, 3);
    assertThat(v.exponents()).hasSize(1);
}

@Test
void forDimension_velocity_hasTwoEntries() {
    DimensionVector v = DimensionVector.forDimension(TestVelocity.class);
    assertThat(v.exponents()).containsEntry(Length.class, 1);
    assertThat(v.exponents()).containsEntry(Time.class, -1);
}

@Test
void volume_algebraicAndDeclared_areCompatible() {
    DimensionVector algebraic = DimensionVector.of(Length.class).power(3);
    DimensionVector declared = DimensionVector.forDimension(TestVolume.class);
    assertThat(algebraic).isEqualTo(declared);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=DimensionVectorTest`
Expected: FAIL — `DimensionDef`, `DerivedDimension` don't exist

- [ ] **Step 3: Create @DimensionDef and DerivedDimension**

```java
// DimensionDef.java
package org.mvel3.units;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DimensionDef {
    Class<? extends Dimension>[] numerator();
    Class<? extends Dimension>[] denominator() default {};
}
```

```java
// DerivedDimension.java
package org.mvel3.units;

public interface DerivedDimension extends Dimension {}
```

- [ ] **Step 4: Reclassify Volume as DerivedDimension**

Change `Volume.java` from:
```java
public interface Volume extends Dimension {}
```
to:
```java
@DimensionDef(numerator = {Length.class, Length.class, Length.class})
public interface Volume extends DerivedDimension {}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=DimensionVectorTest`
Expected: PASS — all tests including forDimension tests

- [ ] **Step 6: Run full test suite**

Run: `mvn clean install`
Expected: PASS — Volume reclassification is source-compatible

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/DimensionDef.java \
       mvel3-core/src/main/java/org/mvel3/units/DerivedDimension.java \
       mvel3-core/src/main/java/org/mvel3/units/Volume.java \
       mvel3-core/src/test/java/org/mvel3/units/DimensionVectorTest.java
git commit -m "feat: add @DimensionDef, DerivedDimension, reclassify Volume Refs #602"
```

---

## Batch 2: Core Model — UnitType and Quantity Updates

Update the core type model. All existing UnitType implementations get
`dimensionVector()`. Quantity gains cross-dimension methods.

### Task 3: Add dimensionVector() to UnitType and all implementations

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/units/UnitType.java` — add `DimensionVector dimensionVector()`
- Modify: All 7 production UnitType implementations (Seconds, Milliseconds, Minutes, Hours, Days, Kelvin, Celsius, Fahrenheit)
- Modify: All 11 test UnitType implementations in QuantityTest and UnitTypeTest
- Test: `mvel3-core/src/test/java/org/mvel3/units/UnitTypeTest.java` — add dimensionVector tests

**Interfaces:**
- Consumes: `DimensionVector` from Task 1
- Produces: `UnitType.dimensionVector()` required method on all implementations

- [ ] **Step 1: Write failing test for dimensionVector**

Add to `UnitTypeTest.java`:

```java
@Test
void seconds_dimensionVector_isTime() {
    assertThat(new TestSeconds().dimensionVector())
        .isEqualTo(DimensionVector.of(Time.class));
}

@Test
void metres_dimensionVector_isLength() {
    assertThat(new TestMetres().dimensionVector())
        .isEqualTo(DimensionVector.of(Length.class));
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=UnitTypeTest -DfailIfNoTests=false`
Expected: FAIL — `dimensionVector()` not found

- [ ] **Step 3: Add dimensionVector() to UnitType interface**

Remove the `default` from `siOffset()` is NOT needed (spec says siOffset retains default).
Add `DimensionVector dimensionVector();` as a required method to `UnitType`.

- [ ] **Step 4: Update all production UnitType implementations**

For each temporal unit (Seconds, Milliseconds, Minutes, Hours, Days):
```java
@Override public DimensionVector dimensionVector() {
    return DimensionVector.of(Time.class);
}
```

For each temperature unit (Kelvin, Celsius, Fahrenheit):
```java
@Override public DimensionVector dimensionVector() {
    return DimensionVector.of(Temperature.class);
}
```

Use `ide_find_implementations` on `UnitType` to find all, then
`ide_insert_member` on each to add the method.

- [ ] **Step 5: Update all test UnitType implementations**

QuantityTest: Metres/Feet → `DimensionVector.of(Length.class)`,
Seconds/Milliseconds → `DimensionVector.of(Time.class)`,
Kelvin/Celsius/Fahrenheit → `DimensionVector.of(Temperature.class)`
(import `org.mvel3.units.temperature.Temperature`)

UnitTypeTest: TestSeconds → `DimensionVector.of(Time.class)`,
TestMinutes → `DimensionVector.of(Time.class)`,
TestMetres → `DimensionVector.of(Length.class)`

- [ ] **Step 6: Build to verify compilation**

Run: `mvn clean install -DskipTests`
Expected: PASS — all implementations compile

- [ ] **Step 7: Run full test suite**

Run: `mvn clean install`
Expected: PASS — all existing tests pass with new dimensionVector method

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/ \
       mvel3-core/src/test/java/org/mvel3/units/
git commit -m "feat: add dimensionVector() to UnitType and all implementations Refs #602"
```

### Task 4: Update Quantity with DimensionVector and cross-dimension methods

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — add `dims` field, cross-dimension methods, runtime checks
- Modify: `mvel3-core/src/test/java/org/mvel3/units/QuantityTest.java` — update test constructors, add cross-dimension tests
- Modify: `mvel3-core/src/main/java/org/mvel3/units/temporal/TemporalUnits.java` — update `fromDuration` Quantity constructor

**Interfaces:**
- Consumes: `DimensionVector` from Task 1, `UnitType.dimensionVector()` from Task 3
- Produces: `Quantity<D>` with `dims` field, `multiplyBy(Quantity<?>)`, `divideBy(Quantity<?>)`, dimension-checked `add()`/`subtract()`

- [ ] **Step 1: Write failing tests for cross-dimension arithmetic**

Add to `QuantityTest.java`:

```java
@Test
void multiplyBy_crossDimension() {
    Quantity<Length> fiveMetres = Quantity.of("5", new Metres());
    Quantity<Time> twoSeconds = Quantity.of("2", new Seconds());
    Quantity<?> result = fiveMetres.multiplyBy(twoSeconds);
    assertThat(result.siValue()).isEqualByComparingTo(new BigDecimal("10"));
    assertThat(result.dims().exponents()).containsEntry(Length.class, 1);
    assertThat(result.dims().exponents()).containsEntry(Time.class, 1);
}

@Test
void divideBy_crossDimension() {
    Quantity<Length> tenMetres = Quantity.of("10", new Metres());
    Quantity<Time> twoSeconds = Quantity.of("2", new Seconds());
    Quantity<?> velocity = tenMetres.divideBy(twoSeconds);
    assertThat(velocity.siValue()).isEqualByComparingTo(new BigDecimal("5"));
    assertThat(velocity.dims().exponents()).containsEntry(Length.class, 1);
    assertThat(velocity.dims().exponents()).containsEntry(Time.class, -1);
}

@Test
void divideBy_sameDimension_producesDimensionless() {
    Quantity<Length> a = Quantity.of("10", new Metres());
    Quantity<Length> b = Quantity.of("5", new Metres());
    Quantity<?> ratio = a.divideBy(b);
    assertThat(ratio.dims().isDimensionless()).isTrue();
    assertThat(ratio.siValue()).isEqualByComparingTo(new BigDecimal("2"));
}

@Test
void add_dimensionMismatch_throws() {
    Quantity<Length> metres = Quantity.of("5", new Metres());
    Quantity<Time> seconds = Quantity.of("3", new Seconds());
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
        metres.add((Quantity) seconds))
        .isInstanceOf(DimensionMismatchException.class);
}

@Test
void dims_populatedFromUnit() {
    Quantity<Length> q = Quantity.of("5", new Metres());
    assertThat(q.dims()).isEqualTo(DimensionVector.of(Length.class));
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=QuantityTest -DfailIfNoTests=false`
Expected: FAIL — `multiplyBy`, `divideBy`, `dims()` don't exist

- [ ] **Step 3: Update Quantity record**

Replace the entire `Quantity.java` with the spec version (§Quantity Changes).
Key changes:
- Add `DimensionVector dims` as third record field
- Add compact constructor with `Objects.requireNonNull(dims)`
- Update `of()` to populate dims from `unit.dimensionVector()`
- Add `of(BigDecimal, UnitType)` factory
- Add runtime dimension checks in `add()`/`subtract()` using `DimensionMismatchException`
- Add `multiplyBy(Quantity<?>)` and `divideBy(Quantity<?>)`
- Add custom `toString()`

- [ ] **Step 4: Update all Quantity constructor call sites**

The record constructor changed from `(BigDecimal, UnitType)` to
`(BigDecimal, UnitType, DimensionVector)`. Use `ide_find_references` on
the Quantity constructor to find all call sites.

Key call sites:
- `TemporalUnits.fromDuration()` — `new Quantity<>(seconds, new Seconds())` → `new Quantity<>(seconds, new Seconds(), DimensionVector.of(Time.class))`
- Internal `Quantity` methods (`add`, `subtract`, `multiply`, `divide`) — already updated in Step 3

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=QuantityTest`
Expected: PASS — all tests including new cross-dimension tests

- [ ] **Step 6: Run full test suite**

Run: `mvn clean install`
Expected: PASS — all existing tests updated for new Quantity shape

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/Quantity.java \
       mvel3-core/src/main/java/org/mvel3/units/temporal/TemporalUnits.java \
       mvel3-core/src/test/java/org/mvel3/units/QuantityTest.java
git commit -m "feat: add DimensionVector to Quantity with cross-dimension arithmetic Refs #602"
```

---

## Batch 3: Registry and Transpiler Integration

Wire the dimension algebra into the transpiler so MVEL expressions produce
correct cross-dimension results.

### Task 5: DimensionRegistry

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/DimensionRegistry.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/Velocity.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/DimensionRegistryTest.java`

**Interfaces:**
- Consumes: `DimensionVector`, `@DimensionDef`, `DerivedDimension` from Tasks 1-2
- Produces: `DimensionRegistry` with `resolve(DimensionVector)` returning the named dimension class (or null)

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DimensionRegistryTest {

    @Test
    void resolve_velocity() {
        DimensionRegistry registry = new DimensionRegistry(Set.of(Velocity.class));
        DimensionVector velocityVector = DimensionVector.of(Length.class)
                .divide(DimensionVector.of(Time.class));
        assertThat(registry.resolve(velocityVector)).isEqualTo(Velocity.class);
    }

    @Test
    void resolve_baseDimension_length() {
        DimensionRegistry registry = new DimensionRegistry(Set.of());
        assertThat(registry.resolve(DimensionVector.of(Length.class))).isEqualTo(Length.class);
    }

    @Test
    void resolve_unregistered_returnsNull() {
        DimensionRegistry registry = new DimensionRegistry(Set.of());
        DimensionVector unknown = DimensionVector.of(Length.class).power(5);
        assertThat(registry.resolve(unknown)).isNull();
    }

    @Test
    void resolve_volume() {
        DimensionRegistry registry = new DimensionRegistry(Set.of());
        DimensionVector cubed = DimensionVector.of(Length.class).power(3);
        assertThat(registry.resolve(cubed)).isEqualTo(Volume.class);
    }

    @Test
    void collision_throwsIllegalState() {
        @DimensionDef(numerator = {Length.class}, denominator = {Time.class})
        class DuplicateVelocity implements DerivedDimension {}

        assertThatThrownBy(() ->
            new DimensionRegistry(Set.of(Velocity.class, DuplicateVelocity.class)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("collision");
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=DimensionRegistryTest -DfailIfNoTests=false`
Expected: FAIL — `DimensionRegistry`, `Velocity` don't exist

- [ ] **Step 3: Create Velocity dimension**

```java
package org.mvel3.units;

@DimensionDef(numerator = {Length.class}, denominator = {Time.class})
public interface Velocity extends DerivedDimension {}
```

- [ ] **Step 4: Implement DimensionRegistry**

Follow the spec (§DimensionRegistry). Key points:
- Constructor registers base dimensions (Length, Time, Mass, Temperature)
- Scans `@DimensionDef` annotated classes
- Uses `DimensionVector.forDimension()` for vector computation
- Fail-fast on vector collision
- Immutable after construction via `Map.copyOf()`
- Note: Volume is registered automatically — it has `@DimensionDef` on it now,
  so if it's in the scanned set it gets picked up. But Volume might not be in
  the passed `scannedClasses` — if the scan only finds classes annotated with
  `@DimensionDef`, Volume will be found since we added the annotation in Task 2.

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=DimensionRegistryTest`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/DimensionRegistry.java \
       mvel3-core/src/main/java/org/mvel3/units/Velocity.java \
       mvel3-core/src/test/java/org/mvel3/units/DimensionRegistryTest.java
git commit -m "feat: add DimensionRegistry with named dimension resolution Refs #602"
```

### Task 6: OverloadRewriter Quantity operator lowering

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java` — add `rightType` to Holder, add Quantity overload function
- Test: `mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java` — add cross-dimension transpilation tests

**Interfaces:**
- Consumes: `Quantity` type resolution, `DimensionRegistry` (future wiring)
- Produces: Transpiler lowers `q1 * q2` → `q1.multiplyBy(q2)`, `q1 / q2` → `q1.divideBy(q2)`, `q1 + q2` → `q1.add(q2)`

- [ ] **Step 1: Write failing transpilation tests**

Add to `UnitTranspilerTest.java`:

```java
@Test
void quantity_addition_transpilesToAdd() {
    test("var x = 5s + 3s;",
         "var x = s(\"5\").add(s(\"3\"));");
}

@Test
void quantity_subtraction_transpilesToSubtract() {
    test("var x = 5s - 3s;",
         "var x = s(\"5\").subtract(s(\"3\"));");
}

@Test
void quantity_crossDimensionMultiply_transpilesToMultiplyBy() {
    test(ctx -> {
             ctx.addStaticImport(org.mvel3.units.temporal.TemporalUnits.class.getCanonicalName() + ".*");
         },
         "var x = 5s * 3s;",
         "var x = s(\"5\").multiplyBy(s(\"3\"));");
}

@Test
void quantity_crossDimensionDivide_transpilesToDivideBy() {
    test(ctx -> {
             ctx.addStaticImport(org.mvel3.units.temporal.TemporalUnits.class.getCanonicalName() + ".*");
         },
         "var x = 10s / 2s;",
         "var x = s(\"10\").divideBy(s(\"2\"));");
}
```

Note: The exact test signatures may need adjustment based on how the
transpiler resolves Quantity types from bare suffix expressions. The
implementer should check how existing BigDecimal overloading tests work
and follow the same pattern.

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest`
Expected: FAIL — quantity operators not yet rewritten

- [ ] **Step 3: Add rightType to OverloadRewriter.Holder**

Add `ResolvedType rightType` field to Holder class:

```java
static class Holder {
    Expression left;
    Expression right;
    BinaryExpr.Operator op;
    boolean needsCast;
    ResolvedType rightType;

    public Holder(Expression left, Expression right, Operator op,
                  boolean needsCast, ResolvedType rightType) {
        this.left = left;
        this.right = right;
        this.op = op;
        this.needsCast = needsCast;
        this.rightType = rightType;
    }

    public ResolvedType getRightType() { return rightType; }
    // ... existing getters ...
}
```

Update the `overload()` method to pass `rightType` to Holder constructor.
Update the existing `overload(subject, left, right, op)` overload to pass
`null` as rightType.

- [ ] **Step 4: Register Quantity overload function**

Add a `quantityOverload()` method to OverloadRewriter, called from the
constructor. Register it for the Quantity type description.

The overload function:
- Checks `rightType` to determine if the right operand is also a Quantity
- If both Quantity:
  - `+` → `left.add(right)`
  - `-` → `left.subtract(right)`
  - `*` → `left.multiplyBy(right)`
  - `/` → `left.divideBy(right)`
- If Quantity op scalar (rightType is not Quantity):
  - `*` → `left.multiply(right)`
  - `/` → `left.divide(right)`

The implementer needs to resolve the `Quantity` type via the type solver
and register the overload for its `describe()` string. Follow the
BigDecimal overload pattern exactly.

- [ ] **Step 5: Run transpilation tests**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest`
Expected: PASS

- [ ] **Step 6: Run full test suite**

Run: `mvn clean install`
Expected: PASS — all 2700+ tests green

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java \
       mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java
git commit -m "feat: add Quantity operator lowering in OverloadRewriter Refs #602"
```

---

## References

- `docs/specs/issue-602-derived-dimension-algebra/2026-12-08-derived-dimension-algebra-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/units/UnitType.java` — current UnitType interface
- `mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — current Quantity record
- `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:30-213` — overload dispatch
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:1594` — where overloader is called
- `mvel3-core/src/main/java/org/mvel3/units/Volume.java` — will be reclassified
- GitHub #602 — focal issue
