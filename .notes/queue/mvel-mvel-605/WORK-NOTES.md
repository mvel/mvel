# Work Notes — mvel/mvel#605: uncertainty propagation ± operator

## 2026-12-09 — Session 1 (complete)

**Status:** All tasks complete. Ready for landing.

**What was done:**
- Designed and implemented `UncertainQuantity<D>` record with mixed-precision storage (BigDecimal value, double uncertainty)
- Added `Uncertainties` utility class for `#value` and `#uncertainty` modifiers
- Added `±` lexer token (Unicode U+00B1) and grammar rule between additive and shift precedence
- Created `PlusMinusExpressionConverter` for visitor lowering (`a ± b` → `UncertainQuantity.of(a, b)`)
- Registered `uncertainQuantityOverload` in `OverloadRewriter` for arithmetic dispatch
- Added `Quantity→UncertainQuantity` promotion via `exact()` in `quantityOverload`
- Full test coverage: 14 unit tests (UncertainQuantity + Uncertainties) + 6 transpiler tests

**Key decisions:**
- Mixed precision (BigDecimal value + double uncertainty) — same coercion strategy as BigDecimal/BigInteger
- `±` over `~` — `~` is unary prefix in Java, creates parse ambiguity
- Point interaction deferred — `UncertainPoint` would double the type matrix
- Comparisons use central value only — Drools needs deterministic booleans

**Full test suite:** 2804 tests, 0 failures.

**Next in queue:** #606 — range/interval types
