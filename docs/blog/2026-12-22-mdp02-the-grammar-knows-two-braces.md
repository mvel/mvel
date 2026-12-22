---
layout: post
title: "The Grammar Knows Two Braces"
date: 2026-12-22
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [interpreter, parser, iterables, grammar-ambiguity]
---

# The Grammar Knows Two Braces

MVEL3's `{T}` syntax — `{String} names = {"Alice", "Bob"}` — creates lazy iterables. The transpiler has handled this since #624, generating `MvelIterable.of(...)` calls in the compiled output. Today I closed the interpreter gap (#675), and the interesting part wasn't the implementation itself — it was where the parser routes `{...}`.

The curly-brace literal `{"fiction", "history", "science"}` looks like it should parse as an `iterableCreationLiteral` expression. And it does, in standalone expression position. But inside a variable initializer, the Java grammar's `variableInitializer` rule tries `arrayInitializer` before `expression`:

```
variableInitializer
    : arrayInitializer    // tried first
    | expression          // tried second
    ;

arrayInitializer
    : '{' (variableInitializer (',' variableInitializer)* ','?)? '}'
    ;
```

So `{String} genres = {"fiction", "history", "science"}` parses the right-hand side as an `arrayInitializer`, not as an expression containing an `iterableCreationLiteral`. The grammar is doing exactly what it should — Java arrays use `{...}` for initializers, and ANTLR tries alternatives in order. The MVEL grammar extends Java's grammar, so it inherits this routing.

![variableInitializer parse routing](images/675-variable-initializer-routing.svg)

The fix is straightforward: `visitLocalVariableDeclaration` now checks both paths. When the target type is `{T}`, an `arrayInitializer` on the right-hand side is evaluated element-by-element and wrapped in `MvelIterable.of(...)`. When the right-hand side is a list literal `[...]` (which goes through the expression path), it's wrapped via `MvelIterable.from()`. The `{T+}` non-empty constraint works through both paths — `MvelIterables.requireNonEmpty()` wraps the result and throws `MVELConstraintViolationException` on first iteration if the source is empty.

The other thing that fell out was exception propagation. `MethodInvoker.invoke()` uses reflection, and `Method.invoke()` wraps everything — including `RuntimeException` — in `InvocationTargetException`. Then `dispatchInstance` wrapped that in `InterpreterException`. So a `MVELConstraintViolationException` thrown inside `MvelIterable.toList()` arrived at the test as an `InterpreterException` with two layers of wrapping. The fix: unwrap `InvocationTargetException` when the cause is a `RuntimeException`, and let `MVELConstraintViolationException` bypass the interpreter's own exception wrapper.

One thing I didn't need to build: lambda support. The existing `MethodInvoker` already converts `InterpretedLambda` to SAM proxies via `java.lang.reflect.Proxy`. So `books.filter(b -> b.length() > 4)` on a `MvelIterable` just works — `findMethod` matches `filter(Predicate)` through its `hasLambdaArgs` fallback, `resolveLambdaArgs` wraps the interpreted lambda in a `Predicate` proxy, and the real `MvelIterable.filter()` method gets called with it. All 27 iterable tests now run in both compiled and interpreted modes.

The `{T}` type syntax is now at full parity between compiled and interpreted execution. The queue has `{T+}` extension work (#677 JSON backing store, #678 YAML backing store) waiting further down, but those are about where the data comes from — the type system and operations layer is complete.
