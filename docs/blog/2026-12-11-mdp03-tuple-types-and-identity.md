---
layout: post
title: "Tuple Types and Identity"
date: 2026-12-11
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [tuples, type-system, transpiler, grammar, signature-key, interning]
series: issue-609-type-safe-tuples
---

# Tuple Types and Identity

Continues from [Tuples: From Parentheses to Records](2026-12-11-mdp02-tuples-from-parentheses-to-records.md).

Last session built tuple creation and destructuring — `("Alice", 42)` and `var (name, age) = pair`. This session adds two things the type system needs: explicit type annotations and runtime type identity.

## Types in Type Position

The first issue was straightforward in concept. MVEL should let you write `(String, Integer)` wherever a type is expected:

```mvel
(String, Integer) pair = ("Alice", 42);
List<(String, Integer)> pairs = new ArrayList<>();
((String, Integer), Boolean) nested = (("Alice", 42), true);
```

The transpiler lowers each to its Java equivalent — `Tuple2<String, Integer>`, `List<Tuple2<String, Integer>>`, `Tuple2<Tuple2<String, Integer>, Boolean>`.

The grammar change was clean. I added a `tupleType` rule and overrode `typeType` in `Mvel3Parser.g4`:

```antlr
typeType
    : annotation* (classOrInterfaceType | primitiveType | tupleType)
      (annotation* '[' ']')*
    ;

tupleType
    : '(' typeType ',' typeType (',' typeType)* ')'
    ;
```

Because `typeType` is used everywhere types appear — variable declarations, method parameters, return types, generics, casts, `instanceof` — all type positions came for free. And because `tupleType` uses `typeType` recursively, nested tuples and tuple arrays work without additional rules.

![Tuple type lowering pipeline](images/626-tuple-type-lowering.svg)

## Following the TupleExpr Pattern

The interesting part wasn't the grammar — it was wiring the new node through the full compilation pipeline. `TupleExpr` from last session established the pattern: ANTLR parse tree → `TypeConverter` creates a `TupleType` JavaParser AST node → `MVELToJavaRewriter.rewriteTupleType()` lowers it to `ClassOrInterfaceType("TupleN<A,B,...>")`.

Three things I didn't anticipate:

**The `resolve()` and `convertToUsage()` methods.** `Type` in JavaParser's fork has two abstract methods for symbol resolution. TupleType never reaches symbol resolution — it's lowered before that stage — so both throw `UnsupportedOperationException`. Correct, but not something the plan predicted.

**The extension generators.** Adding `TupleType` to `ExtensionGeneratorRunner.MVEL_NODE_NAMES` regenerates all visitor adapters — `MvelVoidVisitorAdapter`, `MvelGenericVisitorAdapter`, `MvelCloneVisitor`, and six others. Without this registration, every visitor that traverses the AST throws `UnsupportedOperationException` when it hits a TupleType node. The first test failure pointed straight to it.

**Variable declaration type rewriting.** The rewriter's `VariableDeclarationExpr` handler was rewriting the initialiser expression (where `TupleExpr` lives) but not the declared type. Adding `rewriteNode(declr.getType())` before the initialiser rewrite was a one-liner — but without it, `(String, Integer)` passed through unmodified while `("Alice", 42)` was correctly lowered to `Tuple2.of(...)`.

## Signature Keys — Cheap Type Identity

Java generics are erased at runtime. A `Tuple2<String, Integer>` and a `Tuple2<Object, Object>` are the same class at runtime, indistinguishable by reflection. For a rule engine that needs to match on tuple types, this is a problem.

The fix is an interned signature key — a string like `"(String, Integer)"` carried by each tuple instance. The transpiler knows the types at compile time (from the explicit type annotation) and emits the key as a string literal in the generated Java. String literals are automatically interned by the JVM, so identity comparison with `==` works across all tuples created from the same type annotation.

The design tension was where to put the key. Java records can't have instance fields that aren't components, so `signatureKey` became the last record component of each `TupleN`. That means it participates in the auto-generated `equals()` and `hashCode()` — which is wrong for value equality. Two tuples holding `("Alice", 42)` should be equal regardless of what type annotation created them.

The fix: override `equals()` and `hashCode()` on every `TupleN` to exclude `signatureKey`. The key is there for type identity queries (`tuple.signatureKey()`), not for value comparison.

When an explicit tuple type is present, the transpiler emits:

```java
Tuple2<String, Integer> pair = Tuple2.of("Alice", 42, "(String, Integer)");
```

When no type annotation is present (`var t = ("Alice", 42)`), it uses the two-argument overload and the key defaults to empty string. Future work could infer the key from expression types, but explicit annotations cover the primary use case — declarations in rule conditions where the engine needs to dispatch on tuple type.

## What This Opens Up

With type annotations and signature keys in place, the tuple system has everything it needs for the rule engine integration path. A rule condition can match on `(String, Integer)` as a type, and the engine can dispatch on signature keys without reflection. The next issue in the queue — #628, lazy reification of tuple types in a registry — builds directly on the signature key infrastructure.
