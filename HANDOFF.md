# HANDOFF — mvel

## Last Session

Completed #580 (importable operator functions). Executed #581 Batches 1-2 (mechanical cleanup + bug fixes). Batch 3 remaining.

**#580 (DONE on branch `issue-580-importable-operators`):**
- `org.mvel3.operators` package: Soundex + Operators (4 static methods)
- 14 tests enabled, review fix for strsim NaN

**#581 (IN PROGRESS on branch `issue-581-triage-skipped-tests`, stacked on #580):**

Batch 1 (complete):
- 8 tests moved (7 to Mvel2UnportedTest, 1 to DrlCatchAllTest)
- 15 tests relabeled with tracking info (4 blocked-by:#505, 11 deferred)
- 11 GitHub issues filed for deferred limitations (#583-#593)

Batch 2 (complete):
- OverloadRewriter null-guard extended to relational operators (>, <, >=, <=)
- 3 null-relational tests: test bodies written, re-disabled due to map context Object typing (#591)
- 3 foreach tests: re-disabled — parse error not NPE, needs grammar extension (#592)
- 1 static method test: re-disabled — symbol solver walks to parent class (#593)

Batch 3 (remaining — Task 6 and Task 7):
- Task 6: Fix 3 limitation tests (instanceCheckStringNotInteger, nestedEnumFromJar, bigDecimalVariableCoercion)
- Task 7: Implement 3 with-block edge cases (with2, inlineWithImpliedThis, newUsingWith)

## Immediate Next Step

Execute Batch 3 from the plan at `docs/plans/2026-12-07-triage-skipped-tests.md`.

## Key Findings from Bug Investigation

The "bug fix" tests turned out to be deeper than anticipated:

1. **Null-relational (3 tests):** Map context infers null variables as `Object` type. Java can't do `Object > Integer`. The OverloadRewriter fix is in place for when types are known, but the type inference from map context needs work. Filed #591.

2. **Foreach (3 tests):** Not an NPE — a parse error. MVEL2's `foreach ( item : expr )` colon syntax is not in the ANTLR grammar. Filed #592.

3. **Static method (1 test):** Symbol solver resolves `BRef.getSize()` to `ARef.getSize()` by walking up the class hierarchy. Filed #593.

## Key Gotchas

1. **Hook blocks Edit/Write** on source files; use IntelliJ MCP tools
2. **testListCreationLiteral** failure is pre-existing
3. **#580 is done but not landed** — sitting on its branch
4. Issues filed this session: #583-#593 (11 deferred + 3 from bug investigation)

## References

- Plan: `docs/plans/2026-12-07-triage-skipped-tests.md`
- Spec: `docs/specs/issue-581-triage-skipped-tests/2026-12-07-triage-skipped-tests-design.md`
- Issues: #580 (done), #581 (active), #583-#593 (filed this session)

## Previous Sessions

### Session 21 (this session)
#580 completed — org.mvel3.operators package, 14 tests enabled, review fix. #581 Batches 1-2 — 8 tests moved, 15 relabeled, 11 issues filed, OverloadRewriter null-guard for relational ops, 7 bug tests investigated (all deeper than expected, re-disabled with issues). Batch 3 remaining.

### Session 20
Completed #575 (TCK skip sweep, 7 of 14 fixed) and #579 (operator pipeline proving ground, 16 end-to-end tests). Filed #582 for deeper TCK issues.

### Session 19
#576 JavaCC parser removal. Deleted 10,430 lines. Created DrlCatchAllTest (53 disabled reference tests). Fixed mixed int/double arithmetic. Filed #580, #581.

### Session 18
TCK parity sweep. Filed 7 new issues (#567-#574). Completed all 12 (#563-#574). 197→170 test skips.

### Session 17
#534 Batches 6-8. Deleted entire compat/ directory (-16,758 lines). All 11 TCK reorg tasks complete.
