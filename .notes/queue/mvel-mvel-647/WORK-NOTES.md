# Work Notes — #647 upgrade TCK tests to themed tutorials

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
Resume at **Batch 1, Task 3: Create new TCK classes** (TupleTest, CommentTest, ReifiedTypeTest, ClassFilterTest, OOPathTest, SimilarityTest). Then continue through:
- Batch 2: Relocations + Category A restructuring (Tasks 4-7)
- Batch 3: Category B restructuring (Tasks 8-10)
- Batch 4: Imperfect module (Task 11)

### Key context for next session
- The plan is at `docs/plans/2026-12-20-tck-restructuring.md` — read it before resuming
- Detailed audit files at `/tmp/audit-core-tck.md`, `/tmp/audit-core-nontck.md`, `/tmp/audit-imperfect.md` — these are session-local and won't survive. The plan captures what's needed from them.
- IntelliJ tools required for all code operations (hook blocks Edit on Java files)
- `PluggableOperatorTest` has duplicated comparison helpers (`createComparisonTestMap` etc.) that Phase 2 relocations will resolve
- `ComparisonTest`'s `executeExpression` helper was changed from `getOperatorTestImports()` to `Set.of()` — intentionally tighter for the tests it serves
