# Exploration: Epistemic State — Framework Survey and Unification Analysis

**Issue:** mvel/mvel#657
**Purpose:** Map the overlapping disciplines that model "how well we know a property's value,"
identify where they agree and diverge, and determine whether EpistemicState needs one
representation or two.

## The Two Disciplines

### 1. Expert Systems — Behavioral Classification

Expert systems classify knowledge states to drive system behavior:

| State | Meaning | System action |
|-------|---------|---------------|
| known | Value is established | Use the value |
| unknown | Information absent but acquirable | **Generate a goal** to find it |
| unknowable | Information cannot be obtained in principle | Accept absence — no goal |
| ambiguous | Evidence is contradictory | Resolve the contradiction |

The classification is **operational** — it determines what the system DOES about
each property. An unknown property triggers goal-directed reasoning. An unknowable
property is accepted. This is the MYCIN / Drools heritage.

### 2. Mathematical — Uncertainty Representation

Subjective logic, Dempster-Shafer, and possibility theory model uncertainty as a
mathematical structure with algebraic combination rules:

**Jøsang's Multinomial Opinion:** An opinion ω over frame Θ = {θ₁, ..., θₖ} is:
- Belief masses: b(θᵢ) for each hypothesis, representing evidence FOR that hypothesis
- Uncertainty: u — unassigned belief (absence of evidence)
- Base rates: a(θᵢ) — prior probability distribution
- Constraint: Σ b(θᵢ) + u = 1

Combination: Cumulative Belief Fusion (CBF), commutative, associative, with vacuous
opinion (u=1) as identity element.

**Dempster-Shafer:** Mass functions over subsets of a frame. When restricted to
singletons, reduces to probability functions combined via normalized product.

**Belnap's FOUR:** Four-valued logic {True, False, Both, Neither} with two orderings
(truth lattice, information lattice). Handles contradiction (Both) and absence
(Neither) explicitly. Discrete labels, not continuous degrees.

## Mapping the Overlaps

| Concept | Expert Systems | Subjective Logic | Belnap | DS Theory |
|---------|---------------|-----------------|--------|-----------|
| Established value | known → use | belief mass b(x) | True/False | mass on singleton |
| No information | unknown → seek | uncertainty u | Neither | mass on Ω (frame) |
| Cannot obtain | unknowable → accept | *(not modeled)* | *(not modeled)* | *(not modeled)* |
| Contradictory evidence | ambiguous → resolve | *(conflict)* | Both | conflict mass k |

**Key observation:** The mathematical frameworks don't model "unknowable" — they treat
all uncertainty as potentially resolvable. The expert systems view adds a distinction
the mathematics doesn't make: the difference between "don't know yet" (seek it) and
"can't ever know" (accept it).

## The Unification Argument

EpistemicState(known, ambiguous, notKnown, unknowable) maps naturally to a Jøsang
**multinomial opinion** over the frame Θ = {ESTABLISHED, AMBIGUOUS, UNKNOWABLE}:

| EpistemicState component | Subjective Logic role | Mathematical meaning | Behavioral meaning |
|--------------------------|----------------------|---------------------|-------------------|
| `known` | b(ESTABLISHED) | Evidence that the value is established | Use the value |
| `ambiguous` | b(AMBIGUOUS) | Evidence that evidence is contradictory | Resolve contradiction |
| `unknowable` | b(UNKNOWABLE) | Evidence that the value cannot be obtained | Accept absence |
| `notKnown` | u (uncertainty) | Unassigned belief — absence of evidence | **Seek more evidence** |

**Why this works:** `notKnown` simultaneously IS:
- **Uncertainty** (mathematics): the reservoir that decreases as evidence accumulates
- **Goal-seeking signal** (expert systems): high notKnown = "we need more evidence"

These aren't conflicting views — they're the same phenomenon from two angles. When
uncertainty is high, the system should seek evidence. When evidence arrives, uncertainty
decreases. The CBF combination formula naturally handles this: each new source reduces
the uncertainty term.

Similarly, `unknowable` is simultaneously:
- **Belief mass** (mathematics): evidence that the value cannot be obtained
- **Stop-seeking signal** (expert systems): don't generate goals

Under CBF, `unknowable` CAN decrease if another source provides evidence that the
property IS knowable. This is correct behavior — the assessment is evidence-based,
not authoritative. If a domain needs hard unknowable constraints (privacy/regulatory),
those are enforced at the application level (rule guards), not in the type's algebra.

## Does the Unification Hold?

### Where it works

1. **Combination:** CBF gives commutative, associative evidence aggregation. Two
   sources assessing the same property's epistemic state produce a combined assessment
   where agreement reinforces and uncertainty decreases.

2. **Discount:** Source reliability weighting shifts toward vacuous (all notKnown).
   Unreliable sources contribute less to the combined assessment.

3. **Vacuous state:** (0, 0, 1.0, 0) — "entirely not known." Natural initial state.
   Identity element for CBF. Behavioral meaning: "seek everything."

4. **Marginalization:** toCrisp() = known. Consistent with Belief.toCrisp() = belief.

5. **Goal seeking:** notKnown > threshold triggers goal generation in Drools rules.
   This is a natural use of the uncertainty term.

### Where it has tension

1. **unknowable as belief mass vs structural constraint:** In the mathematical view,
   unknowable is evidence-based and can be revised. In some expert system domains,
   unknowable is a hard constraint (privacy regulation). The resolution: the type
   provides the algebra; the application enforces constraints. Same pattern as
   CertaintyFactor — the type allows combine to any value, but rules can guard
   against specific transitions.

2. **ambiguous as belief mass vs conflict measure:** In DS theory, conflict is a
   scalar k measuring how much evidence contradicts. In Belnap, "Both" is a discrete
   state. In the subjective logic mapping, ambiguous is a belief mass competing with
   known and unknowable. This means high ambiguous reduces known and unknowable via
   the sum-to-1 constraint — which is semantically correct (more contradiction means
   less certainty about any state).

3. **No `and`/`or`/`not`:** Confirmed correct. Epistemic classification combination
   is evidence aggregation (combine), not logical conjunction. The toCrisp() sentinel
   produces a compile diagnostic for `&&`/`||` on EpistemicState.

## The "2..N Candidates" Question

The user raised whether "unknowable" could mean "2..N possible answers, each with
probability." This is a SEPARATE concept from epistemic classification:

- **Epistemic classification** = HOW WELL we know (metadata about knowledge status)
- **Candidate distribution** = WHAT we know (the content of knowledge, when partial)

These are orthogonal. A property can be:
- known with 1 definitive value
- partially known with 2..N candidates (each with probability)
- not known with 0 candidates
- unknowable with 0 candidates (and no goal to find them)

The candidate distribution is modeled by existing types:
- `Probability` for single-hypothesis confidence
- `MassFunction<T>` for multi-hypothesis evidence distribution
- Or a simple `Map<T, Double>` as a separate shadow dimension

EpistemicState doesn't need to carry candidates. It classifies the knowledge STATUS;
the candidates live in a separate structure if needed.

## Conclusion: One Representation, Not Two

The subjective logic multinomial opinion over {ESTABLISHED, AMBIGUOUS, UNKNOWABLE}
with uncertainty = notKnown **unifies** the mathematical and expert systems views:

- It gives correct algebraic combination (CBF)
- It drives correct system behavior (goal seeking on high notKnown)
- It handles all four epistemic categories with their intended semantics
- The "2..N candidates" concept is orthogonal and doesn't need to be part of this type

The type is a 4-double record summing to 1.0, following the existing imperfect type
pattern. No separate representation is needed.
