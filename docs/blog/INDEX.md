# Blog Index

| File | Date | Title |
|------|------|-------|
| [2026-12-03-mdp01-interpreter-feature-completeness.md](2026-12-03-mdp01-interpreter-feature-completeness.md) | 2026-12-03 | Closing nine interpreter gaps from spike to feature complete, plus quality audit findings |
| [2026-12-03-mdp02-error-detection-hardening.md](2026-12-03-mdp02-error-detection-hardening.md) | 2026-12-03 | Unified exception hierarchy, post-increment fix, lambda corruption recovery, cross-path consistency testing |
| [2026-12-04-mdp01-compat-test-review.md](2026-12-04-mdp01-compat-test-review.md) | 2026-12-04 | Compat test review: grammar fix for contains/matches, 49 tests re-enabled, complete method-level coverage |
| [2026-12-04-mdp02-antlr4-javaparser-strategy.md](2026-12-04-mdp02-antlr4-javaparser-strategy.md) | 2026-12-04 | Investigation validating ANTLR4 over JavaCC and designing an extension model to eliminate JavaParser fork divergence |
| [2026-12-05-mdp03-removing-mvel-from-javaparser-base.md](2026-12-05-mdp03-removing-mvel-from-javaparser-base.md) | 2026-12-05 | Removing MVEL nodes from JavaParser base classes — fork diff reduction, bootstrap problem, visitor factories |
| [2026-12-05-mdp04-closing-extension-gaps.md](2026-12-05-mdp04-closing-extension-gaps.md) | 2026-12-05 | Closing follow-up gaps from #515: ExtensionNodeMethodsGenerator, cast-vs-infix grammar fix, TypeExtractor override — zero test errors |
| [2026-12-05-mdp05-extension-generator-pipeline.md](2026-12-05-mdp05-extension-generator-pipeline.md) | 2026-12-05 | Moving extension generators from the fork to MVEL3 — zero new dependencies, generators are tools not components |
| [2026-12-05-mdp06-multi-module-restructure.md](2026-12-05-mdp06-multi-module-restructure.md) | 2026-12-05 | Three-module Maven restructure — mvel3-ast, mvel3-generators, mvel3-core — with MetaModelRegistry for fork decoupling |
| [2026-12-06-mdp01-printer-decoupling.md](2026-12-06-mdp01-printer-decoupling.md) | 2026-12-06 | Removed all org.mvel3 references from fork printer — 463 lines deleted, dispatch moved to MVELPrintVisitor |
| [2026-12-06-mdp02-naming-things.md](2026-12-06-mdp02-naming-things.md) | 2026-12-06 | Test architecture redesign — discovered the whole test suite had only two real patterns, misnamed as compiler/interpreter/compat. TCK-style reorganisation by specification area. |
| [2026-12-06-mdp03-the-accessibility-trap.md](2026-12-06-mdp03-the-accessibility-trap.md) | 2026-12-06 | Batch 4 TCK migration — accessibility trap when moving tests across packages, ImmutableCollections type inference quirk |
| [2026-12-06-mdp04-the-interpreter-gap.md](2026-12-06-mdp04-the-interpreter-gap.md) | 2026-12-06 | Task 6 of Batch 5: absorbed 330 adapted tests into TCK, discovered INTERPRETED mode covers only 86% of test surface |
| [2026-12-06-mdp05-the-last-adapted-tests.md](2026-12-06-mdp05-the-last-adapted-tests.md) | 2026-12-06 | Task 8: absorbing the last 18 compat/mvel3 adapted test files into 16 TCK classes |
| [2026-12-06-mdp06-the-redundancy-discovery.md](2026-12-06-mdp06-the-redundancy-discovery.md) | 2026-12-06 | All 285 unique mvel2 compat tests were already in TCK — annotation was misleading. Deleted entire compat directory (-16,758 lines), moved domain objects to test.res, final package cleanup. |
| [2026-12-06-mdp07-closing-interpreter-gaps.md](2026-12-06-mdp07-closing-interpreter-gaps.md) | 2026-12-06 | Closed 118 INTERPRETED mode test gaps — the biggest turned out to be a one-line grammar fix |
| [2026-12-06-mdp08-interpreter-parity.md](2026-12-06-mdp08-interpreter-parity.md) | 2026-12-06 | Closing the final 49 INTERPRETED mode gaps — ClassRef dispatch, grammar misparse, scope isolation, inner class resolution |
| [2026-12-07-mdp01-compiled-mode-gap-analysis.md](2026-12-07-mdp01-compiled-mode-gap-analysis.md) | 2026-12-07 | Decomposing 191 compiled-mode test skips into 8 root-cause categories — statement blocks dominate, design review catches misdiagnosed BigDecimal, type propagation chosen for lambda inference |
| [2026-12-07-mdp02-return-injection.md](2026-12-07-mdp02-return-injection.md) | 2026-12-07 | Return injection for block-mode transpilation, DrlNameExpr.toString() ghost bug, 31 TCK tests unguarded, 40 pre-existing failures fixed |
| [2026-12-07-mdp03-boundary-fixes.md](2026-12-07-mdp03-boundary-fixes.md) | 2026-12-07 | Five boundary fixes — ClassRef leak, block transpilation, FQCN resolution, hidden class visibility, internal JDK type inference. 28 tests enabled. |
| [2026-12-07-mdp04-lambda-type-inference.md](2026-12-07-mdp04-lambda-type-inference.md) | 2026-12-07 | Enabling lambda type inference in MVEL3 compiled mode — runtime generic recovery, lambda-aware rewriting, and block semicolon fix |
| [2026-12-07-mdp05-misc-compiled-gaps.md](2026-12-07-mdp05-misc-compiled-gaps.md) | 2026-12-07 | Six independent transpiler fixes enabling 10 compiled-mode tests — cast coercion, instanceof widening, string indexing, variable creation, compact-with, and modify |
| [2026-12-07-mdp06-tck-parity-sweep.md](2026-12-07-mdp06-tck-parity-sweep.md) | 2026-12-07 | Swept 12 issues (#563-#574): 3 code fixes, 9 stale skips removed. 197→170 test skips. |
| [2026-12-07-mdp08-tck-fixes-and-operator-pipeline.md](2026-12-07-mdp08-tck-fixes-and-operator-pipeline.md) | 2026-12-07 | TCK parity fixes (7/14) and operator pipeline validation with 16 e2e tests |
