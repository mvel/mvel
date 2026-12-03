---
layout: post
title: "Filling the Interpreter's Gaps — From Spike to Feature Complete"
date: 2026-12-03
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, interpreter, antlr, expression-language, feature-completeness]
---

# Filling the Interpreter's Gaps — From Spike to Feature Complete

Yesterday's interpreter spike proved the architecture — a tree-walking visitor over the ANTLR parse tree that evaluates directly without javac. It handled literals, arithmetic, lambdas, control flow, and method references. What it couldn't do was everything else real MVEL expressions need: list and map literals, null-safe navigation, try/catch, switch, arrays, fully-qualified class names, and the MVEL-specific `modify`/`with` syntax. Nine gaps, each representing something a user would hit within their first hour of serious use.

I wanted to close all nine in one pass. Not because they're individually hard — most are straightforward visitor methods — but because a half-covered interpreter is worse than no interpreter at all. If `[1, 2, 3]` works but `["a": 1]` doesn't, users can't trust it enough to adopt it.

![Interpreter feature matrix — before and after the epic](images/interpreter-feature-matrix.svg)

## The straightforward ones

List and map literals, null-safe navigation, array creation, switch/case — these are mechanical. The ANTLR grammar already parses them. The compiled path already supports them. Each one is a `visitFoo` method that evaluates child nodes and returns the result. List literals collect elements into an `ArrayList`. Map literals collect key-value pairs into a `LinkedHashMap`. Null-safe checks the target for null before dispatching the member access. Switch iterates case groups with a `matched` flag and catches `BreakSignal` to exit.

The only surprise was arrays. `Array.newInstance(componentType, size)` works for both object and primitive types, but `Array.set` on a primitive array needs the value coerced first — you can't `Array.set(intArray, 0, Integer.valueOf(42))` without an explicit unbox. A small `coerceArrayElement` helper handles the primitive type dispatch.

## The hard one: fully-qualified class names

`java.util.List.of(1, 2, 3)` looks simple but the parser sees it as a chain of nested member references: `java` → `.util` → `.List` → `.of()`. When the visitor hits `java`, it's not a variable and it's not a class. The existing code threw "Undefined variable: java".

The fix uses a `PackagePrefix` sentinel — a private record that propagates through the member reference chain, accumulating segments: `java` → `java.util` → `java.util.List` (resolves as a class!) → dispatch `.of()` as a static method call. Each `visitMemberReferenceExpression` tries to resolve the accumulated prefix as a class. If it succeeds, dispatch the operation. If not, return a longer `PackagePrefix` for the next level.

The refactoring that followed was necessary. The original `visitMemberReferenceExpression` had grown to 83 lines with three separate code paths for static dispatch. We split it into four focused methods — `resolveTarget`, `tryResolveFqcn`, `dispatchStatic`, `dispatchInstance` — each with a single responsibility. The sentinel also needed a guard in `evaluate()` to prevent it from leaking to user code as a return value. Without that guard, `com.nonexistent.Foo` would silently return a `PackagePrefix` object instead of throwing.

## Bugs found during the quality audit

The quality pass surfaced issues in existing code that predated this session:

**String escape sequences were never processed.** `visitLiteral` did `text.substring(1, text.length() - 1)` to strip quotes, but never handled `\n`, `\t`, `\"`, or `\\`. The expression `"hello\nworld"` returned the literal string `hello\nworld` — backslash and 'n' — instead of a string with a newline. The ANTLR lexer matches escape sequences in the token grammar but preserves them literally in the token text. An `unescapeJavaString` method now processes them.

**Enhanced for over primitive arrays failed.** `handleEnhancedFor` checked `instanceof Iterable` then `instanceof Object[]`, but `int[]` is neither. A `for (int x : intArray)` threw "Cannot iterate over: [I". The fix uses `Array.getLength` and `Array.get` via reflection, which handles all array types uniformly.

**`finally` didn't execute when the catch body threw or returned.** This was subtle. The Java `catch` handler in `handleTryStatement` contained `result = visit(cc.block())`. If that catch body had a `return` statement, the visitor threw a `ReturnValue` exception — which exited the Java catch handler entirely, skipping the finally block invocation at the bottom of the method. The restructured version captures any exception from the catch body, runs finally unconditionally, then rethrows.

**The semicolon routing heuristic was fooled by string literals.** `MVEL.compileExpression` used `expr.indexOf(';') > 0` to decide block vs expression mode. `"hello; world"` triggered block mode. A character-by-character scanner that tracks quote state now handles this correctly.

## What's left

The interpreter can now evaluate any expression the compiled path can, with the same result. The remaining gap is test parity — many of the new tests run only in interpreted mode. Issue #499 tracks parameterizing them to run on both paths, which will catch future divergence between the two execution modes.

One design question deferred: `modify` and `with` statements currently execute their body as plain blocks without scoping the target identifier specially. In the Drools rule engine, `modify(foo) { ... }` triggers fact update notifications. The interpreter doesn't integrate with the rule engine, so plain execution is correct here — but if that integration ever happens, the scoping semantics will need revisiting.
