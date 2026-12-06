---
layout: post
title: "The Interpreter Gap: What 330 Dual-Mode Tests Reveal"
date: 2026-12-06
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, testing, tck, interpreted-mode]
series: wip/test-tck-reorg
---

# The Interpreter Gap: What 330 Dual-Mode Tests Reveal

Continued from [The Accessibility Trap](2026-12-06-mdp03-the-accessibility-trap.md).

The previous batches established the TCK pattern and migrated the hand-written tests. This session hit the bulk: absorbing ~330 adapted compatibility tests — the MVEL2-to-MVEL3 rewrites that Toshiya created across PRs #460–#470 — into the TCK structure.

Ten adapted test classes, each with its own `executeExpression()` helper, its own `createTestMap()`, its own import set. `ArithmeticAdaptedTest` alone had 123 test methods. The plan grouped them into three tasks by domain: arithmetic/comparison/assignment (Task 6, this session), property/control/collections (Task 7), and everything else (Task 8). Task 6 targets six TCK classes.

![Task 6 absorption flow](images/534-task6-absorption-flow.svg)

The mechanical conversion follows the same pattern every time: strip the `test` prefix, swap `@Test` for `@ParameterizedTest @EnumSource(ExecutionMode.class)`, replace `executeExpression(expr, vars)` with `mode.eval(expr, getImports(), vars)`. Where the original asserted equality, `assertEval(mode, expr, vars, expected)` does it in one call. For tests using `executeExpressionWithDefaultVariables()` — which constructs a map with `Foo`, `Order`, `Person`, and other domain objects — each target TCK class gets a static `createTestMap()`.

The interesting discovery was what happened when these tests ran in both modes.

## The Interpreted Mode Surface

MVEL3's COMPILED path transpiles to Java, compiles with javac, and executes bytecode. The INTERPRETED path evaluates the AST directly. I expected them to agree on everything the adapted tests cover — these are basic arithmetic, comparisons, and assignments. They don't.

The power operator (`**`) doesn't exist in INTERPRETED mode. Shift operators (`<<`, `>>`, `>>>`) don't either. Block expressions with `var` declarations and `return` statements aren't evaluated. Cast annotations (`pi#double#`) aren't parsed. String escape sequences (`"\344"`, `"￿"`) come back as literal backslash-character sequences instead of the processed characters. Static method resolution (`Math.ceil`) fails for some patterns.

![Dual-mode coverage gaps](images/534-interpreted-mode-gaps.svg)

Out of 719 TCK tests, 102 skip INTERPRETED mode — roughly 14%. That's not a rounding error. It's a real surface area where the two paths diverge, and the dual-mode parameterisation makes it visible in a way that single-mode tests never could.

Each `assumeTrue(mode != ExecutionMode.INTERPRETED, "reason")` is documented inline. The skip reason isn't "doesn't work" — it's specific: "power operator unsupported", "block expressions not evaluated", "escape sequences returned as literals". These are specification gaps, not bugs. The INTERPRETED path was never designed to cover the full MVEL3 syntax — it handles the simple expression subset that Drools needs for constraint evaluation. The adapted tests happen to exercise the full transpiler surface.

## The Accessibility Trap, Again

The inner-class accessibility issue from Batch 4 resurfaced. `CompileArithmeticIdentifierAdaptedTest` has a `Bag` inner class used as a POJO context. `PrimitiveTypesAdaptedTest` has `FactWithFloat`. Both failed with the same error: `defined in an inaccessible class or interface`. The fix is the same — make the enclosing test class `public`. ArithmeticTest and TypeCoercionTest both needed it.

This is now a pattern worth calling out explicitly: any TCK class that declares inner types used as POJO contexts in MVEL expressions must be `public`. Package-private test classes work fine for tests that only evaluate string expressions, but the moment the generated evaluator code needs to access an inner type, the access check fails. Three classes hit this across two batches.

## What Remains

Task 6 is complete — 10 adapted classes absorbed, originals deleted, 719 TCK tests green. Tasks 7 and 8 cover the remaining ~500 adapted tests: property access, control flow, collections, method resolution, imports, strings, functions, mutations, regex, projections, and the miscellaneous/regression catch-all classes. The conversion pattern is proven and mechanical. The interesting work is what the dual-mode runs reveal about INTERPRETED mode's actual coverage.
