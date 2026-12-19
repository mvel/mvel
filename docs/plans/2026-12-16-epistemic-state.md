# EpistemicState Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-657-epistemic-state/2026-12-15-epistemic-state-design.md`
**Focal issue:** #657 — multi-valued epistemic types — EpistemicState
**Issue group:** #657

**Goal:** Add EpistemicState — a 4-component epistemic classification type with
Jøsang CBF combination, source reliability discounting, and shadow integration
for property-level knowledge status tracking in Drools.

**Architecture:** EpistemicState is a Java record in `org.mvel3.imperfect` following
the existing imperfect type pattern (Belief, IntuitionisticFuzzy). It uses `combine`
and `discount` named infix operators via `@InfixOperator`. Shadow integration via
`@ShadowDimension("ep")`. TCK tests demonstrate the goal-seeking lifecycle — the
primary Drools integration pattern where `notKnown` drives goal-directed reasoning.

**Tech Stack:** Java 17 records, JUnit 5, AssertJ, MVEL3 convention resolver,
`@InfixOperator` SPI, Shadow system.

## Global Constraints

- All imperfect types are records in `org.mvel3.imperfect`
- Sum-to-1 constraint validated in compact constructor with 1e-10 tolerance
- NaN rejection via `!(x >= 0.0 && x <= 1.0)` pattern (NaN fails all comparisons)
- `toCrisp()` returns double, duck-typed (no Marginalizable interface)
- `@ShadowDimension` tags are short lowercase strings matching existing convention
- `@InfixOperator` classes follow the `ImperfectDiscount` merged handler pattern
- TCK tests use `DualModeTest` interface for compiled/interpreted parity
- Tests use themed, real-world scenarios (medical triage for this type)

---

## Batch 1: EpistemicState type and unit tests

### Task 1: EpistemicState record

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/EpistemicState.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/EpistemicStateTest.java`

**Interfaces:**
- Produces: `EpistemicState` record with `of()`, `known()`, `ambiguous()`,
  `unknowable()`, `vacuous()` factories; `combine(a, b)`, `discount(es, r)`,
  `toCrisp()`, `toProseString()`, `toJsonString()`, `compareTo()`.

- [ ] **Step 1: Write failing construction tests**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class EpistemicStateTest {

    @Test
    void constructValid() {
        var es = EpistemicState.of(0.7, 0.1, 0.15, 0.05);
        assertThat(es.known()).isEqualTo(0.7);
        assertThat(es.ambiguous()).isEqualTo(0.1);
        assertThat(es.notKnown()).isEqualTo(0.15);
        assertThat(es.unknowable()).isEqualTo(0.05);
    }

    @Test
    void componentsNotSummingToOneRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.of(0.5, 0.5, 0.5, 0.5));
    }

    @Test
    void negativeValueRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.of(-0.1, 0.5, 0.3, 0.3));
    }

    @Test
    void nanRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.of(Double.NaN, 0.5, 0.3, 0.2));
    }

    @Test
    void knownFactory() {
        var es = EpistemicState.known(0.8);
        assertThat(es.known()).isEqualTo(0.8);
        assertThat(es.ambiguous()).isEqualTo(0.0);
        assertThat(es.notKnown()).isEqualTo(0.2);
        assertThat(es.unknowable()).isEqualTo(0.0);
    }

    @Test
    void ambiguousFactory() {
        var es = EpistemicState.ambiguous(0.5);
        assertThat(es.known()).isEqualTo(0.0);
        assertThat(es.ambiguous()).isEqualTo(0.5);
        assertThat(es.notKnown()).isEqualTo(0.5);
        assertThat(es.unknowable()).isEqualTo(0.0);
    }

    @Test
    void unknowableFactory() {
        var es = EpistemicState.unknowable(1.0);
        assertThat(es.known()).isEqualTo(0.0);
        assertThat(es.ambiguous()).isEqualTo(0.0);
        assertThat(es.notKnown()).isEqualTo(0.0);
        assertThat(es.unknowable()).isEqualTo(1.0);
    }

    @Test
    void vacuousFactory() {
        var es = EpistemicState.vacuous();
        assertThat(es.known()).isEqualTo(0.0);
        assertThat(es.ambiguous()).isEqualTo(0.0);
        assertThat(es.notKnown()).isEqualTo(1.0);
        assertThat(es.unknowable()).isEqualTo(0.0);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=EpistemicStateTest -pl mvel3-core`
Expected: compilation failure — `EpistemicState` class does not exist.

- [ ] **Step 3: Implement EpistemicState record**

Create `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/EpistemicState.java` with:
- Record components: `known`, `ambiguous`, `notKnown`, `unknowable`
- Compact constructor: validate each component in [0,1], validate sum=1.0 (1e-10 tolerance)
- `@ShadowDimension("ep")` annotation
- `implements Comparable<EpistemicState>`
- Static factories: `of()`, `known(double)`, `ambiguous(double)`, `unknowable(double)`, `vacuous()`
- Stubs for `combine()`, `discount()` (throw `UnsupportedOperationException` — implemented in next steps)
- `toCrisp()` returns `known`
- `toProseString()` with behavioral labels
- `toJsonString()` with all 4 components
- `compareTo()` by `known`

```java
package org.mvel3.imperfect;

import org.mvel3.shadow.ShadowDimension;

@ShadowDimension("ep")
public record EpistemicState(double known, double ambiguous,
                              double notKnown, double unknowable)
        implements Comparable<EpistemicState> {

    public EpistemicState {
        if (!(known >= 0.0 && known <= 1.0)) {
            throw new IllegalArgumentException(
                "Known must be in [0.0, 1.0], got: " + known);
        }
        if (!(ambiguous >= 0.0 && ambiguous <= 1.0)) {
            throw new IllegalArgumentException(
                "Ambiguous must be in [0.0, 1.0], got: " + ambiguous);
        }
        if (!(notKnown >= 0.0 && notKnown <= 1.0)) {
            throw new IllegalArgumentException(
                "NotKnown must be in [0.0, 1.0], got: " + notKnown);
        }
        if (!(unknowable >= 0.0 && unknowable <= 1.0)) {
            throw new IllegalArgumentException(
                "Unknowable must be in [0.0, 1.0], got: " + unknowable);
        }
        if (Math.abs(known + ambiguous + notKnown + unknowable - 1.0) > 1e-10) {
            throw new IllegalArgumentException(
                "Components must sum to 1.0, got: " +
                (known + ambiguous + notKnown + unknowable));
        }
    }

    public static EpistemicState of(double known, double ambiguous,
                                     double notKnown, double unknowable) {
        return new EpistemicState(known, ambiguous, notKnown, unknowable);
    }

    public static EpistemicState known(double degree) {
        return new EpistemicState(degree, 0.0, 1.0 - degree, 0.0);
    }

    public static EpistemicState ambiguous(double degree) {
        return new EpistemicState(0.0, degree, 1.0 - degree, 0.0);
    }

    public static EpistemicState unknowable(double degree) {
        return new EpistemicState(0.0, 0.0, 1.0 - degree, degree);
    }

    public static EpistemicState vacuous() {
        return new EpistemicState(0.0, 0.0, 1.0, 0.0);
    }

    public static EpistemicState combine(EpistemicState a, EpistemicState b) {
        double uA = a.notKnown;
        double uB = b.notKnown;

        if (uA < 1e-10 && uB < 1e-10) {
            return new EpistemicState(
                (a.known + b.known) / 2.0,
                (a.ambiguous + b.ambiguous) / 2.0,
                0.0,
                (a.unknowable + b.unknowable) / 2.0);
        }

        double d = uA + uB - uA * uB;
        return new EpistemicState(
            (a.known * uB + b.known * uA) / d,
            (a.ambiguous * uB + b.ambiguous * uA) / d,
            (uA * uB) / d,
            (a.unknowable * uB + b.unknowable * uA) / d);
    }

    public static EpistemicState discount(EpistemicState es, double reliability) {
        if (!(reliability >= 0.0 && reliability <= 1.0)) {
            throw new IllegalArgumentException(
                "Reliability must be in [0.0, 1.0], got: " + reliability);
        }
        double rKnown = reliability * es.known;
        double rAmbiguous = reliability * es.ambiguous;
        double rUnknowable = reliability * es.unknowable;
        return new EpistemicState(
            rKnown, rAmbiguous,
            1.0 - rKnown - rAmbiguous - rUnknowable,
            rUnknowable);
    }

    public double toCrisp() {
        return known;
    }

    public String toProseString() {
        if (known > 0.8) return String.format("known=%.0f%% (established)", known * 100);
        if (notKnown > 0.8) return String.format("notKnown=%.0f%% (seek)", notKnown * 100);
        if (unknowable > 0.5) return String.format("unknowable=%.0f%% (accept)", unknowable * 100);
        if (ambiguous > 0.5) return String.format("ambiguous=%.0f%% (resolve)", ambiguous * 100);
        return String.format("known=%.0f%%, amb=%.0f%%, notKnown=%.0f%%, unkn=%.0f%%",
            known * 100, ambiguous * 100, notKnown * 100, unknowable * 100);
    }

    public String toJsonString() {
        return "{\"known\":" + known + ",\"ambiguous\":" + ambiguous
            + ",\"notKnown\":" + notKnown + ",\"unknowable\":" + unknowable + "}";
    }

    @Override
    public int compareTo(EpistemicState other) {
        return Double.compare(this.known, other.known);
    }
}
```

- [ ] **Step 4: Run construction tests to verify they pass**

Run: `mvn test -Dtest=EpistemicStateTest -pl mvel3-core`
Expected: all 8 tests PASS.

- [ ] **Step 5: Write CBF combination tests**

Append to `EpistemicStateTest`:

```java
    @Test
    void combineWithVacuousIsIdentity() {
        var es = EpistemicState.of(0.6, 0.1, 0.2, 0.1);
        var combined = EpistemicState.combine(es, EpistemicState.vacuous());
        assertThat(combined.known()).isCloseTo(0.6, within(1e-6));
        assertThat(combined.ambiguous()).isCloseTo(0.1, within(1e-6));
        assertThat(combined.notKnown()).isCloseTo(0.2, within(1e-6));
        assertThat(combined.unknowable()).isCloseTo(0.1, within(1e-6));
    }

    @Test
    void combineIsCommutative() {
        var a = EpistemicState.of(0.5, 0.1, 0.3, 0.1);
        var b = EpistemicState.of(0.3, 0.2, 0.4, 0.1);
        var ab = EpistemicState.combine(a, b);
        var ba = EpistemicState.combine(b, a);
        assertThat(ab.known()).isCloseTo(ba.known(), within(1e-10));
        assertThat(ab.ambiguous()).isCloseTo(ba.ambiguous(), within(1e-10));
        assertThat(ab.notKnown()).isCloseTo(ba.notKnown(), within(1e-10));
        assertThat(ab.unknowable()).isCloseTo(ba.unknowable(), within(1e-10));
    }

    @Test
    void combineIsAssociative() {
        var a = EpistemicState.of(0.4, 0.1, 0.4, 0.1);
        var b = EpistemicState.of(0.3, 0.2, 0.3, 0.2);
        var c = EpistemicState.of(0.5, 0.1, 0.3, 0.1);
        var ab_c = EpistemicState.combine(EpistemicState.combine(a, b), c);
        var a_bc = EpistemicState.combine(a, EpistemicState.combine(b, c));
        assertThat(ab_c.known()).isCloseTo(a_bc.known(), within(1e-10));
        assertThat(ab_c.ambiguous()).isCloseTo(a_bc.ambiguous(), within(1e-10));
        assertThat(ab_c.notKnown()).isCloseTo(a_bc.notKnown(), within(1e-10));
        assertThat(ab_c.unknowable()).isCloseTo(a_bc.unknowable(), within(1e-10));
    }

    @Test
    void combineReducesUncertainty() {
        var a = EpistemicState.of(0.5, 0.1, 0.3, 0.1);
        var b = EpistemicState.of(0.3, 0.2, 0.4, 0.1);
        var combined = EpistemicState.combine(a, b);
        assertThat(combined.notKnown()).isLessThan(Math.min(a.notKnown(), b.notKnown()));
    }

    @Test
    void combineSumPreserved() {
        var a = EpistemicState.of(0.5, 0.1, 0.3, 0.1);
        var b = EpistemicState.of(0.3, 0.2, 0.4, 0.1);
        var combined = EpistemicState.combine(a, b);
        assertThat(combined.known() + combined.ambiguous()
                 + combined.notKnown() + combined.unknowable())
            .isCloseTo(1.0, within(1e-10));
    }

    @Test
    void combineAgreementReinforces() {
        var a = EpistemicState.known(0.6);
        var b = EpistemicState.known(0.6);
        var combined = EpistemicState.combine(a, b);
        assertThat(combined.known()).isGreaterThan(0.6);
    }

    @Test
    void combineDogmatic_weightedAverage() {
        var a = EpistemicState.of(1.0, 0.0, 0.0, 0.0);
        var b = EpistemicState.unknowable(1.0);
        var combined = EpistemicState.combine(a, b);
        assertThat(combined.known()).isCloseTo(0.5, within(1e-10));
        assertThat(combined.unknowable()).isCloseTo(0.5, within(1e-10));
        assertThat(combined.notKnown()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void combineWorkedExample() {
        // Source A: lab test (70% reliable), mostly known
        var discA = EpistemicState.discount(EpistemicState.known(0.8), 0.7);
        // Source B: symptom check (50% reliable), mixed assessment
        var discB = EpistemicState.discount(
            EpistemicState.of(0.5, 0.3, 0.2, 0.0), 0.5);
        var combined = EpistemicState.combine(discA, discB);

        assertThat(combined.known()).isCloseTo(0.574, within(0.001));
        assertThat(combined.ambiguous()).isCloseTo(0.085, within(0.001));
        assertThat(combined.notKnown()).isCloseTo(0.340, within(0.001));
        assertThat(combined.unknowable()).isCloseTo(0.0, within(0.001));
    }
```

- [ ] **Step 6: Run combination tests**

Run: `mvn test -Dtest=EpistemicStateTest -pl mvel3-core`
Expected: all tests PASS.

- [ ] **Step 7: Write discount and comparison tests**

Append to `EpistemicStateTest`:

```java
    @Test
    void discountFullReliability_preservesOriginal() {
        var es = EpistemicState.of(0.6, 0.1, 0.2, 0.1);
        var discounted = EpistemicState.discount(es, 1.0);
        assertThat(discounted.known()).isCloseTo(0.6, within(1e-10));
        assertThat(discounted.ambiguous()).isCloseTo(0.1, within(1e-10));
        assertThat(discounted.notKnown()).isCloseTo(0.2, within(1e-10));
        assertThat(discounted.unknowable()).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void discountZeroReliability_becomesVacuous() {
        var es = EpistemicState.of(0.6, 0.1, 0.2, 0.1);
        var discounted = EpistemicState.discount(es, 0.0);
        assertThat(discounted.known()).isCloseTo(0.0, within(1e-10));
        assertThat(discounted.ambiguous()).isCloseTo(0.0, within(1e-10));
        assertThat(discounted.notKnown()).isCloseTo(1.0, within(1e-10));
        assertThat(discounted.unknowable()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void discountHalfReliability() {
        var discounted = EpistemicState.discount(EpistemicState.known(0.8), 0.5);
        assertThat(discounted.known()).isCloseTo(0.4, within(1e-10));
        assertThat(discounted.notKnown()).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void discountInvalidReliability_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.discount(EpistemicState.vacuous(), 1.5));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EpistemicState.discount(EpistemicState.vacuous(), -0.1));
    }

    @Test
    void toCrisp_returnsKnown() {
        assertThat(EpistemicState.of(0.7, 0.1, 0.15, 0.05).toCrisp()).isEqualTo(0.7);
        assertThat(EpistemicState.vacuous().toCrisp()).isEqualTo(0.0);
    }

    @Test
    void compareTo_ordersByKnown() {
        var low = EpistemicState.known(0.3);
        var high = EpistemicState.known(0.8);
        assertThat(low.compareTo(high)).isLessThan(0);
        assertThat(high.compareTo(low)).isGreaterThan(0);
        assertThat(low.compareTo(EpistemicState.known(0.3))).isEqualTo(0);
    }

    @Test
    void toProseString_behavioralLabels() {
        assertThat(EpistemicState.known(0.9).toProseString()).contains("established");
        assertThat(EpistemicState.vacuous().toProseString()).contains("seek");
        assertThat(EpistemicState.unknowable(0.8).toProseString()).contains("accept");
        assertThat(EpistemicState.ambiguous(0.7).toProseString()).contains("resolve");
    }

    @Test
    void toJsonString_allComponents() {
        var json = EpistemicState.of(0.7, 0.1, 0.15, 0.05).toJsonString();
        assertThat(json).contains("\"known\":0.7");
        assertThat(json).contains("\"ambiguous\":0.1");
        assertThat(json).contains("\"notKnown\":0.15");
        assertThat(json).contains("\"unknowable\":0.05");
    }
```

- [ ] **Step 8: Run all unit tests**

Run: `mvn test -Dtest=EpistemicStateTest -pl mvel3-core`
Expected: all tests PASS.

- [ ] **Step 9: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/EpistemicState.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/EpistemicStateTest.java
git commit -m "feat: add EpistemicState record with CBF combination and discount

4-component epistemic classification (known, ambiguous, notKnown, unknowable)
modeled as Jøsang multinomial opinion. notKnown is the uncertainty parameter
that drives goal-seeking in Drools.

Refs #657"
```

## Batch 2: Operator wiring, ImperfectDiscount integration, and TCK tests

### Task 2: Operator wiring — EpistemicStateCombine and ImperfectDiscount

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/EpistemicStateCombine.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/imperfect/ImperfectDiscount.java:11-23`

**Interfaces:**
- Consumes: `EpistemicState.combine(a, b)`, `EpistemicState.discount(es, r)` from Task 1
- Produces: `EpistemicStateCombine` class (registered via `.addOperator()`),
  `ImperfectDiscount` with EpistemicState branch

- [ ] **Step 1: Create EpistemicStateCombine**

```java
package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "combine", imperfect = true)
public class EpistemicStateCombine {
    public static EpistemicState evaluate(@Left EpistemicState a,
                                          @Right EpistemicState b) {
        return EpistemicState.combine(a, b);
    }
}
```

- [ ] **Step 2: Add EpistemicState branch to ImperfectDiscount**

Add `instanceof EpistemicState` check before the final `throw`:

```java
if (value instanceof EpistemicState es) {
    return EpistemicState.discount(es, reliability);
}
```

The full method body after modification:

```java
public static Object evaluate(@Left Object value, @Right double reliability) {
    if (value instanceof Belief b) {
        return Belief.discount(b, reliability);
    }
    if (value instanceof SubjectiveOpinion so) {
        return SubjectiveOpinion.discount(so, reliability);
    }
    if (value instanceof MassFunction<?> m) {
        return MassFunction.discount((MassFunction) m, reliability);
    }
    if (value instanceof EpistemicState es) {
        return EpistemicState.discount(es, reliability);
    }
    throw new IllegalArgumentException(
        "discount not supported for " + value.getClass().getSimpleName());
}
```

- [ ] **Step 3: Verify compilation**

Run: `mvn compile -pl mvel3-core`
Expected: BUILD SUCCESS.

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/EpistemicStateCombine.java \
       mvel3-core/src/main/java/org/mvel3/imperfect/ImperfectDiscount.java
git commit -m "feat: wire EpistemicState operators — combine and discount

EpistemicStateCombine @InfixOperator for ~combine syntax.
ImperfectDiscount gains EpistemicState branch for ~discount syntax.

Refs #657"
```

### Task 3: TCK tests — goal seeking integration

**Files:**
- Create: `../../mvel3-imperfect/src/test/java/org/mvel3/tck/EpistemicStateTest.java`

**Interfaces:**
- Consumes: `EpistemicState` record (Task 1), `EpistemicStateCombine` (Task 2),
  `ImperfectDiscount` (Task 2), `DualModeTest` interface, `Type`, `Declaration`,
  `MVEL` builder API

- [ ] **Step 1: Write TCK test class with goal-seeking lifecycle tests**

Theme: **Medical diagnostic triage** — a system tracks how well it knows
patient properties, seeks missing information, accepts unknowable fields,
and resolves contradictions.

```java
package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Type;
import org.mvel3.imperfect.EpistemicState;
import org.mvel3.imperfect.EpistemicStateCombine;
import org.mvel3.imperfect.ImperfectDiscount;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * TCK for EpistemicState — epistemic classification of property knowledge status.
 *
 * Theme: a medical diagnostic triage system tracks how well it knows each
 * patient property. notKnown drives goal seeking (find missing data),
 * unknowable signals acceptance (privacy/regulatory), ambiguous triggers
 * resolution (contradictory evidence).
 */
public class EpistemicStateTest implements DualModeTest {

    @Override
    public Set<String> getImports() {
        Set<String> imports = DualModeTest.super.getImports();
        imports.add("org.mvel3.imperfect.EpistemicState");
        return imports;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> EP_TYPES = Map.of(
        "ep", Type.type(EpistemicState.class)
    );

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> TWO_EP_TYPES = Map.of(
        "ep1", Type.type(EpistemicState.class),
        "ep2", Type.type(EpistemicState.class)
    );

    // --- Goal seeking lifecycle: seek then establish ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void seekThenEstablish_notKnownDropsBelowThreshold(ExecutionMode mode) {
        // Patient diagnosis starts vacuous (notKnown=1.0 → seek)
        // Lab result arrives: known=0.8, discounted to 70% reliability
        // After combine, notKnown should drop significantly
        var vars = new HashMap<String, Object>();
        vars.put("ep1", EpistemicState.vacuous());
        vars.put("ep2", EpistemicState.known(0.8));
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.combine(ep1, ep2)", TWO_EP_TYPES, vars);
        assertThat(result.known()).isCloseTo(0.8, within(0.001));
        assertThat(result.notKnown()).isCloseTo(0.2, within(0.001));
    }

    // --- Accept unknowable: privacy regulation ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void acceptUnknowable_ssnMarkedAsPrivate(ExecutionMode mode) {
        // SSN is unknowable due to privacy regulation
        var vars = new HashMap<String, Object>();
        vars.put("ep", EpistemicState.unknowable(1.0));
        double notKnown = (double) eval(mode, "ep.notKnown()", EP_TYPES, vars);
        double unknowable = (double) eval(mode, "ep.unknowable()", EP_TYPES, vars);
        assertThat(notKnown).isEqualTo(0.0);
        assertThat(unknowable).isEqualTo(1.0);
    }

    // --- Resolve ambiguity: contradictory sources ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void resolveAmbiguity_contradictorySourcesRaiseAmbiguous(ExecutionMode mode) {
        // Two sources disagree: one says known, the other says ambiguous
        var vars = new HashMap<String, Object>();
        vars.put("ep1", EpistemicState.known(0.6));
        vars.put("ep2", EpistemicState.ambiguous(0.6));
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.combine(ep1, ep2)", TWO_EP_TYPES, vars);
        assertThat(result.ambiguous()).isGreaterThan(0.0);
        assertThat(result.notKnown()).isLessThan(Math.min(0.4, 0.4));
    }

    // --- Component access for rule conditions ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void componentAccess_knownAccessible(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ep", EpistemicState.of(0.7, 0.1, 0.15, 0.05));
        double known = (double) eval(mode, "ep.known()", EP_TYPES, vars);
        assertThat(known).isEqualTo(0.7);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void componentAccess_notKnownAccessible(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ep", EpistemicState.of(0.7, 0.1, 0.15, 0.05));
        double notKnown = (double) eval(mode, "ep.notKnown()", EP_TYPES, vars);
        assertThat(notKnown).isEqualTo(0.15);
    }

    // --- toCrisp marginalization ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void toCrisp_returnsKnownForThresholdComparison(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ep", EpistemicState.known(0.7));
        boolean aboveThreshold = (boolean) eval(mode,
            "ep.toCrisp() > 0.5", EP_TYPES, vars);
        assertThat(aboveThreshold).isTrue();
    }

    // --- Multi-source convergence with discount ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiSourceConvergence_discountThenCombine(ExecutionMode mode) {
        // Three sources with different reliability — combined via discount+combine
        var labResult = EpistemicState.discount(EpistemicState.known(0.8), 0.7);
        var symptoms = EpistemicState.discount(
            EpistemicState.of(0.5, 0.3, 0.2, 0.0), 0.5);
        var imaging = EpistemicState.discount(EpistemicState.known(0.9), 0.9);

        var step1 = EpistemicState.combine(labResult, symptoms);
        var result = EpistemicState.combine(step1, imaging);

        assertThat(result.known()).isGreaterThan(0.5);
        assertThat(result.notKnown()).isLessThan(0.2);
        assertThat(result.known() + result.ambiguous()
                 + result.notKnown() + result.unknowable())
            .isCloseTo(1.0, within(1e-10));
    }

    // --- Convenience factories ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void knownFactory_via_mvel(ExecutionMode mode) {
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.known(0.8)", new HashMap<>());
        assertThat(result.known()).isEqualTo(0.8);
        assertThat(result.notKnown()).isEqualTo(0.2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void vacuousFactory_via_mvel(ExecutionMode mode) {
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.vacuous()", new HashMap<>());
        assertThat(result.notKnown()).isEqualTo(1.0);
    }
}
```

- [ ] **Step 2: Run TCK tests**

Run: `mvn test -Dtest=org.mvel3.tck.EpistemicStateTest -pl mvel3-core`
Expected: all tests PASS in both COMPILED and INTERPRETED modes.

- [ ] **Step 3: Run the full test suite to verify no regressions**

Run: `mvn test -pl mvel3-core`
Expected: BUILD SUCCESS with no test failures.

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/EpistemicStateTest.java
git commit -m "feat: add EpistemicState TCK tests — goal seeking lifecycle

Medical triage theme: seek-then-establish, accept-unknowable,
resolve-ambiguity, multi-source convergence with discount.
Runs in both compiled and interpreted modes.

Refs #657"
```

### Task 4: Shadow integration test

**Files:**
- Modify: `../../mvel3-imperfect/src/test/java/org/mvel3/shadow/ShadowSchemaTest.java`

**Interfaces:**
- Consumes: `EpistemicState` with `@ShadowDimension("ep")` from Task 1,
  `ShadowSchema`, `Shadow`, `@Imperfect` annotation

- [ ] **Step 1: Write shadow integration test**

Add to `ShadowSchemaTest`:

```java
    @Imperfect(dimensions = {EpistemicState.class})
    public record TriagePatient(String name, String diagnosis) {}

    @Test
    void epistemicState_shadowDimension_resolves() {
        ShadowSchema schema = ShadowSchema.fromClass(TriagePatient.class);
        assertThat(schema.hasDimension("ep")).isTrue();
        assertThat(schema.dimensionType(schema.dimensionIndex("ep")))
            .isEqualTo(EpistemicState.class);
    }

    @Test
    void epistemicState_shadowGetSet() {
        ShadowSchema schema = ShadowSchema.fromClass(TriagePatient.class);
        Shadow shadow = new Shadow(schema);

        EpistemicState ep = EpistemicState.known(0.7);
        int nameIdx = schema.propertyIndex("name");
        int epIdx = schema.dimensionIndex("ep");

        shadow.set(epIdx, nameIdx, ep);
        assertThat(shadow.get(epIdx, nameIdx)).isEqualTo(ep);
        assertThat(((EpistemicState) shadow.get(epIdx, nameIdx)).known()).isEqualTo(0.7);
    }

    @Test
    void epistemicState_withBuiltinDimension() {
        @Imperfect(certainty = true, dimensions = {EpistemicState.class})
        class MultiDimPatient {
            public String getName() { return "test"; }
        }

        ShadowSchema schema = ShadowSchema.fromClass(MultiDimPatient.class);
        assertThat(schema.dimensionCount()).isEqualTo(2);
        assertThat(schema.hasDimension("cf")).isTrue();
        assertThat(schema.hasDimension("ep")).isTrue();
    }
```

Add import: `import org.mvel3.imperfect.EpistemicState;`

- [ ] **Step 2: Run shadow tests**

Run: `mvn test -Dtest=ShadowSchemaTest -pl mvel3-core`
Expected: all tests PASS (existing + 3 new).

- [ ] **Step 3: Run full suite**

Run: `mvn test -pl mvel3-core`
Expected: BUILD SUCCESS.

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/shadow/ShadowSchemaTest.java
git commit -m "feat: add EpistemicState shadow integration tests

Verifies @ShadowDimension(\"ep\") resolves, shadow get/set works,
and EpistemicState coexists with built-in dimensions.

Refs #657"
```

## References

- `docs/specs/issue-657-epistemic-state/2026-12-15-epistemic-state-design.md` — design spec
- `docs/specs/issue-657-epistemic-state/decisions.md` — D1-D11 decisions
- `docs/specs/issue-657-epistemic-state/explorations/D0-epistemic-frameworks.md` — framework survey
- `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/Belief.java` — existing multi-component type pattern
- `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/ImperfectDiscount.java` — merged handler pattern
- `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/BeliefTest.java` — unit test pattern
- `../../mvel3-imperfect/src/test/java/org/mvel3/tck/ImperfectReasoningTest.java` — TCK test pattern
- `../../mvel3-imperfect/src/test/java/org/mvel3/tck/DempsterShaferTest.java` — operator wiring pattern
- `../../mvel3-imperfect/src/test/java/org/mvel3/shadow/ShadowSchemaTest.java` — shadow integration pattern
- `mvel3-core/src/main/java/org/mvel3/shadow/ShadowDimension.java` — dimension annotation
- `mvel3-core/src/main/java/org/mvel3/operator/OperatorRegistry.java` — operator registry
- GitHub #657 — focal issue
- GitHub #611 — parent issue (imperfect reasoning operators)
- GitHub #660 — imperfect algebra types
