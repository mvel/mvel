---
layout: post
title: "Interpreter Parity"
date: 2026-12-06
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, interpreter, antlr4, grammar, scope, dispatch]
series: issue-535-close-interpreted-mode-gaps
---

# Interpreter Parity

[Continuing from the first gap-closing session.](2026-12-06-mdp07-closing-interpreter-gaps.md)

That session closed 118 of 167 interpreter gaps. This one closes the remaining 49. Zero `assumeTrue(mode != ExecutionMode.INTERPRETED)` skips remain in the test suite. The interpreter now has full parity with the compiled path for every ported MVEL2 feature.

The 49 gaps fell into four child issues, but the interesting discoveries cut across all of them.

## A `Class<?>` is two things

`Class.forName("java.lang.String").getName()` was failing. The interpreter dispatched `.getName()` as a static method on `String`, not an instance method on the `Class` object returned by `forName`.

The root cause: `Class.forName(...)` returns a `Class<String>` instance. `visitMemberReferenceExpression` checked `target instanceof Class<?>` and routed to `dispatchStatic`. But the same check fired whether the Class came from identifier resolution (`String` in source code → class reference for static dispatch) or from a method return value (`Class.forName(...)` → runtime instance).

The fix is a wrapper record `ClassRef` that marks "this is a class reference from source code." `resolveTarget` wraps identifier-resolved classes in `ClassRef`. Method return values remain raw `Class<?>`. The visitor dispatches static only on `ClassRef`, instance on everything else.

![ClassRef dispatch disambiguation](images/548-classref-dispatch.svg)

The same ambiguity affected nested type resolution. `Triangle.TriFoo.OBTUSE` — when `dispatchStatic` resolves `TriFoo` as a nested class, it returns a `ClassRef` so the outer `.OBTUSE` lookup continues with static dispatch rather than treating the nested class as a runtime value.

## The grammar was lying about the parse tree

`((Foo) funMap["foo"]).happy()` was returning an `ArrayList` containing `"foo"`. Not a `Foo` instance. Not a cast error. An actual `ArrayList`.

I added debug output to trace the target expression type. The inner expression `(Foo) funMap["foo"]` was parsed as an `InfixOperatorExpressionContext`, not a `CastExpression`.

MVEL's ANTLR grammar supports named infix operators (`x in list`, `x matches pattern`). The rule is `expression identifier expression`. The parser saw `(Foo)` as a parenthesised expression, `funMap` as the operator name, and `["foo"]` as a list creation literal. Three tokens that together satisfy the infix operator rule, none of which are what the developer intended.

![Grammar ambiguity between cast and infix operator](images/548-infix-misparse.svg)

The compiled path already had a workaround. `InfixOperatorExpressionConverter` detects when the left operand is a parenthesised identifier, the right operand is a single-element list literal, and the "operator" is a variable name — then reconstructs it as a cast expression with array access. I added the same detection to `visitInfixOperatorExpression` in the interpreter.

This is a known category of ANTLR4 ambiguity. `PrimaryExpression` (which handles parenthesised expressions) is listed before `CastExpression` in the grammar. ANTLR tries base alternatives in declaration order. By the time `CastExpression` could match `(Foo) funMap["foo"]`, `PrimaryExpression` has already claimed `(Foo)` and the infix operator rule consumes the rest.

## Scope isolation needed two verbs

Block scope isolation for `if (true) { var i = 0; } return i;` required more than pushing a child `EvalContext`. I needed to distinguish *declaring* a variable from *assigning* one.

`declareVariable` always writes to the current scope — the block's own scope for `var i = 0`. `setVariable` walks up the parent chain to find an existing binding, so `i = 5` inside a block modifies the outer `i` rather than creating a shadow. Without this distinction, either declarations leak out (no scope isolation) or assignments create shadows instead of modifying the outer variable.

## Inner classes and generics were the same fix

27 tests tagged `#543 import/type resolution` all failed for the same reason: `Class.forName("org.mvel3.tck.FunctionTest.Funcs")` throws `ClassNotFoundException`. Java's reflection API uses `$` for nested classes, not `.`.

`loadClassWithInnerFallback` tries replacing each `.` with `$` from right to left until one resolves. `org.mvel3.tck.FunctionTest$Funcs` loads on the first attempt. The same method handles arbitrarily deep nesting.

The generics fix was even simpler. `resolveClass("List<Thing>")` failed because `Class.forName` doesn't understand generic type parameters. Stripping everything after `<` at the entry of `resolveClass` fixed all 18 projection tests at once.

## What's next

The interpreter has parity. The 191 remaining skips in the test suite are all on the compiled side — tests that pass in INTERPRETED mode but fail when transpiled to Java. The biggest buckets are statement blocks (~45 tests) and block-body lambdas (~15 tests). Filed as #552.'
