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
