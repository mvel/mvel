# Dempster-Shafer BeliefMass Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-655-dempster-shafer-beliefmass/2026-12-14-dempster-shafer-beliefmass-design.md`
**Focal issue:** #655 — Dempster-Shafer BeliefMass value type
**Issue group:** #655

**Goal:** Implement `MassFunction<T extends Enum<T>>` — a multi-hypothesis
Dempster-Shafer belief function type that integrates with MVEL3's existing
imperfect reasoning infrastructure.

**Architecture:** `MassFunction` is a new class in `org.mvel3.imperfect` that
stores mass assignments as `Map<EnumSet<T>, Double>`. It integrates via the
OverloadRewriter convention table for `+` (Dempster combination) and a merged
`ImperfectDiscount` operator for `discount`. Hash-tag queries (`#belief(H)`,
`#plausibility(H)`) require extending the transpiler and interpreter to
propagate hash-tag arguments in the unqualified static-method path.

**Tech Stack:** Java 17, JUnit 5, AssertJ, JavaParser (MVEL fork)

## Global Constraints

- JDK 17+ required
- All new code in `mvel3-core` module
- Tests use JUnit 5 + AssertJ
- TDD: write failing test first, then implement
- Commit after every task

---

## Batch 1: MassFunction core type and unit tests

### Task 1: MassFunction class with construction, validation, and queries

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/MassFunction.java`
- Test: `mvel3-core/src/test/java/org/mvel3/imperfect/MassFunctionTest.java`

**Interfaces:**
- Produces:
  - `MassFunction.evidence(Map<EnumSet<T>, Double>)` → `MassFunction<T>`
  - `MassFunction.vacuous(Class<T>)` → `MassFunction<T>`
  - `MassFunction.combine(MassFunction<T>, MassFunction<T>)` → `MassFunction<T>`
  - `MassFunction.add(MassFunction<T>, MassFunction<T>)` → `MassFunction<T>` (delegates to combine)
  - `MassFunction.discount(MassFunction<T>, double)` → `MassFunction<T>`
  - `double belief(T)`, `double belief(EnumSet<T>)`
  - `double plausibility(T)`, `double plausibility(EnumSet<T>)`
  - `double uncertainty(T)`
  - `double toCrisp()`, `T toHypothesis()`, `Map<T, Double> toBeliefMap()`
  - `Belief toBelief()`, `MassFunction.fromBelief(Belief, Class<T>)`

- [ ] **Step 1: Write test scaffolding with a Disease enum and basic construction tests**

Create test class with a `Disease` enum and test that `evidence()` constructs
valid mass functions, validates inputs, and rejects invalid states.

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import java.util.EnumSet;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class MassFunctionTest {

    enum Disease { FLU, COLD, ALLERGY }

    @Test
    void evidence_singletonHypotheses_constructsValid() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        assertThat(mf.mass(EnumSet.of(Disease.FLU))).isCloseTo(0.6, within(1e-10));
        assertThat(mf.mass(EnumSet.of(Disease.COLD))).isCloseTo(0.3, within(1e-10));
        // remainder 0.1 auto-assigned to frame
        assertThat(mf.mass(EnumSet.allOf(Disease.class))).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void evidence_subsetHypothesis_constructsValid() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        assertThat(mf.mass(EnumSet.of(Disease.COLD, Disease.ALLERGY))).isCloseTo(0.3, within(1e-10));
    }

    @Test
    void evidence_sumExceedsOne_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.evidence(Map.of(
                EnumSet.of(Disease.FLU), 0.7,
                EnumSet.of(Disease.COLD), 0.5)));
    }

    @Test
    void evidence_negativeMass_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.evidence(Map.of(
                EnumSet.of(Disease.FLU), -0.1)));
    }

    @Test
    void evidence_emptyMap_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.evidence(Map.of()));
    }

    @Test
    void evidence_emptySet_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.evidence(Map.of(
                EnumSet.noneOf(Disease.class), 0.5)));
    }

    @Test
    void vacuous_totalIgnorance() {
        var mf = MassFunction.vacuous(Disease.class);
        assertThat(mf.mass(EnumSet.allOf(Disease.class))).isCloseTo(1.0, within(1e-10));
        assertThat(mf.belief(Disease.FLU)).isCloseTo(0.0, within(1e-10));
    }
}
```

- [ ] **Step 2: Run tests — verify they fail (class does not exist)**

Run: `mvn test -pl mvel3-core -Dtest=MassFunctionTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: compilation failure — `MassFunction` does not exist

- [ ] **Step 3: Implement MassFunction — construction, validation, mass accessor**

```java
package org.mvel3.imperfect;

import java.util.*;
import org.mvel3.shadow.ShadowDimension;

@ShadowDimension("ds")
public class MassFunction<T extends Enum<T>> implements Comparable<MassFunction<T>> {
    private final Class<T> frameType;
    private final EnumSet<T> frame;
    private final Map<EnumSet<T>, Double> masses;

    private MassFunction(Class<T> frameType, Map<EnumSet<T>, Double> masses) {
        this.frameType = frameType;
        this.frame = EnumSet.allOf(frameType);
        this.masses = Collections.unmodifiableMap(new LinkedHashMap<>(masses));
    }

    @SuppressWarnings("unchecked")
    public static <T extends Enum<T>> MassFunction<T> evidence(Map<EnumSet<T>, Double> assignments) {
        if (assignments.isEmpty()) {
            throw new IllegalArgumentException("Mass function requires at least one focal element");
        }
        Class<T> frameType = null;
        double sum = 0.0;
        Map<EnumSet<T>, Double> masses = new LinkedHashMap<>();
        for (var entry : assignments.entrySet()) {
            EnumSet<T> subset = entry.getKey();
            double mass = entry.getValue();
            if (subset.isEmpty()) {
                throw new IllegalArgumentException("Empty set is not a valid focal element");
            }
            if (mass < 0.0) {
                throw new IllegalArgumentException("Mass must be non-negative, got: " + mass);
            }
            if (frameType == null) {
                frameType = (Class<T>) subset.iterator().next().getDeclaringClass();
            }
            if (mass > 0.0) {
                masses.put(EnumSet.copyOf(subset), mass);
            }
            sum += mass;
        }
        if (sum > 1.0 + 1e-10) {
            throw new IllegalArgumentException("Mass sum must be ≤ 1.0, got: " + sum);
        }
        double remainder = 1.0 - sum;
        if (remainder > 1e-10) {
            EnumSet<T> frame = EnumSet.allOf(frameType);
            masses.merge(frame, remainder, Double::sum);
        }
        return new MassFunction<>(frameType, masses);
    }

    public static <T extends Enum<T>> MassFunction<T> vacuous(Class<T> frameType) {
        EnumSet<T> frame = EnumSet.allOf(frameType);
        return new MassFunction<>(frameType, Map.of(frame, 1.0));
    }

    public double mass(EnumSet<T> subset) {
        return masses.getOrDefault(subset, 0.0);
    }

    public Class<T> frameType() { return frameType; }
    public EnumSet<T> frame() { return EnumSet.copyOf(frame); }
    public Map<EnumSet<T>, Double> masses() { return masses; }

    @Override
    public int compareTo(MassFunction<T> other) {
        return Double.compare(this.toCrisp(), other.toCrisp());
    }

    // Query and combination methods added in next steps
    public double belief(T hypothesis) { return belief(EnumSet.of(hypothesis)); }
    public double belief(EnumSet<T> subset) {
        double sum = 0.0;
        for (var entry : masses.entrySet()) {
            if (subset.containsAll(entry.getKey())) {
                sum += entry.getValue();
            }
        }
        return sum;
    }

    public double plausibility(T hypothesis) { return plausibility(EnumSet.of(hypothesis)); }
    public double plausibility(EnumSet<T> subset) {
        double sum = 0.0;
        for (var entry : masses.entrySet()) {
            EnumSet<T> intersection = EnumSet.copyOf(entry.getKey());
            intersection.retainAll(subset);
            if (!intersection.isEmpty()) {
                sum += entry.getValue();
            }
        }
        return sum;
    }

    public double uncertainty(T hypothesis) {
        return plausibility(hypothesis) - belief(hypothesis);
    }

    public double toCrisp() {
        double max = 0.0;
        for (T h : frame) {
            double b = belief(h);
            if (b > max) { max = b; }
        }
        return max;
    }

    public T toHypothesis() {
        T best = null;
        double max = -1.0;
        for (T h : frame) {
            double b = belief(h);
            if (b > max) { max = b; best = h; }
        }
        return best;
    }

    public Map<T, Double> toBeliefMap() {
        Map<T, Double> result = new LinkedHashMap<>();
        for (T h : frame) {
            result.put(h, belief(h));
        }
        return result;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MassFunction<?> that)) return false;
        return frameType.equals(that.frameType) && masses.equals(that.masses);
    }

    @Override
    public int hashCode() {
        return Objects.hash(frameType, masses);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("MassFunction{");
        boolean first = true;
        for (var entry : masses.entrySet()) {
            if (!first) sb.append(", ");
            sb.append(entry.getKey()).append("=").append(String.format("%.4f", entry.getValue()));
            first = false;
        }
        sb.append('}');
        return sb.toString();
    }
}
```

- [ ] **Step 4: Run tests — verify construction and validation tests pass**

Run: `mvn test -pl mvel3-core -Dtest=MassFunctionTest`
Expected: all 7 tests PASS

- [ ] **Step 5: Add query and combination tests**

Append to `MassFunctionTest`:

```java
    @Test
    void belief_singletonHypothesis() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        // belief(FLU) = m({FLU}) = 0.6 (only {FLU} ⊆ {FLU})
        assertThat(mf.belief(Disease.FLU)).isCloseTo(0.6, within(1e-10));
        // belief(COLD) = m({COLD}) = 0.0 (no singleton mass on COLD)
        assertThat(mf.belief(Disease.COLD)).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void belief_subsetQuery() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        // belief({COLD,ALLERGY}) = m({COLD,ALLERGY}) = 0.3
        assertThat(mf.belief(EnumSet.of(Disease.COLD, Disease.ALLERGY)))
            .isCloseTo(0.3, within(1e-10));
    }

    @Test
    void plausibility_singletonHypothesis() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        // plausibility(COLD) = m({COLD,ALLERGY}) + m(Ω) = 0.3 + 0.1 = 0.4
        assertThat(mf.plausibility(Disease.COLD)).isCloseTo(0.4, within(1e-10));
        // plausibility(FLU) = m({FLU}) + m(Ω) = 0.6 + 0.1 = 0.7
        assertThat(mf.plausibility(Disease.FLU)).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void uncertainty_isPlausibilityMinusBelief() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        // uncertainty(COLD) = plausibility(COLD) - belief(COLD) = 0.4 - 0.0 = 0.4
        assertThat(mf.uncertainty(Disease.COLD)).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void combine_twoMassFunctions_dempsterRule() {
        var sensor1 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        var sensor2 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.4,
            EnumSet.of(Disease.COLD), 0.4));
        var combined = MassFunction.combine(sensor1, sensor2);
        // Combined belief in FLU should increase (both sensors support it)
        assertThat(combined.belief(Disease.FLU))
            .isGreaterThan(Math.max(sensor1.belief(Disease.FLU), sensor2.belief(Disease.FLU)));
        // Total mass should sum to 1.0
        double totalMass = combined.masses().values().stream().mapToDouble(d -> d).sum();
        assertThat(totalMass).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void combine_withVacuous_isIdentity() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        var combined = MassFunction.combine(mf, MassFunction.vacuous(Disease.class));
        assertThat(combined.belief(Disease.FLU)).isCloseTo(mf.belief(Disease.FLU), within(1e-6));
        assertThat(combined.belief(Disease.COLD)).isCloseTo(mf.belief(Disease.COLD), within(1e-6));
    }

    @Test
    void combine_totalConflict_throws() {
        var m1 = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 1.0));
        var m2 = MassFunction.evidence(Map.of(EnumSet.of(Disease.COLD), 1.0));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.combine(m1, m2));
    }

    @Test
    void add_delegatesToCombine() {
        var m1 = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.6));
        var m2 = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.4));
        var added = MassFunction.add(m1, m2);
        var combined = MassFunction.combine(m1, m2);
        assertThat(added.belief(Disease.FLU)).isCloseTo(combined.belief(Disease.FLU), within(1e-10));
    }

    @Test
    void discount_reducesConfidence() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.8));
        var discounted = MassFunction.discount(mf, 0.5);
        assertThat(discounted.belief(Disease.FLU)).isLessThan(mf.belief(Disease.FLU));
        double totalMass = discounted.masses().values().stream().mapToDouble(d -> d).sum();
        assertThat(totalMass).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void toCrisp_returnsMaxSingletonBelief() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        assertThat(mf.toCrisp()).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void toHypothesis_returnsHighestBeliefHypothesis() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        assertThat(mf.toHypothesis()).isEqualTo(Disease.FLU);
    }

    @Test
    void toBeliefMap_allHypotheses() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        Map<Disease, Double> beliefMap = mf.toBeliefMap();
        assertThat(beliefMap).containsKeys(Disease.FLU, Disease.COLD, Disease.ALLERGY);
        assertThat(beliefMap.get(Disease.FLU)).isCloseTo(0.6, within(1e-10));
    }
```

- [ ] **Step 6: Run tests — verify all pass**

Run: `mvn test -pl mvel3-core -Dtest=MassFunctionTest`
Expected: all tests PASS

- [ ] **Step 7: Add combination and conversion bridge implementation**

Add to `MassFunction`:

```java
    @SuppressWarnings("unchecked")
    public static <T extends Enum<T>> MassFunction<T> combine(MassFunction<T> a, MassFunction<T> b) {
        Map<EnumSet<T>, Double> combined = new LinkedHashMap<>();
        double conflict = 0.0;
        for (var entryA : a.masses.entrySet()) {
            for (var entryB : b.masses.entrySet()) {
                EnumSet<T> intersection = EnumSet.copyOf(entryA.getKey());
                intersection.retainAll(entryB.getKey());
                double product = entryA.getValue() * entryB.getValue();
                if (intersection.isEmpty()) {
                    conflict += product;
                } else {
                    combined.merge(intersection, product, Double::sum);
                }
            }
        }
        if (Math.abs(1.0 - conflict) < 1e-10) {
            throw new IllegalArgumentException("Total conflict — Dempster's rule undefined");
        }
        double norm = 1.0 / (1.0 - conflict);
        Map<EnumSet<T>, Double> normalized = new LinkedHashMap<>();
        for (var entry : combined.entrySet()) {
            normalized.put(entry.getKey(), entry.getValue() * norm);
        }
        return new MassFunction<>(a.frameType, normalized);
    }

    public static <T extends Enum<T>> MassFunction<T> add(MassFunction<T> a, MassFunction<T> b) {
        return combine(a, b);
    }

    public static <T extends Enum<T>> MassFunction<T> discount(MassFunction<T> m, double reliability) {
        if (!(reliability >= 0.0 && reliability <= 1.0)) {
            throw new IllegalArgumentException("Reliability must be in [0.0, 1.0], got: " + reliability);
        }
        Map<EnumSet<T>, Double> discounted = new LinkedHashMap<>();
        double frameMass = 0.0;
        for (var entry : m.masses.entrySet()) {
            if (entry.getKey().equals(m.frame)) {
                frameMass += entry.getValue();
            } else {
                double adjusted = reliability * entry.getValue();
                if (adjusted > 0.0) {
                    discounted.put(entry.getKey(), adjusted);
                }
                frameMass += (1.0 - reliability) * entry.getValue();
            }
        }
        if (frameMass > 1e-10) {
            discounted.put(EnumSet.allOf(m.frameType), frameMass);
        }
        return new MassFunction<>(m.frameType, discounted);
    }

    public Belief toBelief() {
        if (frame.size() != 2) {
            throw new IllegalStateException(
                "toBelief() requires a binary frame, got " + frame.size() + " hypotheses");
        }
        Iterator<T> it = frame.iterator();
        T h1 = it.next();
        T h2 = it.next();
        return Belief.of(belief(h1), belief(h2), uncertainty(h1));
    }

    public static <T extends Enum<T>> MassFunction<T> fromBelief(Belief b, Class<T> frameType) {
        EnumSet<T> all = EnumSet.allOf(frameType);
        if (all.size() != 2) {
            throw new IllegalArgumentException(
                "fromBelief() requires a binary frame, got " + all.size() + " hypotheses");
        }
        Iterator<T> it = all.iterator();
        T h1 = it.next();
        T h2 = it.next();
        Map<EnumSet<T>, Double> masses = new LinkedHashMap<>();
        if (b.belief() > 0.0) masses.put(EnumSet.of(h1), b.belief());
        if (b.disbelief() > 0.0) masses.put(EnumSet.of(h2), b.disbelief());
        if (b.uncertainty() > 0.0) masses.put(all, b.uncertainty());
        return new MassFunction<>(frameType, masses);
    }
```

- [ ] **Step 8: Add conversion bridge tests**

Append to `MassFunctionTest`:

```java
    enum Binary { TRUE, FALSE }

    @Test
    void toBelief_binaryFrame() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Binary.TRUE), 0.7,
            EnumSet.of(Binary.FALSE), 0.2));
        Belief b = mf.toBelief();
        assertThat(b.belief()).isCloseTo(0.7, within(1e-10));
        assertThat(b.disbelief()).isCloseTo(0.2, within(1e-10));
        assertThat(b.uncertainty()).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void toBelief_nonBinaryFrame_throws() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.5));
        assertThatIllegalStateException().isThrownBy(mf::toBelief);
    }

    @Test
    void fromBelief_roundTrip() {
        Belief b = Belief.of(0.7, 0.2, 0.1);
        var mf = MassFunction.fromBelief(b, Binary.class);
        Belief roundTripped = mf.toBelief();
        assertThat(roundTripped.belief()).isCloseTo(b.belief(), within(1e-10));
        assertThat(roundTripped.disbelief()).isCloseTo(b.disbelief(), within(1e-10));
        assertThat(roundTripped.uncertainty()).isCloseTo(b.uncertainty(), within(1e-10));
    }
```

- [ ] **Step 9: Run all MassFunction tests**

Run: `mvn test -pl mvel3-core -Dtest=MassFunctionTest`
Expected: all tests PASS

- [ ] **Step 10: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/MassFunction.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/MassFunctionTest.java
git commit -m "feat: add MassFunction type for Dempster-Shafer belief functions Refs #655"
```

---

## Batch 2: Merged discount operator and OverloadRewriter integration

### Task 2: Merge BeliefDiscount into ImperfectDiscount with MassFunction support

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/imperfect/ImperfectDiscount.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/imperfect/BeliefDiscount.java` (delete after merge)
- Modify: `mvel3-core/src/main/java/org/mvel3/imperfect/SubjectiveOpinionDiscount.java` (delete after merge)
- Test: `mvel3-core/src/test/java/org/mvel3/imperfect/ImperfectDiscountTest.java`

**Interfaces:**
- Consumes: `MassFunction.discount(MassFunction<T>, double)` from Task 1
- Produces: `ImperfectDiscount.evaluate(Object, double)` — single operator handler for all imperfect discount operations

- [ ] **Step 1: Write tests for the merged discount operator**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import java.util.EnumSet;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class ImperfectDiscountTest {

    enum Hyp { A, B }

    @Test
    void evaluate_belief_delegatestoBeliefDiscount() {
        Belief b = Belief.of(0.8, 0.1, 0.1);
        Object result = ImperfectDiscount.evaluate(b, 0.5);
        assertThat(result).isInstanceOf(Belief.class);
        assertThat(((Belief) result).belief()).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void evaluate_subjectiveOpinion_delegatesToSubjectiveOpinionDiscount() {
        var so = SubjectiveOpinion.of(0.8, 0.1, 0.1, 0.5);
        Object result = ImperfectDiscount.evaluate(so, 0.5);
        assertThat(result).isInstanceOf(SubjectiveOpinion.class);
    }

    @Test
    void evaluate_massFunction_delegatesToMassFunctionDiscount() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Hyp.A), 0.8));
        Object result = ImperfectDiscount.evaluate(mf, 0.5);
        assertThat(result).isInstanceOf(MassFunction.class);
        @SuppressWarnings("unchecked")
        MassFunction<Hyp> discounted = (MassFunction<Hyp>) result;
        assertThat(discounted.belief(Hyp.A)).isLessThan(0.8);
    }

    @Test
    void evaluate_unsupportedType_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> ImperfectDiscount.evaluate("string", 0.5));
    }
}
```

- [ ] **Step 2: Run tests — verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=ImperfectDiscountTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: compilation failure — `ImperfectDiscount` does not exist

- [ ] **Step 3: Implement ImperfectDiscount**

```java
package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "discount", imperfect = true)
public class ImperfectDiscount {
    @SuppressWarnings("unchecked")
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
        throw new IllegalArgumentException(
            "discount not supported for " + value.getClass().getSimpleName());
    }
}
```

- [ ] **Step 4: Run tests — verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=ImperfectDiscountTest`
Expected: all tests PASS

- [ ] **Step 5: Delete BeliefDiscount and SubjectiveOpinionDiscount**

Use `ide_refactor_safe_delete` for `BeliefDiscount` and `SubjectiveOpinionDiscount`.
Update any test that directly references these classes to use `ImperfectDiscount` instead.

- [ ] **Step 6: Run full test suite to verify no regressions**

Run: `mvn test -pl mvel3-core`
Expected: all tests PASS. If `BeliefDiscount` was referenced directly in tests,
fix references to use `ImperfectDiscount`.

- [ ] **Step 7: Commit**

```bash
git add -A
git commit -m "refactor: merge BeliefDiscount + SubjectiveOpinionDiscount into ImperfectDiscount Refs #655"
```

---

## Batch 3: Hash-tag argument propagation (transpiler + interpreter)

### Task 3: Extend hash-tag dispatch to support 2-argument methods

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:350-357` (unqualified hash-tag dispatch)
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:1017-1021` (interpreter hash-tag dispatch)
- Test: `mvel3-core/src/test/java/org/mvel3/imperfect/MassFunctionHashTagTest.java`

**Interfaces:**
- Consumes: `MassFunction.belief(T)`, `MassFunction.plausibility(T)` from Task 1
- Produces: Hash-tag expressions like `mf#belief(FLU)` transpile to `belief(mf, FLU)` and interpret correctly

- [ ] **Step 1: Write transpiler test for 2-argument hash-tag**

Create a test that verifies `mf#belief(FLU)` transpiles to include the enum argument.
Use the existing `TranspilerTest` interface pattern if available, or write a direct
`MVELTranspilerTest`-style test.

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.Declaration;
import org.mvel3.MVEL;
import org.mvel3.Type;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

class MassFunctionHashTagTest {

    public enum Disease { FLU, COLD, ALLERGY }

    private static final Set<String> IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction",
        "java.util.EnumSet");
    private static final Set<String> STATIC_IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction.evidence",
        "org.mvel3.imperfect.MassFunction.belief",
        "org.mvel3.imperfect.MassFunction.plausibility");

    @Test
    void hashTag_belief_singleHypothesis_compiled() {
        Map<String, Type<?>> types = Map.of(
            "mf", Type.type(MassFunction.class, "<" + Disease.class.getName() + ">"));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("mf#belief(FLU)")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        double result = evaluator.eval(Map.of("mf", mf));
        assertThat(result).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void hashTag_plausibility_singleHypothesis_compiled() {
        Map<String, Type<?>> types = Map.of(
            "mf", Type.type(MassFunction.class, "<" + Disease.class.getName() + ">"));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("mf#plausibility(FLU)")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        double result = evaluator.eval(Map.of("mf", mf));
        // plausibility(FLU) = m({FLU}) + m(Ω) = 0.6 + 0.1 = 0.7
        assertThat(result).isCloseTo(0.7, within(1e-10));
    }
}
```

- [ ] **Step 2: Run tests — verify they fail (hash-tag args not propagated)**

Run: `mvn test -pl mvel3-core -Dtest=MassFunctionHashTagTest`
Expected: FAIL — `belief(mf)` called with wrong arity, or FLU arg dropped

- [ ] **Step 3: Extend MVELToJavaRewriter to propagate hash-tag arguments**

In `MVELToJavaRewriter.java`, in the unqualified hash-tag case (around line 351),
modify the method call construction to include hash-tag arguments:

```java
// Before (line 351-356):
MethodCallExpr unitCall = new MethodCallExpr(
        hashTag.getTokenRange().orElse(null),
        null, null,
        new SimpleName(tag),
        NodeList.nodeList(argExpr));
node.replace(unitCall);

// After:
NodeList<Expression> callArgs = new NodeList<>();
callArgs.add(argExpr);
if (hashTag.getArguments() != null) {
    for (Expression htArg : hashTag.getArguments()) {
        callArgs.add(htArg.clone());
    }
}
MethodCallExpr unitCall = new MethodCallExpr(
        hashTag.getTokenRange().orElse(null),
        null, null,
        new SimpleName(tag),
        callArgs);
node.replace(unitCall);
```

- [ ] **Step 4: Extend Mvel3InterpreterVisitor to match multi-argument hash-tag methods**

In `Mvel3InterpreterVisitor.java`, in the static-method hash-tag handler (around line 1017),
change the parameter count check and invocation to include hash-tag arguments:

```java
// Before (line 1018-1021):
if (m.getName().equals(tag)
    && java.lang.reflect.Modifier.isStatic(m.getModifiers())
    && m.getParameterCount() == 1) {
    return m.invoke(null, result);
}

// After:
if (m.getName().equals(tag)
    && java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
    int expectedParams = 1 + (hashTagArgs != null ? hashTagArgs.size() : 0);
    if (m.getParameterCount() == expectedParams) {
        Object[] invokeArgs = new Object[expectedParams];
        invokeArgs[0] = result;
        if (hashTagArgs != null) {
            for (int i = 0; i < hashTagArgs.size(); i++) {
                invokeArgs[i + 1] = hashTagArgs.get(i);
            }
        }
        return m.invoke(null, invokeArgs);
    }
}
```

Note: The interpreter's `visitHashTagExpression` method must also evaluate
hash-tag arguments from the parse context. Check how `hashTagArgs` is
populated — may need to evaluate `qualifiedHashTag.expressionList()` arguments.

- [ ] **Step 5: Run tests — verify hash-tag tests pass**

Run: `mvn test -pl mvel3-core -Dtest=MassFunctionHashTagTest`
Expected: PASS

- [ ] **Step 6: Run full test suite to verify no regressions in existing hash-tag usage**

Run: `mvn test -pl mvel3-core`
Expected: all tests PASS. The change must not break existing 1-argument hash-tags
(`temperature#celsius`, `value#probability`, etc.)

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java \
       mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/MassFunctionHashTagTest.java
git commit -m "feat: extend hash-tag dispatch to support multi-argument methods Refs #655"
```

---

## Batch 4: TCK integration tests

### Task 4: End-to-end TCK tests for MassFunction MVEL expressions

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/tck/DempsterShaferTest.java`

**Interfaces:**
- Consumes: All of Tasks 1-3

- [ ] **Step 1: Write TCK tests covering construction, combination, discounting, and queries**

```java
package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.mvel3.Declaration;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.imperfect.MassFunction;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

public class DempsterShaferTest {

    public enum Disease { FLU, COLD, ALLERGY }

    private static final Set<String> IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction",
        "java.util.EnumSet",
        "java.util.Map");
    private static final Set<String> STATIC_IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction.evidence",
        "org.mvel3.imperfect.MassFunction.belief",
        "org.mvel3.imperfect.MassFunction.plausibility",
        "org.mvel3.imperfect.MassFunction.vacuous");

    // --- Sensor fusion scenario: blood test + symptom analysis ---

    @Test
    void sensorFusion_combineTwoSources_beliefIncreasesForAgreedHypothesis() {
        Map<String, Type<?>> types = Map.of(
            "sensor1", Type.type(MassFunction.class, "<" + Disease.class.getName() + ">"),
            "sensor2", Type.type(MassFunction.class, "<" + Disease.class.getName() + ">"));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<MassFunction>out(MassFunction.class)
            .expression("sensor1 + sensor2")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var s1 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        var s2 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.4,
            EnumSet.of(Disease.COLD), 0.4));
        @SuppressWarnings("unchecked")
        MassFunction<Disease> combined = (MassFunction<Disease>) evaluator.eval(
            Map.of("sensor1", s1, "sensor2", s2));

        assertThat(combined.belief(Disease.FLU)).isGreaterThan(0.6);
        assertThat(combined.toHypothesis()).isEqualTo(Disease.FLU);
    }

    @Test
    void sensorFusion_discountUnreliableSource() {
        Map<String, Type<?>> types = Map.of(
            "sensor", Type.type(MassFunction.class, "<" + Disease.class.getName() + ">"));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<MassFunction>out(MassFunction.class)
            .expression("sensor discount 0.5")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .addOperator(org.mvel3.imperfect.ImperfectDiscount.class)
            .compile();

        var sensor = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.8));
        @SuppressWarnings("unchecked")
        MassFunction<Disease> discounted = (MassFunction<Disease>) evaluator.eval(
            Map.of("sensor", sensor));

        assertThat(discounted.belief(Disease.FLU)).isCloseTo(0.4, within(1e-6));
    }

    @Test
    void hashTagBelief_querySpecificHypothesis() {
        Map<String, Type<?>> types = Map.of(
            "evidence", Type.type(MassFunction.class, "<" + Disease.class.getName() + ">"));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("evidence#belief(FLU)")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        double result = evaluator.eval(Map.of("evidence", mf));
        assertThat(result).isCloseTo(0.6, within(1e-10));
    }
}
```

- [ ] **Step 2: Run TCK tests**

Run: `mvn test -pl mvel3-core -Dtest=DempsterShaferTest`
Expected: all tests PASS

- [ ] **Step 3: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: all tests PASS

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/DempsterShaferTest.java
git commit -m "feat: add TCK tests for Dempster-Shafer MassFunction Refs #655"
```

---

## Deferred: Enum-to-EnumSet rewriter for MVEL construction syntax

The spec includes `evidence([FLU: 0.6, COLD|ALLERGY: 0.3])` MVEL construction syntax,
which requires new rewriter infrastructure:
- Type inference at map key positions to wrap bare enum constants in `EnumSet.of()`
- Context-sensitive `|` disambiguation (enum OR in map keys vs. bitwise OR elsewhere)

This is substantial, general-purpose infrastructure that benefits any enum-based type.
File as a follow-up issue. The core type, operators, and hash-tag queries all work
without it — users construct MassFunction objects in Java and pass them as context
variables.

---

## References

- `docs/specs/issue-655-dempster-shafer-beliefmass/2026-12-14-dempster-shafer-beliefmass-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/imperfect/Belief.java` — existing binary belief type
- `mvel3-core/src/main/java/org/mvel3/imperfect/BeliefCombine.java` — existing combine operator pattern
- `mvel3-core/src/main/java/org/mvel3/imperfect/BeliefDiscount.java` — existing discount operator (to merge)
- `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:220-233` — convention table
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:350-357` — hash-tag unqualified dispatch
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:1017-1021` — interpreter hash-tag dispatch
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/HashTagExpressionConverter.java` — hash-tag arg parsing (already works)
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:283-285` — qualifiedHashTag grammar (already supports args)
- `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java:305-322` — imperfect operator test pattern
- GitHub #655 — focal issue
- GitHub #611 — parent issue (imperfect reasoning operators)
