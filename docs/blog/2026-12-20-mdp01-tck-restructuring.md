---
title: "Making the TCK feel planned"
date: 2026-12-20
entry_type: diary
subtype: note
projects:
  - mvel/mvel
tags: [testing, tck, restructuring]
---

# Making the TCK feel planned

The MVEL3 TCK has ~1,040 tests across 30 classes. They work. They catch regressions. But they accumulated organically — test names like `math47`, `jira208`, `shouldFail9` tell you nothing, comment-parsing tests live in StringTest, boolean logic lives in ControlFlowTest, and OperatorTest is a 2,200-line grab-bag covering everything from bitwise shifts to string similarity to temporal operators.

The goal: make every test class read as if it was designed from the start. Not all tests need tutorial-style themes — arithmetic permutations are fine as structured matrices — but every class needs a clear organizing principle, descriptive names, and no misplaced tests.

## The design decision: two categories

Every TCK class follows one of two patterns:

**Category A — Structured permutation.** Systematic coverage organised by dimension. Test names are functional (`intPlusDoubleWidensToDouble`). No story, no theme — the structure is the documentation. Good for: arithmetic, type coercion, casts, regex, imports.

**Category B — Coherent themed.** A real-world domain scenario that teaches the feature progressively. FuzzyTest's climate control system and TraitTest's veterinary clinic are the exemplars. Good for: collections, control flow, operators, property access.

The key insight: not every class needs the same treatment. Forcing a "temperature conversion" theme onto `1 + 2 → 3` would add noise, not clarity. But a 180-test operator class with no organising principle actively hinders comprehension.

## First structural changes

This session laid the foundation — the mechanical prerequisites that make the later rename-and-theme work possible.

**Shared test fixtures.** `createTestMap()` was copy-pasted identically across five TCK classes. Extracted to `TestFixtures.createTestMap()` with thin delegations. Ten operator fixture classes that were sitting in `tck/operators/` (breaking the "everything in tck/ is a test" principle) moved to `test.res.operators/` via IntelliJ refactoring.

**OperatorTest split.** The 2,200-line monolith split into three focused classes:

- **ComparisonTest** (288 tests) — boolean, equality, relational, logical, instanceof, precedence
- **BitwiseTest** (43 tests) — AND, OR, XOR, shifts, invert  
- **PluggableOperatorTest** (64 tests) — custom operators, temporal, contains, strsim, matches, in, empty, isdef

Total: 395 tests, matching the original count exactly. Full suite stays at 3,614 tests with zero new failures.

![TCK restructuring — before and after](images/2026-12-20-tck-restructuring-before-after.svg)

## What comes next

Nine tasks remain across three batches:

1. **Relocations + Category A** — move all misplaced tests to their correct classes, then rename and organise the structured-permutation classes (ArithmeticTest, AssignmentTest, TypeCoercionTest, RegexTest, StringTest, CastAndConversionTest)
2. **Category B** — split CollectionTest into ListTest/MapTest/ArrayTest, clean ControlFlowTest and PropertyAccessTest, add themes
3. **Imperfect module** — migrate BayesOperatorTest, DempsterShaferTest, and ShadowCompanionTest to DualModeTest

The end state: a TCK that serves simultaneously as compatibility test kit, tutorial, and reference — readable by humans and machines, organised by design rather than accident.
