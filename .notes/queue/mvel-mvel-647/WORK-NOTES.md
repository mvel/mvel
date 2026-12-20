# Work Notes — #647 upgrade TCK tests to themed tutorials

## 2026-12-20 — Session 2: Complete Batch 1 (Task 3)

### What was done
- **Task 3 complete:** Created new TCK classes from promoted non-TCK tests
  - **TupleTest** (new): 19 DualModeTest methods combining TupleIntegrationTest + InterpreterTupleTest — covers creation, component access, destructuring, type declarations, signature keys
  - **CommentTest** (new): 12 dual-mode + 6 compile-only tests extracted from StringTest — covers line comments, block comments, comments in expressions, comments near control flow
  - **ReifiedTypeTest**: moved from `units/ReifiedTypeTCKTest` to `tck/ReifiedTypeTest` (8 tests)
  - **ClassFilterTest**: moved from `api/` to `tck/` (22 tests, compile-time feature stays @Test)
  - **OOPathTest**: moved from `interpreter/InterpreterOOPathTest` to `tck/OOPathTest` (12 tests, stays interpreter-only pending #687)
  - **SimilarityTest**: skipped — SimilarityOpsTest is in mvel3-imperfect testing pure Java API, can't convert to core TCK without new MVEL operators

### Decisions
- Comment tests that test parser edge cases with quote chars in comments (`'` or `"`) kept as `@Test` using `compileMapBlock()` — the ANTLR parser has a known bug where quotes in comments confuse the lexer in `MVEL.executeExpression()`. DualModeTest pattern doesn't apply to these parser edge-case tests.
- `blockCommentInPropertyChain` (originally `comments5` in StringTest) kept as DualModeTest — it was already a pre-existing error in both modes (the 2 baseline errors were from this test)
- OOPathTest stays interpreter-only until #687 (oopath-transpiler-support) is implemented

### Test counts
- Baseline: 3,614 tests, 38 failures, 2 errors, 75 skipped
- After Task 3: 3,655 tests (+41), 38 failures, 2 errors, 75 skipped
- Zero new failures — all +41 are from new dual-mode tests that pass

### Batch 1 (Foundation) complete
All 3 tasks done. OperatorTest → ComparisonTest/BitwiseTest/PluggableOperatorTest split, shared fixtures extracted, new TCK classes created.

## 2026-12-20 — Session 1: Design + Foundation

### What was done
- **Design spec** written and reviewed (`docs/specs/issue-647-upgrade-tck-themed-tutorials/2026-12-20-tck-restructuring-design.md`)
- **Implementation plan** written (`docs/plans/2026-12-20-tck-restructuring.md`) — 11 tasks across 4 batches
- **Task 1 complete:** Extracted `TestFixtures.createTestMap()` shared helper (5 classes delegated), moved 10 operator fixture classes from `tck/operators/` to `test/res/operators/`
- **Task 2 complete:** Split OperatorTest (2200 lines, 180+ tests) into ComparisonTest (288), BitwiseTest (43), PluggableOperatorTest (64) — 395 total, zero coverage loss
- **Code review:** Zero critical/important issues. Duplicated comparison helpers noted — will resolve in Phase 2 relocations

### Baseline
- 3,614 total tests in mvel3-core
- 38 pre-existing failures, 2 pre-existing errors (not regressions)
- Suite count preserved after all changes

### What is next
Resume at **Batch 2, Task 4: Relocate all misplaced tests**. Then continue through:
- Batch 2: Tasks 4-7 (Relocations + Category A restructuring)
- Batch 3: Tasks 8-10 (Category B restructuring)
- Batch 4: Task 11 (Imperfect module)

### Key context for next session
- The plan is at `docs/plans/2026-12-20-tck-restructuring.md` — read it before resuming
- IntelliJ tools required for all code operations (hook blocks Edit on Java files)
- `PluggableOperatorTest` has duplicated comparison helpers (`createComparisonTestMap` etc.) that Phase 2 relocations will resolve
- `ComparisonTest`'s `executeExpression` helper was changed from `getOperatorTestImports()` to `Set.of()` — intentionally tighter for the tests it serves
- Task 4 Step 1 (ControlFlowTest → ComparisonTest): boolean tests use `assertEvalCF`/`evalCF` helpers with `createControlFlowVars()` and `CF_IMPORTS` — these need to be duplicated or moved to ComparisonTest along with the test methods
- The 2 pre-existing errors are from `blockCommentInPropertyChain` (now in CommentTest, was `comments5` in StringTest) — ANTLR parser can't handle `/*` inside property chains
