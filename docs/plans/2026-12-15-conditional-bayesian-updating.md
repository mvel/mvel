# Conditional Bayesian Updating Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-656-conditional-bayesian/2026-12-15-conditional-bayesian-updating-design.md`
**Focal issue:** #656 — conditional Bayesian updating
**Issue group:** #656

**Goal:** Add `bayes()` operator to `Probability` for conditional Bayesian updating with four evidence input forms and a chainable infix operator.

**Architecture:** Four instance/static methods on the existing `Probability` record plus one `@InfixOperator("bayes")` class. The infix operator enables `prior bayes 10.0 bayes 5.0` chaining. All forms compute the same math: posterior odds = prior odds × likelihood ratio, normalised back to probability.

**Tech Stack:** Java 17 records, JUnit 5, AssertJ, existing `@InfixOperator` SPI

## Global Constraints

- All new code in `org.mvel3.imperfect` package
- NaN rejection uses negated form: `!(value >= 0.0 && value <= 1.0)` per IEEE 754
- `Probability` constructor validates [0,1] — no silent clamping
- Named infix operators use `@InfixOperator(value = "name", imperfect = true)`

## Already Implemented

`Probability` record with `and`/`or`/`not`/`multiply`, `toCrisp()`, `toLogOdds()`, `compareTo()`. Convention-based operator overloading in `OverloadRewriter`. `LogOdds` with `combine()` (the log-space equivalent of Bayesian updating). `@InfixOperator` SPI with registry.

---

## Batch 1: bayes() methods and infix operator

### Task 1: bayes() methods on Probability + unit tests

**Files:**
- Modify: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/Probability.java`
- Create: `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/ProbabilityBayesTest.java`

**Interfaces:**
- Consumes: `Probability.value` (existing), `LogOdds.combine()` (existing), `Probability.toLogOdds()` (existing), `LogOdds.toProbability()` (existing)
- Produces: `Probability.bayes(double)`, `Probability.bayes(Probability, Probability)`, `Probability.bayes(LogOdds)`, `static Probability.bayes(Probability, Probability, Probability)` — used by Task 2

- [ ] **Step 1: Write failing tests for bayes(double likelihoodRatio)**

```java
package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class ProbabilityBayesTest {

    // --- Likelihood ratio form ---

    @Test
    void neutralEvidence_posteriorEqualsPrior() {
        var prior = new Probability(0.3);
        assertThat(prior.bayes(1.0)).isEqualTo(prior);
    }

    @Test
    void confirmatoryEvidence_posteriorIncreases() {
        var prior = new Probability(0.3);
        var posterior = prior.bayes(5.0);
        assertThat(posterior.value()).isGreaterThan(prior.value());
    }

    @Test
    void disconfirmatoryEvidence_posteriorDecreases() {
        var prior = new Probability(0.3);
        var posterior = prior.bayes(0.2);
        assertThat(posterior.value()).isLessThan(prior.value());
    }

    @Test
    void medicalScreening_exactPosterior() {
        // 1% prevalence, test LR=10: posterior = 0.01*10 / (0.01*10 + 0.99) ≈ 0.0917
        var prior = new Probability(0.01);
        var posterior = prior.bayes(10.0);
        assertThat(posterior.value()).isCloseTo(0.0917, within(0.001));
    }

    @Test
    void chainedUpdates_matchesCombinedLR() {
        var prior = new Probability(0.01);
        var chained = prior.bayes(10.0).bayes(5.0);
        var combined = prior.bayes(10.0 * 5.0);
        assertThat(chained.value()).isCloseTo(combined.value(), within(1e-10));
    }

    @Test
    void chainOrder_doesNotAffectResult() {
        var prior = new Probability(0.2);
        var ab = prior.bayes(3.0).bayes(0.5);
        var ba = prior.bayes(0.5).bayes(3.0);
        assertThat(ab.value()).isCloseTo(ba.value(), within(1e-10));
    }

    // --- Edge cases ---

    @Test
    void dogmaticDisbelief_absorbs() {
        var zero = new Probability(0.0);
        assertThat(zero.bayes(100.0).value()).isEqualTo(0.0);
    }

    @Test
    void dogmaticBelief_absorbs() {
        var one = new Probability(1.0);
        assertThat(one.bayes(0.01).value()).isEqualTo(1.0);
    }

    @Test
    void lrZero_posteriorIsZero() {
        var prior = new Probability(0.5);
        assertThat(prior.bayes(0.0).value()).isEqualTo(0.0);
    }

    @Test
    void lrInfinity_posteriorIsOne() {
        var prior = new Probability(0.5);
        assertThat(prior.bayes(Double.POSITIVE_INFINITY).value()).isEqualTo(1.0);
    }

    @Test
    void negativeLR_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new Probability(0.5).bayes(-1.0));
    }

    @Test
    void nanLR_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new Probability(0.5).bayes(Double.NaN));
    }

    // --- Conditional probability form ---

    @Test
    void conditionalForm_matchesLR() {
        var prior = new Probability(0.01);
        var pEgivenH = new Probability(0.9);
        var pEgivenNotH = new Probability(0.05);
        var fromConditional = prior.bayes(pEgivenH, pEgivenNotH);
        var fromLR = prior.bayes(0.9 / 0.05);
        assertThat(fromConditional.value()).isCloseTo(fromLR.value(), within(1e-10));
    }

    @Test
    void conditionalForm_pEgivenNotHZero_certainPosterior() {
        var prior = new Probability(0.5);
        var posterior = prior.bayes(new Probability(0.8), new Probability(0.0));
        assertThat(posterior.value()).isEqualTo(1.0);
    }

    @Test
    void conditionalForm_bothZero_priorUnchanged() {
        var prior = new Probability(0.5);
        var posterior = prior.bayes(new Probability(0.0), new Probability(0.0));
        assertThat(posterior.value()).isEqualTo(0.5);
    }

    // --- LogOdds cross-type ---

    @Test
    void logOddsCrossType_matchesLR() {
        var prior = new Probability(0.01);
        var logLR = new LogOdds(Math.log(10.0));
        var fromLogOdds = prior.bayes(logLR);
        var fromLR = prior.bayes(10.0);
        assertThat(fromLogOdds.value()).isCloseTo(fromLR.value(), within(1e-10));
    }

    @Test
    void logOddsCrossType_dogmaticAbsorbs() {
        assertThat(new Probability(0.0).bayes(new LogOdds(5.0)).value()).isEqualTo(0.0);
        assertThat(new Probability(1.0).bayes(new LogOdds(5.0)).value()).isEqualTo(1.0);
    }

    // --- Full formula (static) ---

    @Test
    void fullFormula_matchesLR() {
        var prior = new Probability(0.01);
        var likelihood = new Probability(0.9);  // P(E|H)
        // P(E) = P(E|H)·P(H) + P(E|¬H)·P(¬H) = 0.9·0.01 + 0.05·0.99 = 0.0585
        var evidence = new Probability(0.9 * 0.01 + 0.05 * 0.99);
        var fromFormula = Probability.bayes(prior, likelihood, evidence);
        var fromLR = prior.bayes(0.9 / 0.05);
        assertThat(fromFormula.value()).isCloseTo(fromLR.value(), within(1e-10));
    }

    @Test
    void fullFormula_zeroEvidence_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> Probability.bayes(
                new Probability(0.5), new Probability(0.9), new Probability(0.0)));
    }

    // --- Medical diagnosis scenario ---

    @Test
    void sequentialDiagnosticTests() {
        // 1% disease prevalence
        var prior = new Probability(0.01);

        // Blood test: sensitivity 95%, specificity 90% → LR+ = 0.95/0.10 = 9.5
        var afterBlood = prior.bayes(9.5);
        assertThat(afterBlood.value()).isCloseTo(0.0876, within(0.001));

        // Imaging: sensitivity 80%, specificity 95% → LR+ = 0.80/0.05 = 16.0
        var afterImaging = afterBlood.bayes(16.0);
        assertThat(afterImaging.value()).isCloseTo(0.606, within(0.01));

        // Age risk factor reduces: LR = 0.5
        var afterAge = afterImaging.bayes(0.5);
        assertThat(afterAge.value()).isLessThan(afterImaging.value());
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=ProbabilityBayesTest -pl mvel3-core`
Expected: compilation failure — `bayes` method does not exist on `Probability`

- [ ] **Step 3: Implement bayes() methods on Probability**

Add four methods to `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/Probability.java`, before the `compareTo` method:

```java
    // --- Bayesian updating (conditional probability) ---

    public Probability bayes(double likelihoodRatio) {
        if (likelihoodRatio < 0) {
            throw new IllegalArgumentException(
                "Likelihood ratio must be non-negative, got: " + likelihoodRatio);
        }
        if (Double.isNaN(likelihoodRatio)) {
            throw new IllegalArgumentException("Likelihood ratio must not be NaN");
        }
        if (value == 0.0 || value == 1.0) return this;
        if (likelihoodRatio == 0.0) return new Probability(0.0);
        if (Double.isPositiveInfinity(likelihoodRatio)) return new Probability(1.0);
        double posteriorOdds = (value / (1.0 - value)) * likelihoodRatio;
        return new Probability(posteriorOdds / (1.0 + posteriorOdds));
    }

    public Probability bayes(Probability pEgivenH, Probability pEgivenNotH) {
        if (pEgivenNotH.value == 0.0) {
            return pEgivenH.value > 0.0 ? new Probability(1.0) : this;
        }
        return bayes(pEgivenH.value / pEgivenNotH.value);
    }

    public Probability bayes(LogOdds logLR) {
        if (value == 0.0 || value == 1.0) return this;
        return toLogOdds().combine(logLR).toProbability();
    }

    public static Probability bayes(Probability prior, Probability likelihood, Probability evidence) {
        if (evidence.value == 0.0) {
            throw new IllegalArgumentException("Evidence probability must not be zero");
        }
        return new Probability(likelihood.value * prior.value / evidence.value);
    }
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=ProbabilityBayesTest -pl mvel3-core`
Expected: all tests PASS

- [ ] **Step 5: Run existing Probability tests for regression**

Run: `mvn test -Dtest=ProbabilityTest -pl mvel3-core`
Expected: all tests PASS (no existing behavior changed)

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/Probability.java \
       mvel3-core/src/test/java/org/mvel3/imperfect/ProbabilityBayesTest.java
git commit -m "feat: add bayes() methods to Probability for conditional updating Refs #656"
```

### Task 2: ProbabilityBayes infix operator + TCK tests

**Files:**
- Create: `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/ProbabilityBayes.java`
- Create: `../../mvel3-imperfect/src/test/java/org/mvel3/tck/BayesOperatorTest.java`

**Registration note:** No global built-in operator list exists. Operators are registered per-expression via `MVELBuilder.addOperator()`. The TCK tests register `ProbabilityBayes.class` on the builder, following the `WeightedFuzzyOperatorTest` pattern.

**Interfaces:**
- Consumes: `Probability.bayes(double)` from Task 1
- Produces: `bayes` infix operator usable in MVEL expressions via `.addOperator(ProbabilityBayes.class)`

- [ ] **Step 1: Write failing TCK tests**

Create `../../mvel3-imperfect/src/test/java/org/mvel3/tck/BayesOperatorTest.java`:

```java
package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.imperfect.Probability;
import org.mvel3.imperfect.ProbabilityBayes;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

public class BayesOperatorTest {

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> TYPES = Map.of(
            "prior", Type.type(Probability.class));

    private Set<String> imports() {
        Set<String> imports = new HashSet<>();
        imports.add("org.mvel3.imperfect.Probability");
        imports.add("org.mvel3.imperfect.ProbabilityBayes");
        return imports;
    }

    @Test
    void bayesUpdate_singleLikelihoodRatio() {
        Evaluator<Map<String, Object>, Void, Probability> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<Probability>out(Probability.class)
                    .expression("prior bayes 10.0")
                    .imports(imports())
                    .addOperator(ProbabilityBayes.class)
                    .compile();

        Probability result = evaluator.eval(Map.of("prior", new Probability(0.01)));
        assertThat(result.value()).isCloseTo(0.0917, within(0.001));
    }

    @Test
    void bayesUpdate_chainedEvidence() {
        Evaluator<Map<String, Object>, Void, Probability> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<Probability>out(Probability.class)
                    .expression("prior bayes 10.0 bayes 5.0")
                    .imports(imports())
                    .addOperator(ProbabilityBayes.class)
                    .compile();

        Probability result = evaluator.eval(Map.of("prior", new Probability(0.01)));
        // Combined LR = 50.0 → posterior ≈ 0.336
        assertThat(result.value()).isCloseTo(0.336, within(0.01));
    }

    @Test
    void bayesUpdate_disconfirmatoryEvidence() {
        Evaluator<Map<String, Object>, Void, Probability> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<Probability>out(Probability.class)
                    .expression("prior bayes 0.1")
                    .imports(imports())
                    .addOperator(ProbabilityBayes.class)
                    .compile();

        var prior = new Probability(0.5);
        Probability result = evaluator.eval(Map.of("prior", prior));
        assertThat(result.value()).isLessThan(prior.value());
    }
}
```

- [ ] **Step 2: Run TCK tests to verify they fail**

Run: `mvn test -Dtest=BayesOperatorTest -pl mvel3-core`
Expected: compilation failure — `ProbabilityBayes` class does not exist

- [ ] **Step 3: Create ProbabilityBayes infix operator class**

Create `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/ProbabilityBayes.java`:

```java
package org.mvel3.imperfect;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator(value = "bayes", imperfect = true)
public class ProbabilityBayes {
    public static Probability evaluate(@Left Probability prior,
                                        @Right double likelihoodRatio) {
        return prior.bayes(likelihoodRatio);
    }
}
```

- [ ] **Step 4: Run TCK tests to verify they pass**

Run: `mvn test -Dtest=BayesOperatorTest -pl mvel3-core`
Expected: all tests PASS

- [ ] **Step 5: Run full test suite for regression**

Run: `mvn test -pl mvel3-core`
Expected: all tests PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/imperfect/ProbabilityBayes.java \
       mvel3-core/src/test/java/org/mvel3/tck/BayesOperatorTest.java
git commit -m "feat: add bayes infix operator for chainable Bayesian updating Refs #656"
```

## References

- `docs/specs/issue-656-conditional-bayesian/2026-12-15-conditional-bayesian-updating-design.md` — design spec
- `docs/specs/issue-656-conditional-bayesian/decisions.md` — D1-D2
- `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/Probability.java` — type being extended
- `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/LogOdds.java` — log-space equivalent
- `../../mvel3-imperfect/src/main/java/org/mvel3/imperfect/CertaintyFactorCombine.java` — @InfixOperator pattern
- `../../mvel3-imperfect/src/test/java/org/mvel3/imperfect/ProbabilityTest.java` — existing unit test pattern
- `../../mvel3-imperfect/src/test/java/org/mvel3/tck/ImperfectReasoningTest.java` — TCK test pattern
- GitHub #656, #611
