# HANDOFF — mvel

## Last Session

Completed #580 (importable operator functions) and #581 (triage remaining skipped tests). Both done on their branches, ready to land.

**#580 (DONE on branch `issue-580-importable-operators`):**
- `org.mvel3.operators` package: Soundex + Operators (4 static methods)
- 14 tests enabled, review fix for strsim NaN

**#581 (DONE on branch `issue-581-triage-skipped-tests`, stacked on #580):**
- All 36 tests addressed: 11 enabled, 25 properly annotated with tracking
- 14 GitHub issues filed (#583-#596) for deferred limitations
- OverloadRewriter null-guard extended to relational operators
- 4 BigDecimal transpiler test expectations updated for null-guard output

## Immediate Next Step

Queue is empty. Run `work find` or `work start #N` to pick up new work.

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
