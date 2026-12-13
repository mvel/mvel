---
layout: post
title: "Clearing the Queue — When 'Won't Fix' Is the Right Answer"
date: 2026-12-13
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, operators, with-statement, transpiler, optimisation]
---

# Clearing the Queue — When "Won't Fix" Is the Right Answer

The MVEL3 backlog has a long tail of MVEL2 compatibility items — features that existed in the old runtime and got carried forward as skipped tests or known limitations. Today's session worked through four of them. Two needed fixing. Two needed closing.

## The operators that never should have been

`<<<` (unsigned left shift) has been sitting in the Known Limitations section of CLAUDE.md since the project started. The issue description said "would need grammar extension and transpilation to `Integer.rotateLeft` or equivalent." I'd never questioned it.

Turns out, "unsigned left shift" is a contradiction in terms. Left shift is identical for signed and unsigned values — it's right shift where sign extension vs zero fill creates the distinction. That's why `>>>` exists in Java and `<<<` doesn't. Neither Kotlin (`shl`/`shr`/`ushr`) nor Ceylon (`leftLogicalShift`/`rightLogicalShift`/`rightArithmeticShift`) implements one either. The only meaningful interpretation — rotate left — is too niche for operator syntax. `Integer.rotateLeft()` is there if someone needs it.

The chained-or operator (`chor`) was similar. MVEL2's `a or b or c` collapsed to the first truthy value. MVEL3's elvis operator (`a ?: b ?: c`) already does exactly that — same semantics, different spelling.

Both got closed as "not planned" with rationale comments in `Mvel2UnportedTest` explaining the cross-language reasoning.

## The `with` statement that already worked (mostly)

Issue #506 said the `with` statement only accepted bare identifiers, not dotted expressions like `with (foo.bar) { ... }`. The grammar had already been updated to accept `expression` — the issue description was stale. The transpiler had code for non-NameExpr targets too, creating temp vars (`var __with1 = foo.bar;`).

What was actually broken: the interpreter ignored the target entirely. `visitWithStatement` just visited the body statements against the current scope — the `with` target had no effect at all. We added `withTarget` tracking to the interpreter so bare-name assignments resolve as property sets, bare-name reads resolve as property gets, and unscoped method calls dispatch on the target.

The transpiler had a subtler bug. When the target wasn't a simple name, it called `calculateResolvedType()` on the expression, which StackOverflowed. The root cause was a circular dependency: `var __with1 = foo.bar;` with `var` type triggered the solver to resolve the initialiser, which walked the AST and hit `__with1` references in the rewritten body, which tried to resolve `var` again. The fix: resolve the target type while it's still connected to the AST (before `replace` disconnects it), then declare the temp var with an explicit type instead of `var`.

## Block-level context writeback

The last item was an optimisation I'd deferred. The compiled transpiler wraps every assignment to a context variable with `__context.put("x", x = 5)` — one hash table insert per assignment. In a loop doing `x += 1` a thousand times, that's a thousand puts where one suffices.

The writeback only needs to happen at the method boundary — no one observes the context map mid-evaluation. The fix wraps the method body in `try/finally`, with a single batch of `__context.put()` calls in the `finally` block. The rewriter tracks which context vars are assigned (`modifiedContextVars`) and skips per-assignment wrapping for those in block mode. Expression mode and new-variable handling keep inline writeback since they need the value to flow through.

The session touched four different parts of the codebase — grammar, interpreter, transpiler, and compiler — but each change was scoped and tested independently. 3483 tests green across all four issues.
