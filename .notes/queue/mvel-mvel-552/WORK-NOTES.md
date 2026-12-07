# Work Notes — mvel/mvel#552: close COMPILED mode gaps

## Session 1 — 2026-12-07: Design and Planning

### What was done

- Brainstormed and analysed all 191 TCK test skips by root cause
- Created design spec: `docs/specs/issue-552-close-compiled-mode-gaps/2026-12-06-close-compiled-mode-gaps-design.md`
- Ran light design review — caught misdiagnosed BigDecimal root cause, missing internal JDK types category, undercounted lambda tests
- Revised spec with 6 decisions (D1-D6) covering scope, ordering, structure, return injection semantics, variable write-back scope, and lambda type inference strategy
- Created implementation plan: `workspace/plans/2026-12-07-close-compiled-mode-gaps.md` — detailed TDD plan for child issue 1 (statement blocks)
- Created 8 child issues on GitHub: #554-#561
- Added all child issues to work queue
- Wrote diary entry

### Current state

**Branch:** `issue-552-close-compiled-mode-gaps`
**Active item:** mvel/mvel#552 (epic — not finished)
**Queue position:** child issues #554-#561 queued after #552

### What is next

1. `work continue` — picks up #554 (statement block transpilation)
2. Execute the plan in `workspace/plans/2026-12-07-close-compiled-mode-gaps.md`
3. Start with Batch 1: return injection (uncomment MVELTranspiler lines 215-229)

### Key context for next session

- The `.plan` `covers:` field still says `mvel/mvel#549` (stale from prior epic). The `ISSUE_N=549` in pipeline output is from this — the actual active issue is #552.
- Statement blocks have ~45 tests. The rewriter already has `declaredVars` (Set<String>) for block-local variable tracking. `CompilationUnitGenerator.repopulateMapBlock` shows the template for map write-back. The commented-out return injection code at MVELTranspiler:215-229 is the starting point.
- IntelliJ was opened for this project — `mcp__intellij-index__ide_*` tools work with `project_path=/Users/mdproctor/dev/mvel`.
