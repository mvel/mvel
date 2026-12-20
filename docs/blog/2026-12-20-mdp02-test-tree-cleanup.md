---
title: "When renaming isn't enough"
date: 2026-12-20
entry_type: note
subtype: diary
projects:
  - mvel/mvel
tags: [testing, restructuring, organization]
series: issue-647-upgrade-tck-themed-tutorials
---

# When renaming isn't enough

Continues from [Making the TCK feel planned](2026-12-20-mdp01-tck-restructuring.md).

The previous session renamed every opaque test method and reorganised tests within their classes. `math47` became `mulDivIntChainWithParens`. `shouldFail9` became `emptyAssignmentThrows`. OperatorTest split into three focused classes. The TCK methods read well.

Then I looked at the test tree from the outside.

`MiscTestClass` sits in the root package. `MvelIterableTest` is properly in `collections/`. `MVELTranspilerTest` is in the root. Seven mock operator fixtures called `TestFuzzyContainsOperator` live in `internal/` pretending to be test classes. A sub-package called `res2` exists because someone needed a `ClassProvider` and the name collided. `Foo`, `Bar`, `Base`, and `Cheese` are duplicated across two packages.

Renaming test methods inside a well-structured class is polishing the furniture. If the furniture is in the wrong room, the house still looks chaotic.

## The junk drawer

The root test package `org.mvel3` had 15 test classes and 12 fixture classes — no organising principle. Transpiler tests mixed with compiler tests mixed with API tests mixed with domain objects. Everything that didn't have an obvious home ended up here.

The standard Java convention is simple: test classes go in the same package as the source they test. `MVELTranspilerTest` tests code in `org.mvel3.transpiler` — it belongs there. `BuilderConvenienceTest` tests the public API — it belongs in `org.mvel3.api`. `MiscTestClass` is a fixture — it belongs in `test.res`.

Five of the root-package test classes access package-private methods on `MVELBuilder` (`generatedSuperName()`, `generatedClassName()`). These tests are in the root for a reason — same-package access. Moving them out breaks compilation. I found this the hard way: moved everything, got seven compiler errors, moved five back. The remaining ten relocated cleanly.

![Test tree before and after cleanup](images/2026-12-20-mdp02-test-tree-before-after.svg)

## Naming as honesty

`TestFuzzyContainsOperator` is not a test. It's a mock operator fixture — a fake `contains` operator annotated with `@InfixOperator(imperfect = true)` that `OperatorRegistryTest` and `PluggableOperatorTest` use to verify the operator registration framework handles the `imperfect` flag. The `Test` prefix makes it show up in searches for test classes. It makes developers wonder "where are the fuzzy contains tests?" when the class is actually a piece of test plumbing.

Seven of these sat in `org.mvel3.internal` with misleading names. All seven were renamed (drop the `Test` prefix, add clarity: `ImperfectContainsOperator`, `StaticStrsimOperator`, `InstanceStrsimOperator`) and moved to `test.res.operators/` alongside the other operator fixtures. `MiscTestClass` — a class whose sole method packs arguments into a list — became `ArgCollector`.

`res2` was the worst offender. A sub-package of `res` containing `ClassProvider`, `PrivateClass`, and `PublicClass` — three classes that exist solely for a method-resolution test in `MethodInvocationTest`. The `res2` package existed because the class names were too generic for the parent directory. The fix: flatten them into `test.res` and let the names stand on their own.

## Dead code

`APITest` had four tests: `mvelEvalSimpleExpression`, `mvelEvalPropertyAccess`, `mvelEvalTernary`, `mvelEvalStringConcat`. Every one already existed in the TCK — `ArithmeticTest`, `PropertyAccessTest`, `ControlFlowTest`, `StringTest` — with better coverage. `ComprehensiveAPITest` covers the `MVEL.eval()` entry point more thoroughly. Four redundant tests deleted.

`DSLTest` had one test with zero assertions. It constructed a builder chain and never evaluated or verified anything. Scratch code that got committed and never cleaned up.

## What the tree looks like now

The root package has six test classes (all needing same-package access) plus fixture classes. Everything else has a home that matches what it tests: transpiler tests in `transpiler/`, compiler tests in `javacompiler/`, API tests in `api/`, fixtures in `test.res/`.

The remaining mess is the fixture classes themselves. `Foo`, `Bar`, `Base`, `Cheese` exist in both `org.mvel3` and `test.res` — different shapes of the same opaque names. That's the next layer: not just where the classes live, but what they're called and whether the TCK needs its own domain model rather than reaching into legacy fixtures from MVEL2.
