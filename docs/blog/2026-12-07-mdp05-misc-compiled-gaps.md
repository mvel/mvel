---
layout: post
title: "Six Fixes, Six Different Symptoms, One Root Cause"
date: 2026-12-07
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [transpiler, compiled-mode, coercion, type-system]
---

# Six Fixes, Six Different Symptoms, One Root Cause

The compiled-mode gap closure has reached the miscellaneous bucket — the
fixes that didn't cluster into their own epic. These are the
one-offs and two-offs left after statement blocks, lambdas, method
references, null-safe operators, and FQCN resolution all got their own
branches. Individually small, but collectively they expose a recurring
pattern: the transpiler assumes Java's type rules match MVEL's. They don't.

MVEL treats `(int) someDouble` as "give me this value as an int." Java
treats it as "reinterpret these bits through narrowing conversion" — and
rejects it outright when the source is a boxed `Double`. Same syntax,
different contract. Five of the six fixes in this session are variations
on that theme.

![Pipeline showing where each fix lands](images/561-compiled-mode-gaps.svg)

## The cast problem runs deeper than it looks

The transpiler already handled MVEL's inline cast syntax (`expr#Type`)
through `processInlineCastExpr`, which checks `isAssignableBy` and falls
back to `CoerceRewriter` when Java can't handle the cast natively. But
standard Java-syntax casts (`(Type) expr`) had no equivalent handler —
`CastExpr` wasn't in the rewriter's switch statement at all. It fell
through to `default: rewriteChildren(node)`, which recursively processed
the inner expression but left the cast itself untouched.

Adding a `CastExpr` case was straightforward, but the first attempt broke
nine arithmetic tests. The issue: `isAssignableBy` treats all numeric
types as mutually assignable ("leave javac to pick up widening issues"),
so coercion-first ordering intercepted valid primitive casts like
`(int) 3.14` and replaced them with `((Number) 3.14).intValue()`. The
fix: only attempt coercion when the source is a reference type (boxed)
and the target is primitive. Primitive-to-primitive casts are valid Java
and should be left alone.

The `CoerceRewriter` also needed new entries. It already had coercions
for `String → int`, `BigDecimal → double`, and similar cross-type
conversions, but nothing for boxed-number-to-narrower-primitive — the
pattern `java.lang.Double → int`. We added a
`boxedNumberToNarrowerPrimitiveCoercion` method that generates
`((Number) e).intValue()` (or `shortValue()`, `longValue()`, etc.)
for each boxed-to-narrower pair.

## instanceof: a compile-time rejection that only surfaces at runtime

`x instanceof String` where `x` is 42 returns `false` in interpreted
mode. In compiled mode, the transpiler infers `x`'s type as `Integer`
from the map value and generates `Integer x = (Integer) map.get("x")`.
Java then rejects `x instanceof String` at compile time — `Integer` is
final and unrelated to `String`, so the check is statically impossible.

The fix is in `evalPre`, where variable declarations are generated from
the input map. Before emitting declarations, we scan the rewritten AST
for `InstanceOfExpr` nodes and collect the variable names that appear as
their expression. Those variables get declared as `Object` instead of
their inferred type. The runtime check works correctly; the type system
stays out of the way.

## The smaller fixes

**String indexing** — `s[0]` on a String was rewritten to `s.get(0)`,
which doesn't exist. Added a `java.lang.String` type check in
`rewriteArrayAccessExpr` that emits `s.charAt(0)` instead.

**In-expression variable creation** — `x = 10` where `x` doesn't exist
in the input map. The transpiler never declared `x`, so javac failed with
"cannot find symbol." The fix converts the assignment to
`Object x = 10; map.put("x", x);` when the target variable isn't a
known input or declared local.

**Compact-with in return context** — `foo{name = "alice"}` as a
standalone expression gets wrapped in `ReturnStmt` by the transpiler. The
compact-with rewriter only handled `ExpressionStmt` parents, so the MVEL
syntax passed through to javac untouched. Added a `ReturnStmt` branch
that expands the property assignments and returns the target.

**Modify without Drools** — `modify(foo) { ... }` emits an `update(foo)`
call, which is a Drools-specific method for notifying the rule engine.
Standalone MVEL evaluators don't have it. We gate on
`generatedSuperName() != null` — DRL evaluators extend a base class
that provides `update()`; standalone evaluators don't extend anything.

Ten tests now pass in compiled mode that were previously skipped. The
remaining gaps on the epic are lambda-related: void forEach returns,
overloaded method references, lambda body type resolution, and implicit
variables in lambda bodies. Each of those is its own issue, waiting in
the queue.
