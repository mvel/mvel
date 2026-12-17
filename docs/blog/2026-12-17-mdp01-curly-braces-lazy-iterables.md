---
layout: post
title: "Curly Braces Learn a New Trick"
date: 2026-12-17
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [type-syntax, collections, lazy-evaluation, language-design]
series: issue-624-lazy-iterable-type-syntax
---

# Curly Braces Learn a New Trick

With `[T]` for arrays and `(T, U)` for tuples already in the grammar, `{T}` for lazy iterables completes the set. Three bracket types, three collection semantics: `[]` eager and indexed, `()` fixed-arity, `{}` lazy and sequential. Each mirrors its creation literal — `[a, b, c]` for arrays, `(a, b)` for tuples, `{a, b, c}` for iterables.

![MVEL3's type syntax family — arrays, iterables, and tuples share grammar patterns and disambiguation traits](images/2026-12-17-mdp01-mvel-type-syntax-family.svg)

## The `{}` disambiguation problem that wasn't

The first reaction to "use curly braces for a new type syntax" is usually alarm. Java already uses `{}` for blocks, switch bodies, modify statements, and compact-with expressions. Adding a fourth meaning sounds like a grammar disaster.

It turns out the existing language structure already solves it. Two properties, neither of which I had to engineer:

**Blocks are not expressions.** In any expression context — after `=`, inside parentheses, as a method argument, in a ternary — `{...}` can only be an iterable literal, because block syntax doesn't apply there. The parser doesn't even consider it.

**Mandatory semicolons disambiguate statement position.** `{x + 1;}` is a block containing an expression statement. `{x + 1};` is an iterable literal used as an expression statement. The semicolons inside versus outside tell the parser which interpretation to take. Multi-element `{a, b, c}` is never ambiguous — commas aren't valid between statements.

![How two existing language properties disambiguate {} without special lookahead](images/2026-12-17-mdp01-disambiguation-mechanism.svg)

This is the same mechanism that made `[T]` work in #622 — ANTLR4 ALL(\*) looks past the closing delimiter to decide declaration versus expression. `{T}` follows the identical pattern.

## MvelIterable — an interface, not rewriter magic

The initial instinct was to lower `{T}` to Java's `Iterable<T>` and use the rewriter to intercept `.filter()`, `.map()` calls, rewriting them to `StreamSupport.stream()` pipelines. That works for simple cases, but falls apart as the operation count grows — every new method needs a bespoke rewriting rule, chaining gets complex, and creating a full Stream pipeline on every iteration is heavier than it needs to be.

A custom `MvelIterable<T>` interface with `default` methods turned out to be the cleaner path. Each lazy operation returns a lightweight iterator decorator — `FilteringIterable` wraps the source iterator with a predicate, `MappingIterable` wraps it with a function. No Stream allocation per iteration, natural chaining, and adding an operation later means adding a method rather than a rewriting rule.

The choice of interface over abstract class came from the spec review. An abstract class would block `ReifiableArrayList` and `ReifiableHashSet` from adopting `MvelIterable` in the future (#674) — they already extend `ArrayList` and `HashSet`. Java's single-inheritance constraint makes abstract classes a poor fit for cross-cutting interfaces. `default` methods give the same convenience without the hierarchy lock-in.

## The two paths to `MvelIterable.of()`

The implementation surfaced a parser behaviour I hadn't anticipated. When the user writes:

```mvel
{String} names = {"Alice", "Bob"};
```

the `{"Alice", "Bob"}` on the right side is *not* parsed by my new `iterableCreationLiteral` rule. It's parsed by Java's `arrayInitializer` — a rule inherited from the base `JavaParser.g4` grammar, which fires first inside `variableInitializer`.

This isn't a bug. Java's `variableInitializer` tries `arrayInitializer` before `expression`, and `{expr, expr}` matches the array initializer pattern exactly. The parser produces an `ArrayInitializerExpr` node rather than a `MethodCallExpr("MvelIterable.of()")`.

My `iterableCreationLiteral` grammar rule still serves a purpose — it fires in standalone expression contexts (method arguments, ternary branches, assignment right-hand sides that aren't variable declarations). But in the common case — a variable declaration with an initializer — the rewriter handles both paths:

```
{String} x = ["Alice", "Bob"];   → ListCreationLiteralExpression → rewriter → MvelIterable.of(...)
{String} x = {"Alice", "Bob"};   → ArrayInitializerExpr          → rewriter → MvelIterable.of(...)
```

![How {a, b} reaches MvelIterable.of() through two different parse paths depending on syntactic position](images/2026-12-17-mdp01-dual-parse-paths.svg)

The rewriter's `convertToMvelIterable` method checks the initializer's type and routes accordingly. The existing `Iterable<T>` → `ReifiableArrayList` mapping is untouched — only targets typed as `MvelIterable` take the new path.

## Ceylon's path, then Scala's journey

The memoization question was the most interesting design debate. Ceylon's `{T*}` doesn't memoize — elements re-evaluate on each iteration. Scala started the same way with `Stream`, then migrated to `LazyList` with memoization after discovering the footgun. Kotlin's `Sequence` takes Ceylon's side. Haskell memoizes everything via thunks.

Both sides have real footguns. No memoization means redundant computation and potential side-effect surprises. Memoization means silent memory retention, stale data, and GC pressure. The design starts with no memoization — the simpler default, no hidden overhead — with `.memoize()` tracked as a future addition (#673). The key insight: `.memoize()` is purely additive. If the community gravitates toward using it everywhere, that's the signal to flip the default. Starting with memoization and discovering users need to opt out is harder to walk back.

## `{T+}` — non-empty with an honest contract

The issue body says "compile-time guarantee" for `{T+}`. The spec delivers a runtime assertion — and is explicit about why. MVEL's pipeline has no flow analysis to prove that an arbitrary Java method returns a non-empty iterable. Pretending otherwise would be dishonest.

The guard wraps the iterable at assignment time. On first `iterator()` call, it peeks with `hasNext()` — if empty, throws `MVELConstraintViolationException`. The same iterator continues for the actual loop, so nothing is consumed. This design survived the spec review's adversarial probing — the reviewer caught that a naive separate-iterator guard breaks on single-traversal sources like `DirectoryStream`.

Full static analysis — tracking non-emptiness through assignments and control flow — is a separate engineering effort. The runtime guard gives `{T+}` teeth today. The annotation establishes the syntax so static analysis can build on it later.

## What this opens up

The type syntax is in the grammar, `MvelIterable<T>` has 22 operations, and 69 tests cover the full pipeline from parse through execution. But the more interesting follow-up is #674 — unifying all MVEL collection types under the `MvelIterable` interface. When `ReifiableArrayList` implements `MvelIterable`, `.filter()` and `.map()` work on lists too. The return type determines whether the result is eager (on a list) or lazy (on an iterable), following Kotlin's model.

And once `.memoize()` (#673) lands, the lazy iterable story has a caching escape hatch without baking it into the type system. No annotation magic, no configuration — just a method call where the developer decides it's worth the memory trade-off.
