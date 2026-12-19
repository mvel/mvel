# Imperfect Reasoning Algebra Types Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-660-imperfect-algebra-types/2026-12-14-imperfect-algebra-types-design.md`
**Focal issue:** #660 — imperfect reasoning algebra types full coverage
**Issue group:** #660, #611

**Goal:** Add 7 new imperfect reasoning value types to `org.mvel3.imperfect`, plus conversion methods on existing types, completing Layer 1 coverage.

**Architecture:** Each type is a Java record with convention methods (`and`/`or`/`not` for types with conjunction algebra, `combine` via `@InfixOperator` for evidence aggregation types). The existing convention resolver in `OverloadRewriter` (lines 240-326) and interpreter (`Mvel3InterpreterVisitor` lines 23-88) discover methods by signature — no registration needed. Named infix operators register via `OperatorRegistry`.

**Tech Stack:** Java 17 records, JUnit 5, AssertJ

## Global Constraints

- All types in `org.mvel3.imperfect` package
- NaN rejection uses negated form: `!(value >= 0.0 && value <= 1.0)` per IEEE 754 (see FuzzyValue spec)
- Every type implements `Comparable<Self>` and provides `toCrisp()` returning `double`
- Lossless conversions are instance methods on the source; lossy conversions are named static factories on the target (D6)
- Named infix operators use `@InfixOperator(value = "name", imperfect = true)`
- Serialization: `toProseString()`, `toJsonString()` on every type (follow FuzzyValue pattern)

## Already Implemented

The convention resolver, Probability, CertaintyFactor, FuzzyValue (with blend/cand/serialization), defuzzification, aggregation strategies, and weighted operators are all in place. This plan adds only the new types from #660.

---

## Batch 1: Single-Scalar and Interval Types

### Task 1: LogOdds record + LogOddsCombine operator

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/LogOdds.java`
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/LogOddsCombine.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/LogOddsTest.java`

**Interfaces:**
- Consumes: `@InfixOperator` annotation from `org.mvel3.operator`; `Probability` for conversion
- Produces: `LogOdds` record used by Task 7 (conversions on Probability)

- [ ] **Step 1: Write failing tests for LogOdds construction and algebra**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class LogOddsTest {

    @Test
    void constructFromValue() {
        var lo = new LogOdds(1.5);
        assertThat(lo.logOdds()).isEqualTo(1.5);
    }

    @Test
    void nanRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new LogOdds(Double.NaN));
    }

    @Test
    void factoryFromString() {
        var lo = LogOdds.logodds("2.3");
        assertThat(lo.logOdds()).isCloseTo(2.3, within(1e-10));
    }

    @Test
    void combineAddsSumOfLogOdds() {
        var lo1 = new LogOdds(1.0);
        var lo2 = new LogOdds(0.5);
        var combined = LogOdds.combine(lo1, lo2);
        assertThat(combined.logOdds()).isCloseTo(1.5, within(1e-10));
    }

    @Test
    void notNegates() {
        var lo = new LogOdds(2.0);
        var negated = LogOdds.not(lo);
        assertThat(negated.logOdds()).isCloseTo(-2.0, within(1e-10));
    }

    @Test
    void notNotRoundTrips() {
        var lo = new LogOdds(1.7);
        assertThat(LogOdds.not(LogOdds.not(lo))).isEqualTo(lo);
    }

    @Test
    void toCrispReturnsLogisticProbability() {
        var lo = new LogOdds(0.0);
        assertThat(lo.toCrisp()).isCloseTo(0.5, within(1e-10));

        var positive = new LogOdds(2.0);
        assertThat(positive.toCrisp()).isCloseTo(1.0 / (1.0 + Math.exp(-2.0)), within(1e-10));
    }

    @Test
    void toProbabilityBijectiveRoundTrip() {
        var lo = new LogOdds(1.5);
        var p = lo.toProbability();
        assertThat(p.value()).isCloseTo(lo.toCrisp(), within(1e-10));
    }

    @Test
    void compareTo() {
        var lo1 = new LogOdds(1.0);
        var lo2 = new LogOdds(2.0);
        assertThat(lo1).isLessThan(lo2);
    }

    @Test
    void medicalTestEvidenceCombination() {
        // Prior: 1% disease prevalence → lo = ln(0.01/0.99) ≈ -4.595
        double prior = Math.log(0.01 / 0.99);
        // Test A: LR+ = 10 → lo = ln(10) ≈ 2.303
        double testA = Math.log(10.0);
        // Test B: LR+ = 5 → lo = ln(5) ≈ 1.609
        double testB = Math.log(5.0);

        var combined = LogOdds.combine(
            LogOdds.combine(new LogOdds(prior), new LogOdds(testA)),
            new LogOdds(testB));
        // Expected: σ(-4.595 + 2.303 + 1.609) ≈ σ(-0.683) ≈ 0.335
        assertThat(combined.toCrisp()).isCloseTo(0.335, within(0.01));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=LogOddsTest -pl mvel3-core`
Expected: compilation failure — LogOdds class does not exist

- [ ] **Step 3: Implement LogOdds record**

Create `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/LogOdds.java`:

```java
package org.mvel3.imperfect;

public record LogOdds(double logOdds) implements Comparable<LogOdds> {

    public LogOdds {
        if (Double.isNaN(logOdds)) {
            throw new IllegalArgumentException("LogOdds value must not be NaN");
        }
    }

    public static LogOdds logodds(String v) {
        return new LogOdds(Double.parseDouble(v));
    }

    public static LogOdds logodds(double v) {
        return new LogOdds(v);
    }

    public static LogOdds combine(LogOdds a, LogOdds b) {
        return new LogOdds(a.logOdds + b.logOdds);
    }

    public static LogOdds not(LogOdds v) {
        return new LogOdds(-v.logOdds);
    }

    public double toCrisp() {
        return 1.0 / (1.0 + Math.exp(-logOdds));
    }

    public Probability toProbability() {
        return new Probability(toCrisp());
    }

    public String toProseString() {
        double p = toCrisp();
        if (p >= 0.9) return "strong evidence for (lo=" + String.format("%.2f", logOdds) + ")";
        if (p >= 0.7) return "moderate evidence for (lo=" + String.format("%.2f", logOdds) + ")";
        if (p >= 0.3) return "weak evidence (lo=" + String.format("%.2f", logOdds) + ")";
        if (p >= 0.1) return "moderate evidence against (lo=" + String.format("%.2f", logOdds) + ")";
        return "strong evidence against (lo=" + String.format("%.2f", logOdds) + ")";
    }

    public String toJsonString() {
        return "{\"logOdds\":" + logOdds + ",\"probability\":" + String.format("%.6f", toCrisp()) + "}";
    }

    @Override
    public int compareTo(LogOdds other) {
        return Double.compare(this.logOdds, other.logOdds);
    }
}
```

- [ ] **Step 4: Create LogOddsCombine infix operator**

Create `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/LogOddsCombine.java`:

```java
package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "combine", imperfect = true)
public class LogOddsCombine {
    public static LogOdds evaluate(@Left LogOdds a, @Right LogOdds b) {
        return LogOdds.combine(a, b);
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -Dtest=LogOddsTest -pl mvel3-core`
Expected: all tests PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/LogOdds.java \
       mvel3-core/src/main/java/org/mvel3/imperfect/LogOddsCombine.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/LogOddsTest.java
git commit -m "feat: add LogOdds algebra type with combine operator Refs #660"
```

### Task 2: IntervalProbability record

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/IntervalProbability.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/IntervalProbabilityTest.java`

**Interfaces:**
- Consumes: `Probability` for conversion
- Produces: `IntervalProbability` record used by Task 7 (conversions), Task 5 (Belief conversion)

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class IntervalProbabilityTest {

    @Test
    void constructValid() {
        var ip = IntervalProbability.of(0.3, 0.7);
        assertThat(ip.lower()).isEqualTo(0.3);
        assertThat(ip.upper()).isEqualTo(0.7);
    }

    @Test
    void lowerGreaterThanUpperRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> IntervalProbability.of(0.8, 0.2));
    }

    @Test
    void outOfRangeRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> IntervalProbability.of(-0.1, 0.5));
    }

    @Test
    void andMultipliesBounds() {
        var a = IntervalProbability.of(0.6, 0.8);
        var b = IntervalProbability.of(0.5, 0.9);
        var result = IntervalProbability.and(a, b);
        assertThat(result.lower()).isCloseTo(0.3, within(1e-10));
        assertThat(result.upper()).isCloseTo(0.72, within(1e-10));
    }

    @Test
    void orClampsToUnitInterval() {
        var a = IntervalProbability.of(0.1, 0.9);
        var b = IntervalProbability.of(0.1, 0.9);
        var result = IntervalProbability.or(a, b);
        assertThat(result.lower()).isGreaterThanOrEqualTo(0.0);
        assertThat(result.upper()).isLessThanOrEqualTo(1.0);
    }

    @Test
    void notComplementsAndSwaps() {
        var ip = IntervalProbability.of(0.3, 0.7);
        var notIp = IntervalProbability.not(ip);
        assertThat(notIp.lower()).isCloseTo(0.3, within(1e-10));
        assertThat(notIp.upper()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void notNotRoundTrips() {
        var ip = IntervalProbability.of(0.2, 0.8);
        assertThat(IntervalProbability.not(IntervalProbability.not(ip))).isEqualTo(ip);
    }

    @Test
    void toCrispReturnsMidpoint() {
        var ip = IntervalProbability.of(0.3, 0.7);
        assertThat(ip.toCrisp()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void widthMeasuresImprecision() {
        var ip = IntervalProbability.of(0.3, 0.7);
        assertThat(ip.width()).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void degenerateIntervalFromProbability() {
        var ip = IntervalProbability.of(0.5, 0.5);
        assertThat(ip.width()).isCloseTo(0.0, within(1e-10));
        assertThat(ip.toCrisp()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void deMorgansLaw() {
        var a = IntervalProbability.of(0.3, 0.7);
        var b = IntervalProbability.of(0.4, 0.6);
        var notAndNot = IntervalProbability.not(
            IntervalProbability.and(IntervalProbability.not(a), IntervalProbability.not(b)));
        var orAB = IntervalProbability.or(a, b);
        assertThat(notAndNot.lower()).isCloseTo(orAB.lower(), within(1e-10));
        assertThat(notAndNot.upper()).isCloseTo(orAB.upper(), within(1e-10));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=IntervalProbabilityTest -pl mvel3-core`
Expected: compilation failure

- [ ] **Step 3: Implement IntervalProbability**

Create `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/IntervalProbability.java` following the spec's code listing (Section: IntervalProbability D8). Include `of()`, `and()`, `or()` (with [0,1] clamping), `not()`, `toCrisp()`, `width()`, `beliefInterval(Belief)`, `toProseString()`, `toJsonString()`, `compareTo()`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=IntervalProbabilityTest -pl mvel3-core`
Expected: all PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/IntervalProbability.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/IntervalProbabilityTest.java
git commit -m "feat: add IntervalProbability algebra type Refs #660"
```

### Task 3: IntuitionisticFuzzy record

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/IntuitionisticFuzzy.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/IntuitionisticFuzzyTest.java`

**Interfaces:**
- Consumes: `FuzzyValue` for conversion
- Produces: `IntuitionisticFuzzy` record used by Task 7 (conversions on FuzzyValue)

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class IntuitionisticFuzzyTest {

    @Test
    void constructValid() {
        var ifz = IntuitionisticFuzzy.of(0.6, 0.3);
        assertThat(ifz.membership()).isEqualTo(0.6);
        assertThat(ifz.nonMembership()).isEqualTo(0.3);
    }

    @Test
    void sumExceedingOneRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> IntuitionisticFuzzy.of(0.6, 0.5));
    }

    @Test
    void hesitancyComputed() {
        var ifz = IntuitionisticFuzzy.of(0.6, 0.3);
        assertThat(ifz.hesitancy()).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void andTakesMinMembershipMaxNonMembership() {
        var a = IntuitionisticFuzzy.of(0.7, 0.2);
        var b = IntuitionisticFuzzy.of(0.5, 0.3);
        var result = IntuitionisticFuzzy.and(a, b);
        assertThat(result.membership()).isCloseTo(0.5, within(1e-10));
        assertThat(result.nonMembership()).isCloseTo(0.3, within(1e-10));
    }

    @Test
    void orTakesMaxMembershipMinNonMembership() {
        var a = IntuitionisticFuzzy.of(0.7, 0.2);
        var b = IntuitionisticFuzzy.of(0.5, 0.3);
        var result = IntuitionisticFuzzy.or(a, b);
        assertThat(result.membership()).isCloseTo(0.7, within(1e-10));
        assertThat(result.nonMembership()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void notSwapsComponents() {
        var ifz = IntuitionisticFuzzy.of(0.7, 0.2);
        var notIfz = IntuitionisticFuzzy.not(ifz);
        assertThat(notIfz.membership()).isCloseTo(0.2, within(1e-10));
        assertThat(notIfz.nonMembership()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void notNotRoundTrips() {
        var ifz = IntuitionisticFuzzy.of(0.6, 0.3);
        assertThat(IntuitionisticFuzzy.not(IntuitionisticFuzzy.not(ifz))).isEqualTo(ifz);
    }

    @Test
    void toCrispReturnsMembership() {
        var ifz = IntuitionisticFuzzy.of(0.6, 0.3);
        assertThat(ifz.toCrisp()).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void fromFuzzyMaximallyHesitant() {
        var fv = new FuzzyValue(0.8, "hot");
        var ifz = IntuitionisticFuzzy.fromFuzzy(fv);
        assertThat(ifz.membership()).isCloseTo(0.8, within(1e-10));
        assertThat(ifz.nonMembership()).isCloseTo(0.0, within(1e-10));
        assertThat(ifz.hesitancy()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void deMorgansLaw() {
        var a = IntuitionisticFuzzy.of(0.7, 0.2);
        var b = IntuitionisticFuzzy.of(0.5, 0.3);
        var notAndNot = IntuitionisticFuzzy.not(
            IntuitionisticFuzzy.and(IntuitionisticFuzzy.not(a), IntuitionisticFuzzy.not(b)));
        var orAB = IntuitionisticFuzzy.or(a, b);
        assertThat(notAndNot.membership()).isCloseTo(orAB.membership(), within(1e-10));
        assertThat(notAndNot.nonMembership()).isCloseTo(orAB.nonMembership(), within(1e-10));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=IntuitionisticFuzzyTest -pl mvel3-core`
Expected: compilation failure

- [ ] **Step 3: Implement IntuitionisticFuzzy**

Create `mvel3-core/src/main/java/org/mvel3/imperfect/IntuitionisticFuzzy.java` following the spec's code listing. Include `of()`, `and()`, `or()`, `not()`, `toCrisp()`, `hesitancy()`, `fromFuzzy(FuzzyValue)`, `toProseString()`, `toJsonString()`, `compareTo()`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=IntuitionisticFuzzyTest -pl mvel3-core`
Expected: all PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/IntuitionisticFuzzy.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/IntuitionisticFuzzyTest.java
git commit -m "feat: add IntuitionisticFuzzy algebra type Refs #660"
```

## Batch 2: Multi-Component Types

### Task 4: PossibilityMeasure + PossibilityDistribution

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/PossibilityMeasure.java`
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/PossibilityDistribution.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/PossibilityTest.java`

**Interfaces:**
- Consumes: `FuzzyValue` for `fromFuzzy()` conversion
- Produces: `PossibilityMeasure` (value type), `PossibilityDistribution` (provider type)

- [ ] **Step 1: Write failing tests for PossibilityMeasure**

```java
package org.mvel3.imperfect;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class PossibilityTest {

    // --- PossibilityMeasure ---

    @Test
    void constructValid() {
        var pm = PossibilityMeasure.of(0.8, 0.3);
        assertThat(pm.possibility()).isEqualTo(0.8);
        assertThat(pm.necessity()).isEqualTo(0.3);
    }

    @Test
    void necessityGreaterThanPossibilityRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> PossibilityMeasure.of(0.3, 0.8));
    }

    @Test
    void andTakesMinOfBothComponents() {
        var a = PossibilityMeasure.of(0.9, 0.3);
        var b = PossibilityMeasure.of(0.7, 0.5);
        var result = PossibilityMeasure.and(a, b);
        assertThat(result.possibility()).isCloseTo(0.7, within(1e-10));
        assertThat(result.necessity()).isCloseTo(0.3, within(1e-10));
    }

    @Test
    void orTakesMaxOfBothComponents() {
        var a = PossibilityMeasure.of(0.9, 0.3);
        var b = PossibilityMeasure.of(0.7, 0.5);
        var result = PossibilityMeasure.or(a, b);
        assertThat(result.possibility()).isCloseTo(0.9, within(1e-10));
        assertThat(result.necessity()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void notSwapsAndComplements() {
        var pm = PossibilityMeasure.of(0.8, 0.2);
        var notPm = PossibilityMeasure.not(pm);
        assertThat(notPm.possibility()).isCloseTo(0.8, within(1e-10));  // 1 - 0.2
        assertThat(notPm.necessity()).isCloseTo(0.2, within(1e-10));    // 1 - 0.8
    }

    @Test
    void notNotRoundTrips() {
        var pm = PossibilityMeasure.of(0.9, 0.1);
        var roundTripped = PossibilityMeasure.not(PossibilityMeasure.not(pm));
        assertThat(roundTripped.possibility()).isCloseTo(pm.possibility(), within(1e-10));
        assertThat(roundTripped.necessity()).isCloseTo(pm.necessity(), within(1e-10));
    }

    @Test
    void hesitancyIsGapBetweenComponents() {
        var pm = PossibilityMeasure.of(0.9, 0.1);
        assertThat(pm.hesitancy()).isCloseTo(0.8, within(1e-10));
    }

    @Test
    void toCrispReturnsPossibility() {
        var pm = PossibilityMeasure.of(0.8, 0.3);
        assertThat(pm.toCrisp()).isCloseTo(0.8, within(1e-10));
    }

    @Test
    void fromFuzzyVacuousNecessity() {
        var fv = new FuzzyValue(0.7, "warm");
        var pm = PossibilityMeasure.fromFuzzy(fv);
        assertThat(pm.possibility()).isCloseTo(0.7, within(1e-10));
        assertThat(pm.necessity()).isCloseTo(0.0, within(1e-10));
    }

    // --- PossibilityDistribution ---

    @Test
    void distributionNormalized() {
        var dist = PossibilityDistribution.of(Map.of(
            "rain", 0.8, "snow", 0.3, "clear", 1.0));
        assertThat(dist.possibility("clear")).isEqualTo(1.0);
    }

    @Test
    void unnormalizedDistributionRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> PossibilityDistribution.of(Map.of("a", 0.5, "b", 0.3)));
    }

    @Test
    void measureComputesPossibilityAndNecessity() {
        var dist = PossibilityDistribution.of(Map.of(
            "rain", 0.8, "snow", 0.3, "clear", 1.0));
        var rainMeasure = dist.measure("rain");
        assertThat(rainMeasure.possibility()).isCloseTo(0.8, within(1e-10));
        // necessity = 1 - max(other values) = 1 - max(0.3, 1.0) = 1 - 1.0 = 0.0
        assertThat(rainMeasure.necessity()).isCloseTo(0.0, within(1e-10));

        var clearMeasure = dist.measure("clear");
        assertThat(clearMeasure.possibility()).isCloseTo(1.0, within(1e-10));
        // necessity = 1 - max(0.8, 0.3) = 1 - 0.8 = 0.2
        assertThat(clearMeasure.necessity()).isCloseTo(0.2, within(1e-10));
    }

    @Test
    void unknownPropositionZeroPossibility() {
        var dist = PossibilityDistribution.of(Map.of("a", 1.0));
        assertThat(dist.possibility("b")).isEqualTo(0.0);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=PossibilityTest -pl mvel3-core`
Expected: compilation failure

- [ ] **Step 3: Implement PossibilityMeasure and PossibilityDistribution**

Create both files following the spec's code listings. PossibilityMeasure is the value type with convention operators. PossibilityDistribution is the provider type (not a value type, no operator overloading).

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=PossibilityTest -pl mvel3-core`
Expected: all PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/PossibilityMeasure.java \
       mvel3-core/src/main/java/org/mvel3/imperfect/PossibilityDistribution.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/PossibilityTest.java
git commit -m "feat: add PossibilityMeasure and PossibilityDistribution types Refs #660"
```

### Task 5: Belief + BeliefCombine + BeliefDiscount operators

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/Belief.java`
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/BeliefCombine.java`
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/BeliefDiscount.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/BeliefTest.java`

**Interfaces:**
- Consumes: `Probability` for `dogmatic()` conversion, `IntervalProbability` for `beliefInterval()`
- Produces: `Belief` record used by Task 6 (SubjectiveOpinion wraps it)

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class BeliefTest {

    @Test
    void constructValid() {
        var b = Belief.of(0.7, 0.2, 0.1);
        assertThat(b.belief()).isEqualTo(0.7);
        assertThat(b.disbelief()).isEqualTo(0.2);
        assertThat(b.uncertainty()).isEqualTo(0.1);
    }

    @Test
    void tripleNotSummingToOneRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> Belief.of(0.5, 0.5, 0.5));
    }

    @Test
    void vacuousStateTotalIgnorance() {
        var b = Belief.vacuous();
        assertThat(b.belief()).isEqualTo(0.0);
        assertThat(b.disbelief()).isEqualTo(0.0);
        assertThat(b.uncertainty()).isEqualTo(1.0);
    }

    @Test
    void combineWithVacuousIsIdentity() {
        var b = Belief.of(0.7, 0.2, 0.1);
        var combined = Belief.combine(b, Belief.vacuous());
        assertThat(combined.belief()).isCloseTo(0.7, within(1e-10));
        assertThat(combined.disbelief()).isCloseTo(0.2, within(1e-10));
        assertThat(combined.uncertainty()).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void combineTwoBeliefs() {
        var b1 = Belief.of(0.6, 0.2, 0.2);
        var b2 = Belief.of(0.5, 0.3, 0.2);
        var combined = Belief.combine(b1, b2);
        assertThat(combined.belief() + combined.disbelief() + combined.uncertainty())
            .isCloseTo(1.0, within(1e-10));
        assertThat(combined.uncertainty()).isLessThan(Math.min(b1.uncertainty(), b2.uncertainty()));
    }

    @Test
    void totalConflictThrows() {
        var b1 = Belief.of(1.0, 0.0, 0.0);
        var b2 = Belief.of(0.0, 1.0, 0.0);
        assertThatIllegalArgumentException()
            .isThrownBy(() -> Belief.combine(b1, b2));
    }

    @Test
    void discountReducesCertainty() {
        var b = Belief.of(0.8, 0.1, 0.1);
        var discounted = Belief.discount(b, 0.5);
        assertThat(discounted.belief()).isCloseTo(0.4, within(1e-10));
        assertThat(discounted.disbelief()).isCloseTo(0.05, within(1e-10));
        assertThat(discounted.uncertainty()).isCloseTo(0.55, within(1e-10));
    }

    @Test
    void discountWithZeroReliabilityIsVacuous() {
        var b = Belief.of(0.8, 0.1, 0.1);
        var discounted = Belief.discount(b, 0.0);
        assertThat(discounted.belief()).isCloseTo(0.0, within(1e-10));
        assertThat(discounted.uncertainty()).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void toCrispReturnsBelief() {
        var b = Belief.of(0.7, 0.2, 0.1);
        assertThat(b.toCrisp()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void dogmaticFromProbability() {
        var b = Belief.dogmatic(new Probability(0.8));
        assertThat(b.belief()).isCloseTo(0.8, within(1e-10));
        assertThat(b.disbelief()).isCloseTo(0.2, within(1e-10));
        assertThat(b.uncertainty()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void withBaseRateProducesSubjectiveOpinion() {
        var b = Belief.of(0.7, 0.2, 0.1);
        var so = b.withBaseRate(0.5);
        assertThat(so.belief()).isEqualTo(b);
        assertThat(so.baseRate()).isEqualTo(0.5);
    }

    @Test
    void beliefIntervalConversion() {
        var b = Belief.of(0.6, 0.2, 0.2);
        var ip = IntervalProbability.beliefInterval(b);
        assertThat(ip.lower()).isCloseTo(0.6, within(1e-10));
        assertThat(ip.upper()).isCloseTo(0.8, within(1e-10));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=BeliefTest -pl mvel3-core`
Expected: compilation failure

- [ ] **Step 3: Implement Belief, BeliefCombine, BeliefDiscount**

Create all three files following the spec. Belief uses Dempster's rule for `combine`. Note: `IntervalProbability.beliefInterval(Belief)` was added in Task 2 — if not, add it now.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=BeliefTest -pl mvel3-core`
Expected: all PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/Belief.java \
       mvel3-core/src/main/java/org/mvel3/imperfect/BeliefCombine.java \
       mvel3-core/src/main/java/org/mvel3/imperfect/BeliefDiscount.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/BeliefTest.java
git commit -m "feat: add Belief type with Dempster combine and discount Refs #660"
```

### Task 6: SubjectiveOpinion + operators

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/SubjectiveOpinion.java`
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/SubjectiveOpinionFuse.java`
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/SubjectiveOpinionDiscount.java`
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/SubjectiveOpinionTest.java`

**Interfaces:**
- Consumes: `Belief` (wraps it), `Probability` for conversion
- Produces: `SubjectiveOpinion` record

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SubjectiveOpinionTest {

    @Test
    void constructViaFactory() {
        var so = SubjectiveOpinion.of(0.7, 0.2, 0.1, 0.5);
        assertThat(so.belief().belief()).isEqualTo(0.7);
        assertThat(so.baseRate()).isEqualTo(0.5);
    }

    @Test
    void constructFromBelief() {
        var b = Belief.of(0.7, 0.2, 0.1);
        var so = b.withBaseRate(0.3);
        assertThat(so.belief()).isEqualTo(b);
        assertThat(so.baseRate()).isEqualTo(0.3);
    }

    @Test
    void toCrispUsesBaseRate() {
        var so = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        // toCrisp = belief + baseRate * uncertainty = 0.6 + 0.5 * 0.2 = 0.7
        assertThat(so.toCrisp()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void toProbability() {
        var so = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        var p = so.toProbability();
        assertThat(p.value()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void combineCumulativeFusion() {
        var so1 = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        var so2 = SubjectiveOpinion.of(0.5, 0.3, 0.2, 0.5);
        var combined = SubjectiveOpinion.combine(so1, so2);
        var b = combined.belief();
        assertThat(b.belief() + b.disbelief() + b.uncertainty())
            .isCloseTo(1.0, within(1e-10));
    }

    @Test
    void averageFusionIsCommutative() {
        var so1 = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        var so2 = SubjectiveOpinion.of(0.3, 0.5, 0.2, 0.4);
        var avg12 = SubjectiveOpinion.average(so1, so2);
        var avg21 = SubjectiveOpinion.average(so2, so1);
        assertThat(avg12.toCrisp()).isCloseTo(avg21.toCrisp(), within(1e-10));
    }

    @Test
    void discountReducesCertainty() {
        var so = SubjectiveOpinion.of(0.8, 0.1, 0.1, 0.5);
        var discounted = SubjectiveOpinion.discount(so, 0.5);
        assertThat(discounted.belief().belief()).isCloseTo(0.4, within(1e-10));
        assertThat(discounted.baseRate()).isEqualTo(0.5);
    }

    @Test
    void compareTo() {
        var so1 = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.5);
        var so2 = SubjectiveOpinion.of(0.8, 0.1, 0.1, 0.5);
        assertThat(so1).isLessThan(so2);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=SubjectiveOpinionTest -pl mvel3-core`
Expected: compilation failure

- [ ] **Step 3: Implement SubjectiveOpinion and operators**

Create all three files following the spec. SubjectiveOpinion wraps Belief (D5). `combine` delegates to Belief's Dempster's rule with weighted base rate (D12).

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=SubjectiveOpinionTest -pl mvel3-core`
Expected: all PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/SubjectiveOpinion.java \
       mvel3-core/src/main/java/org/mvel3/imperfect/SubjectiveOpinionFuse.java \
       mvel3-core/src/main/java/org/mvel3/imperfect/SubjectiveOpinionDiscount.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/SubjectiveOpinionTest.java
git commit -m "feat: add SubjectiveOpinion with cumulative/averaging fusion Refs #660"
```

## Batch 3: Conversions + Operator Registration + Integration

### Task 7: Conversion methods on existing types + operator registration

**Files:**
- Modify: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/Probability.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/imperfect/FuzzyValue.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/MVELCompiler.java` (or `MVELBuilder.java` — register new operators)
- Test: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/ConversionGraphTest.java`

**Interfaces:**
- Consumes: All types from Tasks 1-6
- Produces: Complete conversion graph (D7), operator registration

- [ ] **Step 1: Write failing tests for conversion graph**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class ConversionGraphTest {

    // --- Bijective: Probability ↔ LogOdds ---

    @Test
    void probabilityToLogOddsRoundTrips() {
        var p = new Probability(0.8);
        var lo = p.toLogOdds();
        var back = lo.toProbability();
        assertThat(back.value()).isCloseTo(0.8, within(1e-10));
    }

    @Test
    void logOddsToProbabilityRoundTrips() {
        var lo = new LogOdds(1.5);
        var p = lo.toProbability();
        var back = p.toLogOdds();
        assertThat(back.logOdds()).isCloseTo(1.5, within(1e-10));
    }

    // --- Interpretive: Probability → Belief (dogmatic) ---

    @Test
    void dogmaticBeliefHasZeroUncertainty() {
        var b = Belief.dogmatic(new Probability(0.75));
        assertThat(b.belief()).isCloseTo(0.75, within(1e-10));
        assertThat(b.disbelief()).isCloseTo(0.25, within(1e-10));
        assertThat(b.uncertainty()).isCloseTo(0.0, within(1e-10));
    }

    // --- Interpretive: Belief → Probability (pignistic) ---

    @Test
    void pignisticProbabilityWithVacuousPrior() {
        var b = Belief.of(0.6, 0.2, 0.2);
        var p = Probability.pignistic(b);
        assertThat(p.value()).isCloseTo(0.7, within(1e-10)); // 0.6 + 0.5 * 0.2
    }

    // --- Lossless: Belief → SubjectiveOpinion ---

    @Test
    void beliefWithBaseRateToSubjectiveOpinion() {
        var b = Belief.of(0.6, 0.2, 0.2);
        var so = b.withBaseRate(0.3);
        assertThat(so.belief()).isEqualTo(b);
        assertThat(so.baseRate()).isEqualTo(0.3);
    }

    // --- Projective: SubjectiveOpinion → Probability ---

    @Test
    void subjectiveOpinionToProjectedProbability() {
        var so = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.3);
        var p = so.toProbability();
        assertThat(p.value()).isCloseTo(0.66, within(1e-10)); // 0.6 + 0.3 * 0.2
    }

    // --- Interpretive: FuzzyValue → PossibilityMeasure ---

    @Test
    void fuzzyToPossibilityVacuousNecessity() {
        var fv = new FuzzyValue(0.7, "warm");
        var pm = PossibilityMeasure.fromFuzzy(fv);
        assertThat(pm.possibility()).isCloseTo(0.7, within(1e-10));
        assertThat(pm.necessity()).isCloseTo(0.0, within(1e-10));
    }

    // --- Projective: IntuitionisticFuzzy → FuzzyValue ---

    @Test
    void intuitionisticToFuzzyDropsNonMembership() {
        var ifz = IntuitionisticFuzzy.of(0.7, 0.2);
        var fv = FuzzyValue.fromIntuitionistic(ifz);
        assertThat(fv.degree()).isCloseTo(0.7, within(1e-10));
        assertThat(fv.setName()).isNull();
    }

    // --- Interpretive: FuzzyValue → IntuitionisticFuzzy ---

    @Test
    void fuzzyToIntuitionisticMaximallyHesitant() {
        var fv = new FuzzyValue(0.8, "hot");
        var ifz = IntuitionisticFuzzy.fromFuzzy(fv);
        assertThat(ifz.membership()).isCloseTo(0.8, within(1e-10));
        assertThat(ifz.nonMembership()).isCloseTo(0.0, within(1e-10));
    }

    // --- Interpretive: Belief → IntervalProbability ---

    @Test
    void beliefToPlausibilityInterval() {
        var b = Belief.of(0.6, 0.2, 0.2);
        var ip = IntervalProbability.beliefInterval(b);
        assertThat(ip.lower()).isCloseTo(0.6, within(1e-10));
        assertThat(ip.upper()).isCloseTo(0.8, within(1e-10));
    }

    // --- Projective: IntervalProbability → Probability ---

    @Test
    void intervalToMidpointProbability() {
        var ip = IntervalProbability.of(0.3, 0.7);
        var p = Probability.midpoint(ip);
        assertThat(p.value()).isCloseTo(0.5, within(1e-10));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=ConversionGraphTest -pl mvel3-core`
Expected: compilation failures — `toLogOdds()`, `pignistic()`, `midpoint()`, `fromIntuitionistic()` don't exist yet on Probability/FuzzyValue

- [ ] **Step 3: Add conversion methods to Probability**

Add to `Probability.java` using `ide_insert_member`:
- `public LogOdds toLogOdds()` — `new LogOdds(Math.log(value / (1.0 - value)))`
- `public static Probability pignistic(Belief b)` — `new Probability(b.belief() + 0.5 * b.uncertainty())`
- `public static Probability midpoint(IntervalProbability ip)` — `new Probability((ip.lower() + ip.upper()) / 2.0)`

- [ ] **Step 4: Add conversion method to FuzzyValue**

Add to `FuzzyValue.java` using `ide_insert_member`:
- `public static FuzzyValue fromIntuitionistic(IntuitionisticFuzzy ifz)` — `new FuzzyValue(ifz.membership(), null)`

- [ ] **Step 5: Register new infix operators**

Find where existing operators are registered (check `MVELCompiler` or `MVELBuilder` for `BlendOperator`, `CompensatoryAndOperator`, `CertaintyFactorCombine`). Add registrations for `LogOddsCombine`, `BeliefCombine`, `BeliefDiscount`, `SubjectiveOpinionFuse`, `SubjectiveOpinionDiscount`.

Use `ide_find_symbol` to locate the registration site:
```
ide_find_symbol("BlendOperator")
```

- [ ] **Step 6: Run all conversion tests**

Run: `mvn test -Dtest=ConversionGraphTest -pl mvel3-core`
Expected: all PASS

- [ ] **Step 7: Run full test suite to verify no regressions**

Run: `mvn test -pl mvel3-core`
Expected: all tests PASS

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/Probability.java \
       mvel3-core/src/main/java/org/mvel3/imperfect/FuzzyValue.java \
       mvel3-core/src/main/java/org/mvel3/MVELCompiler.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/ConversionGraphTest.java
git commit -m "feat: add conversion graph and register new infix operators Refs #660"
```

## References

- `docs/specs/issue-660-imperfect-algebra-types/2026-12-14-imperfect-algebra-types-design.md` — design spec
- `docs/specs/issue-660-imperfect-algebra-types/decisions.md` — D1-D12
- `docs/specs/issue-611-imperfect-reasoning/2026-12-13-imperfect-reasoning-operators-design.md` — convention overloading spec
- `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:220-326` — convention table + resolver
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:23-88` — interpreter convention cache
- `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/Probability.java` — template for record types
- `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/CertaintyFactorCombine.java` — template for @InfixOperator
- `mvel3-core/src/main/java/org/mvel3/operator/OperatorRegistry.java` — operator registration
- GitHub #660, #611, #648
