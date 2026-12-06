---
layout: post
title: "The Redundancy Discovery"
date: 2026-12-06
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, testing, tck, compat]
series: wip/test-tck-reorg
---

# The Redundancy Discovery

Continued from [The Last Adapted Tests](2026-12-06-mdp05-the-last-adapted-tests.md).

The adapted tests were done. All 38 compat/mvel3 files had been absorbed into TCK — 1878 tests, zero failures. Next on the plan: handle the compat/mvel2 originals. These were the MVEL2 test classes that Toshiya had adapted to MVEL3 in PRs #460–#470. The adapted versions were the ones we'd just finished absorbing. The originals were still sitting there — 73 files, ~16,000 lines of code — serving as reference material.

The plan called for diffing each mvel2 class against its adapted counterpart, finding methods that existed only in the mvel2 version, and rewriting those for MVEL3. The `@KnownCompatibility` annotation marked which mvel2 methods had adapted counterparts. Methods without it were "unique" — presumably tests that hadn't been adapted because they used MVEL2-only features or were left for later.

I counted 285 unique methods across 27 test classes. That was a substantial rewrite job.

## The Annotation Was Misleading

The first group of tests went out for analysis — 90 arithmetic methods from ArithmeticTests, CompileArithmeticIdentifierTest, and LiteralParsingTests. The report came back unexpected: every single one of them was already in TCK. Not just the ones marked `@KnownCompatibility`. All of them.

The second group — 46 methods from ComparisonTests, CoreOperatorsTests, LiteralBooleanPrecedenceTest — same result. Already present. The third and fourth groups confirmed the pattern across all remaining files.

What happened: `@KnownCompatibility` didn't mark "this method has an adapted counterpart." It marked "this method has a known behavioural difference between MVEL2 and MVEL3." The adapted files contained *all* methods from the originals, not just the annotated ones. When we absorbed the adapted files in Batches 3–5, we absorbed everything.

The 285 "unique" methods were never unique. They just weren't annotated.

## Delete, Don't Rewrite

Batch 6 collapsed from "rewrite 230 tests" to "verify and delete." But the deletion wasn't clean — 43 references from TCK classes pointed into the compat directory's domain objects. `ImportTest` referenced `org.mvel3.compat.mvel2.res.Cheese`. `MethodInvocationTest` referenced `KnowledgeHelper` and `WorkingMemoryImpl`. `MutationBlockTest` used inner classes from `WithTests`. String literals in MVEL expressions contained fully-qualified class names like `org.mvel3.compat.mvel2.res.MyInterface.STATIC_ENUM.BAR`.

![Package structure before and after](images/534-compat-deletion.svg)

The 33 domain objects from `compat/mvel2/res/` moved to `org.mvel3.test.res/` using IntelliJ's move refactoring, which updated all Java imports and type references automatically. The string literal FQCNs — the ones inside MVEL expression strings that the IDE's refactoring engine doesn't touch — needed manual text replacement. Inner classes referenced externally (`AbstractTest.Message`, `AbstractTest.Item`, `WithTests.Person`, `WithTests.Recipient`) got extracted to standalone files.

Then the compat directory went away. 73 files, 16,758 lines deleted.

## Final Structure

Batch 7 reorganised the internal test packages. Five test classes and their fixtures moved from `interpreter/`, `operator/`, and `transpiler/` into `org.mvel3.internal/`. The empty directories were removed.

The test tree now has a clean taxonomy: `tck/` for behaviour tests (all dual-mode), `test/` for infrastructure and domain objects, `api/` for compilation API tests, `internal/` for implementation tests, and `parser/` / `javalambda/` / `lambdaextractor/` for their respective concerns. No `compat/` directory. No provenance-based packages.

1879 TCK tests. Zero failures. 357 INTERPRETED-mode skips, each documented with a specific reason. The reorg that started at 2595 tests scattered across provenance-based packages ends with the same tests organised by what they verify, running in both execution modes, with every skip explained and every gap visible.
