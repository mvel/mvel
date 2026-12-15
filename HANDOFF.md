# HANDOFF — mvel

## Last Session (2026-12-15 — Conditional Bayesian Updating)

Completed #656 (conditional Bayesian updating). Branch: `issue-656-conditional-bayesian`.

### What Was Built

**#656 — bayes() operator on Probability**

Four `bayes()` method overloads on `Probability` for conditional Bayesian updating:
- `bayes(double likelihoodRatio)` — chainable instance method, the workhorse
- `bayes(Probability pEgivenH, Probability pEgivenNotH)` — textbook conditional form
- `bayes(LogOdds logLR)` — cross-type, delegates through existing conversions
- `static bayes(Probability prior, Probability likelihood, Probability evidence)` — full formula

`ProbabilityBayes` `@InfixOperator("bayes")` class enables `prior bayes 10.0 bayes 5.0` syntax. Registered as crisp namespace (no `~` prefix) — same pattern as `blend`/`cand`.

20 unit tests (ProbabilityBayesTest) + 3 TCK tests (BayesOperatorTest). Full suite (3790) green.

### Key Decisions

- `bayes()` and the neocortex BJT are two different tools based on the same theorem. BJT handles graph-level multi-variable inference; `bayes()` handles expression-level single-variable updating.
- Registered with `@InfixOperator("bayes")` (crisp namespace) rather than `imperfect = true`. The `~` prefix in the grammar is a namespace disambiguator, not a semantic marker. `imperfect = true` would require `~bayes` syntax.
- Dogmatic priors (0.0, 1.0) are absorbing states — consistent with Bayesian math.
- `LogOdds.combine()` is the log-space equivalent. No `bayes` alias added to LogOdds.

### Queue State

- #656 marked done on branch, not yet landed
- #665 (shadow-classloader-bug) is the next active item — not started

### Design Artifacts

- Spec: `docs/specs/issue-656-conditional-bayesian/2026-12-15-conditional-bayesian-updating-design.md`
- Plan: `docs/plans/2026-12-15-conditional-bayesian-updating.md`
- Decisions: `docs/specs/issue-656-conditional-bayesian/decisions.md` (D1-D2)
- Diary: `docs/blog/2026-12-15-mdp02-two-tools-same-theorem.md`
