# Uncertainty Propagation ± Operator — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** docs/specs/issue-605-uncertainty-propagation/2026-12-09-uncertainty-propagation-design.md
**Focal issue:** #605 — uncertainty propagation ± operator
**Issue group:** #605

**Goal:** Add `UncertainQuantity<D>` type with `±` binary operator, quadrature-based uncertainty propagation through arithmetic, and `#value`/`#uncertainty` modifiers.

**Architecture:** New record `UncertainQuantity<D>` follows the `Point<D>` pattern — parallel type alongside `Quantity<D>` with its own arithmetic semantics. `±` is a built-in symbolic operator (lexer token + grammar rule) lowered to `UncertainQuantity.of()` by the visitor. `OverloadRewriter` dispatches arithmetic via a new overload function. `#value`/`#uncertainty` are static methods in a new `Uncertainties` utility class, auto-imported like `Spaces`.

**Tech Stack:** Java 17, ANTLR4, JavaParser (mvel fork), JUnit 5, AssertJ

## Global Constraints

- JDK 17+ required
- All SI values stored as `BigDecimal`; uncertainty stored as `double` (inherently approximate)
- `UncertainQuantity` follows the `Quantity`/`Point` record pattern exactly
- `±` is Unicode U+00B1, no ASCII fallback
- Dimension type parameter uses `D extends Dimension` bound

---

## Batch 1: Runtime types — UncertainQuantity and Uncertainties

### Task 1: UncertainQuantity record + Uncertainties utility + unit tests

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/UncertainQuantity.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/Uncertainties.java`
- Create: `mvel3-core/src/test/java/org/mvel3/units/UncertainQuantityTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/units/UncertaintiesTest.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/UncertainQuantityTest.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/UncertaintiesTest.java`

**Interfaces:**
- Produces: `UncertainQuantity<D>` record with `of(Quantity, Quantity)`, `exact(Quantity)`, `add(UncertainQuantity)`, `add(Quantity)`, `subtract(UncertainQuantity)`, `subtract(Quantity)`, `multiply(BigDecimal)`, `divide(BigDecimal)`, `multiplyBy(UncertainQuantity)`, `multiplyBy(Quantity)`, `divideBy(UncertainQuantity)`, `divideBy(Quantity)`, `siValue()`, `siUncertainty()`, `unit()`, `dims()`
- Produces: `Uncertainties.value(UncertainQuantity<D>) → Quantity<D>`, `Uncertainties.uncertainty(UncertainQuantity<D>) → Quantity<D>`

- [ ] **Step 1: Write failing tests for UncertainQuantity**

Create `mvel3-core/src/test/java/org/mvel3/units/UncertainQuantityTest.java`:

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;

class UncertainQuantityTest {

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Length.class); }
    }

    static class Seconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Time.class); }
    }

    private final Metres metres = new Metres();
    private final Seconds seconds = new Seconds();

    // --- factory methods ---

    @Test
    void of_createsFromTwoQuantities() {
        Quantity<Length> value = Quantity.of("5.2", metres);
        Quantity<Length> uncertainty = Quantity.of("0.1", metres);
        UncertainQuantity<Length> uq = UncertainQuantity.of(value, uncertainty);
        assertThat(uq.siValue()).isEqualByComparingTo(new BigDecimal("5.2"));
        assertThat(uq.siUncertainty()).isCloseTo(0.1, offset(1e-15));
        assertThat(uq.dims()).isEqualTo(DimensionVector.of(Length.class));
    }

    @Test
    void of_dimensionMismatch_throws() {
        Quantity<Length> value = Quantity.of("5", metres);
        Quantity<Time> uncertainty = Quantity.of("1", seconds);
        assertThatThrownBy(() -> UncertainQuantity.of(value, (Quantity) uncertainty))
            .isInstanceOf(DimensionMismatchException.class);
    }

    @Test
    void exact_wrapsWithZeroUncertainty() {
        Quantity<Length> q = Quantity.of("5", metres);
        UncertainQuantity<Length> uq = UncertainQuantity.exact(q);
        assertThat(uq.siValue()).isEqualByComparingTo(new BigDecimal("5"));
        assertThat(uq.siUncertainty()).isEqualTo(0.0);
    }

    // --- addition/subtraction (quadrature) ---

    @Test
    void add_uncertainQuantity_propagatesQuadrature() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        UncertainQuantity<Length> b = UncertainQuantity.of(
            Quantity.of("3.0", metres), Quantity.of("0.2", metres));
        UncertainQuantity<Length> sum = a.add(b);
        assertThat(sum.siValue()).isEqualByComparingTo(new BigDecimal("8.2"));
        // √(0.1² + 0.2²) = √(0.01 + 0.04) = √0.05 ≈ 0.2236
        assertThat(sum.siUncertainty()).isCloseTo(Math.sqrt(0.05), offset(1e-10));
    }

    @Test
    void subtract_uncertainQuantity_propagatesQuadrature() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("10", metres), Quantity.of("0.3", metres));
        UncertainQuantity<Length> b = UncertainQuantity.of(
            Quantity.of("3", metres), Quantity.of("0.4", metres));
        UncertainQuantity<Length> diff = a.subtract(b);
        assertThat(diff.siValue()).isEqualByComparingTo(new BigDecimal("7"));
        // √(0.3² + 0.4²) = √(0.09 + 0.16) = √0.25 = 0.5
        assertThat(diff.siUncertainty()).isCloseTo(0.5, offset(1e-15));
    }

    @Test
    void add_plainQuantity_preservesUncertainty() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5", metres), Quantity.of("0.1", metres));
        Quantity<Length> b = Quantity.of("3", metres);
        UncertainQuantity<Length> sum = a.add(b);
        assertThat(sum.siValue()).isEqualByComparingTo(new BigDecimal("8"));
        // σ₁ only, no contribution from exact operand: √(0.1² + 0²) = 0.1
        assertThat(sum.siUncertainty()).isCloseTo(0.1, offset(1e-15));
    }

    // --- scalar multiply/divide ---

    @Test
    void multiply_scalar_scalesLinearly() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("5", metres), Quantity.of("0.1", metres));
        UncertainQuantity<Length> scaled = uq.multiply(new BigDecimal("3"));
        assertThat(scaled.siValue()).isEqualByComparingTo(new BigDecimal("15"));
        assertThat(scaled.siUncertainty()).isCloseTo(0.3, offset(1e-15));
    }

    @Test
    void divide_scalar_scalesLinearly() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("10", metres), Quantity.of("0.4", metres));
        UncertainQuantity<Length> scaled = uq.divide(new BigDecimal("2"));
        assertThat(scaled.siValue()).isEqualByComparingTo(new BigDecimal("5"));
        assertThat(scaled.siUncertainty()).isCloseTo(0.2, offset(1e-15));
    }

    // --- cross-dimension multiply/divide (relative quadrature) ---

    @Test
    void multiplyBy_uncertainQuantity_relativeQuadrature() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        UncertainQuantity<Time> b = UncertainQuantity.of(
            Quantity.of("3.0", seconds), Quantity.of("0.2", seconds));
        UncertainQuantity<?> product = a.multiplyBy(b);
        assertThat(product.siValue()).isEqualByComparingTo(new BigDecimal("15.6"));
        // relative quadrature: |15.6| × √((0.1/5.2)² + (0.2/3.0)²)
        double expected = 15.6 * Math.sqrt(
            Math.pow(0.1 / 5.2, 2) + Math.pow(0.2 / 3.0, 2));
        assertThat(product.siUncertainty()).isCloseTo(expected, offset(1e-10));
        assertThat(product.dims().exponents()).containsEntry(Length.class, 1);
        assertThat(product.dims().exponents()).containsEntry(Time.class, 1);
    }

    @Test
    void divideBy_uncertainQuantity_relativeQuadrature() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        UncertainQuantity<Time> b = UncertainQuantity.of(
            Quantity.of("2.0", seconds), Quantity.of("0.05", seconds));
        UncertainQuantity<?> velocity = a.divideBy(b);
        assertThat(velocity.siValue()).isEqualByComparingTo(new BigDecimal("2.6"));
        double expected = 2.6 * Math.sqrt(
            Math.pow(0.1 / 5.2, 2) + Math.pow(0.05 / 2.0, 2));
        assertThat(velocity.siUncertainty()).isCloseTo(expected, offset(1e-10));
        assertThat(velocity.dims().exponents()).containsEntry(Length.class, 1);
        assertThat(velocity.dims().exponents()).containsEntry(Time.class, -1);
    }

    @Test
    void multiplyBy_plainQuantity_singleRelativeUncertainty() {
        UncertainQuantity<Length> a = UncertainQuantity.of(
            Quantity.of("5", metres), Quantity.of("0.1", metres));
        Quantity<Time> b = Quantity.of("2", seconds);
        UncertainQuantity<?> product = a.multiplyBy(b);
        assertThat(product.siValue()).isEqualByComparingTo(new BigDecimal("10"));
        // |10| × (0.1/5) = 0.2
        assertThat(product.siUncertainty()).isCloseTo(0.2, offset(1e-15));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=UncertainQuantityTest -DfailIfNoTests=false`
Expected: compilation failure — `UncertainQuantity` does not exist

- [ ] **Step 3: Implement UncertainQuantity record**

Create `mvel3-core/src/main/java/org/mvel3/units/UncertainQuantity.java`:

```java
package org.mvel3.units;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Objects;

public record UncertainQuantity<D extends Dimension>(
        BigDecimal siValue, double siUncertainty,
        UnitType<D> unit, DimensionVector dims) {

    public UncertainQuantity {
        Objects.requireNonNull(dims, "dims must not be null");
        if (siUncertainty < 0) {
            throw new IllegalArgumentException("uncertainty must be non-negative");
        }
    }

    public static <D extends Dimension> UncertainQuantity<D> of(Quantity<D> value, Quantity<D> uncertainty) {
        if (!value.dims().equals(uncertainty.dims())) {
            throw new DimensionMismatchException(value.dims(), uncertainty.dims());
        }
        return new UncertainQuantity<>(value.siValue(), uncertainty.siValue().doubleValue(),
                                       value.unit(), value.dims());
    }

    public static <D extends Dimension> UncertainQuantity<D> exact(Quantity<D> value) {
        return new UncertainQuantity<>(value.siValue(), 0.0, value.unit(), value.dims());
    }

    public UncertainQuantity<D> add(UncertainQuantity<D> other) {
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new UncertainQuantity<>(siValue.add(other.siValue),
                quadrature(siUncertainty, other.siUncertainty), unit, dims);
    }

    public UncertainQuantity<D> add(Quantity<D> other) {
        if (!dims.equals(other.dims())) {
            throw new DimensionMismatchException(dims, other.dims());
        }
        return new UncertainQuantity<>(siValue.add(other.siValue()), siUncertainty, unit, dims);
    }

    public UncertainQuantity<D> subtract(UncertainQuantity<D> other) {
        if (!dims.equals(other.dims)) {
            throw new DimensionMismatchException(dims, other.dims);
        }
        return new UncertainQuantity<>(siValue.subtract(other.siValue),
                quadrature(siUncertainty, other.siUncertainty), unit, dims);
    }

    public UncertainQuantity<D> subtract(Quantity<D> other) {
        if (!dims.equals(other.dims())) {
            throw new DimensionMismatchException(dims, other.dims());
        }
        return new UncertainQuantity<>(siValue.subtract(other.siValue()), siUncertainty, unit, dims);
    }

    public UncertainQuantity<D> multiply(BigDecimal scalar) {
        return new UncertainQuantity<>(siValue.multiply(scalar),
                Math.abs(scalar.doubleValue()) * siUncertainty, unit, dims);
    }

    public UncertainQuantity<D> divide(BigDecimal scalar) {
        return new UncertainQuantity<>(siValue.divide(scalar, MathContext.DECIMAL128),
                siUncertainty / Math.abs(scalar.doubleValue()), unit, dims);
    }

    public UncertainQuantity<?> multiplyBy(UncertainQuantity<?> other) {
        BigDecimal resultSi = siValue.multiply(other.siValue);
        DimensionVector resultDims = dims.multiply(other.dims);
        double resultUncertainty = Math.abs(resultSi.doubleValue())
                * relativeQuadrature(siUncertainty, siValue.doubleValue(),
                                     other.siUncertainty, other.siValue.doubleValue());
        return new UncertainQuantity<>(resultSi, resultUncertainty, null, resultDims);
    }

    public UncertainQuantity<?> multiplyBy(Quantity<?> other) {
        BigDecimal resultSi = siValue.multiply(other.siValue());
        DimensionVector resultDims = dims.multiply(other.dims());
        double resultUncertainty = Math.abs(resultSi.doubleValue())
                * (siUncertainty / Math.abs(siValue.doubleValue()));
        return new UncertainQuantity<>(resultSi, resultUncertainty, null, resultDims);
    }

    public UncertainQuantity<?> divideBy(UncertainQuantity<?> other) {
        BigDecimal resultSi = siValue.divide(other.siValue, MathContext.DECIMAL128);
        DimensionVector resultDims = dims.divide(other.dims);
        double resultUncertainty = Math.abs(resultSi.doubleValue())
                * relativeQuadrature(siUncertainty, siValue.doubleValue(),
                                     other.siUncertainty, other.siValue.doubleValue());
        return new UncertainQuantity<>(resultSi, resultUncertainty, null, resultDims);
    }

    public UncertainQuantity<?> divideBy(Quantity<?> other) {
        BigDecimal resultSi = siValue.divide(other.siValue(), MathContext.DECIMAL128);
        DimensionVector resultDims = dims.divide(other.dims());
        double resultUncertainty = Math.abs(resultSi.doubleValue())
                * (siUncertainty / Math.abs(siValue.doubleValue()));
        return new UncertainQuantity<>(resultSi, resultUncertainty, null, resultDims);
    }

    @Override
    public String toString() {
        if (unit != null) {
            return "UncertainQuantity[" + siValue + " ± " + siUncertainty + " " + unit.getClass().getSimpleName() + "]";
        }
        return "UncertainQuantity[" + siValue + " ± " + siUncertainty + " " + dims + "]";
    }

    private static double quadrature(double a, double b) {
        return Math.sqrt(a * a + b * b);
    }

    private static double relativeQuadrature(double sigmaA, double valA, double sigmaB, double valB) {
        double relA = sigmaA / Math.abs(valA);
        double relB = sigmaB / Math.abs(valB);
        return Math.sqrt(relA * relA + relB * relB);
    }
}
```

- [ ] **Step 4: Implement Uncertainties utility**

Create `mvel3-core/src/main/java/org/mvel3/units/Uncertainties.java`:

```java
package org.mvel3.units;

import java.math.BigDecimal;

public final class Uncertainties {

    private Uncertainties() {}

    public static <D extends Dimension> Quantity<D> value(UncertainQuantity<D> uq) {
        return new Quantity<>(uq.siValue(), uq.unit(), uq.dims());
    }

    public static <D extends Dimension> Quantity<D> uncertainty(UncertainQuantity<D> uq) {
        return new Quantity<>(BigDecimal.valueOf(uq.siUncertainty()), uq.unit(), uq.dims());
    }
}
```

- [ ] **Step 5: Run UncertainQuantityTest — verify tests pass**

Run: `mvn test -pl mvel3-core -Dtest=UncertainQuantityTest`
Expected: all tests PASS

- [ ] **Step 6: Write and run Uncertainties tests**

Create `mvel3-core/src/test/java/org/mvel3/units/UncertaintiesTest.java`:

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class UncertaintiesTest {

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
        @Override public DimensionVector dimensionVector() { return DimensionVector.of(Length.class); }
    }

    private final Metres metres = new Metres();

    @Test
    void value_extractsQuantityFromUncertainQuantity() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        Quantity<Length> v = Uncertainties.value(uq);
        assertThat(v.siValue()).isEqualByComparingTo(new BigDecimal("5.2"));
        assertThat(v.dims()).isEqualTo(DimensionVector.of(Length.class));
    }

    @Test
    void uncertainty_extractsUncertaintyAsQuantity() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("5.2", metres), Quantity.of("0.1", metres));
        Quantity<Length> u = Uncertainties.uncertainty(uq);
        assertThat(u.siValue()).isEqualByComparingTo(new BigDecimal("0.1"));
        assertThat(u.dims()).isEqualTo(DimensionVector.of(Length.class));
    }

    @Test
    void value_roundTrip_preservesPrecision() {
        UncertainQuantity<Length> uq = UncertainQuantity.of(
            Quantity.of("3.14159", metres), Quantity.of("0.00001", metres));
        Quantity<Length> v = Uncertainties.value(uq);
        assertThat(v.siValue()).isEqualByComparingTo(new BigDecimal("3.14159"));
    }
}
```

Run: `mvn test -pl mvel3-core -Dtest=UncertaintiesTest`
Expected: all tests PASS

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/UncertainQuantity.java \
        mvel3-core/src/main/java/org/mvel3/units/Uncertainties.java \
        mvel3-core/src/test/java/org/mvel3/units/UncertainQuantityTest.java \
        mvel3-core/src/test/java/org/mvel3/units/UncertaintiesTest.java
git commit -m "feat: add UncertainQuantity record and Uncertainties utility

Introduces UncertainQuantity<D> record with mixed-precision storage
(BigDecimal value, double uncertainty) and standard error propagation:
quadrature for +/-, relative quadrature for ×/÷, linear for scalars.

Uncertainties utility provides #value and #uncertainty modifier methods.

Refs #605"
```

---

## Batch 2: Parsing and transpilation — ± operator and OverloadRewriter

### Task 2: Lexer token + grammar rule + PlusMinusExpressionConverter

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4:20` — add PLUS_MINUS token
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:113-115` — add PlusMinusExpression alternative
- Create: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/PlusMinusExpressionConverter.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java:204` — add visitPlusMinusExpression
- Test: `mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java`

**Interfaces:**
- Consumes: `UncertainQuantity.of(Quantity, Quantity)` from Task 1
- Produces: `visitPlusMinusExpression` visitor method, `PlusMinusExpressionConverter.convert()` static method

- [ ] **Step 1: Write failing transpiler test for ± lowering**

Add to `mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java`:

```java
// --- Uncertainty operator ---

@Test
void plusMinus_transpilesToUncertainQuantityOf() {
    test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
         "var x = 5s ± 1s;",
         "var x = UncertainQuantity.of(s(\"5\"), s(\"1\"));");
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest#plusMinus_transpilesToUncertainQuantityOf`
Expected: FAIL — parser does not recognise `±`

- [ ] **Step 3: Add PLUS_MINUS lexer token**

In `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4`, after line 20 (`EXCL_DOT`), add:

```antlr
PLUS_MINUS : '±';
```

- [ ] **Step 4: Add PlusMinusExpression grammar rule**

In `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4`, between the additive operators (line 113) and the shift operators (line 114–115), insert:

```antlr
    // Level 10.5, Uncertainty operator (MVEL extension, lower precedence than additive)
    | expression PLUS_MINUS expression                        #PlusMinusExpression
```

- [ ] **Step 5: Rebuild to generate ANTLR sources**

Run: `mvn generate-sources -pl mvel3-core`
Expected: BUILD SUCCESS — ANTLR generates `Mvel3Parser.PlusMinusExpressionContext` and `visitPlusMinusExpression` in the visitor interface.

- [ ] **Step 6: Create PlusMinusExpressionConverter**

Create `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/PlusMinusExpressionConverter.java`:

```java
package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.TokenRangeConverter;

public final class PlusMinusExpressionConverter {

    private PlusMinusExpressionConverter() {}

    public static Node convert(
            final Mvel3Parser.PlusMinusExpressionContext ctx,
            final Mvel3ToJavaParserVisitor visitor) {
        Expression left = (Expression) visitor.visit(ctx.expression(0));
        Expression right = (Expression) visitor.visit(ctx.expression(1));

        // a ± b  →  UncertainQuantity.of(a, b)
        return new MethodCallExpr(
                TokenRangeConverter.createTokenRange(ctx),
                new NameExpr("UncertainQuantity"),
                null,
                new com.github.javaparser.ast.expr.SimpleName("of"),
                new NodeList<>(left, right));
    }
}
```

- [ ] **Step 7: Add visitPlusMinusExpression to Mvel3ToJavaParserVisitor**

In `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java`, after `visitPowerExpression` (around line 206), add:

```java
@Override
public Node visitPlusMinusExpression(Mvel3Parser.PlusMinusExpressionContext ctx) {
    return PlusMinusExpressionConverter.convert(ctx, this);
}
```

- [ ] **Step 8: Run transpiler test — verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest#plusMinus_transpilesToUncertainQuantityOf`
Expected: PASS

- [ ] **Step 9: Add precedence test**

Add to `UnitTranspilerTest.java`:

```java
@Test
void plusMinus_lowerPrecedenceThanAdditive() {
    test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
         "var x = 5s + 3s ± 1s;",
         "var x = UncertainQuantity.of(s(\"5\").add(s(\"3\")), s(\"1\"));");
}
```

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest#plusMinus_lowerPrecedenceThanAdditive`
Expected: PASS — `+` binds tighter than `±`, so `5s + 3s` is the left operand

- [ ] **Step 10: Commit**

```bash
git add mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4 \
        mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4 \
        mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/PlusMinusExpressionConverter.java \
        mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java \
        mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java
git commit -m "feat: add ± operator — lexer token, grammar rule, visitor lowering

PLUS_MINUS lexer token for Unicode ±. Grammar rule between additive and
shift precedence so a + b ± c parses as (a + b) ± c. Visitor lowers to
UncertainQuantity.of(left, right).

Refs #605"
```

### Task 3: OverloadRewriter integration + Quantity promotion + transpiler tests

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:42-54,77-108` — add `uncertainQuantityOverload()`, modify `quantityOverload()` for promotion
- Test: `mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java`

**Interfaces:**
- Consumes: `UncertainQuantity` record and methods from Task 1, `PlusMinusExpression` parsing from Task 2
- Produces: transpiler support for `UncertainQuantity + UncertainQuantity`, `UncertainQuantity + Quantity`, `Quantity + UncertainQuantity`, `UncertainQuantity * scalar`, comparisons

- [ ] **Step 1: Write failing transpiler tests for UncertainQuantity arithmetic**

Add to `mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java`:

```java
// --- UncertainQuantity operator overloading ---

@Test
void uncertainQuantity_addition_transpilesToAdd() {
    test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
         "var a = 5s ± 1s; var b = 3s ± 2s; var x = a + b;",
         "var a = UncertainQuantity.of(s(\"5\"), s(\"1\"));\nvar b = UncertainQuantity.of(s(\"3\"), s(\"2\"));\nvar x = a.add(b);");
}

@Test
void uncertainQuantity_multiplyScalar_transpilesToMultiply() {
    test(ctx -> ctx.addStaticImport(TemporalUnits.class.getCanonicalName() + ".*"),
         "var a = 5s ± 1s; var x = a * 3;",
         "var a = UncertainQuantity.of(s(\"5\"), s(\"1\"));\nvar x = a.multiply(new BigDecimal(3));");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest#uncertainQuantity_addition_transpilesToAdd`
Expected: FAIL — OverloadRewriter has no entry for UncertainQuantity

- [ ] **Step 3: Add uncertainQuantityOverload to OverloadRewriter**

In `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java`:

Add the constant and method after `pointOverload()` (after line 154):

```java
private static final String UNCERTAIN_QUANTITY_NAME = org.mvel3.units.UncertainQuantity.class.getCanonicalName();

private void uncertainQuantityOverload() {
    Function<Holder, Expression> overload = e -> {
        boolean rightIsUQ = isUncertainQuantityType(e.getRightType());
        boolean rightIsQuantity = isQuantityType(e.getRightType());

        switch (e.getOperator()) {
            case PLUS:
            case MINUS: {
                String method = e.getOperator() == BinaryExpr.Operator.PLUS ? "add" : "subtract";
                List<Expression> args = getArgumentsWithUnwrap(e.getRight().clone());
                MethodCallExpr call = new MethodCallExpr(method, args.toArray(new Expression[0]));
                call.setScope(e.getLeft().clone());
                return call;
            }
            case MULTIPLY:
            case DIVIDE: {
                String method;
                if (rightIsUQ || rightIsQuantity) {
                    method = e.getOperator() == BinaryExpr.Operator.MULTIPLY ? "multiplyBy" : "divideBy";
                } else {
                    method = e.getOperator() == BinaryExpr.Operator.MULTIPLY ? "multiply" : "divide";
                }
                List<Expression> args = getArgumentsWithUnwrap(e.getRight().clone());
                MethodCallExpr call = new MethodCallExpr(method, args.toArray(new Expression[0]));
                call.setScope(e.getLeft().clone());
                return call;
            }
            case EQUALS:
            case NOT_EQUALS:
            case GREATER:
            case GREATER_EQUALS:
            case LESS:
            case LESS_EQUALS:
                return rewriteCompareTo(e.getLeft(), e.getRight(), e.getOperator());
            default:
                throw new RuntimeException("Overloading not supported for the operator: " + e.getOperator());
        }
    };

    overloads.put(UNCERTAIN_QUANTITY_NAME, overload);
}

private boolean isUncertainQuantityType(ResolvedType type) {
    if (type == null) { return false; }
    String desc = type.describe();
    return desc.equals(UNCERTAIN_QUANTITY_NAME) || desc.startsWith(UNCERTAIN_QUANTITY_NAME + "<");
}
```

- [ ] **Step 4: Wire uncertainQuantityOverload in constructor**

In the constructor (line 42-54), add `uncertainQuantityOverload();` after `pointOverload();`:

```java
bigDecimalOverload();
quantityOverload();
pointOverload();
uncertainQuantityOverload();
```

- [ ] **Step 5: Add Quantity→UncertainQuantity promotion in quantityOverload**

In `quantityOverload()` (line 79-108), before the switch statement, add a check for right operand being UncertainQuantity. When detected, promote the left Quantity and delegate:

After `boolean rightIsQuantity = isQuantityType(e.getRightType());` (line 82), add:

```java
boolean rightIsUQ = isUncertainQuantityType(e.getRightType());
if (rightIsUQ) {
    // Promote left Quantity to UncertainQuantity.exact(left), then delegate
    MethodCallExpr exact = new MethodCallExpr("exact", e.getLeft().clone());
    exact.setScope(new NameExpr("UncertainQuantity"));
    List<Expression> args = getArgumentsWithUnwrap(e.getRight().clone());
    String method;
    switch (e.getOperator()) {
        case PLUS: method = "add"; break;
        case MINUS: method = "subtract"; break;
        case MULTIPLY: method = "multiplyBy"; break;
        case DIVIDE: method = "divideBy"; break;
        default: throw new RuntimeException("Overloading not supported for the operator: " + e.getOperator());
    }
    MethodCallExpr call = new MethodCallExpr(method, args.toArray(new Expression[0]));
    call.setScope(exact);
    return call;
}
```

- [ ] **Step 6: Run transpiler tests — verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest`
Expected: all tests PASS (existing + new)

- [ ] **Step 7: Run full test suite to check for regressions**

Run: `mvn test -pl mvel3-core`
Expected: BUILD SUCCESS — no regressions in existing tests

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java \
        mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java
git commit -m "feat: wire UncertainQuantity into OverloadRewriter

Registers uncertainQuantityOverload for arithmetic dispatch (add,
subtract, multiplyBy, divideBy, multiply, divide) and comparisons
(siValue-only). Adds Quantity→UncertainQuantity promotion via exact()
when left is Quantity and right is UncertainQuantity.

Refs #605"
```

---

## References

- docs/specs/issue-605-uncertainty-propagation/2026-12-09-uncertainty-propagation-design.md — design spec
- mvel3-core/src/main/java/org/mvel3/units/Quantity.java — record pattern to follow
- mvel3-core/src/main/java/org/mvel3/units/Point.java — parallel type precedent
- mvel3-core/src/main/java/org/mvel3/units/Spaces.java — modifier utility pattern
- mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:79-108 — quantityOverload pattern
- mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:118-154 — pointOverload pattern
- mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/PowerExpressionConverter.java — visitor converter pattern
- mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java:204 — visit method registration
- mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4:18-20 — custom token pattern
- mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:109-115 — expression precedence
- mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java — transpiler test pattern
- mvel3-core/src/test/java/org/mvel3/units/QuantityTest.java — unit test pattern
- GitHub #605 — focal issue
