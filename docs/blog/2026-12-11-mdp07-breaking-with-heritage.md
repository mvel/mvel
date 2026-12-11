---
layout: post
title: "Breaking with Heritage"
date: 2026-12-11
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [language-design, null-safety, operators, grammar]
---

# Breaking with Heritage

MVEL2 used `!.` for null-safe navigation — inherited from Drools, where `!` already carried "assertion" connotations. It worked, but it was wrong. Every modern language that added null-safe navigation chose `?.` — Kotlin, Swift, C#, TypeScript, Groovy. When a developer sees `?.`, they know what it does without reading the docs. When they see `!.`, they guess "not-dot?" and reach for the manual.

MVEL3 is pre-release. No backward compatibility obligation. If I'm going to break this convention, now is the only time it's free.

## The switch

The grammar change is small — rename `EXCL_DOT` to `QUESTION_DOT` in the lexer, swap the token reference in the parser rule. The AST nodes (`NullSafeFieldAccessExpr`, `NullSafeMethodCallExpr`) stay the same — they represent the semantics, not the syntax. The interpreter doesn't care which character triggered the visitor. Twenty-odd test strings needed updating from `!.` to `?.`, and the `MVELPrintVisitor` needed its output strings changed.

What's interesting is what didn't need to change. The rewriter that lowers `$p?.name` to `$p != null ? $p.getName() : null` is entirely AST-driven — it matches on `NullSafeFieldAccessExpr`, not on lexer tokens. The visitor that converts ANTLR parse trees to JavaParser AST nodes dispatches on the grammar rule label (`#NullSafeExpression`), which I kept. So the transpilation pipeline didn't notice the difference.

## Elvis enters

With `?.` handling null-safe navigation, adding `?:` as the elvis operator was the natural next step. The pattern `name != null ? name : "unknown"` appears constantly in rules code. `name ?: "unknown"` says the same thing in five characters.

The grammar needed a new lexer token (`ELVIS : '?:'`) and a new expression rule between logical OR and ternary — right-associative, so `a ?: b ?: c` chains naturally as `a ?: (b ?: c)`.

ANTLR's maximal munch handles the potential conflict with ternary. When the lexer sees `?:` together, it picks `ELVIS` (2 chars) over `QUESTION` (1 char). When it sees `? b :` with an expression between, it picks `QUESTION` and later `COLON` as separate tokens. No ambiguity.

The interpreter implementation is four lines — evaluate the left side, return it if non-null, otherwise evaluate the right. Short-circuit: the right side is never evaluated when the left is non-null. The transpiler lowers `a ?: b` to `a != null ? a : b` — a straightforward ternary.

## The precedence trap

The interesting bug surfaced when combining elvis with null-safe: `$p?.name ?: "default"`.

The visitor builds the AST bottom-up. First, `$p?.name` becomes a `NullSafeFieldAccessExpr`. Then the elvis lowering wraps it: `NullSafeFieldAccessExpr != null ? NullSafeFieldAccessExpr : "default"`. Later, the rewriter expands the `NullSafeFieldAccessExpr` to a `ConditionalExpr` (`$p != null ? $p.getName() : null`). The AST is correct at every stage.

But when JavaParser prints it, the `ConditionalExpr` ends up as the left operand of a `BinaryExpr` (`!= null`). The ternary operator has the lowest precedence of any expression, so it needs parentheses in that position. JavaParser's pretty printer doesn't add them.

![Elvis operator lowering — simple and compound cases](images/elvis-lowering.svg)

Without parens, `$p != null ? $p.getName() : null != null ? ... : "default"` is parsed by javac as `$p != null ? $p.getName() : (null != null ? ... : "default")`. The null check on the name result disappears entirely — if `$p.getName()` returns null, the original expression should return `"default"`, but the flattened version returns null.

The fix: wrap the left operand in `EnclosedExpr` when it's a `NullSafeFieldAccessExpr` or `NullSafeMethodCallExpr` — the two AST types that the rewriter will expand to ternary. After expansion, the `EnclosedExpr` preserves the parentheses in the printed output. Simple names like `name ?: "default"` are unaffected — no redundant parens.

This is a JavaParser limitation, not an MVEL one. The printer should handle precedence when a `ConditionalExpr` appears inside a higher-precedence context. But fixing the printer is a cross-repo change in the javaparser-mvel fork — the `EnclosedExpr` workaround is correct and targeted.

## What `!.` becomes

With `?.` taking over null-safe navigation, `!.` is now free. The natural repurposing: non-null assertion. `name!.length()` would mean "I know `name` is not null — assert it at runtime and access `.length()` without a null check." Kotlin uses `!!.` for this; TypeScript uses `!.`. That's a separate issue, but the namespace is now clear.
