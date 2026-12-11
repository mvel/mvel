---
layout: post
title: "Tuples: From Parentheses to Records"
date: 2026-12-11
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [tuples, transpiler, grammar, antlr4, java-records, destructuring]
series: issue-609-type-safe-tuples
---

# Tuples: From Parentheses to Records

Last session designed the tuple syntax. This session built it.

The design constraint from the Pizza Principle is strict: `(a, b, c)` in MVEL must transpile to plain Java that any developer can read and debug. No runtime magic, no bytecode weaving, no hidden type system. Java 17 records give us everything tuples need — `equals`, `hashCode`, immutability, named accessors — so the transpiler's job is to lower MVEL's tuple syntax into record construction and accessor calls.

## The Grammar Problem That Wasn't

I expected the grammar to be the hard part. ANTLR4 already parses `(expression)` as a parenthesised expression and `(Type) expression` as a cast. Adding `(a, b, c)` as a tuple looked like it would create ambiguity.

It didn't. The comma after the first expression disambiguates cleanly:

```
| '(' expression ',' expression (',' expression)* ')'   #TupleExpression
```

A single-element `(42)` stays a parenthesised expression. Two or more elements with commas becomes a tuple. Java doesn't use commas inside expression-level parentheses, so there's no conflict. The rule slots into `Mvel3Parser.g4` without touching the cast expression or primary rules.

## Seven Layers, One Feature

What looks like "add tuples" touches every layer of the transpiler:

![Tuple compilation pipeline](images/609-tuple-pipeline.svg)

1. **Runtime records** (`Tuple` sealed interface + `Tuple2`–`Tuple8`) — Java records with `componentN()` accessors and `of()` factories. The sealed hierarchy enables future pattern matching.

2. **AST node** (`TupleExpr` in `mvel3-ast`) — holds a `NodeList<Expression>` of elements. Follows the `RangeExpr` pattern exactly: custom MetaModel, extension visitor dispatch, manual `clone()` to avoid cross-module visitor dependencies.

3. **Grammar rule** — the `#TupleExpression` alternative in the expression rule.

4. **Converter** (`TupleExpressionConverter`) — walks the ANTLR4 parse tree and builds the `TupleExpr` node.

5. **Rewriter** — the interesting part. `MVELToJavaRewriter.rewriteTupleExpr()` selects `TupleN` by arity and replaces the AST node with a `MethodCallExpr` for `TupleN.of(...)`. Auto-imports the right class.

6. **Extension generators** — adding `TupleExpr` to `MVEL_NODE_NAMES` in `ExtensionGeneratorRunner` regenerates all the visitor adapters, the clone visitor, and the print visitor. Miss this and every visitor that traverses the AST throws `UnsupportedOperationException` on tuples.

7. **Interpreter** — `Mvel3InterpreterVisitor` handles destructuring by casting to `Tuple` and calling `component(i)`.

## Destructuring and the Scope Trap

Destructuring — `var (a, b, _) = expr` — is where the interesting problems live.

The grammar extension is straightforward: override `localVariableDeclaration` to match `VAR '(' identifier (',' identifier)* ')' '=' expression`. The `_` identifier parses naturally; the converter checks for it and skips the extraction.

The converter generates a temp variable and individual `componentN()` calls:

```java
var __tuple_0 = Tuple2.of(1, 2);
var a = __tuple_0.component1();
var b = __tuple_0.component2();
```

The trap: `VariableConverter.convertLocalVariableDeclaration()` normally returns a single `VariableDeclarationExpr`. Destructuring produces multiple statements. Wrapping them in a `BlockStmt` creates a nested block — and variables declared inside `{ }` are block-scoped in Java. `var (a, b) = (1, 2); return a + b;` would fail because `a` and `b` aren't visible to the `return`.

The fix uses a `DataKey` marker on the `BlockStmt`. `BlockConverter.convertBlock()` checks for the marker and inlines the statements into the parent block instead of nesting them. Only destructuring blocks get this treatment — legitimate nested blocks pass through unchanged. I found this after the first full test suite run broke 26 tests in `ConstraintTranspilerTest`, which uses real nested blocks.

A second subtlety: the temp variable name. Using a fixed `__tuple_temp` works for a single destructuring, but two in the same block would redeclare the variable — a javac error. Each destructuring now gets a unique name via a counter: `__tuple_0`, `__tuple_1`, and so on.

## What's Deferred

Three follow-up issues are queued immediately after this one:

- **#626** — explicit tuple type syntax in type position: `(String, Integer) pair = ...`
- **#627** — signature key interning for cheap runtime type identity
- **#628** — `TupleTypeRegistry` for lazy reification when `instanceof` or pattern matching needs concrete types

The current implementation uses generic `TupleN<A, B, ...>` everywhere. That's enough for creation and destructuring. Reification only matters when you need runtime type dispatch — and paying for it only when you use it is the right trade-off.

The arity-1 decision holds: no single-element tuples. `(42)` is a parenthesised expression, full stop. If someone needs a wrapper, they should use `Optional` or a named type.
