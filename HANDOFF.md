# HANDOFF — mvel

## Last Session

Completed #597 (type resolution fixes) and #598 (null-relational + void-method + with-expression).
Also landed #580 and #581 from prior sessions.

**#597 (DONE on branch `issue-597-type-resolution-fixes`):**
- Fixed NullSafeFieldAccessExpr in MvelTypeExtractor — resolve scope type first
- Enabled 3 tests: nullsafe field, nullsafe method call, text block method call
- Reclassified static method test as lambda cache collision (#599)

**#598 (DONE on branch `issue-598-null-relational-void-method`):**
- Object-typed relational operators: cast to Comparable with null-guard, flip for primitive sides
- with-block grammar: expression targets (`with (new Foo()) { ... }`)
- Fixed pre-existing testListCreationLiteral failure (mutable ArrayList expectation)
- Ported foreach tests to Java for-each syntax
- Moved 8 MVEL2-only tests to Mvel2UnportedTest
- Fixed feat/interpreter-spike branch stamp (wrong SHA)

**Test suite:** 2671 tests, 0 failures, 84 skipped (was 92 skipped + 1 failure)

## Immediate Next Step

Queue: #599 (lambda cache key collision), #594 (external classloader wiring), #600 (infix operator grammar).

## Key Findings

- NullSafeFieldAccessExpr type resolution was a one-line bug — passed `node.getScope()` instead of resolving scope type first
- 3 tests had wrong @Disabled annotations (instanceCheckStringNotInteger, bigDecimalVariableCoercion, testMultiLineStringLiteralAsMethodCallExpr) — map context types as Object, making previously "impossible" Java valid
- with-block leading-dot syntax (`.aValue`) was redundant — `with` already implies target, no grammar change needed
- `List.of()` can't replace `Arrays.asList()` for list literals because `List.of()` rejects nulls
- Modify statement should stay with identifier targets (handle resolution constraint for Drools)

## References

- Issues filed: #594-#600
- Branches: issue-597-type-resolution-fixes, issue-598-null-relational-void-method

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
