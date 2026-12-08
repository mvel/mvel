# Work Notes — mvel/mvel#581

## Session 22 (2026-12-08) — Batch 3 complete, issue closed

Completed the final batch of #581 (triage remaining skipped tests).

**Enabled (pass as-is):**
- `instanceCheckStringNotInteger` — `@Disabled` was wrong; map context types `pi` as `Object`, so `Object instanceof Integer` is valid Java
- `bigDecimalVariableCoercion` — `@Disabled` was wrong; `new BigDecimal(5)` is valid Java
- `with2` — variable capture in with-blocks already works; wrote test body

**Deferred with issues filed:**
- `nestedEnumFromJar` — blocked-by:#594, custom classloader not wired to symbol solver or javac
- `inlineWithImpliedThis` — blocked-by:#595, leading-dot syntax needs grammar extension
- `newUsingWith` — blocked-by:#596, with-as-expression has no Java equivalent

**Also fixed:**
- Missing `Disabled` import in MethodInvocationTest (from prior session)
- 4 BigDecimal transpiler test expectations updated for null-guard output from prior session's OverloadRewriter fix

**Result:** All 36 tests addressed. 11 enabled, 25 properly annotated with tracking. 0 unaddressed.

## Session 21 (2026-12-07) — Batches 1-2

Batch 1: 8 tests moved, 15 relabeled, 11 issues filed (#583-#593).
Batch 2: OverloadRewriter null-guard for relational ops, 7 bug tests investigated (all deeper than expected, re-disabled).
