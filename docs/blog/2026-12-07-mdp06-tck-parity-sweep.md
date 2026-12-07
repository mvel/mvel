---
layout: post
title: "The Parity Sweep"
date: 2026-12-07
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [transpiler, compiled-mode, parity, testing]
series: issue-563-void-foreach-return
---

# The Parity Sweep

I started this session wanting to know how many tests were still skipped
and why. The answer was 197 — but the interesting part was what that
number was actually made of.

About 109 are non-TCK (the legacy JavaCC parser, mostly). Another 46 or
so are by-design: MVEL2 operators like `soundslike` and `isdef` that
MVEL3 intentionally doesn't port, or Java semantics differences like
null relational comparisons throwing NPE instead of returning false.
Those aren't bugs — they're policy decisions.

That left roughly 40 tests that *should* pass but didn't. I filed seven
new issues to cover the ones that had no tracking (#567–#574), then
started working through the whole list.

![Three code fixes and their positions in the compilation pipeline](images/563-574-parity-sweep.svg)

## Three fixes that mattered

**Void return handling.** `list.forEach(x -> result.add(...))` was being
wrapped in `return list.forEach(...)` by the compilation pipeline. javac
rightfully rejects that — void can't be converted to Object. The fix
adds a `fixVoidReturns` pass in `MVELCompiler` that detects void
expressions via the symbol solver's `calculateResolvedType()` and splits
them into `expr; return null;`. The same logic also got a guard inside
`injectBlockReturn` for the block-content path.

**Lambda body type resolution.** Block-body lambdas with if/else
branches — `x -> { if (x > 0) { return x; } else { return -x; } }` —
caused an NPE deep in javaparser-mvel's `TypeExtractor.resolveLambda()`.
The type inference for branching return paths produces a null type that
`InferenceContext.placeInferenceVariables` doesn't handle. Rather than
patching the fork, I broadened the catch blocks in
`MVELToJavaRewriter` — both in scope type resolution and
`maybeCoerceArguments` — to treat resolution failures as "leave it for
javac." javac does its own type inference and handles these cases fine.

**Implicit variable creation.** MVEL lets you write `y = x * 2` without
declaring `y`. The interpreter creates it on the fly. The compiled path
generates `y = x * 2;` as an `AssignExpr`, but javac doesn't know what
`y` is. The fix detects undeclared names on the left side of simple
assignments in `processAssignExpr` and converts them to
`var y = x * 2;`. Three guards keep it from over-firing: only simple
`=` assignments (not `+=`), only when the parent is an `ExpressionStmt`
(not inside a `return`), and not inside a `with` block where the name is
a property, not a variable.

## The stale-skip discovery

The more interesting finding: nine of the twelve issues I "fixed" needed
no code changes at all. The `@Disabled` and `assumeTrue` annotations
were stale — the underlying issues had already been resolved by earlier
work or dependency updates. `String::toUpperCase` overload resolution,
`for (int x : list)` type inference, `for (var x : list)`, bracket
indexing, FQCN resolution for `BigDecimal.valueOf()`, enum constants on
interfaces — all passing. The skip annotations were just never removed.

This is a thing that accumulates silently. Each `@Disabled` was correct
when written. Nobody re-runs disabled tests to check if they've been
unblocked. The gap between "fixed" and "enabled" grows until someone
does a sweep. That sweep took the skip count from 197 to 170.

## What's left

Of the remaining 170 skips, about 15 are genuinely fixable:
nested list literals (parse error), mutable list guarantees, FQCN with
`var` in list literals, map context generic erasure, static method
override resolution, BigNumber null-safe comparison, and the external
JAR classloader. The rest are either non-TCK or by-design.

The post-increment issue is an unexpected find: `{ int y = x++; y + x; }`
returns 10 instead of 11 in COMPILED mode. That's a pre-existing bug
that was masked by the implicit-variable skip — `x++` doesn't propagate
the incremented value correctly in block context. Worth its own issue.
