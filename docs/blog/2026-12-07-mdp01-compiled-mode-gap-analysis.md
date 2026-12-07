---
layout: post
title: "The Compiled Mode Gap Analysis"
date: 2026-12-07
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [transpiler, compiled-mode, design, architecture]
series: issue-552-close-compiled-mode-gaps
---

# The Compiled Mode Gap Analysis

After closing the interpreted mode gaps across three epics (#535, #548, #549-551), the TCK suite had 191 skips remaining. All of them in COMPILED mode — tests that pass when the interpreter runs the MVEL expression directly, but fail when the transpiler converts it to Java and compiles via javac.

191 is a large number. I needed to understand whether it was 191 distinct problems or a smaller set of root causes with many test manifestations.

## The Dominant Gap

I brought Claude in to research the transpiler architecture while I categorised the test skips by their `assumeTrue` messages. The search turned up 104 `assumeTrue` conditional skips and 87 `@Disabled` annotations. Of the disabled tests, roughly 38 are deliberate won't-port decisions — MVEL2 features like `def`, `isdef`, `soundslike`, and `.class` literals that MVEL3 intentionally doesn't support.

The categorisation revealed that a single root cause accounts for nearly half the assumeTrue skips: **statement blocks**. Around 45 tests fail because the transpiler can't handle multi-statement expressions like `{ x = 1; y = x + 1; y }`.

The interesting part: the transpiler already has the machinery for this. `MVELTranspiler.transpileContent()` branches on `ContentType.BLOCK` at line 109, wraps the input in braces, and parses it as a `BlockStmt`. The parsing works. But then three things are missing downstream. First, there's no return injection — the last expression needs to become a `return` statement, and the code for this exists at lines 215-229 but is commented out. Second, the rewriter doesn't track which variables were modified during the block for write-back to the map context. Third, variable scoping across statements within the block isn't wired up.

Commented-out code that almost works is the best kind of gap to find. It means someone designed the solution and got partway through implementing it.

## The Lambda Surprise

The second-largest category looked like it would be "block-body lambdas" — `(x) -> { return x + 1; }` failing in compiled mode. Claude dug into `DualModeTest` and found something broader: `assertEvalLambda()` unconditionally skips ALL lambdas in COMPILED mode, not just block-body ones. Even simple expression lambdas like `list.stream().map(x -> x + 1)` are skipped.

The root cause is type erasure in the map context. When variables come from `Map<String, Object>`, `map.get("list")` returns `Object`. The JavaParser symbol solver can't infer that it's a `List<Integer>`, so lambda parameter types are unresolvable. The rewriter has zero lambda-specific logic — no `LambdaExpr` handling at all.

This is fundamentally harder than the statement block gap. Statement blocks need plumbing — the architecture supports them, the code is half-written. Lambda type inference needs the transpiler to propagate type information from the builder API's declarations down through stream chains and into lambda parameter positions.

## The Misdiagnosed Root Cause

We ran a design review against the initial spec, and it caught a material error. I'd attributed 6 `@Disabled` BigDecimal tests to a classpath issue — `NoClassDefFoundError` for classes like `OperatorDescriptor` and `DECIMAL128`. The review showed this was actually two distinct problems masquerading as one.

Four of those tests fail with "Unsolved symbol DECIMAL128" — `java.math.MathContext.DECIMAL128` is a fully-qualified class name that the type solver can't resolve. Same root cause as the other FQCN failures. The remaining three fail because generated evaluator code references `OperatorDescriptor` and `SourcePositionMap` at runtime — classes that are in `mvel3-core` itself, not missing dependencies. The generated code is loaded via `defineHiddenClass()`, and the hidden class can't see MVEL3 internals. Generated evaluator bytecode shouldn't reference transpiler internals at all.

Without the review, I'd have spent time looking for a dependency to add. The fix is in the generated output, not the classpath.

![Epic decomposition by root cause](images/compiled-mode-gap-decomposition.svg)

## Eight Root Causes, Dependency-Ordered

The analysis produced 8 child issues, ordered so each builds on what came before:

**Foundation (independent):** Statement blocks (~45), FQCN resolution (~16), hidden-class visibility (~3). These share no code paths and can be worked in any order, though statement blocks go first because they're the highest count with the most scaffolding already in place.

**Type inference chain:** Internal JDK types (~11) feeds into lambda type inference (~27), which feeds into method references (~7). The JDK type issue — `List.of(1,2,3)` resolving to `ImmutableCollections$ListN` instead of `List` — needs fixing before lambdas, because some lambda tests fail on both problems simultaneously.

**Isolated fixes:** Null-safe `!.` operator (4 tests, rewriter code exists) and miscellaneous gaps (~8 tests).

## The Lambda Strategy Decision

For lambda type inference, I decided on type propagation from `TranspilerContext` declarations rather than pure cast injection. When a user declares `list` as `List<Integer>` via the builder API, the transpiler generates `((List<Integer>) map.get("list"))` — a typed cast at the extraction point. Undeclared types fail at compile time with a clear error.

The alternative was runtime cast injection — generate casts without type information and let `ClassCastException` surface mismatches at runtime. That contradicts the whole point of transpiling to Java. MVEL3 compiles specifically to get compile-time type safety. Losing that for the hardest case would be an odd trade.

The constraint is that users must declare variable types when using lambdas in map context. POJO context doesn't have this problem — types come from getters. For Drools, where MVEL3 ultimately lives, variable types are always declared in the rule definitions, so this constraint costs nothing in practice.

## What's Next

Statement blocks first. The commented-out return injection code, the `declaredVars` set that already tracks block-local variables in the rewriter, and the `repopulateMapBlock` template that shows how map write-back works — all the pieces exist. The job is assembly, not invention.
