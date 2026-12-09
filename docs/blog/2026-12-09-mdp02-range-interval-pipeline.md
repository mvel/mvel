---
layout: post
title: "Threading Range Syntax Through the MVEL3 Pipeline"
date: 2026-12-09
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, ranges, antlr4, transpiler, grammar]
---

# Threading Range Syntax Through the MVEL3 Pipeline

Yesterday's session designed the range/interval feature and built the runtime types — `Range<T>`, `Progression<T>`, the `MvelCollections` slice helper. Today was about threading the syntax through the entire transpilation pipeline: ANTLR grammar, JavaParser AST nodes, visitor converters, and the rewriter that lowers range expressions to actual `Range.closed()` and `Progression.of()` calls.

The interesting part wasn't the boilerplate. It was the ambiguity problems that surfaced when a contextual keyword meets a greedy parser.

## The `step` Keyword Problem

`step` needs to be two things at once: a keyword in `1..10 step 2` and a valid variable name in `int step = 5`. ANTLR4 handles contextual keywords by defining them as lexer tokens and including them in the `identifier` rule. The same pattern MVEL already uses for `in`, `contains`, `matches`.

The problem: ANTLR4's left-recursive expression rule calls `expression(0)` (no precedence restriction) for the right-hand side of the range operator. This lets the InfixOperator rule — which accepts any identifier — consume `step` as an infix operator before the range's optional step clause can match it. `1..10 step 2` parses as `RangeExpression(1, InfixOperatorExpression(10, step, 2))` instead of `RangeExpression(1, 10, step=2)`.

The fix: split `identifier` into two rules. `infixIdentifier` includes everything except `STEP`. `identifier` includes everything including `STEP`. The InfixOperator rule uses `infixIdentifier`. Everywhere else uses `identifier`. Now `step` can't be consumed as an infix operator, but it still works as a variable name, method name, or field name. Clean separation.

## The Float Literal Collision

`1..10` should tokenize as `DECIMAL_LITERAL(1)` `RANGE(..)` `DECIMAL_LITERAL(10)`. But Java's `FLOAT_LITERAL` rule matches `1.` — a trailing-dot double. ANTLR4's longest-match rule picks `FLOAT_LITERAL(1.)` over `DECIMAL_LITERAL(1)`, consuming the first dot. The range tokenizes as `1.` `.` `10`.

I overrode `FLOAT_LITERAL` in the MVEL lexer to require digits after the dot (or a suffix or exponent). `1.` is no longer valid — users write `1.0`. The same approach Kotlin takes. One existing test (`trailingDotDouble`) needed updating, nothing else broke.

## In-Operator Interception

The `in` operator with ranges (`x in 1..10`) requires careful ordering in the rewriter. The standard rewriting pass visits children first, transforming `RangeExpr(1, 10)` into `Range.closed(1, 10)` before the `InfixOperatorExpr` handler runs. By the time it checks whether the right side is a `RangeExpr`, it's already been lowered to a method call.

The fix: intercept the `in` + `RangeExpr` pattern in the `InfixOperatorExpr` case block, before child rewriting. If the operator is `in` and the right side is a `RangeExpr`, handle it directly — rewrite to `Range.closed(1, 10).contains(x)` without visiting the range's children first.

## The Pipeline

![Range expression pipeline](images/range-pipeline.svg)

An MVEL range expression like `1..10 step 2` passes through four pipeline stages. The ANTLR parser recognises the new tokens (`RANGE`, `RANGE_EXCL`, `STEP`, `DOLLAR`) and builds a parse tree. The visitor converter translates that into a `RangeExpr` JavaParser AST node. The rewriter transforms the `RangeExpr` into a `Progression.of(1, 10, 2)` method call — or `Range.closed()` / `Range.closedOpen()` when there's no step.

Bracket slicing (`list[..3]`, `list[2..]`, `list[..]`) is parsed by dedicated grammar rules that handle omitted bounds. The visitor creates `ArrayAccessExpr` with a `RangeExpr` as the index — `RangeExpr` with nullable left/right fields for the omitted bounds. The rewriter lowering for slices (transforming these into `subList()`/`substring()` calls) is Batch 5 — the AST representation is in place, the code generation isn't.

One limitation I deliberately accepted: `list[2.. step 3]` doesn't parse. The inner `expression(0)` before `RANGE` greedily consumes the range token because `step` looks like a valid expression. Users write `list[2..<$ step 3]` instead — explicit end bound. All other slice+step combinations work fine.

## What's Next

Batches 5 and 6 are the experimental slice lowering — transforming bracket-range expressions into `subList()`, `substring()`, and `Arrays.copyOfRange()` calls, with `^n` from-end resolution and `$` end-position arithmetic. The code review flagged one gap: `Range` and `Progression` aren't auto-imported in generated compilation units, so end-to-end `MVEL.map().compile("1..10")` would fail at javac. That's the first thing to fix before the slice rewriter can be tested end-to-end.
