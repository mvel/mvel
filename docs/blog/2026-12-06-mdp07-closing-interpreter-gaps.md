---
layout: post
title: "Closing the Interpreter Gaps"
date: 2026-12-06
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, interpreter, tck, antlr4, grammar]
series: issue-535-close-interpreted-mode-gaps
---

# Closing the Interpreter Gaps

Yesterday's TCK reorganisation surfaced 357 tests skipping INTERPRETED mode. Today I set out to close those gaps. The result: 118 tests unlocked, pushing dual-mode parity from 81% to 87%.

The surprise was what the biggest gap turned out to be.

## The linchpin was a grammar rule

Issue #544 — block statements — accounted for roughly 125 of the 357 skipped tests. The skip messages said things like "block with var/return not supported" and "block with if/return not supported," which made it sound like the interpreter lacked control flow, variable declarations, and return handling.

It didn't. The visitor code for all of those — `visitBlock`, `visitStatement`, `visitLocalVariableDeclaration`, `handleIfStatement`, `handleForStatement`, the whole lot — was already written and complete. What was missing was a way to reach it.

The ANTLR4 grammar's `mvelStart` rule had two alternatives:

```antlr
mvelStart
    : mvelExpression SEMI? EOF
    | block EOF
    ;
```

The `block` rule requires braces: `'{' blockStatement* '}'`. But MVEL block expressions — `var a = "foo"; return a;` — have no braces. ANTLR4 tried the expression alternative, choked on `var`, and threw a parse error. The visitor code was never reached.

The fix was one line in the grammar:

```antlr
mvelStart
    : mvelExpression SEMI? EOF
    | block EOF
    | blockStatement+ EOF
    ;
```

With `visitMvelStart` updated to iterate the new alternative, 65 block tests started passing immediately. The other 37 "block" tests failed on secondary issues — import resolution, cast annotations, array operations — that had been invisible behind the parse failure. I re-tagged those to their actual root causes so future work targets the real gaps.

## The easy wins

Four categories were surgical fixes in existing code:

**Shift operators** (`<<`, `>>`, `>>>`) — three missing switch cases in `visitBinaryOperatorExpression` plus three `ArithmeticOps` methods. The twist: shift operators are parsed as separate tokens (`'<' '<'`), so the operator extraction logic needed to concatenate children between expressions rather than reading a single child.

**Power operator** (`**`) — a new `visitPowerExpression` method. `**` has its own grammar rule (`PowerExpression`, not `BinaryOperatorExpression`), so it needed a dedicated visitor rather than another switch case. Always returns `Double` to match the compiled path.

**Escape sequences** — `unescapeJavaString` handled `\n`, `\t`, `\r` and friends but not octal (`\344`) or unicode (`￿`). The octal parsing needed Java's three-digit rule: leading digits 0–3 consume up to three octals, leading digits 4–7 consume at most two. `\777` becomes `?7` (octal 77 = `?` followed by literal `7`), not `ǿ` (octal 777).

**Array `.length` and 2D arrays** — Java arrays don't expose `.length` through reflection. `ReflectivePropertyResolver` needed an explicit `isArray()` check using `java.lang.reflect.Array.getLength()`. For 2D arrays, `visitObjectCreationExpression` needed recursive handling of nested `arrayInitializer` nodes.

## The medium fixes

**Wildcard imports** — `EvalContext.resolveClass` only matched exact imports (`java.util.HashMap`). Wildcard imports (`java.util.*`) need `Class.forName(packagePrefix + simpleName)`. This unblocked 15 import tests, though 8 remain for deeper issues: `.class` literals, inner class resolution, and nested enum constants.

**`#type#` cast annotation** — MVEL's inline cast syntax (`pi#double# * hour`) had a grammar rule (`InlineCastExpression`) but no visitor method. The implementation needed String-to-Number coercion for cases where a string variable like `pi` is cast to `double`.

**Static method resolution** — `Math.sin(1)` was failing because `MethodInvoker.invokeStatic` didn't handle numeric widening: `Integer` doesn't satisfy `double` through `isAssignableFrom`. The fix was a two-pass resolution — exact match first, numeric widening second — with argument coercion for reflective invocation. Getting the pass order right matters: without it, `String.valueOf(Integer.MAX_VALUE)` matched `valueOf(double)` before `valueOf(int)`, returning `2.147483647E9` instead of `2147483647`.

**Null argument dispatch** — `base.readBack(null)` failed because `findMethod` mapped null arguments to `Object.class`, then `isAssignable` rejected `String.class.isAssignableFrom(Object.class)`. Null can be passed to any reference parameter — the fix allows `Object.class` sentinel values through for non-primitive parameters.

![Gap closure by category](images/interpreter-gap-categories.svg)

## What remains

The 238 remaining skips are a different category of work. Many are COMPILED-only skips (things the compiled path doesn't support yet). The INTERPRETED-specific gaps that remain are architectural:

- **Function definitions** (~18 tests) — MVEL `def foo() {...}` requires a function registry the interpreter doesn't have
- **Projections** (~18 tests) — MVEL collection projection syntax `(item in list)` needs its own visitor
- **Map-to-POJO cast coercion** — casting a `Map` to a POJO type should construct the POJO from map entries
- **.class literals, inner classes, nested enums** — deeper type resolution

Each of those is a new interpreter subsystem, not a missing switch case. The easy surface area is closed.
