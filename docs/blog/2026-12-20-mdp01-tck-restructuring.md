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

## What comes next

Batch 1 (Foundation) is complete. Eight tasks remain across three batches:

1. **Relocations + Category A** — move all misplaced tests to their correct classes (boolean tests out of ControlFlowTest, forEach tests out of CollectionTest), then rename and organise the structured-permutation classes
2. **Category B** — split CollectionTest into ListTest/MapTest/ArrayTest, clean ControlFlowTest and PropertyAccessTest, add themes
3. **Imperfect module** — migrate BayesOperatorTest, DempsterShaferTest, and ShadowCompanionTest to DualModeTest

The end state: a TCK that serves simultaneously as compatibility test kit, tutorial, and reference — readable by humans and machines, organised by design rather than accident.
