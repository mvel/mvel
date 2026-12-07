# Work Notes — mvel/mvel#560 null-safe !. operator

## Session 1 (2026-12-07) — COMPLETE

### What was done
- Diagnosed root cause: null values in vars map → `getTypeMap` infers `Object` → property/method access unresolvable at compile time
- Added typed `eval` overloads to `ExecutionMode` (COMPILED overrides to use `MVEL.COMPILED.executeExpression` with explicit types; INTERPRETED default ignores types) and `DualModeTest`
- Updated 4 tests to provide explicit `Type<?>` declarations: `nullSafePropertyOnNull` (Foo), `nullSafeMethodOnNull` (String), `chainedNullSafeAllNull` (Foo), `nullSafeInTernary` (String)
- Removed all 4 `assumeTrue(mode != ExecutionMode.COMPILED)` guards
- All 2628 tests pass, 0 failures
- Code review: clean, no issues

### State
Item is **done**. Branch `issue-560-null-safe-operator` ready to land.

### Next in queue
mvel/mvel#561 — misc-compiled-gaps (not started)
