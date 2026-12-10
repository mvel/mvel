# Idea Log

Undecided possibilities — things worth remembering but not yet decided.
Promote to an ADR when ready to decide; discard when no longer relevant.

---

## 2026-12-10 — Mine Ceylon for MVEL3 transpiler sugar (Pizza approach)

**Priority:** medium
**Status:** active

Survey Ceylon language features for safe layering onto MVEL3 as transpiler sugar.
The filter: Pizza language approach — strict superset of Java, every feature lowers
to what a Java developer would write by hand. If it needs its own runtime SDK or
ecosystem, it's out.

Candidates to evaluate: union types (→ sealed interfaces), flow typing / type narrowing
(→ instanceof patterns), string interpolation (→ concatenation/format), null safety
(→ Optional or null checks), ranges (→ IntStream/iteration), named arguments
(→ builders or constructor calls), comprehensions (→ streams), defaulted parameters
(→ overloaded methods).

**Context:** Surfaced during #609 (tuples) design discussion. Ceylon was well-designed
but died by diverging from Java into its own ecosystem — Kotlin won by staying close.
MVEL3 must avoid that trap. The Pizza language (Odersky) is the model: additive sugar
that feeds the Java ecosystem, never forks from it.
