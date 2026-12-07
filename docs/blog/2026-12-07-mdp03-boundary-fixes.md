---
layout: post
title: "Five Boundary Fixes"
date: 2026-12-07
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [transpiler, interpreter, type-inference, fqcn, block-mode]
series: issue-552-close-compiled-mode-gaps
---

# Five Boundary Fixes

Continuing the [compiled mode gap closure](2026-12-07-mdp01-compiled-mode-gap-analysis.md). Five issues landed today, all children of #552. The pattern that emerged: the transpiler's core machinery — the rewriter, the return injector, the variable analyser — already does the right thing for the common cases. What breaks is what happens at the boundaries.

## ClassRef Leaking Through Value Boundaries (#553)

The interpreter's `ClassRef` wrapper, introduced in #548 to disambiguate class references from `Class<?>` instances, leaked as a raw record when used as a method argument or stored in a variable. `evaluate()` unwraps it at the top level, and `visitMemberReferenceExpression` unwraps it for dot-chain dispatch, but `evaluateArguments` and `handleAssignment` passed it through raw. A method receiving `ClassRef("Foo")` instead of `Class<Foo>` couldn't match its signature.

The fix is a single `unwrapClassRef()` helper called at three value boundaries: argument evaluation, assignment, and local variable declaration. The interesting part is that `evaluate()` already masked the bug for simple return cases — `var x = Triangle.Foo; return x;` passed because the top-level unwrap caught it. The leak only surfaced when the ClassRef was used before reaching the top level.

## Block Transpilation — Three Bugs in One (#554)

The issue claimed ~45 tests. The actual count was 6 — the rest were unrelated features (lambdas, method references, null-safe operators) sharing the same test classes.

Three distinct bugs:

**Double-brace nesting.** MVEL block content like `{ x += 5; x; }` gets wrapped by `parseBlock("{" + content + "}")` into `{{ x += 5; x; }}`. After `EvalPre` prepends variable declarations, the method body is `{ Integer x = ...; { x += 5; x; } }`. The inner block is a plain `BlockStmt` — `injectBlockReturn` only saw the outer block's last statement (the inner block itself) and appended `return null` after it. The `x;` inside remained a bare expression — invalid Java.

The fix: `injectBlockReturn` now flattens a trailing `BlockStmt` by inlining its statements into the parent before processing. This preserves the semantics (the statements were always going to execute in sequence) while giving the return injector a flat list to work with.

**Unreachable code.** `{ return 99; x.add(2); }` — javac rejects statements after `return`. `stripUnreachable()` walks blocks recursively and removes statements following any `return` or `throw`.

**Empty block detection.** `{ }` has no semicolons, so `containsBlockSemicolon()` routed it to EXPRESSION mode where `{` is invalid syntax. The fix adds brace-wrapper detection.

A design decision also landed here: Java semantics for variable declarations in compiled mode. No implicit variable creation (`x = 10` without `var`). Context variables passed as parameters are already declared — that's fine. But new variables need at least `var`.

## FQCN Resolution — The Rewriter Swallowing Too Much (#555)

`java.lang.Math.abs(-1)` compiled fine in the ANTLR parser and would compile fine in javac. The problem was in between: the rewriter's `calculateResolvedType()` couldn't resolve the intermediate package nodes in a FieldAccessExpr chain and threw `UnsolvedSymbolException`.

Two call sites needed catches — scope type resolution in the `MethodCallExpr` case and `maybeCoerceArguments`. The original catches used `Exception`, which was too broad. Code review caught this and we narrowed to `UnsolvedSymbolException`.

This one fix also resolved #556 (hidden class visibility) — the `NoClassDefFoundError` for `OperatorDescriptor` and `SourcePositionMap` was the same FQCN resolution failure manifesting at a different point in the pipeline. And it unblocked four DECIMAL128 BigDecimal tests that failed because the rewriter emits `java.math.MathContext.DECIMAL128` — another FQCN.

19 tests enabled across 8 test classes.

## Internal JDK Type Inference (#557)

`List.of("a", "b", "c")` returns `ImmutableCollections$ListN` at runtime — a non-public JDK class. The transpiler used `getClass()` to infer variable types from runtime values, so the generated code declared `ImmutableCollections$ListN list = ...` which javac can't see.

![Runtime type to transpiled declaration](images/557-type-inference-chain.svg)

`ClassUtils.publicType()` walks the full interface hierarchy using `getAllImplementedInterfaceNames()` and picks the most specific public interface by method count. `List` wins over `Serializable` (35 methods vs 0) and over `RandomAccess` (0 methods). The superclass chain (`AbstractImmutableCollection` → `AbstractCollection`) is the fallback if no public interfaces exist.

The method count heuristic is coincidentally correct for JDK collections — a more specific interface inherits more methods and therefore scores higher. It's not deterministic when two unrelated interfaces have equal counts, but that case doesn't arise for the types we're dealing with.

4 tests enabled, 7 re-guarded with more accurate skip reasons (for-each type coercion, nested index access, lambda capture — deeper issues beyond type inference).

## The Skip Inventory

We catalogued all 237 remaining skips. The big buckets: 98 old JavaCC parser (phasing out), 13 MVEL2 unported, 15 dropped operators, 37 lambda/method reference features not yet transpilable, 14 actual bugs. The rest are deliberate MVEL3 ≠ MVEL2 semantic differences.

This session enabled 28 tests total. The skip count went from 269 to 237 — but the real progress is that the remaining skips now have accurate categorisation. The next session picks up #558 (lambda type inference).
