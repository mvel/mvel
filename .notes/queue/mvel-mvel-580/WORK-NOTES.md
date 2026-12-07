# Work Notes — mvel/mvel#580 importable-operator-functions

## 2026-12-07 — Session context

### Completed this session

**#575 (remaining fixable TCK skips):**
- 7 of 14 tests fixed: BigNumber null comparison, post-increment sync, nested list literals, mutable list return, strong typing mismatch, FQCN in list, inner class resolution
- Remaining 7 filed as #582 (deeper architectural issues)
- Branch: `issue-575-remaining-fixable-tck-skips`

**#579 (port operator tests):**
- 8 operator implementations created: AfterOperator, BeforeOperator, MatchesOperator, ContainsOperator, IncludesOperator, StartsWithOperator, EndsWithOperator, StrLengthOperator, StrOperator
- 16 end-to-end tests added to OperatorTest
- Rewriter enhanced: missing inline args handled gracefully (bounds check + null fill across static, managed, and instance paths)
- 16 DrlCatchAllTest entries removed (ported)
- Branch: `issue-579-port-operator-tests` (stacked on 575)

### State of #580

Not started. This is the next queue item — importable operator functions.
Both #575 and #579 are done on their branches but not yet landed.

### What the next session must know

1. The branch stack is: `main` → `issue-575-remaining-fixable-tck-skips` → `issue-579-port-operator-tests`
2. `work end` was running but the close ceremony (squash, land, push) hasn't completed yet
3. The rewriter now supports optional `@Arg` parameters via null-fill — operators can use boxed types with null checks for optional args
4. `StrOperator` matches DRL's `str[op]` design — single operator with parameter dispatch, not separate operators per operation
