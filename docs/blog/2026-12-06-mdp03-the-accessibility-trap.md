---
layout: post
title: "The Accessibility Trap: When Moving a Test Breaks the Compiler"
date: 2026-12-06
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, testing, java, tck]
series: wip/test-tck-reorg
---

# The Accessibility Trap: When Moving a Test Breaks the Compiler

Continued from [Naming Things: When Your Test Names Are Lying to You](2026-12-06-mdp02-naming-things.md).

The first migration batch extracted the infrastructure and moved `Mvel3InterpreterTest` into 14 TCK categories. That was the proof-of-concept — establishing the pattern that every subsequent batch would follow. This session tackled the next layer: `MVELCompilerTest` and `TypesAndInferenceTest`, plus four standalone test classes scattered across `org.mvel3`.

The mechanical work was straightforward. `MVELCompilerTest` had 30 tests that split cleanly into three groups: map/list/pojo API surface tests, behaviour tests that belonged in existing TCK categories, and custom operator tests. `TypesAndInferenceTest` had 72 methods that fanned out across nine categories — property access, method invocation, type coercion, arithmetic, assignment, cast/conversion, collections, operators, and a batch of `ExpressionAnalyzer` API tests that didn't belong in TCK at all.

![Batch 4 migration flow](images/534-test-migration-flow.svg)

The categorisation was the interesting part. I'd expected `TypesAndInferenceTest` to be primarily type coercion tests — the name says "types and inference." Instead, 15 methods were property access tests, 13 were method invocation tests, and only 4 were actually type coercion. The class was a catch-all, same as `MVELCompilerTest` — whatever test someone wrote, it went into whichever file was open.

## The Accessibility Trap

The surprise came when I moved `MVELPersistenceTest` from `org.mvel3` to `org.mvel3.api`. Every test failed with:

```
Compilation failed: [org.mvel3.api.MVELPersistenceTest.Bar is defined
in an inaccessible class or interface]
```

The class had `public static` inner classes used as POJO contexts — `Foo`, `Bar`, `MyPerson`. They'd worked fine in `org.mvel3` because that's where the MVEL compiler generates its evaluator code. The generated class could see the inner classes because they were in the same package. Move the test to a different package and the generated code can no longer access inner classes of a package-private enclosing class.

The fix was one word: make the test class `public`. But the failure mode is subtle — it's not a compilation error in your test code, it's a compilation error in code generated from your test code. The error message names the inner class with a doubled package prefix (`org.mvel3.api.MVELPersistenceTest.org.mvel3.api.MVELPersistenceTest.Bar`), which makes it look like a bug rather than a visibility issue.

The same problem hit `PojoContextTest` — a new class I created in `org.mvel3.api` with context inner classes migrated from `MVELCompilerTest`. Same fix, same one-word change. It won't hit the TCK test classes in `org.mvel3.tck` because those use `DualModeTest.eval()` with `Map<String, Object>` — they don't pass inner classes as POJO contexts.

## ImmutableCollections and Type Inference

A second gotcha from the migration: `List.of("hello", "world")` returns a `java.util.ImmutableCollections.List12`, which is a package-private class. When MVEL's compiled path infers types from runtime values, it sees `List12` and tries to generate code against it — which fails because `List12` isn't accessible outside `java.util`.

The original tests avoided this by using `compileMapExpression` with explicit type declarations: `types.put("list", Type.type(List.class, "<String>"))`. When I converted them to the `DualModeTest` pattern where types are inferred from the vars map, the inference picked up the concrete runtime type instead of the declared interface.

The fix: `new ArrayList<>(List.of(...))` instead of `List.of(...)`. The `ArrayList` class is public, so type inference works. This is a real MVEL3 quirk that any user passing immutable collections as variables would hit — worth noting but not urgent to fix.

## What's Left

Batch 4 migrated 102 tests and moved 4 standalone classes. The test suite has the same failure profile as before — 9 pre-existing failures, all in compat tests or parser tests, none introduced by the migration. Three intentional duplicate removals (`testTypeCoercion2`, `testJIRA151d`, `testJIRA165b` — exact copies of other methods).

Five batches remain. Batch 5 is the big one — absorbing ~830 compat/mvel3 adapted tests into TCK. That's 38 classes, each following the same conversion pattern: strip the `test` prefix, replace `executeExpression()` with `assertEval()`, add `@ParameterizedTest @EnumSource(ExecutionMode.class)`, delete the source. The pattern is established; the remaining work is volume.
