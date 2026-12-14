# Imperfect Reasoning Algebra Types — Full Coverage

**Issues:** mvel/mvel#611, mvel/mvel#660
**Epic:** mvel/mvel#648 (fuzzy and imperfect reasoning)
**Depends on:** #610 (fuzzy membership values foundation)
**Branch:** issue-660-imperfect-algebra-types
**Date:** 2026-12-14
**Decisions:** `decisions.md` (D1–D12)

## Overview

MVEL3's convention-based operator overloading (#611) makes algebra types cheap to add:
each is a record with static methods that the convention resolver discovers by signature.
This spec covers the full operator overloading infrastructure plus all imperfect reasoning
value types shipped in Layer 1.

**Layer 1 scope:** Value types that hold imperfect reasoning results and combine them
algebraically. These are data carriers, not inference engines. External libraries
produce values via inference; these types hold and combine them in MVEL expressions.

## Part 1: Convention-Based Operator Overloading (#611)

This section is a summary of the existing #611 spec. The full details (resolution
algorithm, OverloadRewriter refactoring, BigDecimal retention, type migration changes,
interpreted mode) are in `docs/specs/issue-611-imperfect-reasoning/2026-12-13-imperfect-reasoning-operators-design.md`.

### Convention Table

| Operator | Candidate Methods (tried in order) | Style |
|----------|-------------------------------------|-------|
| `+`      | `add(T)`, `shift(T)`               | instance |
| `-`      | `subtract(T)`, `unshift(T)`, `distance(T)` | instance |
| `*`      | `multiply(T, T)`, `multiplyBy(T)`, `multiply(T)` | static or instance |
| `/`      | `divideBy(T)`, `divide(T)`         | instance |
| `&&`     | `and(T, T)`                        | static |
| `\|\|`   | `or(T, T)`                         | static |
| `!`      | `not(T)`                           | static |
| `==`, `!=`, `<`, `>`, `<=`, `>=` | `compareTo(T)` | instance |

Numeric comparison fallback: if no `compareTo` match and right operand is numeric,
generates `left.toCrisp() [op] right` (D9 marginalization contract).

### Named Infix Operators

Domain-specific operations that don't map to Java operators use `@InfixOperator`:

```mvel
cf1 combine cf2    // CertaintyFactor MYCIN aggregation
lo1 combine lo2    // LogOdds Bayesian combination
b1 combine b2      // Belief Dempster's rule
so1 fuse so2       // SubjectiveOpinion cumulative fusion
b1 discount 0.8    // Belief source reliability weighting
so1 discount 0.8   // SubjectiveOpinion source reliability weighting
```

The operator registry dispatches by name + operand type (SETTLED: `combine` is shared
across frameworks — see §Registry redesign for type-polymorphic operators).

## Part 2: Type Catalogue (#660)

### Existing types (from #610, #611)

| Type | Components | Convention ops | Named ops |
|------|-----------|---------------|-----------|
| `FuzzyValue(degree, setName, source)` | scalar | `&&`=min, `\|\|`=max, `!`=1-x | — |
| `Probability(value)` | scalar [0,1] | `&&`=product, `\|\|`=union, `!`=complement, `*`=product | — |
| `CertaintyFactor(cf)` | scalar [-1,1] | `&&`=min, `\|\|`=max, `!`=negate | `combine` |

### New types

#### LogOdds (D2)

```java
public record LogOdds(double logOdds) implements Comparable<LogOdds> {

    public LogOdds {
        if (Double.isNaN(logOdds)) {
            throw new IllegalArgumentException("LogOdds must be finite, got NaN");
        }
    }

    public static LogOdds logodds(String v) {
        return new LogOdds(Double.parseDouble(v));
    }

    public static LogOdds logodds(double v) {
        return new LogOdds(v);
    }

    public static LogOdds not(LogOdds v) {
        return new LogOdds(-v.logOdds);
    }

    public static LogOdds combine(LogOdds a, LogOdds b) {
        return new LogOdds(a.logOdds + b.logOdds);
    }

    public double toCrisp() {
        return 1.0 / (1.0 + Math.exp(-logOdds));
    }

    // --- Bijective conversions (D6, D7) ---

    public Probability toProbability() {
        return new Probability(toCrisp());
    }

    public String toProseString() {
        return "log-odds(" + logOdds + ")";
    }

    public String toJsonString() {
        return "{\"logOdds\": " + logOdds + "}";
    }

    @Override
    public int compareTo(LogOdds other) {
        return Double.compare(this.logOdds, other.logOdds);
    }
}
```

No `and`/`or` — evidence combination is `combine`, not conjunction (D2).
`toCrisp()` returns probability equivalent via logistic function.

**Convention error behaviour:** `lo1 && lo2` must produce a compile-time diagnostic.
The current `OverloadRewriter.conventionResolve()` only generates errors when a type
has at least one binary convention method in CONVENTION_TABLE. LogOdds has none, so
the error path is not reached and `&&` silently falls through to Java reference-type
boolean AND. Fix required in `OverloadRewriter`: when a type declares `toCrisp()` but
has no matching binary convention method, throw a diagnostic rather than returning null.
This sentinel check covers LogOdds, Belief, and SubjectiveOpinion. (D2 revised.)

**Infix operator:**

```java
@InfixOperator(value = "combine", imperfect = true)
public class LogOddsCombine {
    public static LogOdds evaluate(@Left LogOdds a, @Right LogOdds b) {
        return LogOdds.combine(a, b);
    }
}
```

#### PossibilityMeasure (D1)

```java
public record PossibilityMeasure(double possibility, double necessity)
        implements Comparable<PossibilityMeasure> {

    public PossibilityMeasure {
        if (!(possibility >= 0.0 && possibility <= 1.0)) {
            throw new IllegalArgumentException(
                "Possibility must be in [0.0, 1.0], got: " + possibility);
        }
        if (!(necessity >= 0.0 && necessity <= 1.0)) {
            throw new IllegalArgumentException(
                "Necessity must be in [0.0, 1.0], got: " + necessity);
        }
        if (necessity > possibility) {
            throw new IllegalArgumentException(
                "Necessity (" + necessity + ") must be ≤ possibility (" + possibility + ")");
        }
    }

    public static PossibilityMeasure of(double possibility, double necessity) {
        return new PossibilityMeasure(possibility, necessity);
    }

    public static PossibilityMeasure and(PossibilityMeasure a, PossibilityMeasure b) {
        return new PossibilityMeasure(
            Math.min(a.possibility, b.possibility),
            Math.min(a.necessity, b.necessity));
    }

    public static PossibilityMeasure or(PossibilityMeasure a, PossibilityMeasure b) {
        return new PossibilityMeasure(
            Math.max(a.possibility, b.possibility),
            Math.max(a.necessity, b.necessity));
    }

    public static PossibilityMeasure not(PossibilityMeasure v) {
        return new PossibilityMeasure(1.0 - v.necessity, 1.0 - v.possibility);
    }

    public double toCrisp() {
        return possibility;
    }

    public double hesitancy() {
        return possibility - necessity;
    }

    // --- Interpretive conversion (D6, D7) ---

    public static PossibilityMeasure fromFuzzy(FuzzyValue fv) {
        return new PossibilityMeasure(fv.degree(), 0.0);
    }

    public String toProseString() {
        return "possibility(" + possibility + ", necessity=" + necessity + ")";
    }

    public String toJsonString() {
        return "{\"possibility\": " + possibility + ", \"necessity\": " + necessity + "}";
    }

    // compareTo == 0 means equal possibility (Π), NOT equal necessity or hesitancy.
    @Override
    public int compareTo(PossibilityMeasure other) {
        return Double.compare(this.possibility, other.possibility);
    }
}
```

`not` swaps and complements — genuinely different from FuzzyValue. Invariant: `necessity ≤ possibility`.

#### PossibilityDistribution\<T\> (D1)

Provider type, not a value type. Does not participate in operator overloading.

```java
public class PossibilityDistribution<T> {
    private final Map<T, Double> possibilities;

    public PossibilityDistribution(Map<T, Double> possibilities) {
        for (Map.Entry<T, Double> e : possibilities.entrySet()) {
            double v = e.getValue();
            if (!(v >= 0.0 && v <= 1.0)) {
                throw new IllegalArgumentException(
                    "Possibility value must be in [0.0, 1.0], got " + v + " for " + e.getKey());
            }
        }
        double max = possibilities.values().stream()
                .mapToDouble(Double::doubleValue).max().orElse(0.0);
        if (Math.abs(max - 1.0) > 1e-10) {
            throw new IllegalArgumentException(
                "Distribution must be normalized (max=1.0), got max=" + max);
        }
        this.possibilities = Map.copyOf(possibilities);
    }

    public static <T> PossibilityDistribution<T> of(Map<T, Double> possibilities) {
        return new PossibilityDistribution<>(possibilities);
    }

    public PossibilityMeasure measure(T proposition) {
        double pi = possibilities.getOrDefault(proposition, 0.0);
        double maxOther = possibilities.entrySet().stream()
                .filter(e -> !e.getKey().equals(proposition))
                .mapToDouble(Map.Entry::getValue)
                .max().orElse(0.0);
        double n = 1.0 - maxOther;
        return new PossibilityMeasure(pi, n);
    }

    public double possibility(T proposition) {
        return possibilities.getOrDefault(proposition, 0.0);
    }

    public Set<T> universe() {
        return possibilities.keySet();
    }

    public String toJsonString() {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<T, Double> e : possibilities.entrySet()) {
            if (!first) sb.append(", ");
            sb.append("\"").append(e.getKey()).append("\": ").append(e.getValue());
            first = false;
        }
        sb.append("}");
        return sb.toString();
    }
}
```

#### Belief (D5)

Jøsang's binary opinion without base rate. `b + d + u = 1`.

```java
public record Belief(double belief, double disbelief, double uncertainty)
        implements Comparable<Belief> {

    public Belief {
        if (!(belief >= 0.0 && belief <= 1.0)) {
            throw new IllegalArgumentException("Belief must be in [0.0, 1.0], got: " + belief);
        }
        if (!(disbelief >= 0.0 && disbelief <= 1.0)) {
            throw new IllegalArgumentException("Disbelief must be in [0.0, 1.0], got: " + disbelief);
        }
        if (!(uncertainty >= 0.0 && uncertainty <= 1.0)) {
            throw new IllegalArgumentException("Uncertainty must be in [0.0, 1.0], got: " + uncertainty);
        }
        if (Math.abs(belief + disbelief + uncertainty - 1.0) > 1e-10) {
            throw new IllegalArgumentException(
                "Belief triple must sum to 1.0, got: " + (belief + disbelief + uncertainty));
        }
    }

    public static Belief of(double belief, double disbelief, double uncertainty) {
        return new Belief(belief, disbelief, uncertainty);
    }

    public static Belief vacuous() {
        return new Belief(0.0, 0.0, 1.0);
    }

    public static Belief combine(Belief a, Belief b) {
        double k = a.belief * b.disbelief + a.disbelief * b.belief;
        if (Math.abs(1.0 - k) < 1e-10) {
            throw new IllegalArgumentException("Total conflict — Dempster's rule undefined");
        }
        double norm = 1.0 / (1.0 - k);
        return new Belief(
            (a.belief * b.belief + a.belief * b.uncertainty + a.uncertainty * b.belief) * norm,
            (a.disbelief * b.disbelief + a.disbelief * b.uncertainty + a.uncertainty * b.disbelief) * norm,
            (a.uncertainty * b.uncertainty) * norm);
    }

    public static Belief discount(Belief b, double reliability) {
        if (!(reliability >= 0.0 && reliability <= 1.0)) {
            throw new IllegalArgumentException("Reliability must be in [0.0, 1.0], got: " + reliability);
        }
        return new Belief(
            reliability * b.belief,
            reliability * b.disbelief,
            1.0 - reliability * (b.belief + b.disbelief));
    }

    public double toCrisp() {
        return belief;
    }

    // --- Conversions (D6, D7) ---

    public SubjectiveOpinion withBaseRate(double baseRate) {
        return new SubjectiveOpinion(this, baseRate);
    }

    public static Belief dogmatic(Probability p) {
        return new Belief(p.value(), 1.0 - p.value(), 0.0);
    }

    public String toProseString() {
        return "belief(b=" + belief + ", d=" + disbelief + ", u=" + uncertainty + ")";
    }

    public String toJsonString() {
        return "{\"belief\": " + belief + ", \"disbelief\": " + disbelief + ", \"uncertainty\": " + uncertainty + "}";
    }

    // compareTo == 0 means equal belief mass; disbelief and uncertainty may still differ.
    @Override
    public int compareTo(Belief other) {
        return Double.compare(this.belief, other.belief);
    }
}
```

No `and`/`or`/`not` — Dempster's rule is evidence aggregation (`combine`), not conjunction.

**Infix operators:**

```java
@InfixOperator(value = "combine", imperfect = true)
public class BeliefCombine {
    public static Belief evaluate(@Left Belief a, @Right Belief b) {
        return Belief.combine(a, b);
    }
}

@InfixOperator(value = "discount", imperfect = true)
public class BeliefDiscount {
    public static Belief evaluate(@Left Belief b, @Right double reliability) {
        return Belief.discount(b, reliability);
    }
}
```

#### SubjectiveOpinion (D5)

Wraps Belief with an explicit base rate.

```java
public record SubjectiveOpinion(Belief belief, double baseRate)
        implements Comparable<SubjectiveOpinion> {

    public SubjectiveOpinion {
        if (!(baseRate >= 0.0 && baseRate <= 1.0)) {
            throw new IllegalArgumentException("Base rate must be in [0.0, 1.0], got: " + baseRate);
        }
    }

    public static SubjectiveOpinion of(double b, double d, double u, double baseRate) {
        return new SubjectiveOpinion(Belief.of(b, d, u), baseRate);
    }

    public static SubjectiveOpinion combine(SubjectiveOpinion a, SubjectiveOpinion b) {
        Belief combined = Belief.combine(a.belief, b.belief);
        double aU = a.belief.uncertainty();
        double bU = b.belief.uncertainty();
        // weighted base rate (Jøsang CBF §12): commutative, reduces to a.baseRate when both dogmatic
        double combinedBaseRate = (aU + bU < 1e-10)
            ? a.baseRate
            : (a.baseRate * bU + b.baseRate * aU) / (aU + bU);
        return new SubjectiveOpinion(combined, combinedBaseRate);
    }

    public static SubjectiveOpinion average(SubjectiveOpinion a, SubjectiveOpinion b) {
        return new SubjectiveOpinion(
            Belief.of(
                (a.belief.belief() + b.belief.belief()) / 2.0,
                (a.belief.disbelief() + b.belief.disbelief()) / 2.0,
                (a.belief.uncertainty() + b.belief.uncertainty()) / 2.0),
            (a.baseRate + b.baseRate) / 2.0);
    }

    public static SubjectiveOpinion discount(SubjectiveOpinion so, double reliability) {
        Belief discounted = Belief.discount(so.belief, reliability);
        return new SubjectiveOpinion(discounted, so.baseRate);
    }

    // deduction(x, yGivenX): deferred to Layer 2 — requires two conditional opinions
    // (ω_{Y|X} and ω_{Y|¬X}); single-conditional simplification gives uY=0 for vacuous X (D10).

    public double toCrisp() {
        return belief.belief() + baseRate * belief.uncertainty();
    }

    public String toProseString() {
        return "opinion(b=" + belief.belief() + ", d=" + belief.disbelief()
            + ", u=" + belief.uncertainty() + ", a=" + baseRate + ")";
    }

    public String toJsonString() {
        return "{\"belief\": " + belief.belief() + ", \"disbelief\": " + belief.disbelief()
            + ", \"uncertainty\": " + belief.uncertainty() + ", \"baseRate\": " + baseRate + "}";
    }

    // compareTo == 0 means equal expected probability toCrisp(); opinion components may differ.
    @Override
    public int compareTo(SubjectiveOpinion other) {
        return Double.compare(this.toCrisp(), other.toCrisp());
    }
}
```

**Infix operators:**

```java
@InfixOperator(value = "fuse", imperfect = true)
public class SubjectiveOpinionFuse {
    public static SubjectiveOpinion evaluate(@Left SubjectiveOpinion a,
                                              @Right SubjectiveOpinion b) {
        return SubjectiveOpinion.combine(a, b);
    }
}

@InfixOperator(value = "discount", imperfect = true)
public class SubjectiveOpinionDiscount {
    public static SubjectiveOpinion evaluate(@Left SubjectiveOpinion so,
                                              @Right double reliability) {
        return SubjectiveOpinion.discount(so, reliability);
    }
}
```

#### IntervalProbability (D8)

```java
public record IntervalProbability(double lower, double upper)
        implements Comparable<IntervalProbability> {

    public IntervalProbability {
        if (!(lower >= 0.0 && lower <= 1.0)) {
            throw new IllegalArgumentException("Lower must be in [0.0, 1.0], got: " + lower);
        }
        if (!(upper >= 0.0 && upper <= 1.0)) {
            throw new IllegalArgumentException("Upper must be in [0.0, 1.0], got: " + upper);
        }
        if (lower > upper) {
            throw new IllegalArgumentException(
                "Lower (" + lower + ") must be ≤ upper (" + upper + ")");
        }
    }

    public static IntervalProbability of(double lower, double upper) {
        return new IntervalProbability(lower, upper);
    }

    public static IntervalProbability and(IntervalProbability a, IntervalProbability b) {
        return new IntervalProbability(a.lower * b.lower, a.upper * b.upper);
    }

    public static IntervalProbability or(IntervalProbability a, IntervalProbability b) {
        // independence: f(A,B)=A+B-AB is monotone non-decreasing; min at lower corners, max at upper corners
        return new IntervalProbability(
            Math.max(0.0, Math.min(1.0, a.lower + b.lower - a.lower * b.lower)),
            Math.max(0.0, Math.min(1.0, a.upper + b.upper - a.upper * b.upper)));
    }

    public static IntervalProbability not(IntervalProbability v) {
        return new IntervalProbability(1.0 - v.upper, 1.0 - v.lower);
    }

    public double toCrisp() {
        return (lower + upper) / 2.0;
    }

    public double width() {
        return upper - lower;
    }

    // --- Conversions (D6, D7) ---

    public static IntervalProbability beliefInterval(Belief b) {
        return new IntervalProbability(b.belief(), b.belief() + b.uncertainty());
    }

    public String toProseString() {
        return "P[" + lower + ", " + upper + "]";
    }

    public String toJsonString() {
        return "{\"lower\": " + lower + ", \"upper\": " + upper + "}";
    }

    // compareTo == 0 means equal midpoint; interval width and bounds may differ.
    @Override
    public int compareTo(IntervalProbability other) {
        return Double.compare(this.toCrisp(), other.toCrisp());
    }
}
```

`and`/`or` assume stochastic independence (matching `Probability`). (D11)

#### IntuitionisticFuzzy (D3)

```java
public record IntuitionisticFuzzy(double membership, double nonMembership)
        implements Comparable<IntuitionisticFuzzy> {

    public IntuitionisticFuzzy {
        if (!(membership >= 0.0 && membership <= 1.0)) {
            throw new IllegalArgumentException(
                "Membership must be in [0.0, 1.0], got: " + membership);
        }
        if (!(nonMembership >= 0.0 && nonMembership <= 1.0)) {
            throw new IllegalArgumentException(
                "Non-membership must be in [0.0, 1.0], got: " + nonMembership);
        }
        if (membership + nonMembership > 1.0 + 1e-10) {
            throw new IllegalArgumentException(
                "μ + ν must be ≤ 1.0, got: " + (membership + nonMembership));
        }
    }

    public static IntuitionisticFuzzy of(double membership, double nonMembership) {
        return new IntuitionisticFuzzy(membership, nonMembership);
    }

    public static IntuitionisticFuzzy and(IntuitionisticFuzzy a, IntuitionisticFuzzy b) {
        return new IntuitionisticFuzzy(
            Math.min(a.membership, b.membership),
            Math.max(a.nonMembership, b.nonMembership));
    }

    public static IntuitionisticFuzzy or(IntuitionisticFuzzy a, IntuitionisticFuzzy b) {
        return new IntuitionisticFuzzy(
            Math.max(a.membership, b.membership),
            Math.min(a.nonMembership, b.nonMembership));
    }

    public static IntuitionisticFuzzy not(IntuitionisticFuzzy v) {
        return new IntuitionisticFuzzy(v.nonMembership, v.membership);
    }

    public double toCrisp() {
        return membership;
    }

    public double hesitancy() {
        return 1.0 - membership - nonMembership;
    }

    // --- Conversions (D6, D7) ---

    public static IntuitionisticFuzzy fromFuzzy(FuzzyValue fv) {
        return new IntuitionisticFuzzy(fv.degree(), 0.0);
    }

    public String toProseString() {
        return "ifz(μ=" + membership + ", ν=" + nonMembership + ", π=" + hesitancy() + ")";
    }

    public String toJsonString() {
        return "{\"membership\": " + membership + ", \"nonMembership\": " + nonMembership + "}";
    }

    @Override
    public int compareTo(IntuitionisticFuzzy other) {
        return Double.compare(this.membership, other.membership);
    }
}
```

`not` swaps components. Hesitancy = 1 - μ - ν measures indeterminacy.

## Modifications to Existing Types

### Probability (from #611)

Add conversion methods for the graph:

```java
public LogOdds toLogOdds() {
    return new LogOdds(Math.log(value / (1.0 - value)));
}

public static Probability pignistic(Belief b) {
    return new Probability(b.belief() + 0.5 * b.uncertainty());
}

public static Probability midpoint(IntervalProbability ip) {
    return new Probability((ip.lower() + ip.upper()) / 2.0);
}

public static Probability fromOpinion(SubjectiveOpinion so) {
    return new Probability(so.toCrisp());
}
```

### FuzzyValue (from #610)

`toCrisp()` already exists (returns `degree`). Add:

```java
public static FuzzyValue fromIntuitionistic(IntuitionisticFuzzy ifz) {
    return new FuzzyValue(ifz.membership(), null);
}
```

## Conversion Graph (D7)

| From | To | Category | Method | Formula |
|------|----|----------|--------|---------|
| Probability | LogOdds | bijective | `p.toLogOdds()` | `ln(p/(1-p))` |
| LogOdds | Probability | bijective | `lo.toProbability()` | `1/(1+exp(-lo))` |
| Probability | Belief | interpretive | `Belief.dogmatic(p)` | `(p, 1-p, 0)` |
| Belief | Probability | interpretive | `Probability.pignistic(b)` | `b + 0.5·u` |
| Belief | SubjectiveOpinion | lossless | `b.withBaseRate(a)` | add base rate |
| SubjectiveOpinion | Probability | projective | `Probability.fromOpinion(so)` | `b + a·u` |
| FuzzyValue | PossibilityMeasure | interpretive | `PossibilityMeasure.fromFuzzy(fv)` | `(μ, 0)` |
| IntuitionisticFuzzy | FuzzyValue | projective | `FuzzyValue.fromIntuitionistic(ifz)` | drop ν |
| FuzzyValue | IntuitionisticFuzzy | interpretive | `IntuitionisticFuzzy.fromFuzzy(fv)` | `(μ, 0)` |
| Belief | IntervalProbability | interpretive | `IntervalProbability.beliefInterval(b)` | `[b, b+u]` |
| IntervalProbability | Probability | projective | `Probability.midpoint(ip)` | `(l+u)/2` |

**Absent by design:** LogOdds↔Belief, PossibilityMeasure↔Probability, IntuitionisticFuzzy↔PossibilityMeasure.

## Marginalization Contract (D9)

Every imperfect type provides `toCrisp()` returning `double`. Duck-typed — no interface.

| Type | `toCrisp()` | In range |
|------|------------|----------|
| FuzzyValue | `degree` | [0,1] |
| Probability | `value` | [0,1] |
| CertaintyFactor | `cf` | [-1,1] |
| LogOdds | `σ(logOdds)` = probability | [0,1] |
| PossibilityMeasure | `possibility` (Π) | [0,1] |
| Belief | `belief` (b) | [0,1] |
| SubjectiveOpinion | `b + a·u` (expected probability) | [0,1] |
| IntervalProbability | `(lower+upper)/2` (midpoint) | [0,1] |
| IntuitionisticFuzzy | `membership` (μ) | [0,1] |

Enables numeric comparison fallback: `imperfectValue > 0.6` → `imperfectValue.toCrisp() > 0.6`.

## Package Structure

All in `org.mvel3.imperfect`:

```
org.mvel3.imperfect/
├── (existing from #610)
│   ├── FuzzyValue.java               (modified: add fromIntuitionistic())
│   ├── FuzzyOps.java
│   ├── FuzzySetProvider.java
│   ├── MembershipFunction.java
│   ├── AbstractMembershipFunction.java
│   ├── TriangularMembership.java
│   ├── TrapezoidalMembership.java
│   ├── GaussianMembership.java
│   └── SigmoidMembership.java
│
├── (new from #611)
│   ├── Probability.java              (new: record + convention ops)
│   ├── CertaintyFactor.java          (new: record + convention + combine)
│   └── CertaintyFactorCombine.java   (new: @InfixOperator)
│
└── (new from #660)
    ├── LogOdds.java
    ├── LogOddsCombine.java            (@InfixOperator("combine"))
    ├── PossibilityMeasure.java
    ├── PossibilityDistribution.java
    ├── Belief.java
    ├── BeliefCombine.java             (@InfixOperator("combine"))
    ├── BeliefDiscount.java            (@InfixOperator("discount"))
    ├── SubjectiveOpinion.java
    ├── SubjectiveOpinionFuse.java     (@InfixOperator("fuse"))
    ├── SubjectiveOpinionDiscount.java (@InfixOperator("discount"))
    ├── IntervalProbability.java
    └── IntuitionisticFuzzy.java
```

## Registration

All infix operators are pre-registered as built-in. `MVELBuilder`/`MVELCompiler` includes
the operator classes in the default operator list alongside existing built-in operators.

### Registry redesign for type-polymorphic operators

Multiple types share the same operator name (e.g., `combine` is used by `LogOddsCombine`,
`BeliefCombine`, and the existing `CertaintyFactorCombine`). The current `OperatorRegistry`
stores imperfect operators in `Map<String, OperatorDescriptor>` and throws on duplicate
registration (lines 72–77). This must be changed:

1. Change `Map<String, OperatorDescriptor> imperfectOperators` to
   `Map<String, List<OperatorDescriptor>> imperfectOperators`.
2. In `register()`: replace the duplicate-name check with a duplicate-left-type check —
   two descriptors for the same operator name are allowed as long as their `@Left` parameter
   types are distinct. Throw if the same (name, left-type) pair is registered twice.
3. Add `getImperfect(String name, ResolvedType leftType)` — selects the first descriptor
   whose `@Left` parameter type is assignable from the given left operand type. The existing
   `getImperfect(String name)` can delegate to this with `null` for compatibility.
4. The transpiler's infix-operator rewrite path calls `getImperfect(name, leftType)` and
   emits a type-mismatch diagnostic if no matching descriptor is found.

SETTLED: type-polymorphic dispatch for `combine` and `discount` by left operand type at transpile time (D12).

## Testing Strategy

TCK tests for each type. Themed scenarios per type category:

**Medical diagnostics theme** (LogOdds, Probability, Belief):
- Sequential test results as log-odds → combine → verify probability equivalent
- Disease prior as Probability → Belief.dogmatic → update with evidence via combine
- Source reliability discounting on diagnostic opinions

**Climate/environmental theme** (PossibilityMeasure, PossibilityDistribution, IntuitionisticFuzzy):
- Weather possibility distribution → measure specific events → verify necessity
- Multi-criteria environmental assessment with hesitancy
- PossibilityDistribution edge cases: proposition with π=0, proposition not in map,
  empty-map constructor rejection, negative-value constructor rejection

**Risk assessment theme** (IntervalProbability, SubjectiveOpinion):
- Bounded risk estimates → interval operations → verify containment
- Expert opinions with base rates → fusion → probability projection

**Per-type tests:**

1. **Construction validation** — valid inputs, edge cases (boundary values), invalid inputs
   (out of range, constraint violations), NaN rejection
2. **Operator algebra** — verify formulas against hand-computed expected values
3. **Operator identity laws** — `and(x, full) = x`, `or(x, empty) = x`, `not(not(x)) = x`,
   De Morgan's laws: `not(and(a,b)) == or(not(a),not(b))` and `not(or(a,b)) == and(not(a),not(b))`
   for all types with `and`/`or`/`not` (FuzzyValue, Probability, PossibilityMeasure,
   IntervalProbability, IntuitionisticFuzzy, CertaintyFactor)
4. **Comparison** — `Comparable` contract, consistency with `toCrisp()`
5. **Conversion graph** — each conversion from D7, verify round-trip where bijective,
   verify information loss where projective, verify assumption in name where interpretive
6. **Marginalization** — `toCrisp()` returns expected value, within documented range
7. **Convention integration** — `&&`, `||`, `!` dispatch correctly for types that support
   them; for types with only infix/unary operators (LogOdds, Belief, SubjectiveOpinion),
   the convention resolver must emit a diagnostic (requires sentinel check in
   `OverloadRewriter.conventionResolve` on `toCrisp()` presence — see §LogOdds above)
8. **Named operator integration** — `combine`, `fuse`, `discount` via infix syntax
9. **Cross-type safety** — `fuzzyA && probabilityB` is a compile error (type mismatch)

**PossibilityDistribution unit tests:**
- `measure(x)` where x has the max possibility: π=1.0, N=1.0−max(others)
- `measure(x)` where x is not in the map: π=0.0, N=1.0−max(all)=0.0 (when max=1.0)
- `measure(x)` where π(x) is not the max: N=1.0−max(others), verify N < π(x) is possible
- Constructor rejects values outside [0.0, 1.0]; constructor rejects unnormalized distributions
- `universe()` returns all keys; `possibility()` returns 0.0 for absent keys

**Serialization tests** — `toProseString()` and `toJsonString()` round-trip for all 7 new types.

## Decisions

| ID | Decision | Key point |
|----|----------|-----------|
| D1 | Possibility as dual-pair type | PossibilityDistribution (provider) + PossibilityMeasure (value), not single scalar |
| D2 | LogOdds uses combine, not and/or | Evidence combination ≠ conjunction; `&&`/`||` on LogOdds must generate a compile diagnostic (requires OverloadRewriter sentinel check on toCrisp()) |
| D3 | Add IntuitionisticFuzzy | Genuinely different algebra: not swaps components |
| D4 | Junction trees out of scope | Graph-level, not value-level |
| D5 | SubjectiveOpinion wraps Belief | Base rate annotates belief state; CBF + ABF operators |
| D6 | Conversion by method placement | Lossless (invertible/info-preserving) = instance on source; projective/interpretive (lossy) = named factory on target |
| D7 | Explicit conversion graph | 11 directed conversions; absent conversions documented |
| D8 | IntervalProbability included | and/or assume independence; width measures imprecision |
| D9 | Duck-typed marginalization | toCrisp() by convention, no Marginalizable interface |
| D10 | SubjectiveOpinion.deduction deferred to Layer 2 | Full Jøsang deduction requires two conditional opinions (ω_{Y\|X} and ω_{Y\|¬X}); single-conditional simplification gives uY=bX·uY\|X, which is 0 for vacuous X (bX=0) — semantically wrong. GitHub issue to be filed for Layer 2 scope. |
| D11 | IntervalProbability.or uses independence corners | Lower = al+bl−al·bl, upper = au+bu−au·bu (f=A+B−AB is monotone, so min at lower corners, max at upper corners). Prior formula used cross-corners (Fréchet-width behaviour), inconsistent with the stated independence assumption and with and and Probability.or. |
| D12 | SubjectiveOpinion.combine uses weighted base rate; registry redesigned for type-polymorphic dispatch | a_combined = (a.baseRate·u_B + b.baseRate·u_A) / (u_A + u_B); dogmatic case uses a.baseRate. Registry changed to Map<String, List<OperatorDescriptor>> with left-type dispatch. |

## References

- mvel/mvel#611 — imperfect reasoning operators spec (convention overloading, Probability, CertaintyFactor)
- mvel/mvel#660 — this issue
- mvel/mvel#610 — fuzzy membership values foundation
- mvel/mvel#648 — parent epic
- mvel/mvel#655 — BeliefMass (Layer 2, deferred)
- mvel/mvel#657 — EpistemicState (Layer 2, deferred)
- docs/specs/issue-611-imperfect-reasoning/2026-12-13-imperfect-reasoning-operators-design.md — full #611 spec
- docs/specs/issue-610-fuzzy-membership-values/2026-12-12-fuzzy-membership-values-design.md — fuzzy foundation spec
- Zadeh (1965) — fuzzy set theory
- Zadeh (1978) — possibility theory
- Dubois & Prade (1988) — possibility theory extensions
- Jøsang (2016) — Subjective Logic, Springer
- Wilson (1927) — confidence intervals
- Walley (1991) — imprecise probabilities
