## D1: Overall approach

**Choice:** Instance method + infix operator (Approach A)
**Alternatives:**
- Static methods only — simpler but chaining is ugly (nested calls)
- LogOdds-primary with Probability convenience — adds indirection for the common case
**Rationale:** Infix `bayes` operator makes chained evidence updates read left-to-right, matching how evidence arrives incrementally. Method overloads cover other evidence forms. LogOdds.combine() stays as the log-space equivalent.
**Trade-offs:** Adds an infix operator to the registry; slightly more surface area than static methods alone.
**Sources:** #611 spec (Layer 2 future work section), existing @InfixOperator pattern (combine, discount, fuse), LogOdds.combine() math equivalence
**Exploration:** quick
**Status:** captured

## D2: Method overloads / API surface

**Choice:** Four forms — LR infix, conditional probs, LogOdds cross-type, full formula
**Alternatives:**
- LR infix only — minimal surface but forces users to compute LR themselves
- LR + conditional only — covers 95% of cases, smaller API
**Rationale:** Different evidence forms suit different contexts. LR is chainable. Conditional probs match textbook Bayes. LogOdds cross-type bridges log-space. Full formula covers the explicit case. All four compute the same result — different input shapes, same math.
**Trade-offs:** Four overloads is more surface area; the full formula form risks misuse if users compute P(E) incorrectly.
**Sources:** Probability.java (existing overload patterns), LogOdds.java (cross-type conversion), #611 spec D10 (multiply/and synonym precedent)
**Exploration:** quick
**Status:** captured
