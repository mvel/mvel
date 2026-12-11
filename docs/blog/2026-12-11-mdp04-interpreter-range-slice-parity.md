---
layout: post
title: "Closing the Interpreter Gap: Ranges and Slices"
date: 2026-12-11
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [interpreter, range, slice, parity]
---

# Closing the Interpreter Gap: Ranges and Slices

MVEL3 has two execution paths: compiled (transpile to Java, compile via javac, run bytecode) and interpreted (walk the ANTLR parse tree directly). The compiled path got range and slice support back when #606 landed — `1..10`, `list[1..3]`, `list[^1]`, `x in 1..10`. The interpreter got none of it.

The TCK tests told the story clearly. Twelve runtime tests restricted to `COMPILED` mode, each one a feature the interpreter couldn't handle. Standalone ranges returned raw integers instead of `Range` objects. The `in` operator threw "Unsupported infix operator." Slicing just crashed.

## The Index-Target Problem

Most of the work was straightforward — add visitor methods that call the same runtime types (`Range.closed()`, `Progression.of()`, `MvelCollections.slice()`) the compiled path generates code for. But `^n` (from-end) and `$` (end-position) posed an interesting problem.

In the compiled path, the rewriter resolves these at transpile time — it knows the target and rewrites `^1` to `target.size() - 1` in the generated Java. The interpreter doesn't have that luxury. It evaluates expressions bottom-up. When `visitFromEndExpression` runs, it has no idea what collection it's indexing into.

The solution: thread the indexing target through `EvalContext`. Before evaluating an index expression inside brackets, the visitor sets `evalContext.setIndexTarget(target)`. Then `visitEndPositionExpression` returns `target.size()` and `visitFromEndExpression` returns `target.size() - n` as plain integers. This matters because `$ - 1` is parsed as a binary subtraction — if `$` returns a real number, the arithmetic works automatically with no special-casing needed. A `try/finally` clears the target after each index evaluation.

![Interpreter range/slice dispatch flow](images/613-interpreter-range-slice.svg)

## What the Visitor Handles

Ten visitor methods cover the full range of syntax the grammar already parses:

| Expression | Visitor | Result |
|---|---|---|
| `1..10` | `visitRangeExpression` | `Range.closed(1, 10)` |
| `1..<10` | `visitRangeExclExpression` | `Range.closedOpen(1, 10)` |
| `1..10 step 2` | `visitRangeExpression` | `Progression.of(1, 10, 2)` |
| `x in 1..10` | `visitInfixOperatorExpression` | `range.contains(x)` |
| `list[1..3]` | `visitSquareBracketExpression` | `subList(1, 4)` |
| `list[..3]` | `visitSlicePrefixExpression` | `subList(0, 4)` |
| `list[2..]` | `visitSlicePostfixExpression` | `subList(2, size)` |
| `list[..]` | `visitSliceFullExpression` | `new ArrayList<>(list)` |
| `list[^1]` | `visitFromEndExpression` | `size - 1` |
| `list[$-1]` | `visitEndPositionExpression` + binary op | `size - 1` |

The `performSlice` helper centralises the lowering logic — four slice visitors plus the range-index path in `visitSquareBracketExpression` all delegate to it. It handles lists (via `subList`), strings (via `substring`), and arrays (via `System.arraycopy`), with step support routing to `MvelCollections.slice()`.

## Review Catches

A fresh-eyes code review caught three real issues. Primitive array slicing was casting to `Object[]`, which would blow up on `int[]`. The indexed assignment path (`list[^1] = value`) wasn't threading the index target, so from-end writes would fail. And `sizeOf` was throwing a raw `IllegalArgumentException` instead of an `InterpreterException` with source location. All fixed before merge.

The review also flagged that stepped ranges inside explicit-endpoint brackets (`list[1..10 step 2]`) produce a `Progression` that the bracket visitor doesn't handle. The grammar parses it; the visitor doesn't dispatch it. That's a known limitation — no TCK test exists for it in either mode.

## Result

All twelve runtime TCK tests now pass for both COMPILED and INTERPRETED. The full suite stays green at 3061 tests. The interpreter and compiler produce identical results for every range and slice expression the TCK covers.

The interpreter gap keeps shrinking. Each parity issue closed means fewer surprises for users who switch between evaluation modes — or for Drools, which uses both paths depending on context.
