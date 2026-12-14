## D1: Possibility as dual-pair type, not single scalar

**Choice:** PossibilityDistribution<T> + PossibilityMeasure(possibility, necessity) instead of Possibility(double value)
**Alternatives:**
- Single-scalar Possibility(double value) — identical algebra to FuzzyValue, can't compute necessity
- No Possibility type — defer to future issue
**Rationale:** A single-scalar Possibility has identical algebra to FuzzyValue and can't compute necessity — the defining feature of possibility theory. The dual pair (Π, N) has genuinely different algebra: not swaps and complements, the gap between components IS the uncertainty, and necessity ≤ possibility is a structural invariant.
**Trade-offs:** More complex than a single scalar — two types instead of one, distribution management
**Sources:** #610 FuzzyValue spec, possibility theory (Zadeh 1978, Dubois & Prade 1988)
**Exploration:** deep-analysis
**Status:** captured

## D2: LogOdds uses combine, not and/or

**Choice:** LogOdds gets `combine` as named infix operator and `not` as convention method. No `and`/`or` methods.
**Alternatives:**
- Map `and` = sum, `or` = sum-of-complements — matches issue description
- No LogOdds type — just use Probability
**Rationale:** Empirically verified — summing log-odds is Bayesian evidence combination, not conjunction. For P(A)=0.8, P(B)=0.7: sum gives σ(2.24)=0.90 but P(A∧B)=0.56. No clean conjunction/disjunction exists in log-odds space. Convention resolver already generates diagnostic errors for unsupported operators ("Type LogOdds does not support || — supported: combine, !").
**Trade-offs:** Users can't write `loA && loB` — must use `loA combine loB`. This is correct: the operation IS combination, not conjunction.
**Sources:** Bayesian updating math, medical test / spam filter worked examples
**Exploration:** deep-analysis
**Status:** captured

## D3: Add IntuitionisticFuzzy to type list

**Choice:** Add IntuitionisticFuzzy(membership, nonMembership) where μ+ν≤1, hesitancy=1-μ-ν
**Alternatives:**
- Skip — reduce scope
- Neutrosophic (T,I,F) — too similar to Belief's triple
- Rough sets — set-level, not value-level
**Rationale:** Genuinely different algebra: and=(min(μ),max(ν)), or=(max(μ),min(ν)), not=(ν,μ). Different from PossibilityMeasure (μ+ν≤1 vs necessity≤possibility). Real practical use in multi-criteria decision analysis (TOPSIS, VIKOR).
**Trade-offs:** One more type in the API surface
**Sources:** Survey of imperfect reasoning formalisms, practical adoption assessment
**Exploration:** deep-analysis
**Status:** captured

## D4: Bayesian junction trees are out of scope

**Choice:** Exclude graph-level inference structures from the algebra type system
**Alternatives:**
- Include a simplified junction tree value type
**Rationale:** Junction trees are graph-level structures orchestrating message-passing over conditional probability tables. They don't decompose into scalar/tuple records with static algebra methods. Fundamentally different abstraction level from value types.
**Trade-offs:** Users needing junction trees must use external libraries
**Sources:** First-principles analysis of junction tree structure
**Exploration:** deep-analysis
**Status:** captured

## D5: SubjectiveOpinion wraps Belief

**Choice:** SubjectiveOpinion contains a Belief field plus baseRate, delegating combination to Belief's Dempster's rule
**Alternatives:**
- Fully independent types — duplicate Dempster's rule, no structural relationship
**Rationale:** Base rate is an annotation on a belief state, not a fundamentally different structure. Wrapping makes conversion natural (`belief.withBaseRate(0.5)`, `opinion.belief()`), reduces code duplication, and makes the conceptual relationship explicit.
**Trade-offs:** Coupling between types — Belief changes affect SubjectiveOpinion
**Sources:** Jøsang's subjective logic framework
**Exploration:** quick
**Status:** captured

## D6: Conversion differentiation by method placement

**Choice:** Lossless conversions are instance methods on the source (`self.toX()`). Lossy conversions are named static factories on the target (`X.dogmatic(probability)`, `X.fromIntuitionistic(ifz)`).
**Alternatives:**
- Naming prefix convention (`reduce*()` for lossy) — adds noise, less discoverable
- Wrapper return type (`Lossy<T>`) — heavy, annoying for common operations
- No differentiation — just Javadoc
**Rationale:** Method placement makes it structurally impossible to confuse lossy with lossless — the API shape is different. Named factories encode the specific interpretation/loss in the name. Fits a type system whose purpose is making information semantics explicit. Three categories: bijective (`to*()`), interpretive (named factory: `Belief.dogmatic(p)`), projective (factory: `FuzzyValue.fromIntuitionistic(ifz)`).
**Trade-offs:** Less uniform API — not everything is `to*()`. But the non-uniformity IS the signal.
**Sources:** First-principles analysis of information-preserving conversions
**Exploration:** quick
**Status:** captured
