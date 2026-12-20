---
title: "Making the TCK feel planned"
date: 2026-12-20
entry_type: note
subtype: diary
projects:
  - mvel/mvel
tags: [testing, tck, restructuring]
series: issue-647-upgrade-tck-themed-tutorials
---

# Making the TCK feel planned

The MVEL3 TCK has ~1,040 tests across 30 classes. They work. They catch regressions. But they accumulated organically — test names like `math47`, `jira208`, `shouldFail9` tell you nothing, comment-parsing tests live in StringTest, boolean logic lives in ControlFlowTest, and OperatorTest is a 2,200-line grab-bag covering everything from bitwise shifts to string similarity to temporal operators.

The goal: make every test class read as if it was designed from the start. Not all tests need tutorial-style themes — arithmetic permutations are fine as structured matrices — but every class needs a clear organizing principle, descriptive names, and no misplaced tests.

## The design decision: two categories

Every TCK class follows one of two patterns:

**Category A — Structured permutation.** Systematic coverage organised by dimension. Test names are functional (`intPlusDoubleWidensToDouble`). No story, no theme — the structure is the documentation. Good for: arithmetic, type coercion, casts, regex, imports.

**Category B — Coherent themed.** A real-world domain scenario that teaches the feature progressively. FuzzyTest's climate control system and TraitTest's veterinary clinic are the exemplars. Good for: collections, control flow, operators, property access.

The key insight: not every class needs the same treatment. Forcing a "temperature conversion" theme onto `1 + 2 → 3` would add noise, not clarity. But a 180-test operator class with no organising principle actively hinders comprehension.

## Structural foundation

The first structural changes laid the foundation — the mechanical prerequisites that make the later rename-and-theme work possible.

**Shared test fixtures.** `createTestMap()` was copy-pasted identically across five TCK classes. Extracted to `TestFixtures.createTestMap()` with thin delegations. Ten operator fixture classes that were sitting in `tck/operators/` (breaking the "everything in tck/ is a test" principle) moved to `test.res.operators/` via IntelliJ refactoring.

**OperatorTest split.** The 2,200-line monolith split into three focused classes:

- **ComparisonTest** (288 tests) — boolean, equality, relational, logical, instanceof, precedence
- **BitwiseTest** (43 tests) — AND, OR, XOR, shifts, invert
- **PluggableOperatorTest** (64 tests) — custom operators, temporal, contains, strsim, matches, in, empty, isdef

![TCK restructuring — OperatorTest split](images/2026-12-20-tck-restructuring-before-after.svg)

## Promoting scattered tests

Tests don't belong in the TCK just because they test MVEL features. They belong when they run in both compiled and interpreted modes (DualModeTest), when they live in the `tck/` package, and when they're organised by feature rather than by when someone wrote them.

Several test classes were doing TCK-level work from the wrong address. TupleIntegrationTest sat in `org.mvel3` testing only compiled mode. InterpreterTupleTest sat in `interpreter/` testing only interpreted mode. Comment-parsing tests were buried inside StringTest's 500-line grab-bag. ReifiedTypeTCKTest had "TCK" in its name but lived in `units/`.

The fix: combine, convert, and relocate.

**TupleTest** combined both tuple test classes into a single DualModeTest with 19 methods — covering creation, component access, destructuring, type declarations, and signature keys. Each test runs in both modes, replacing 24 single-mode tests with 38 dual-mode runs. The originals were deleted.

**CommentTest** extracted all comment-parsing tests from StringTest. The interesting design decision was what to do with the parser edge-case tests — the ones that verify quotes inside comments don't confuse the lexer. These were written as compile-only tests using `compileMapBlock()`, and for good reason: the ANTLR parser still has this bug in the `executeExpression()` path. A single quote inside a line comment breaks parsing when the first real token is `return` or `if`. Converting these to DualModeTest would surface the bug, but this is a restructuring task, not a parser-fix task. They stayed as `@Test` with `compileMapBlock()`.

Three more classes moved with package renames: **ReifiedTypeTest** from `units/`, **ClassFilterTest** from `api/`, and **OOPathTest** from `interpreter/`. ClassFilterTest stays compile-only because class filtering is a transpilation-time feature with no interpreter equivalent. OOPathTest stays interpreter-only until the transpiler supports OOPath syntax (#687).

![Test promotion — scattered origins to tck/](images/2026-12-20-tck-promotion-map.svg)

## Putting tests where they belong

With the structural foundation in place, the next problem was misplaced tests — tests that work correctly but live in the wrong class. Boolean operator tests (`&&`, `||`, short-circuit evaluation) sitting in ControlFlowTest. `forEach` iteration tests in CollectionTest. String concatenation, object instantiation, and increment operators scattered across PropertyAccessTest. Regex `matches()` calls in ComparisonTest.

These aren't bugs. They're the residue of organic growth — someone wrote a test, picked the nearest class, and moved on. But a TCK that teaches needs each class to cover one concern. A developer reading ComparisonTest to understand how MVEL handles `==` and `!=` shouldn't have to wade through `String.matches()` calls to get there.

The relocation order matters. Tests move *before* either the source or target class is restructured, because both will be restructured in later tasks. Moving tests into a class that's about to be renamed and reorganised is easier than moving them after, when section structure has been imposed and insertion points are more constrained.

![Test relocations — Batch 2](images/2026-12-20-tck-relocation-flows.svg)

The largest move was 13 boolean/logical operator tests from ControlFlowTest to ComparisonTest. These tests use variables like `foo.bar.name`, `pi`, and `hour` — context-dependent expressions that need a populated variable map and specific imports. ComparisonTest already had its own variable map (`createComparisonTestMap`) from the OperatorTest split, but it was missing `base` as a named variable. Adding it, plus a set of `evalOp`/`assertEvalOp` helpers that parallel ControlFlowTest's `evalCF` pattern, made the tests portable without changing what they assert.

## Naming as documentation

After relocation came the Category A restructuring — renaming every opaque test name to describe what it verifies.

`math3` became `mulDivIntChainWithParens`. `jira208` became `subtractChainConsistency` with a `// Regression: #208` comment. `shouldFail9` became `emptyAssignmentThrows`. ArithmeticTest alone had 40+ `mathN` and 15 `jiraNNN` tests. The same treatment applied to RegexTest (`regExpOK` → `basicPatternMatching`), StringTest (`edson` → `stringConcatWithEscapedApostrophe`), and TypeCoercionTest (`jIRA93` → `intAutoBoxedToMethodParam`).

The renames are individually trivial. Collectively, they transform the TCK's searchability. `grep -r "subtractChain" src/test/` now finds exactly the tests that verify subtraction chaining. A developer investigating a precedence bug can scan ArithmeticTest's method list and immediately see `mulSubAddPrecedenceNoParens`, `addMulPowerPrecedence`, `chainedPowerThenMultiply` — the test name tells them whether it's relevant before they read a line of code.

The naming also exposed a gap. Adding compound assignment tests for `&=`, `|=`, and `^=` — straightforward tests that should have existed from the start — revealed that the interpreter doesn't support bitwise compound operators at all. The compiled transpiler handles them correctly. The tests document the gap precisely: they pass in compiled mode and error in interpreted mode. When someone fixes the interpreter, the tests are already there waiting.

## What comes next

Two batches remain. The larger one is CollectionTest — 160 tests across 1,600 lines that need splitting into ListTest, MapTest, and ArrayTest. After that, ControlFlowTest and PropertyAccessTest get their naming cleanup, and the imperfect reasoning module's TCK classes migrate to DualModeTest.

The end state: a TCK that serves simultaneously as compatibility test kit, tutorial, and reference — readable by humans and machines, organised by design rather than accident.
