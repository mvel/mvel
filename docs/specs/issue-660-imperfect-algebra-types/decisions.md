## D1: Possibility as dual-pair type, not single scalar

**Choice:** PossibilityDistribution<T> (provider type) + PossibilityMeasure(possibility, necessity) (value type) instead of Possibility(double value)
**Alternatives:**
- Single-scalar Possibility(double value) — identical algebra to FuzzyValue, can't compute necessity
- No Possibility type — defer to future issue

**Rationale:** A single-scalar Possibility has identical algebra to FuzzyValue and can't compute necessity — the defining feature of possibility theory. The dual pair (Π, N) has genuinely different algebra: not swaps and complements, the gap between components IS the uncertainty, and necessity ≤ possibility is a structural invariant.

**Type relationship:** PossibilityDistribution<T> and PossibilityMeasure are at different abstraction levels by design:
- `PossibilityMeasure(double possibility, double necessity)` is the value type — a point pair for a specific event, analogous to FuzzyValue. It participates in the convention resolver with `and`/`or`/`not`.
- `PossibilityDistribution<T>` is a provider type — a function from discourse element to PossibilityMeasure, analogous to MembershipFunction producing FuzzyValue. It is NOT a value type and does NOT participate in the convention resolver directly. Interface: `PossibilityMeasure measure(T proposition)`.

**PossibilityMeasure operator formulas:**
- `and(pm1, pm2)` = `PossibilityMeasure(min(Π1,Π2), min(N1,N2))` — conjunction takes the most restrictive possibility; min(N) is a conservative lower bound on necessity
- `or(pm1, pm2)` = `PossibilityMeasure(max(Π1,Π2), max(N1,N2))` — disjunction takes the most permissive possibility
- `not(pm)` = `PossibilityMeasure(1-pm.necessity, 1-pm.possibility)` — swaps and complements: Π(¬A)=1-N(A), N(¬A)=1-Π(A)
- `toCrisp()` returns `possibility` (Π) — the more permissive component, in [0, 1]

**Trade-offs:** More complex than a single scalar — two types instead of one, distribution management. PossibilityDistribution<T> is infrastructure, not a value algebra type.
**Sources:** #610 FuzzyValue spec, possibility theory (Zadeh 1978, Dubois & Prade 1988)
**Exploration:** deep-analysis
**Status:** revised

## D2: LogOdds uses combine, not and/or

**Choice:** LogOdds gets `combine` as named infix operator and `not` as convention method. No `and`/`or` methods.
**Alternatives:**
- Map `and` = sum, `or` = sum-of-complements — matches issue description
- No LogOdds type — just use Probability

**Rationale:** Empirically verified — summing log-odds is Bayesian evidence combination, not conjunction. For P(A)=0.8, P(B)=0.7: sum gives σ(2.24)=0.90 but P(A∧B)=0.56. No clean conjunction/disjunction exists in log-odds space. Convention resolver already generates diagnostic errors for unsupported operators ("Type LogOdds does not support || — supported: combine, !").

**Record shape:** `record LogOdds(double logOdds)` where logOdds = ln(p/(1-p)). The field is named `logOdds` to make the domain explicit.

**Operator semantics:**
- `combine(lo1, lo2)` = `LogOdds(lo1.logOdds + lo2.logOdds)` — Bayesian evidence combination; addition in log-odds space equals multiplying likelihood ratios
- `not(lo)` = `LogOdds(-lo.logOdds)` — negation; corresponds to P(¬A) = 1-P(A). If lo = ln(p/(1-p)), then -lo = ln((1-p)/p).
- `toCrisp()` = `1.0 / (1.0 + Math.exp(-logOdds))` — returns probability equivalent via logistic function, mapping to [0, 1]. This maintains the platform invariant that all `toCrisp()` values are in a bounded, intuitive range suitable for threshold comparison. `lo > 0.6` compares against probability 0.6, not log-odds 0.6.

**Trade-offs:** Users can't write `loA && loB` — must use `loA combine loB`. This is correct: the operation IS combination, not conjunction.
**Sources:** Bayesian updating math, medical test / spam filter worked examples
**Exploration:** deep-analysis
**Status:** revised

## D3: Add IntuitionisticFuzzy to type list

**Choice:** Add IntuitionisticFuzzy(membership, nonMembership) where μ+ν≤1, hesitancy=1-μ-ν
**Alternatives:**
- Skip — reduce scope
- Neutrosophic (T,I,F) — too similar to Belief's triple
- Rough sets — set-level, not value-level

**Rationale:** Genuinely different algebra: and=(min(μ),max(ν)), or=(max(μ),min(ν)), not=(ν,μ). Different from PossibilityMeasure (μ+ν≤1 vs necessity≤possibility). Real practical use in multi-criteria decision analysis (TOPSIS, VIKOR).

**toCrisp() formula:** Returns `membership` (μ), in [0, 1]. Consistent with FuzzyValue.toCrisp() = degree. Alternative formulas considered:
- `μ - ν` (net belief) — conflates membership and non-membership dimensions
- `(μ + 1 - ν) / 2` (balanced aggregation) — averaging obscures the distinction the type preserves
Returning μ makes `ifz > 0.6` compare membership degree against the threshold, matching user expectation from FuzzyValue.

**Trade-offs:** One more type in the API surface. toCrisp() discards ν and hesitancy — appropriate since numeric comparison is a lossy shortcut.
**Sources:** Survey of imperfect reasoning formalisms, practical adoption assessment
**Exploration:** deep-analysis
**Status:** revised

## D4: Bayesian junction trees are out of scope

**Choice:** Exclude graph-level inference structures from the algebra type system
**Alternatives:**
- Include a simplified junction tree value type

**Rationale:** Junction trees are graph-level structures orchestrating message-passing over conditional probability tables. They don't decompose into scalar/tuple records with static algebra methods. Fundamentally different abstraction level from value types.

**Relationship to Belief (D5):** The Belief type (Layer 1) is a point-level data carrier — it holds a belief state for a single proposition. It is NOT an inference primitive. Users who want to run Bayesian inference must use external libraries and surface the resulting Belief values into MVEL expressions. Junction trees produce Belief values as outputs; this issue covers the type that holds those outputs. The inference infrastructure itself is Layer 2.

**Trade-offs:** Users needing junction trees must use external libraries. Belief without inference infrastructure is a data carrier at Layer 1 — this is intentional.
**Sources:** First-principles analysis of junction tree structure
**Exploration:** deep-analysis
**Status:** revised

## D5: SubjectiveOpinion wraps Belief; Belief is Jøsang's binary triplet, not BeliefMass

**Choice:** `Belief(double belief, double disbelief, double uncertainty)` where b+d+u=1. `SubjectiveOpinion` contains a Belief field plus baseRate, adding averaging fusion and projection to probability.
**Alternatives:**
- Fully independent types — duplicate Dempster's rule, no structural relationship
- Use BeliefMass for belief states — wrong: BeliefMass is a full power-set DS mass function (Layer 2)

**What Belief is:** Belief(b, d, u) is Jøsang's binary opinion without base rate — the binary frame of discernment where every DS mass function reduces to a triple (b, d, u). This is NOT `BeliefMass(double[] masses, String[] hypotheses)`, the full Dempster-Shafer mass function over a power set, which is deferred to Layer 2 (#655). The name "Belief" in this spec refers to Jøsang's subjective logic framework, not the broader DS framework. The Layer 2 gate from #611 applies to `BeliefMass` (power-set functions); `Belief` as a binary triplet is a new type introduced here and does not bypass that gate.

**SubjectiveOpinion operators:** SubjectiveOpinion does NOT define `and`/`or`/`not` — Jøsang's operators are DEDUCTION, ABDUCTION, and DISCOUNTING, which do not map to conjunction algebra. Its operators are:
- `combine` infix operator — Cumulative Belief Fusion (CBF): equivalent to Dempster's rule in the binary frame; delegates to Belief's combination rule on the (b,d,u) component, then carries base rate through. For sequential evidence accumulation.
- `SubjectiveOpinion.average(o1, o2)` — Averaging Belief Fusion (ABF): for parallel independent sources where neither is authoritative. CBF is order-dependent; ABF is commutative.
- `discount(double reliability)` — weight evidence by source reliability
- `deduction(SubjectiveOpinion conditional)` — subjective logic deduction operator

**Belief operators:** Belief itself exposes only `combine` (Dempster's rule). No `and`/`or`/`not`.

**Marginalization (toCrisp):**
- `Belief.toCrisp()` = `belief` (b component), in [0, 1]. Returns the primary component — how much evidence directly supports the proposition. Consistent with FuzzyValue (degree), PossibilityMeasure (Π), IntuitionisticFuzzy (μ): each type's `toCrisp()` returns its primary component, not a derived measure. The alternative `b + 0.5 * u` (pignistic probability with vacuous prior) injects an arbitrary base rate assumption — the entire design point of separating Belief from SubjectiveOpinion is that Belief does NOT carry a base rate.
- `SubjectiveOpinion.toCrisp()` = `belief + baseRate * uncertainty` (expected probability), in [0, 1]. Uses the opinion's OWN base rate — no arbitrary assumption needed. Matches `opinion.toProbability()` from D7, maintaining the convention that `toCrisp()` = "the most natural probability-like summary." The base rate is part of the type, so this projection is lossless in the probability dimension.

**Rationale:** Base rate is an annotation on a belief state, not a fundamentally different structure. Wrapping makes conversion natural (`belief.withBaseRate(0.5)`, `opinion.belief()`), reduces code duplication, and makes the conceptual relationship explicit. CBF (Dempster's rule) is for sequential evidence; ABF is for parallel aggregation — both are needed for trust systems.

**Layer 1 boundary:** Belief is a data carrier at Layer 1. External libraries produce belief values via inference; this type holds and combines them in MVEL expressions.

**Trade-offs:** Coupling between types — Belief changes affect SubjectiveOpinion. SubjectiveOpinion has no `&&`/`||` support — MVEL rules must use `combine` infix or method calls.
**Sources:** Jøsang's subjective logic framework; Jøsang (2016) "Subjective Logic," Springer
**Exploration:** quick (D5 decision); deep-analysis (operator definitions added in review)
**Status:** revised

## D6: Conversion differentiation by method placement

**Choice:** Lossless conversions are instance methods on the source (`self.toX()`). Lossy conversions are named static factories on the target (`X.dogmatic(probability)`, `X.fromIntuitionistic(ifz)`).
**Alternatives:**
- Naming prefix convention (`reduce*()` for lossy) — adds noise, less discoverable
- Wrapper return type (`Lossy<T>`) — heavy, annoying for common operations
- No differentiation — just Javadoc

**Rationale:** Method placement makes it structurally impossible to confuse lossy with lossless — the API shape is different. Named factories encode the specific interpretation/loss in the name. Three categories: bijective (`to*()`), interpretive (named factory: `Belief.dogmatic(p)`), projective (factory: `FuzzyValue.fromIntuitionistic(ifz)`).

**Primitive-target exception:** `toCrisp()` returning `double` is an intentional exception to the "lossy → named factory on target" rule. Java primitives cannot have static factory methods, so `toCrisp()` must be an instance method on the source. This exception is narrow: applies only when the target type is a Java primitive. See marginalization contract (D9).

**Trade-offs:** Less uniform API — not everything is `to*()`. But the non-uniformity IS the signal. The primitive-target exception is unavoidable given Java's type system.
**Sources:** First-principles analysis of information-preserving conversions
**Exploration:** quick
**Status:** revised

## D7: Explicit conversion graph

**Choice:** Define an explicit, closed conversion graph. Conversions not in the graph are absent by design.
**Alternatives:**
- Ad-hoc conversions added as needed — leads to inconsistency
- Full N×M conversion surface — 56 directed pairs for 8 types; most are semantically nonsensical

**Conversion graph:**

| From | To | Category | Method |
|------|----|----------|--------|
| Probability | LogOdds | bijective | `probability.toLogOdds()` → `LogOdds(ln(p/(1-p)))` |
| LogOdds | Probability | bijective | `logOdds.toProbability()` → `Probability(1/(1+exp(-lo)))` |
| Probability | Belief | interpretive | `Belief.dogmatic(p)` → `Belief(p, 1-p, 0)` — full certainty, no uncertainty |
| Belief | Probability | interpretive | `Probability.pignistic(belief)` → `Probability(b + 0.5*u)` — vacuous base rate |
| Belief | SubjectiveOpinion | lossless | `belief.withBaseRate(a)` → `SubjectiveOpinion(belief, a)` |
| SubjectiveOpinion | Probability | lossless | `opinion.toProbability()` → `Probability(b + a*u)` where a is base rate |
| FuzzyValue | PossibilityMeasure | interpretive | `PossibilityMeasure.fromFuzzy(fv)` → `PossibilityMeasure(μ, 0)` — vacuous necessity: fuzzy degree gives possibility but no information about necessity; gap (μ-0=μ) is maximum uncertainty |
| IntuitionisticFuzzy | FuzzyValue | projective | `FuzzyValue.fromIntuitionistic(ifz)` → `FuzzyValue(μ)` — drops ν and hesitancy |
| Belief | IntervalProbability | interpretive | `IntervalProbability.beliefInterval(belief)` → `IntervalProbability(b, b+u)` — plausibility interval |
| IntervalProbability | Probability | projective | `Probability.midpoint(ip)` → `Probability((lower+upper)/2)` |

**Absent conversions (by design):**
- `LogOdds → Belief`: no natural map; different frameworks
- `PossibilityMeasure → Probability`: π-probability transformation exists but is contested; deferred
- `IntuitionisticFuzzy → PossibilityMeasure`: no standard isomorphism
- `Probability → PossibilityMeasure`: reinterpretation requires semantic commitment; deferred

**Rationale:** A closed graph prevents proliferation of ad-hoc conversions. The named factory pattern (D6) enforces that each conversion has an explicit name encoding its semantics.
**Sources:** Issue #660 conversion graph; Dubois & Prade (1992); Jøsang (2016) ch.3
**Exploration:** quick
**Status:** captured

## D8: Include IntervalProbability

**Choice:** Include `IntervalProbability(double lower, double upper)` in this issue.
**Alternatives:**
- Defer to a follow-up issue

**Record shape:** `record IntervalProbability(double lower, double upper)` where 0 ≤ lower ≤ upper ≤ 1.

**Operators (assume independent events):**
- `and(ip1, ip2)` = `IntervalProbability(lower_a*lower_b, upper_a*upper_b)` — P(A∧B)=P(A)·P(B) independence assumption, applied to bounds
- `or(ip1, ip2)` = `IntervalProbability(lower_a+lower_b-upper_a*upper_b, upper_a+upper_b-lower_a*lower_b)` — P(A∨B)=P(A)+P(B)-P(A)·P(B) independence assumption, with min/max selection on bounds
- `not(ip)` = `IntervalProbability(1-upper, 1-lower)` — complement interval
- `toCrisp()` = `(lower + upper) / 2` — midpoint, in [0, 1]; width = upper-lower is the imprecision measure

The `and` and `or` operators assume stochastic independence, matching `Probability.and()` which uses the same P(A∧B)=P(A)·P(B) assumption (documented in the #611 spec). Valid only for independent events.

**Rationale:** When you can bound a probability but not pin it — Wilson confidence intervals produce these naturally. The DS plausibility interval [bel, bel+unc] is a special case.
**Sources:** Issue #660 original scope; Wilson (1927); Walley (1991)
**Exploration:** quick
**Status:** captured

## D9: Duck-typing for marginalization contract (no Marginalizable interface)

**Choice:** `toCrisp()` is a convention method discovered via duck-typing, not enforced by a `Marginalizable` interface.
**Alternatives:**
- Java interface `Marginalizable { double toCrisp(); }` implemented by all imperfect types

**Rationale:**
1. **Architectural consistency:** The entire convention resolver is duck-typed — `and`, `or`, `not`, `combine` are all discovered by name via JavaParser's static analysis. Adding a Java interface for `toCrisp()` while keeping conventions for operators creates a mixed contract model.
2. **Transpile-time enforcement:** OverloadRewriter.java discovers `toCrisp()` via method name match (line 298: `m.getName().equals("toCrisp") && !m.isStatic() && m.getNumberOfParams() == 0`). Users get a transpile-time error on `imperfectValue > 5.0` without `toCrisp()`.
3. **No retrofit:** Probability, FuzzyValue, and CertaintyFactor already implement `toCrisp()` without any interface.

**Trade-offs:** Polymorphic Java code using `Marginalizable` as a bound is impossible. This is intentional — imperfect types are designed for MVEL expressions, not for polymorphic Java APIs.
**Sources:** ArithmeticOps.java lines 119-130; OverloadRewriter.java line 298
**Exploration:** quick
**Status:** captured

## SETTLED: `combine` is the cross-framework name for evidence aggregation

The name `combine` is intentionally shared by CertaintyFactor (MYCIN), LogOdds (Bayesian), and Belief (Dempster). Same verb, different algebra — analogous to `+` for String and int. The InfixOperator SPI dispatches by type at transpile time. Framework-specific names (bayes, mycin, dempster) would encode the FRAMEWORK in the operator name rather than the OPERATION.
