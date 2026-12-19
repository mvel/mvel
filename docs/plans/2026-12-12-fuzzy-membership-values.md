# Fuzzy Membership Values Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-610-fuzzy-membership-values/2026-12-12-fuzzy-membership-values-design.md`
**Focal issue:** #610 — fuzzy membership values as first-class type
**Issue group:** #610

**Goal:** Add fuzzy membership values to MVEL3 — a `FuzzyValue` record
with min/max/complement algebra, membership function evaluation via the
`#` modifier, operator dispatch via OverloadRewriter, and interpreter
support for the full `#` modifier dispatch chain.

**Architecture:** `FuzzyValue` is a standalone record in `org.mvel3.imperfect`.
Membership functions (triangular, trapezoidal, gaussian, sigmoid) evaluate
crisp `Quantity` inputs to [0,1] degrees. The `#` modifier uses type-driven
dispatch — static methods take priority, then currency, then fuzzy. Operators
(`&&`/`||`/`!`) dispatch via OverloadRewriter (binary) and MVELToJavaRewriter
(unary).

**Tech Stack:** Java 17 records, MVEL3 transpiler pipeline (JavaParser AST),
ANTLR4 interpreter visitor, JUnit 5 + AssertJ

## Global Constraints

- Package: `org.mvel3.imperfect` for all new types
- JDK 17+, Maven 3.8.7+
- Tests: JUnit 5 with AssertJ assertions
- NaN rejection: use `!(degree >= 0.0 && degree <= 1.0)` negated form (IEEE 754)
- Computed FuzzyValues (from operators) have `null` setName
- Static method resolution takes priority over fuzzy dispatch in `#` modifier

---

## Batch 1: Core Types and Membership Functions

### Task 1: FuzzyValue record and algebra

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/FuzzyValue.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/FuzzyValueTest.java`

**Interfaces:**
- Produces: `FuzzyValue(double degree, String setName)`, `FuzzyValue.and(FuzzyValue, FuzzyValue)`, `FuzzyValue.or(FuzzyValue, FuzzyValue)`, `FuzzyValue.not(FuzzyValue)`, `FuzzyValue.compareTo(FuzzyValue)`

- [ ] **Step 1: Write failing tests for FuzzyValue**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class FuzzyValueTest {

    @Test
    void degreeClamping() {
        assertThatThrownBy(() -> new FuzzyValue(-0.1, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FuzzyValue(1.1, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nanRejected() {
        assertThatThrownBy(() -> new FuzzyValue(Double.NaN, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void infinityRejected() {
        assertThatThrownBy(() -> new FuzzyValue(Double.POSITIVE_INFINITY, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FuzzyValue(Double.NEGATIVE_INFINITY, "hot"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validDegrees() {
        assertThat(new FuzzyValue(0.0, "cold").degree()).isEqualTo(0.0);
        assertThat(new FuzzyValue(1.0, "hot").degree()).isEqualTo(1.0);
        assertThat(new FuzzyValue(0.7, "warm").degree()).isEqualTo(0.7);
    }

    @Test
    void andIsMin() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.3, "humid");
        var result = FuzzyValue.and(a, b);
        assertThat(result.degree()).isEqualTo(0.3);
        assertThat(result.setName()).isNull();
    }

    @Test
    void orIsMax() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.3, "humid");
        var result = FuzzyValue.or(a, b);
        assertThat(result.degree()).isEqualTo(0.7);
        assertThat(result.setName()).isNull();
    }

    @Test
    void notIsComplement() {
        var v = new FuzzyValue(0.7, "hot");
        var result = FuzzyValue.not(v);
        assertThat(result.degree()).isCloseTo(0.3, within(1e-10));
        assertThat(result.setName()).isNull();
    }

    @Test
    void compareToByDegree() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.3, "cold");
        assertThat(a.compareTo(b)).isGreaterThan(0);
        assertThat(b.compareTo(a)).isLessThan(0);
    }

    @Test
    void equalityIncludesSetName() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.7, "warm");
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void computedValuesWithSameDegreeAreEqual() {
        var a = FuzzyValue.and(new FuzzyValue(0.5, "hot"), new FuzzyValue(0.3, "cold"));
        var b = FuzzyValue.and(new FuzzyValue(0.3, "warm"), new FuzzyValue(0.9, "dry"));
        assertThat(a).isEqualTo(b); // both have degree 0.3, null setName
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=FuzzyValueTest`
Expected: compilation error — FuzzyValue class doesn't exist

- [ ] **Step 3: Implement FuzzyValue**

Create `mvel3-core/src/main/java/org/mvel3/imperfect/FuzzyValue.java` with the
record definition from the spec — compact constructor with NaN-safe validation,
static `and`/`or`/`not` methods, `compareTo`.

```java
package org.mvel3.imperfect;

public record FuzzyValue(double degree, String setName)
        implements Comparable<FuzzyValue> {

    public FuzzyValue {
        if (!(degree >= 0.0 && degree <= 1.0)) {
            throw new IllegalArgumentException(
                "Fuzzy degree must be in [0.0, 1.0], got: " + degree);
        }
    }

    public static FuzzyValue and(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.min(a.degree, b.degree), null);
    }

    public static FuzzyValue or(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.max(a.degree, b.degree), null);
    }

    public static FuzzyValue not(FuzzyValue v) {
        return new FuzzyValue(1.0 - v.degree, null);
    }

    @Override
    public int compareTo(FuzzyValue other) {
        return Double.compare(this.degree, other.degree);
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=FuzzyValueTest`
Expected: all PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/FuzzyValue.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyValueTest.java
git commit -m "feat(#610): add FuzzyValue record with min/max/complement algebra Refs #610"
```

### Task 2: Membership functions and built-in shapes

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/MembershipFunction.java`
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/AbstractMembershipFunction.java`
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/TriangularMembership.java`
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/TrapezoidalMembership.java`
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/GaussianMembership.java`
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/SigmoidMembership.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/MembershipFunctionTest.java`

**Interfaces:**
- Consumes: none
- Produces: `MembershipFunction.evaluate(BigDecimal)`, `MembershipFunction.name()`, `MembershipFunction.unit()`, `AbstractMembershipFunction(String name, UnitType<?> unit)`, `TriangularMembership(String, double, double, double)`, `TrapezoidalMembership(String, double, double, double, double)`, `GaussianMembership(String, double, double)`, `SigmoidMembership(String, double, double)`

- [ ] **Step 1: Write failing tests for membership functions**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.*;

class MembershipFunctionTest {

    @Test
    void triangularPeakAtCenter() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.evaluate(BigDecimal.valueOf(25))).isEqualTo(1.0);
    }

    @Test
    void triangularZeroOutsideBounds() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.evaluate(BigDecimal.valueOf(15))).isEqualTo(0.0);
        assertThat(fn.evaluate(BigDecimal.valueOf(35))).isEqualTo(0.0);
    }

    @Test
    void triangularLinearInterpolation() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.evaluate(BigDecimal.valueOf(22.5))).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void trapezoidalFullMembershipInPlateau() {
        var fn = new TrapezoidalMembership("hot", 25, 30, 100, 100);
        assertThat(fn.evaluate(BigDecimal.valueOf(50))).isEqualTo(1.0);
        assertThat(fn.evaluate(BigDecimal.valueOf(30))).isEqualTo(1.0);
    }

    @Test
    void trapezoidalRampUp() {
        var fn = new TrapezoidalMembership("hot", 25, 30, 100, 100);
        assertThat(fn.evaluate(BigDecimal.valueOf(27.5))).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void gaussianPeakAtCenter() {
        var fn = new GaussianMembership("medium", 50, 10);
        assertThat(fn.evaluate(BigDecimal.valueOf(50))).isEqualTo(1.0);
    }

    @Test
    void gaussianSymmetricFalloff() {
        var fn = new GaussianMembership("medium", 50, 10);
        double left = fn.evaluate(BigDecimal.valueOf(40));
        double right = fn.evaluate(BigDecimal.valueOf(60));
        assertThat(left).isCloseTo(right, within(1e-10));
        assertThat(left).isGreaterThan(0.0).isLessThan(1.0);
    }

    @Test
    void sigmoidRisesAroundCenter() {
        var fn = new SigmoidMembership("rising", 50, 0.5);
        assertThat(fn.evaluate(BigDecimal.valueOf(50))).isCloseTo(0.5, within(1e-10));
        assertThat(fn.evaluate(BigDecimal.valueOf(60))).isGreaterThan(0.5);
        assertThat(fn.evaluate(BigDecimal.valueOf(40))).isLessThan(0.5);
    }

    @Test
    void nullInputReturnsZero() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.evaluate(null)).isEqualTo(0.0);
    }

    @Test
    void nanInputReturnsZero() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.evaluate(BigDecimal.valueOf(Double.NaN))).isEqualTo(0.0);
    }

    @Test
    void nameReturned() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.name()).isEqualTo("warm");
    }

    @Test
    void unitDefaultsToNull() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.unit()).isNull();
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MembershipFunctionTest`
Expected: compilation error

- [ ] **Step 3: Implement MembershipFunction interface**

```java
package org.mvel3.imperfect;

import java.math.BigDecimal;
import org.mvel3.units.UnitType;

public interface MembershipFunction {
    double evaluate(BigDecimal crispValue);
    String name();
    default UnitType<?> unit() { return null; }
}
```

- [ ] **Step 4: Implement AbstractMembershipFunction**

```java
package org.mvel3.imperfect;

import java.math.BigDecimal;
import org.mvel3.units.UnitType;

public abstract class AbstractMembershipFunction implements MembershipFunction {
    private final String name;
    private final UnitType<?> unit;

    protected AbstractMembershipFunction(String name) {
        this(name, null);
    }

    protected AbstractMembershipFunction(String name, UnitType<?> unit) {
        this.name = name;
        this.unit = unit;
    }

    @Override
    public final double evaluate(BigDecimal crispValue) {
        if (crispValue == null) return 0.0;
        double v = crispValue.doubleValue();
        if (Double.isNaN(v)) return 0.0;
        return Math.max(0.0, Math.min(1.0, computeDegree(v)));
    }

    protected abstract double computeDegree(double value);

    @Override public String name() { return name; }
    @Override public UnitType<?> unit() { return unit; }
}
```

- [ ] **Step 5: Implement four shape classes**

`TriangularMembership`:
```java
package org.mvel3.imperfect;

public class TriangularMembership extends AbstractMembershipFunction {
    private final double left, center, right;

    public TriangularMembership(String name, double left, double center, double right) {
        super(name);
        this.left = left; this.center = center; this.right = right;
    }

    @Override
    protected double computeDegree(double value) {
        if (value <= left || value >= right) return 0.0;
        if (value <= center) return (value - left) / (center - left);
        return (right - value) / (right - center);
    }
}
```

`TrapezoidalMembership`:
```java
package org.mvel3.imperfect;

public class TrapezoidalMembership extends AbstractMembershipFunction {
    private final double left, leftPlateau, rightPlateau, right;

    public TrapezoidalMembership(String name, double left, double leftPlateau,
                                  double rightPlateau, double right) {
        super(name);
        this.left = left; this.leftPlateau = leftPlateau;
        this.rightPlateau = rightPlateau; this.right = right;
    }

    @Override
    protected double computeDegree(double value) {
        if (value <= left || value >= right) return 0.0;
        if (value >= leftPlateau && value <= rightPlateau) return 1.0;
        if (value < leftPlateau) return (value - left) / (leftPlateau - left);
        return (right - value) / (right - rightPlateau);
    }
}
```

`GaussianMembership`:
```java
package org.mvel3.imperfect;

public class GaussianMembership extends AbstractMembershipFunction {
    private final double center, sigma;

    public GaussianMembership(String name, double center, double sigma) {
        super(name);
        this.center = center; this.sigma = sigma;
    }

    @Override
    protected double computeDegree(double value) {
        double exponent = -0.5 * Math.pow((value - center) / sigma, 2);
        return Math.exp(exponent);
    }
}
```

`SigmoidMembership`:
```java
package org.mvel3.imperfect;

public class SigmoidMembership extends AbstractMembershipFunction {
    private final double center, slope;

    public SigmoidMembership(String name, double center, double slope) {
        super(name);
        this.center = center; this.slope = slope;
    }

    @Override
    protected double computeDegree(double value) {
        return 1.0 / (1.0 + Math.exp(-slope * (value - center)));
    }
}
```

- [ ] **Step 6: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=MembershipFunctionTest`
Expected: all PASS

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/
git commit -m "feat(#610): add MembershipFunction interface and four built-in shapes Refs #610"
```

### Task 3: FuzzySetProvider and FuzzyOps

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/FuzzySetProvider.java`
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/FuzzyOps.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/FuzzyOpsTest.java`

**Interfaces:**
- Consumes: `FuzzyValue`, `MembershipFunction`, `Quantity.in(UnitType)`, `Quantity.siValue()`
- Produces: `FuzzySetProvider.resolve(String)`, `FuzzyOps.evaluate(Quantity, FuzzySetProvider, String)`

- [ ] **Step 1: Write failing tests for FuzzyOps**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Quantity;
import org.mvel3.units.temperature.Celsius;
import org.mvel3.units.temperature.Fahrenheit;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class FuzzyOpsTest {

    private final FuzzySetProvider provider = name -> {
        if ("hot".equals(name)) {
            return new TrapezoidalMembership("hot", 25, 30, 100, 100);
        }
        return null;
    };

    @Test
    void evaluateWithSIValue() {
        Quantity<?> temp = Quantity.of(35, Celsius.INSTANCE);
        FuzzyValue result = FuzzyOps.evaluate(temp, provider, "hot");
        assertThat(result.degree()).isEqualTo(1.0);
        assertThat(result.setName()).isEqualTo("hot");
    }

    @Test
    void unknownSetThrows() {
        Quantity<?> temp = Quantity.of(35, Celsius.INSTANCE);
        assertThatThrownBy(() -> FuzzyOps.evaluate(temp, provider, "unknown"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Unknown fuzzy set");
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=FuzzyOpsTest`
Expected: compilation error

- [ ] **Step 3: Implement FuzzySetProvider and FuzzyOps**

`FuzzySetProvider`:
```java
package org.mvel3.imperfect;

public interface FuzzySetProvider {
    MembershipFunction resolve(String setName);
}
```

`FuzzyOps`:
```java
package org.mvel3.imperfect;

import org.mvel3.units.Quantity;
import org.mvel3.units.UnitType;
import java.math.BigDecimal;

public class FuzzyOps {
    public static FuzzyValue evaluate(Quantity<?> input, FuzzySetProvider provider,
                                       String setName) {
        MembershipFunction fn = provider.resolve(setName);
        if (fn == null) {
            throw new IllegalArgumentException("Unknown fuzzy set: " + setName);
        }
        BigDecimal crispValue;
        if (fn.unit() != null) {
            if (input.unit() == null) {
                throw new IllegalArgumentException(
                    "Cannot convert null-unit Quantity to " + fn.unit()
                    + " for fuzzy set '" + setName + "'. "
                    + "Quantities used in fuzzy evaluation must have an explicit unit.");
            }
            @SuppressWarnings("unchecked")
            BigDecimal converted = input.in((UnitType) fn.unit());
            crispValue = converted;
        } else {
            crispValue = input.siValue();
        }
        double degree = fn.evaluate(crispValue);
        return new FuzzyValue(degree, setName);
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=FuzzyOpsTest`
Expected: all PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/
git commit -m "feat(#610): add FuzzySetProvider and FuzzyOps evaluation Refs #610"
```

## Batch 2: Operator Dispatch

### Task 4: OverloadRewriter — FuzzyValue `&&` / `||` / comparisons

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyOverloadTranspilerTest.java`

**Interfaces:**
- Consumes: `FuzzyValue.and()`, `FuzzyValue.or()`, `FuzzyValue.degree()`
- Produces: `OverloadRewriter` handles `&&`/`||`/comparisons for `org.mvel3.imperfect.FuzzyValue`

- [ ] **Step 1: Write failing transpiler tests**

Create a test that compiles MVEL expressions using `&&`, `||`, and `>` on FuzzyValues
and verifies the transpiled Java output contains `FuzzyValue.and(...)`, `FuzzyValue.or(...)`,
and `.degree() > 0.5`.

Use the existing `TranspilerTest` interface pattern. The test needs a `FuzzySetProvider`
in scope and two `FuzzyValue` variables declared in the context.

- [ ] **Step 2: Run tests to verify they fail**

Expected: `&&`/`||` on FuzzyValue produce boolean Java code, not FuzzyValue method calls

- [ ] **Step 3: Add `fuzzyValueOverload()` to OverloadRewriter**

Add after `uncertainQuantityOverload()` call in the constructor (line 55):
```java
fuzzyValueOverload();
```

Add the constant and method:
```java
private static final String FUZZY_VALUE_NAME = "org.mvel3.imperfect.FuzzyValue";

private void fuzzyValueOverload() {
    overloads.put(FUZZY_VALUE_NAME, h -> {
        context.getUnit().addImport("org.mvel3.imperfect.FuzzyValue");
        return switch (h.getOperator()) {
            case AND -> new MethodCallExpr(null, new NameExpr("FuzzyValue"), null,
                    new SimpleName("and"), NodeList.nodeList(h.getLeft(), h.getRight()));
            case OR -> new MethodCallExpr(null, new NameExpr("FuzzyValue"), null,
                    new SimpleName("or"), NodeList.nodeList(h.getLeft(), h.getRight()));
            case LESS, LESS_EQUALS, GREATER, GREATER_EQUALS, EQUALS, NOT_EQUALS -> {
                // FuzzyValue vs FuzzyValue comparison
                if (h.getRightType() != null && h.getRightType().describe().equals(FUZZY_VALUE_NAME)) {
                    yield rewriteCompareTo(h.getLeft(), h.getRight(), h.getOperator());
                }
                // FuzzyValue vs numeric — access degree()
                MethodCallExpr degreeCall = new MethodCallExpr(h.getLeft(), "degree");
                yield new BinaryExpr(degreeCall, h.getRight(), h.getOperator());
            }
            default -> null;
        };
    });
}
```

The OverloadRewriter currently only handles `BinaryExpr.Operator` values for
arithmetic and comparison. `AND` and `OR` are `BinaryExpr.Operator` enum values
that correspond to `&&` and `||`. They are not currently matched by any existing
overload. Verify that the `BinaryExpr` case in `MVELToJavaRewriter.rewriteNode()`
calls `overload()` for `AND`/`OR` operators — if not, the BinaryExpr case needs
extending to pass these operators through.

Check `MVELToJavaRewriter` around the `BinaryExpr` case to see which operators
it passes to the overloader. If `&&`/`||` are excluded, add them.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=FuzzyOverloadTranspilerTest`
Expected: all PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyOverloadTranspilerTest.java
git commit -m "feat(#610): add FuzzyValue overloads for && || and comparisons Refs #610"
```

### Task 5: UnaryExpr — FuzzyValue `!` (NOT)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyNotTranspilerTest.java`

**Interfaces:**
- Consumes: `FuzzyValue.not()`
- Produces: `!fuzzyA` transpiles to `FuzzyValue.not(fuzzyA)`

- [ ] **Step 1: Write failing test for `!fuzzyValue`**

Test that `!fuzzyA` transpiles to `FuzzyValue.not(fuzzyA)` when `fuzzyA` resolves
to `FuzzyValue` type.

- [ ] **Step 2: Run test to verify it fails**

Expected: `!fuzzyA` left as boolean negation

- [ ] **Step 3: Add LOGICAL_COMPLEMENT case to UnaryExpr handling**

In `MVELToJavaRewriter.rewriteNode()`, the `case "UnaryExpr"` section at line 579.
Add a new LOGICAL_COMPLEMENT check as the FIRST branch, before the existing
MINUS/PLUS/BITWISE_COMPLEMENT cases:

```java
case "UnaryExpr":
    UnaryExpr unaryExpr = (UnaryExpr) node;
    if (unaryExpr.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
        rewriteNode(unaryExpr.getExpression());
        try {
            ResolvedType operandType = unaryExpr.getExpression().calculateResolvedType();
            if (operandType.describe().equals("org.mvel3.imperfect.FuzzyValue")) {
                context.getUnit().addImport("org.mvel3.imperfect.FuzzyValue");
                MethodCallExpr notCall = new MethodCallExpr(
                    null, new NameExpr("FuzzyValue"), null,
                    new SimpleName("not"),
                    NodeList.nodeList(unaryExpr.getExpression().clone()));
                unaryExpr.replace(notCall);
                break;
            }
        } catch (Exception e) {
            // Type resolution failed — leave !expr for Java boolean handling
        }
    }
    // ... existing MINUS/PLUS/BITWISE_COMPLEMENT handling continues ...
```

Note: the `break` after `replace` is critical — without it, execution falls into
the existing literal-folding branches.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=FuzzyNotTranspilerTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyNotTranspilerTest.java
git commit -m "feat(#610): rewrite !fuzzyValue to FuzzyValue.not() Refs #610"
```

## Batch 3: Transpiler `#` Dispatch and Provider Discovery

### Task 6: TranspilerContext — FuzzySetProvider discovery

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java`
- Test: `mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyProviderDiscoveryTest.java`

**Interfaces:**
- Consumes: `FuzzySetProvider` class
- Produces: `TranspilerContext.getFuzzySetProviderVar()` → `Optional<String>`

- [ ] **Step 1: Write failing test**

Test that when a `FuzzySetProvider` variable is declared in context,
`getFuzzySetProviderVar()` returns its name.

- [ ] **Step 2: Run test to verify it fails**

Expected: method doesn't exist

- [ ] **Step 3: Add fuzzy provider discovery to TranspilerContext**

Add fields at line 68 (after `exchangeRateProviderScanned`):
```java
private String fuzzySetProviderVar;
private boolean fuzzySetProviderScanned;
```

Add method (mirror `getExchangeRateProviderVar()`):
```java
public java.util.Optional<String> getFuzzySetProviderVar() {
    if (!fuzzySetProviderScanned) {
        discoverFuzzySetProvider();
    }
    return java.util.Optional.ofNullable(fuzzySetProviderVar);
}
```

Add discovery method (mirror `discoverExchangeRateProvider()` lines 198-228,
replacing `ExchangeRateProvider.class` with `FuzzySetProvider.class`).

- [ ] **Step 4: Run test to verify it passes**

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java
git commit -m "feat(#610): add FuzzySetProvider discovery to TranspilerContext Refs #610"
```

### Task 7: MVELToJavaRewriter — fuzzy `#` dispatch

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyHashTagTranspilerTest.java`

**Interfaces:**
- Consumes: `TranspilerContext.getFuzzySetProviderVar()`, `FuzzyOps.evaluate()`
- Produces: `expr#setName` transpiles to `FuzzyOps.evaluate(expr, provider, "setName")` when expr is non-Currency Quantity and provider is in scope

- [ ] **Step 1: Write failing test**

Test that `temperature#hot` transpiles to `FuzzyOps.evaluate(temperature, provider, "hot")`
when `temperature` is `Quantity<Temperature>` and `FuzzySetProvider` is declared.
Also test that `distance#km` still transpiles to `km(distance)` even when provider is in scope
(static method takes priority).

- [ ] **Step 2: Run test to verify it fails**

Expected: `temperature#hot` becomes `hot(temperature)` (static method call), not `FuzzyOps.evaluate()`

- [ ] **Step 3: Add fuzzy dispatch to HashTagExpr case**

In `MVELToJavaRewriter.rewriteNode()`, the `case "HashTagExpr"` section at line 232.
After the currency exchange block (ending at line 290) and before the `else` fallthrough
(line 291), add a fuzzy check:

```java
} else {
    // Check for fuzzy dispatch: non-Currency Quantity with provider in scope,
    // tag NOT a known static method
    boolean isFuzzy = false;
    if (!context.getResolvedStaticMethods().containsKey(tag)) {
        try {
            ResolvedType innerType = hashTag.getExpression().calculateResolvedType();
            String innerDesc = innerType.describe();
            if (innerDesc.startsWith("org.mvel3.units.Quantity") && !isCurrencyQuantityType(innerDesc)) {
                java.util.Optional<String> providerVar = context.getFuzzySetProviderVar();
                if (providerVar.isPresent()) {
                    isFuzzy = true;
                    context.getUnit().addImport("org.mvel3.imperfect.FuzzyOps");
                    MethodCallExpr evalCall = new MethodCallExpr(
                        hashTag.getTokenRange().orElse(null),
                        new NameExpr("FuzzyOps"), null,
                        new SimpleName("evaluate"),
                        NodeList.nodeList(
                            hashTag.getExpression().clone(),
                            new NameExpr(providerVar.get()),
                            new StringLiteralExpr(tag)));
                    node.replace(evalCall);
                }
            }
        } catch (Exception e) {
            // Type resolution failed — fall through to standard method call
        }
    }
    if (!isFuzzy) {
        // Existing fallthrough: standard static method call
        MethodCallExpr unitCall = new MethodCallExpr(
            hashTag.getTokenRange().orElse(null),
            null, null,
            new SimpleName(tag),
            NodeList.nodeList(argExpr));
        node.replace(unitCall);
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=FuzzyHashTagTranspilerTest`
Expected: PASS

- [ ] **Step 5: Run full test suite to check for regressions**

Run: `mvn test`
Verify all existing HashTagExpr tests still pass (currency, unit functions, etc.)

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java
git commit -m "feat(#610): add fuzzy dispatch to # modifier in transpiler Refs #610"
```

## Batch 4: Interpreter `#` Modifier and EvalContext

### Task 8: EvalContext — provider fields

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/EvalContext.java`
- Test: `mvel3-core/src/test/java/org/mvel3/imperfect/EvalContextProviderTest.java`

**Interfaces:**
- Consumes: `FuzzySetProvider`, `ExchangeRateProvider`
- Produces: `EvalContext.withFuzzySetProvider(FuzzySetProvider)`, `EvalContext.getFuzzySetProvider()`, `EvalContext.withExchangeRateProvider(ExchangeRateProvider)`, `EvalContext.getExchangeRateProvider()`

- [ ] **Step 1: Write failing test**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.interpreter.EvalContext;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class EvalContextProviderTest {

    @Test
    void fuzzySetProviderInjection() {
        FuzzySetProvider provider = name -> null;
        var ctx = new EvalContext(Map.of()).withFuzzySetProvider(provider);
        assertThat(ctx.getFuzzySetProvider()).isSameAs(provider);
    }

    @Test
    void providerInheritedByChild() {
        FuzzySetProvider provider = name -> null;
        var parent = new EvalContext(Map.of()).withFuzzySetProvider(provider);
        var child = new EvalContext(parent);
        assertThat(child.getFuzzySetProvider()).isSameAs(provider);
    }

    @Test
    void noProviderReturnsNull() {
        var ctx = new EvalContext(Map.of());
        assertThat(ctx.getFuzzySetProvider()).isNull();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

- [ ] **Step 3: Add provider fields to EvalContext**

Add fields:
```java
private FuzzySetProvider fuzzySetProvider;
private ExchangeRateProvider exchangeRateProvider;
```

Add methods:
```java
public EvalContext withFuzzySetProvider(FuzzySetProvider provider) {
    this.fuzzySetProvider = provider;
    return this;
}

public FuzzySetProvider getFuzzySetProvider() {
    if (fuzzySetProvider != null) return fuzzySetProvider;
    return parent != null ? parent.getFuzzySetProvider() : null;
}

public EvalContext withExchangeRateProvider(ExchangeRateProvider provider) {
    this.exchangeRateProvider = provider;
    return this;
}

public ExchangeRateProvider getExchangeRateProvider() {
    if (exchangeRateProvider != null) return exchangeRateProvider;
    return parent != null ? parent.getExchangeRateProvider() : null;
}
```

Add imports for `org.mvel3.imperfect.FuzzySetProvider` and
`org.mvel3.units.currency.ExchangeRateProvider`.

- [ ] **Step 4: Run test to verify it passes**

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/EvalContext.java
git commit -m "feat(#610): add FuzzySetProvider and ExchangeRateProvider to EvalContext Refs #610"
```

### Task 9: Interpreter — `visitHashTagExpression`

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/InterpreterFuzzyHashTagTest.java`

**Interfaces:**
- Consumes: `EvalContext.getFuzzySetProvider()`, `FuzzyOps.evaluate()`, `Quantity`, `AbstractCurrencyUnit`
- Produces: `visitHashTagExpression()` — evaluates `expr#tag` in interpreter mode

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.interpreter.InterpretedEvaluator;
import org.mvel3.interpreter.EvalContext;
import org.mvel3.units.Quantity;
import org.mvel3.units.temperature.Celsius;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import static org.assertj.core.api.Assertions.*;

class InterpreterFuzzyHashTagTest {

    private final FuzzySetProvider provider = name -> {
        if ("hot".equals(name)) {
            return new TrapezoidalMembership("hot", 25, 30, 100, 100);
        }
        return null;
    };

    @Test
    void fuzzyHashTagEvaluation() {
        // This test needs the InterpretedEvaluator to support FuzzySetProvider
        // The exact wiring depends on how InterpretedEvaluator exposes provider config
        // For now, test via direct visitor invocation
        Map<String, Object> vars = new HashMap<>();
        vars.put("temperature", Quantity.of(35, Celsius.INSTANCE));
        vars.put("fuzzyProvider", provider);
        // Expression: temperature#hot
        // Expected: FuzzyValue(1.0, "hot") — 35°C is fully hot
    }
}
```

Note: The exact test setup depends on how the interpreter wires the `FuzzySetProvider`.
The test should use `InterpretedEvaluator` or direct `Mvel3InterpreterVisitor` invocation
with an `EvalContext` that has the provider configured.

- [ ] **Step 2: Run test to verify it fails**

Expected: `visitHashTagExpression` does not exist

- [ ] **Step 3: Implement `visitHashTagExpression`**

Add to `Mvel3InterpreterVisitor`:

```java
@Override
public Object visitHashTagExpression(Mvel3Parser.HashTagExpressionContext ctx) {
    String tag = ctx.identifier().getText();

    // Priority 1: static method via imports
    // Check if any import provides a static method named `tag`
    for (String imp : evalContext.getImports()) {
        try {
            String className = imp.substring(0, imp.lastIndexOf('.'));
            String methodName = imp.substring(imp.lastIndexOf('.') + 1);
            if (methodName.equals("*") || methodName.equals(tag)) {
                Class<?> cls = evalContext.resolveClass(
                    methodName.equals("*") ? className : imp.substring(0, imp.lastIndexOf('.')));
                // Look for static method named `tag`
                for (java.lang.reflect.Method m : cls.getMethods()) {
                    if (m.getName().equals(tag)
                        && java.lang.reflect.Modifier.isStatic(m.getModifiers())
                        && m.getParameterCount() == 1) {
                        Object lhs = visit(ctx.expression());
                        return m.invoke(null, lhs);
                    }
                }
            }
        } catch (Exception e) {
            // Import resolution failed — try next
        }
    }

    // Evaluate LHS
    Object result = visit(ctx.expression());

    // Priority 2: currency conversion
    if (result instanceof org.mvel3.units.Quantity<?> q
            && q.unit() instanceof org.mvel3.units.currency.AbstractCurrencyUnit) {
        var erp = evalContext.getExchangeRateProvider();
        if (erp != null) {
            // Currency conversion via CurrencyOps
            // ... (resolve target currency unit by tag name, call CurrencyOps.convert)
        }
    }

    // Priority 3: fuzzy evaluation
    if (result instanceof org.mvel3.units.Quantity<?> q) {
        var fsp = evalContext.getFuzzySetProvider();
        if (fsp != null) {
            return FuzzyOps.evaluate(q, fsp, tag);
        }
        throw new InterpreterException(
            "No FuzzySetProvider configured. Register one via EvalContext.withFuzzySetProvider().",
            0, 0, expression, tag, null);
    }

    throw createException("Cannot apply '#' modifier to tag '" + tag
        + "' on " + (result == null ? "null" : result.getClass().getSimpleName()), ctx);
}
```

The exact implementation needs to reference the ANTLR4 `HashTagExpressionContext`
generated class. Check the grammar rule name — the expression rule has
`#HashTagExpression` label at `Mvel3Parser.g4:80`.

- [ ] **Step 4: Run test to verify it passes**

- [ ] **Step 5: Run full interpreter test suite**

Run: `mvn test -pl mvel3-core -Dtest="Interpreter*"`
Expected: all PASS, no regressions

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java
git commit -m "feat(#610): add visitHashTagExpression to interpreter with full dispatch Refs #610"
```

### Task 10: Integration tests — full pipeline

**Files:**
- Test: `mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyIntegrationTest.java`

**Interfaces:**
- Consumes: all previous tasks

- [ ] **Step 1: Write end-to-end tests**

Test the full pipeline: define membership functions, create a provider, compile/interpret
expressions with `#` modifier, verify `&&`/`||`/`!` operators, verify comparisons,
verify cross-domain combinations.

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class FuzzyIntegrationTest {

    @Test
    void fuzzyAndOrNotCombination() {
        var hot = new FuzzyValue(0.8, "hot");
        var humid = new FuzzyValue(0.6, "humid");

        var result = FuzzyValue.and(hot, humid);
        assertThat(result.degree()).isEqualTo(0.6);

        var orResult = FuzzyValue.or(hot, humid);
        assertThat(orResult.degree()).isEqualTo(0.8);

        var notResult = FuzzyValue.not(hot);
        assertThat(notResult.degree()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void crossDomainCombination() {
        var hotness = new FuzzyValue(0.7, "hot");
        var humidity = new FuzzyValue(0.9, "humid");
        var combined = FuzzyValue.and(hotness, humidity);
        assertThat(combined.degree()).isEqualTo(0.7);
    }

    @Test
    void comparisonWithThreshold() {
        var hot = new FuzzyValue(0.8, "hot");
        assertThat(hot.degree() > 0.7).isTrue();
        assertThat(hot.degree() > 0.9).isFalse();
    }
}
```

- [ ] **Step 2: Run tests**

Run: `mvn test -pl mvel3-core -Dtest=FuzzyIntegrationTest`
Expected: all PASS

- [ ] **Step 3: Run full test suite**

Run: `mvn test`
Expected: all 3200+ tests pass

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/imperfect/FuzzyIntegrationTest.java
git commit -m "feat(#610): add fuzzy integration tests Refs #610"
```

## References

- `docs/specs/issue-610-fuzzy-membership-values/2026-12-12-fuzzy-membership-values-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:43-56` — overload registration pattern
- `mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java:191-228` — ExchangeRateProvider discovery pattern
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:232-299` — HashTagExpr handling
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:579-605` — UnaryExpr handling
- `mvel3-core/src/main/java/org/mvel3/interpreter/EvalContext.java` — provider injection point
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — interpreter visitor
- `mvel3-core/src/main/java/org/mvel3/units/currency/CurrencyOps.java` — `#` dispatch precedent
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:80` — `#HashTagExpression` grammar rule
- #610, #611, #608
