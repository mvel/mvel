---
layout: post
title: "Completing the Slice Vocabulary"
date: 2026-12-13
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, slices, assignment, transpiler, interpreter]
---

# Completing the Slice Vocabulary

MVEL3 already had slice reads — `list[1..3]` returns a sublist. But a language that lets you read a range but not write to it is a half-finished vocabulary. Issue #614 closes that gap: `list[1..3] = [10, 20, 30]` now replaces the elements at positions 1 through 3 with the provided values.

The read path was already well-factored. `rewriteSliceAccess` in the transpiler handles all the bound variants — omitted start, omitted end, from-end (`^2`), inclusive vs exclusive — and computes begin/end indices using `resolveSliceBound` and `inclusiveEndIndex`. The interpreter mirrors this with `performSlice`. The question was where to intercept for writes, and what Java to emit.

For the transpiler, the assignment path in `processAssignExpr` already handles `list[i] = value` by emitting `list.set(i, value)`. When the index is a `RangeExpr` instead of a scalar, we now branch into `rewriteSliceAssign`, which reuses the same bound-resolution helpers and emits `MvelCollections.sliceAssign(list, begin, end, values)`. The utility does `subList(begin, end).clear(); addAll(begin, values)` — the standard Java idiom for range replacement — and returns the assigned values so the expression works in chained assignment position.

The interpreter needed more wiring. `handleIndexedAssignment` already handled `SquareBracketExpressionContext` for single-index writes, but `list[1..3]` evaluates the index to a `Range` object, not a `Number`. Adding a `Range` check there covers the both-bounds case. The other slice variants — `list[..3]`, `list[2..]`, `list[..]`, `list[1..<3]` — each have their own ANTLR context types (`SlicePrefixExpressionContext`, etc.) that weren't routed through `handleAssignment` at all. Those each needed their own clause, with `evalContext.setIndexTarget(target)` set before evaluating bounds — without it, from-end expressions like `^2` can't resolve against the target's size.

One thing I appreciated about this feature: the design question was genuinely simple but the implementation surface was wide. Five different ANTLR parse contexts, two execution modes (compiled and interpreted), and several bound variants (inclusive, exclusive, omitted, from-end) all had to be handled consistently. The existing slice read infrastructure made this tractable — the bound-resolution code was already correct, so the write path only needed to call it.

The whole feature lands in 184 lines across four source files and seven TCK tests covering both modes.
