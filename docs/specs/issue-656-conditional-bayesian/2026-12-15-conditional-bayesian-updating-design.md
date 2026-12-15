# Conditional Bayesian Updating — `bayes()` Operator

**Issue:** mvel/mvel#656
**Parent:** mvel/mvel#611 (imperfect reasoning operators)
**Depends on:** #611 (convention-based operator overloading, Probability type)
**Decisions:** `decisions.md` (D1–D2)

## Summary

Add `bayes()` to `Probability` for conditional Bayesian updating — P(H|E) where
events are NOT independent. Complements `&&`/`*` which compute P(A)·P(B) for
independent events only. Four evidence input forms, all computing the same
underlying math. Infix operator for chainable likelihood-ratio updates.

`bayes()` is an expression-level algebraic operator on `Probability` values. The
neocortex BJT is a separate tool for graph-level multi-variable inference. Both
are based on Bayes' theorem — different tools, same math.

## Architectural Context

### Where `bayes()` fits

```
BJT inference engine (neocortex)
  → marginalises N variables → Probability values
  → land on shadow properties of @Imperfect domain objects
  → toCrisp() syncs the domain property

MVEL expressions consume shadow properties algebraically:
  &&  — P(A∧B) = P(A)·P(B)         (independent events)
  ||  — P(A∨B) = P(A)+P(B)-P(A)·P(B) (independent events)
  !   — P(¬A) = 1-P(A)
  *   — synonym for && on Probability
  bayes — P(H|E) via likelihood ratio  (dependent events) ← NEW
```

### Relationship to `LogOdds.combine()`

`Probability.bayes(lr)` and `LogOdds.combine()` compute the same result in
different spaces:

- `prior bayes lr` — multiplies prior odds by LR, normalises back to probability
- `prior.toLogOdds() combine LogOdds.logodds(Math.log(lr))` — adds log-LR to
  log-prior-odds

Both produce identical posteriors. `bayes()` stays in probability space;
`combine` works in log-odds space. No `bayes` alias is added to `LogOdds` —
`combine` is already the log-space equivalent.

## Design Decisions Summary

| # | Decision | Choice |
|---|----------|--------|
| D1 | Overall approach | Instance method + infix operator |
| D2 | Method overloads | Four forms: LR infix, conditional probs, LogOdds cross-type, full formula |

## Implementation

### Methods on `Probability`

#### Likelihood ratio form (chainable)

```java
public Probability bayes(double likelihoodRatio) {
    if (likelihoodRatio < 0) {
        throw new IllegalArgumentException(
            "Likelihood ratio must be non-negative, got: " + likelihoodRatio);
    }
    if (Double.isNaN(likelihoodRatio)) {
        throw new IllegalArgumentException(
            "Likelihood ratio must not be NaN");
    }
    if (value == 0.0 || value == 1.0) return this;
    if (likelihoodRatio == 0.0) return new Probability(0.0);
    if (Double.isPositiveInfinity(likelihoodRatio)) return new Probability(1.0);
    double posteriorOdds = (value / (1.0 - value)) * likelihoodRatio;
    return new Probability(posteriorOdds / (1.0 + posteriorOdds));
}
```

The core computation: posterior odds = prior odds × LR, then normalise.

#### Conditional probabilities form

```java
public Probability bayes(Probability pEgivenH, Probability pEgivenNotH) {
    if (pEgivenNotH.value == 0.0) {
        return pEgivenH.value > 0.0 ? new Probability(1.0) : this;
    }
    return bayes(pEgivenH.value / pEgivenNotH.value);
}
```

Textbook Bayes: P(E|H) and P(E|¬H) produce the likelihood ratio internally.

#### LogOdds cross-type

```java
public Probability bayes(LogOdds logLR) {
    if (value == 0.0 || value == 1.0) return this;
    return toLogOdds().combine(logLR).toProbability();
}
```

Delegates through existing `toLogOdds()` → `combine()` → `toProbability()`
conversions. Useful when evidence is already in log-odds space (e.g., from a
LogOdds-based evidence pipeline).

#### Full Bayes formula (static)

```java
public static Probability bayes(Probability prior, Probability likelihood, Probability evidence) {
    if (evidence.value == 0.0) {
        throw new IllegalArgumentException("Evidence probability must not be zero");
    }
    return new Probability(likelihood.value * prior.value / evidence.value);
}
```

Direct P(H|E) = P(E|H)·P(H)/P(E). The `Probability` constructor validates [0,1]
— inconsistent inputs (result > 1.0) throw rather than silently clamping.

### Infix Operator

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

Registered as a built-in operator alongside `CertaintyFactorCombine`,
`LogOddsCombine`, etc. in the operator registration site.

### Edge Cases

| Input | Result | Rationale |
|-------|--------|-----------|
| prior = 0.0, any LR | 0.0 (unchanged) | Dogmatic disbelief — no finite evidence changes it |
| prior = 1.0, any LR | 1.0 (unchanged) | Dogmatic belief |
| LR = 1.0 | posterior = prior | Neutral evidence — no update |
| LR = 0.0 | 0.0 | Evidence impossible under H |
| LR = +∞ | 1.0 | Evidence impossible under ¬H |
| LR < 0 | throws `IllegalArgumentException` | LR must be non-negative |
| LR = NaN | throws `IllegalArgumentException` | NaN rejection (all imperfect types) |
| P(E|¬H) = 0.0, P(E|H) > 0 | 1.0 | Evidence implies H is certain |
| P(E|¬H) = 0.0, P(E|H) = 0.0 | prior (unchanged) | Evidence tells us nothing |

Dogmatic priors (0.0 and 1.0) are absorbing states — consistent with the
mathematical property that zero prior odds times any finite LR remains zero.

### Interpreted Mode

`@InfixOperator("bayes")` is discovered by the interpreter's operator dispatch at
runtime. `Mvel3InterpreterVisitor` handles `ImperfectOperatorExpression` via the
operator registry — `bayes` is registered alongside `combine`, `discount`, `fuse`
and discovered the same way. No new interpreter infrastructure needed.

The `bayes()` instance methods are invoked via standard method resolution in the
interpreter — the convention cache is not involved since `bayes` is not a
Java-operator-symbol convention (it's a named infix operator).

## Syntax Examples

### Sequential evidence updates

```mvel
import static org.mvel3.imperfect.Probability.*;

// Medical diagnosis — sequential test results
var pDisease = 0.01#probability;
var posterior = pDisease bayes 10.0 bayes 5.0 bayes 0.3;
// Each `bayes` applies a likelihood ratio and returns the updated posterior
// 0.01 → 0.0917 (blood test LR=10) → 0.337 (x-ray LR=5) → 0.132 (age LR=0.3)
```

### Conditional probabilities

```mvel
var pFlu = 0.01#probability;
var pFeverGivenFlu = 0.9#probability;
var pFeverGivenNoFlu = 0.05#probability;
var posterior = pFlu.bayes(pFeverGivenFlu, pFeverGivenNoFlu);
// LR = 0.9/0.05 = 18.0 → posterior ≈ 0.154
```

### Cross-type with LogOdds

```mvel
import static org.mvel3.imperfect.LogOdds.*;

var pDisease = 0.01#probability;
var logLR = LogOdds.logodds(2.3);  // ln(10) ≈ 2.3
var posterior = pDisease.bayes(logLR);
// Same result as pDisease bayes 10.0
```

### Mixed with other imperfect operators

```mvel
var pA = 0.3#probability;
var pB = 0.5#probability;

// Independent combination then conditional update
var pBoth = pA && pB;             // 0.15 (independent)
var updated = pBoth bayes 4.0;    // conditional update with new evidence
var isCertain = updated > 0.5;    // marginalization comparison
```

### Drools integration

```drl
rule "Update diagnosis with test result"
when
    $d : Diagnosis(probability > 0.1#probability)
    $t : TestResult(type == "blood_panel", $lr : likelihoodRatio)
then
    modify($d) { probability = probability bayes $lr }
end

rule "Sequential evidence accumulation"
when
    $d : Diagnosis($prior : probability)
    $results : List() from collect(TestResult(diseaseType == $d.name))
then
    var posterior = $prior;
    for (var r : $results) {
        posterior = posterior bayes r.getLikelihoodRatio();
    }
    modify($d) { probability = posterior }
end
```

## Testing Strategy

### Unit Tests (`ProbabilityBayesTest`)

**Likelihood ratio form:**
- LR = 1.0 → posterior equals prior (neutral evidence)
- LR > 1.0 → posterior > prior (confirmatory)
- LR < 1.0 → posterior < prior (disconfirmatory)
- LR = 10.0 on 0.01 prior → verify exact posterior (0.01·10 / (0.01·10 + 0.99) ≈ 0.0917)
- Chained updates: `prior bayes lr1 bayes lr2` equals `prior bayes (lr1 * lr2)`
- Commutativity of chaining: order of LRs does not affect final posterior

**Conditional probability form:**
- Matches LR form: `prior.bayes(pEH, pENotH)` equals `prior.bayes(pEH.value()/pENotH.value())`
- P(E|¬H) = 0 edge case

**LogOdds cross-type:**
- `prior.bayes(LogOdds.logodds(Math.log(lr)))` equals `prior.bayes(lr)`

**Full formula:**
- `Probability.bayes(prior, likelihood, evidence)` equals `prior.bayes(likelihood.value()/evidence.value())`
  when evidence = P(E|H)·P(H) + P(E|¬H)·P(¬H)
- Zero evidence throws
- Inconsistent inputs (result > 1.0) throw via Probability constructor

**Edge cases:**
- Dogmatic priors (0.0, 1.0) are absorbing
- LR = 0.0 → 0.0
- LR = +∞ → 1.0
- Negative LR throws
- NaN LR throws

**Medical diagnosis scenario:**
- 1% disease prevalence, test with 90% sensitivity and 5% false positive rate
- Sequential tests with known LRs
- Verify posterior matches hand-computed values

### TCK Tests (extend `ImperfectReasoningTest`)

- Compiled mode: `pDisease bayes 10.0` produces correct result
- Interpreted mode: same expression, same result
- Chained: `prior bayes 10.0 bayes 5.0` in both modes
- Mixed: `(pA && pB) bayes 4.0` — independent combination then conditional update

### Convention Migration Tests

Verify existing `Probability` tests still pass — `bayes()` adds methods, changes
nothing existing.

## Files Changed

| File | Change |
|------|--------|
| `Probability.java` | Add four `bayes()` methods |
| New: `ProbabilityBayes.java` | `@InfixOperator("bayes")` class |
| Operator registration site | Register `ProbabilityBayes` as built-in |
| New: `ProbabilityBayesTest.java` | Unit tests |
| `ImperfectReasoningTest.java` | TCK tests for `bayes` in dual mode |

## References

- [Issue #656](https://github.com/mvel/mvel/issues/656) — conditional Bayesian updating
- [Issue #611](https://github.com/mvel/mvel/issues/611) — imperfect reasoning operators (parent)
- `docs/specs/issue-611-imperfect-reasoning/2026-12-13-imperfect-reasoning-operators-design.md` — #611 spec, Layer 2 section lists `bayes()` as follow-up
- `docs/specs/issue-660-imperfect-algebra-types/2026-12-14-imperfect-algebra-types-design.md` — type catalogue and conversion graph
- `Probability.java` — existing type being extended
- `LogOdds.java` — log-space equivalent (`combine()`)
- `ProbabilityBayes.java` pattern: `CertaintyFactorCombine.java`, `ImperfectDiscount.java`
- Neocortex `BayesInstance` — BJT engine (separate tool, same math)
