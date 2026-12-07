# Work Notes — mvel/mvel#552: close COMPILED mode gaps

## Session 2 — 2026-12-07: Return Injection + Pre-existing Fixes

### What was done

- Implemented `injectBlockReturn()` and `definitelyReturns()` in MVELCompiler (not MVELTranspiler — architectural decision to keep transpiler output testable)
- Unguarded 31 TCK tests across 7 test classes (ControlFlowTest, AssignmentTest, MethodInvocationTest, MutationBlockTest, TypeCoercionTest, CollectionTest, LambdaTest)
- TCK skips reduced from 191 to 160
- Fixed 40 pre-existing test failures (full test suite now BUILD SUCCESS):
  - 30 MathContext.DECIMAL128 unsolved symbol → lazy import in OverloadRewriter
  - 5 ClassFilterTest FQCN → simple name `Runtime.getRuntime()`
  - 4 ANTLR4 super suffix → safe name extraction from DrlNameExpr
  - 1 POJO setter method name → `getNameAsString()` instead of `toString()`
  - 1 EvalContextTest → `declareVariable()` for shadowing semantics
- Code review caught `toString()` on assign target in `injectBlockReturn` — fixed
- Wrote diary entry

### Current state

**Branch:** `issue-552-close-compiled-mode-gaps`
**Active item:** mvel/mvel#553 (classref-leak-fix — not started)
**Queue:** #553 through #561 waiting
**#552 status:** done (design/planning complete, return injection implemented)

### What is next

1. Next session picks up #553 (classref-leak-fix) or skips to #555 (FQCN resolution)
2. The 15 remaining ControlFlowTest skips are tagged with specific root causes:
   - Implicit variable creation (`x = 1` without type): 2 tests
   - Unreachable code after return: 1 test
   - Empty block parsing: 1 test
   - Var type inference in for-each: 2 tests
   - Throw string not valid Java: 2 tests
   - Type inference exposes internal JDK types: 5 tests
   - Block-body lambda: 2 tests

### Key context for next session

- Return injection lives in `MVELCompiler.injectBlockReturn()` (line ~230), NOT in MVELTranspiler. The transpiler produces clean AST; the compiler adds returns before javac.
- `DrlNameExpr.toString()` returns empty string — always use `getNameAsString()` or `PrintUtil.printNode()`. Root fix belongs in javaparser-mvel fork.
- MathContext import is lazy — only added in `OverloadRewriter` when BigDecimal arithmetic is rewritten (line ~225). This avoids breaking ClassFilter allowlist tests.
- The `.plan` queue has #552 marked done. #553 is next but was never started.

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
