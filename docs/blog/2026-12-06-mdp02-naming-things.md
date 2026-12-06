---
layout: post
title: "Naming Things: When Your Test Names Are Lying to You"
date: 2026-12-06
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, testing, architecture, tck]
series: wip/test-tck-reorg
---

# Naming Things: When Your Test Names Are Lying to You

I started the session wanting to rename one class. I ended it redesigning the entire test architecture.

The trigger was `Mvel3InterpreterTest` — the class name that had been bothering me. MVEL3 transpiles to Java and compiles to bytecode. We don't have an interpreter in the traditional sense. So why is the main test class called "interpreter test"? And why is it the only class that runs both COMPILED and INTERPRETED modes, while `MVELCompilerTest` only runs compiled?

That question pulled a thread.

## The Audit

I asked Claude to audit all 141 test files. The findings were worse than I expected. Across roughly 2,600 tests, only about 130 ran in both execution modes. The rest — including the class literally named `MVELCompilerTest` — ran compiled-only.

But the real insight came from looking at what the tests actually *do*, not what they're *called*. There are only two assertion patterns in the entire codebase:

1. **Source assertion** — feed an MVEL expression in, check the generated Java source comes out right. This genuinely tests the transpiler.

2. **Behaviour assertion** — feed an MVEL expression in, evaluate it, check the result. This tests expression semantics.

Everything labelled "compiler test" or "interpreter test" is pattern 2. They're not testing compilation or interpretation — they're testing that `x + 1` returns `2`. The names are lying about what the tests do.

The transpiler tests? Those are honestly named. `MVELTranspilerTest` checks generated source code. It tests a pipeline stage. That's correct.

## The Compat Problem

Then there's the compat layer. Toshiya ported the MVEL2 test suite in six PRs (#460–#470). For each class — `ArithmeticTests`, `ComparisonTests`, etc. — he created two copies: the original MVEL2 version running through a 220-line API shim, and a hand-adapted MVEL3 version using native syntax. Same expressions, same coverage, two copies, two API surfaces. The mvel2 versions use JUnit 3 patterns (`extends Assert`). The adapted versions use JUnit 5 and AssertJ. Both run compiled-only.

The compat tests served their purpose — proving MVEL3 could handle the same expressions as MVEL2. But once the adapted versions exist, the originals are reference copies with a maintenance-heavy shim nobody wants to touch.

## The Design

The target architecture is TCK-style: tests organised by specification area, not by where they came from. `ArithmeticTest`, `StringTest`, `CollectionTest`, `ControlFlowTest`, `OperatorTest` — 14 categories total. Every behaviour test runs both COMPILED and INTERPRETED through a shared `DualModeTest` interface.

![TCK test architecture](images/tck-architecture.svg)

The `ExecutionMode` enum that was trapped inside `Mvel3InterpreterTest` gets extracted to `org.mvel3.test.ExecutionMode`. Any test class implements `DualModeTest` and gets dual-mode parameterisation for free.

Compat tests get absorbed into their natural categories. `ArithmeticAdaptedTest` becomes part of `ArithmeticTest`. Expressions that use MVEL2 syntax get rewritten to MVEL3. No tests deleted — duplicates stay until a later dedup pass confirms 100% overlap.

MVEL2 features that aren't ported yet — `empty` operator, `isdef` — go into `tck.compat/` as `@Disabled` tests. Living documentation of the feature gap. When someone implements `empty`, the tests are already there waiting.

## What's Already There

I expected the porting audit to surface features we'd need to implement before the test reorg. Instead, I discovered we already have more than I thought. `with`/`modify`/compact mutation blocks — full pipeline, grammar to interpreter. `!.` null-safe navigation — same. Both work in interpreted mode; compiled mode skips some edge cases but the transpiler generates correct Java. These aren't missing features — they're missing test coverage in one execution path.

The only genuinely unimplemented features are `empty` (syntactic sugar for null-or-empty checks) and `isdef` (variable existence check — which doesn't even make sense when MVEL3 resolves variables statically at compile time).

## First Migration

I built the infrastructure — `ExecutionMode`, `DualModeTest` — and migrated all of `Mvel3InterpreterTest` into 14 TCK category classes. A Python script handled the mechanical split (130+ methods across 14 files, with signature adaptation). 464 dual-mode tests pass, 2 pre-existing errors from fully-qualified class name resolution in compiled mode.

The original `Mvel3InterpreterTest` is deleted. Five more batches of migration remain, absorbing `MVELCompilerTest`, the standalone tests, and all ~1,600 compat tests.

## The Naming Lesson

The whole session started because a name was wrong. `Mvel3InterpreterTest` was testing expression behaviour, not interpreter internals. `MVELCompilerTest` was testing expression behaviour, not compilation. The names made the architecture invisible — you couldn't see that these were the same kind of test, running different execution paths, without reading the code.

Naming things isn't about labels. It's about whether the name helps or hurts the next person's understanding of the structure. A test suite organised by "where the code came from" (interpreter, compiler, compat/mvel2, compat/mvel3) is a test suite organised by accident. A test suite organised by "what it verifies" (arithmetic, control flow, type coercion) is one you can reason about.
