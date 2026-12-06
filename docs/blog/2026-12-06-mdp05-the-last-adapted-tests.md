---
layout: post
title: "The Last Adapted Tests"
date: 2026-12-06
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, testing, tck, test-migration]
series: wip/test-tck-reorg
---

# The Last Adapted Tests

Continued from [The Interpreter Gap](2026-12-06-mdp04-the-interpreter-gap.md).

Task 6 handled the arithmetically-flavoured adapted tests. Task 7 ate the property access, control flow, and collections ones. Task 8 is the remainder — eighteen source files spanning operators, type coercion, imports, strings, functions, regex, projections, mutations, with-blocks, and three "miscellaneous" classes whose tests belong everywhere and nowhere.

The miscellaneous classes are the interesting problem. `CoreMiscAdaptedTest` has 25 tests covering instanceof operators, BigDecimal arithmetic, null-safe property access, array creation, var keyword usage, and character-to-string coercion. `CoreRegressionAdaptedTest` has 19 JIRA-numbered tests touching ternary operators, map access with bracket-laden keys, for-loop array assignment, and method resolution through package-private classes. `FailureAdaptedTest` has 15 negative tests that assert the parser throws on garbage input. Each test method needs to land in the right TCK class by what it exercises, not where it came from.

![Task 8 distribution](images/534-task8-distribution.svg)

## Two Waves

The first fifteen source files have clear targets — `CoreOperatorsAdaptedTest` goes to `OperatorTest`, `CoreTypeCoercionAdaptedTest` plus most of `TypesAndInferenceAdaptedTest` goes to `TypeCoercionTest`, and so on. We ran five parallel forks, each owning a set of target files with no overlap. That produced the bulk of the absorption: 34 tests into OperatorTest, 71 into TypeCoercionTest, 76 across ImportTest and StringTest, 51 across PropertyAccessTest and MutationBlockTest, 46 across CollectionTest and two new classes — `FunctionTest` and `RegexTest`.

The second wave handled the three distribute files. Each test in CoreMisc, CoreRegression, and Failure got classified by what it actually tests: `testInstanceofOnInnerClass` is an operator test, `testMultiplyIntByDouble` is arithmetic, `testJIRA176` (map access with keys containing brackets) is a collection test, `testShouldFail8` (bad for-each over HashMap) is control flow. Two more parallel forks, each owning non-overlapping target files.

## The Compilation API Split

The adapted tests use two patterns. Some call `new MVEL().executeExpression(expr, imports, vars)` — these can run in both COMPILED and INTERPRETED modes through `mode.eval()`. Others call `new MVEL().compileMapExpression(expr, type, imports, typeMap)` or `compileMapBlock(...)` with explicit `Type.type()` declarations — these are inherently COMPILED-only because they exercise the compilation API directly.

The split matters for the TCK. Dual-mode tests get `@ParameterizedTest @EnumSource(ExecutionMode.class)` and double the coverage. Compilation API tests stay as plain `@Test` methods. About a third of the adapted tests turned out to be compilation API tests — TypeCoercionTest especially, where most tests compile with explicit type maps to exercise strict typing.

## The Inner Class Migration

Each adapted test file carries its own inner classes — domain objects that the MVEL expressions reference at compile time. `TypesAndInferenceAdaptedTest` alone has `Person`, `A`, `B`, `C`, `ScriptHelper228`, `Person228`, `MapWrapper`, `EchoContext`, `AGenericTestClass`, `Address`, and `PersonAddresses`. These had to move into the target TCK classes with names that don't collide with existing inner classes. `B` became `TypesB`. `A` became `TypesA`. `Triangle` became `MiscTriangle` or `OperatorTriangle` depending on the target.

The tricky case was `CoreRegressionAdaptedTest` — its inner classes (`Bz`, `Az`, `MvelContext`, `A221`, `B221`) were still referenced by their fully qualified names in test expressions like `Type.type(CoreRegressionAdaptedTest.Bz.class)`. After deleting the original file, those references became compilation errors. Each needed a local copy in the target TCK class and updated references.

## Final State

Eighteen adapted test files deleted. 5,254 lines removed. Two new TCK classes created. 1,878 TCK tests, zero failures, 357 skipped. The `compat/mvel3/` directory has no adapted test files left.

The remaining work shifts to a different kind of problem: `compat/mvel2/` holds the original MVEL2 test classes that the adapted tests were ported from. Most are 1:1 pairs — both written by Toshiya across PRs #460–#470, the adapted versions being the MVEL3 rewrites. With all adapted tests absorbed, the mvel2 originals are redundant except where they test features MVEL3 hasn't implemented yet: `empty`, `isdef`, `foreach`, projections, `soundslike`. Those become `@Disabled` documentation in `tck/compat/`, and the rest can go.
