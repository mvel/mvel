---
layout: post
title: "Generators Are Tools, Not Components"
date: 2026-12-05
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, javaparser, code-generation, architecture]
---

# Generators Are Tools, Not Components

The javaparser-mvel fork has 29 extension node classes — BigDecimalLiteralExpr, InfixOperatorExpr, and 27 others — each with hand-written boilerplate: `accept()`, getters, setters, `remove()`, `replace()`, `clone()`, `getMetaModel()`. The methods had `@Generated` annotations on them, which was a lie. They were hand-written to match what the generators would produce, but the generators never actually ran on these nodes.

This matters because hand-written boilerplate drifts. When the generator output format changes, the hand-written copies don't update. When a new extension node is added, someone has to copy the pattern manually and hope they get it right. And when you're trying to minimise a fork diff, hand-written boilerplate is MVEL-specific code sitting in the fork — exactly what we're trying to eliminate.

## The dependency question

The obvious approach: add the extension nodes to the existing generator pipeline. But the existing generators live in `javaparser-core-generators`, which is a fork module that MVEL3 doesn't depend on. The generators extend `NodeGenerator`, which hardcodes iteration over `JavaParserMetaModel` — base nodes only. Extension nodes aren't there. And `generateNode()` is `protected`, so you can't call it from outside the class hierarchy.

I could have added `javaparser-core-generators` as a build-time dependency. That would have pulled in all the core generators, their base classes, and their internal infrastructure. It works, but it creates a coupling that shouldn't exist. MVEL3's extension generators need exactly two utility methods from the fork's `Generator` class: `addOrReplaceWhenSameSignature` and `annotateGenerated`. That's about 30 lines of code.

So I extracted those utilities into MVEL3's own `ExtensionGenerator` base class. Zero new dependencies — just `javaparser-core`, which MVEL3 already has. The extension generators extend this base and follow the same pattern as the fork's `ExtensionNodeMethodsGenerator`: take a `SourceRoot` and a list of metamodels, iterate manually, generate methods.

![Extension generator architecture](images/extension-generator-architecture.svg)

## Where the tool lives vs where its output goes

The interesting architectural insight: generators are developer tools, not runtime components. They take a source directory, modify `.java` files, and you commit the result. Where the generator code lives doesn't have to match where its output goes.

MVEL3's `ExtensionGeneratorRunner` takes a path argument pointing to the fork's source tree. It runs, modifies 29 node files, and the output gets committed to the fork. The generator classes live in MVEL3; the generated code lives in the fork. This is the right separation — MVEL-specific logic in MVEL3, generated output in the fork where the node classes are.

## What the generators produce

Six generator classes, each handling one type of boilerplate:

| Generator | What it produces | Key detail |
|-----------|-----------------|------------|
| `ExtensionNodeMethodsGenerator` | `clone()`, `getMetaModel()` | Moved from fork — identical logic |
| `ExtensionAcceptGenerator` | `accept()` with `visitExtensionNode` | Core AcceptGenerator emits `v.visit(this, arg)` — wrong for extensions |
| `ExtensionPropertyGenerator` | Getters and setters | Uses existing `ObservableProperty` constants where they match; skips `notifyPropertyChange` for extension-only properties |
| `ExtensionRemoveMethodGenerator` | `remove(Node)` override | Handles NodeList iteration and optional property removal |
| `ExtensionReplaceMethodGenerator` | `replace(Node, Node)` override | Same patterns as remove, with replacement semantics |

The `ObservableProperty` handling was the trickiest design decision. The base `PropertyGenerator.after()` wipes and rebuilds the `ObservableProperty` enum from scratch — only base node properties survive. Extension properties like `IMPERFECT` on InfixOperatorExpr have no constant. Rather than fighting the enum rebuild, the extension property generator checks at runtime which constants exist and conditionally emits `notifyPropertyChange` only for properties that have matching constants. For InfixOperatorExpr, `LEFT`, `RIGHT`, `OPERATOR`, and `ARGUMENTS` all exist in the base enum (they're shared with `BinaryExpr`). `IMPERFECT` doesn't — and the hand-written setter already skipped the notification for it. The generated output matches.

## The result

Running the generator against all 29 extension nodes: 333 lines added, 252 removed. The changes are almost entirely `@Generated` annotations being added where they were missing, and annotation class names updating from the fork's generator names to MVEL3's. The actual method bodies are semantically identical to the hand-written versions.

The fork gets smaller. MVEL3 gets a generator pipeline that can produce correct boilerplate for any extension node. When the next extension node is added, it gets wired into the metamodel and the generators handle the rest.

Three existing extension generators (DefaultMethodGenerator, VisitorClassGenerator, TypeCastingGenerator) still live in the fork. They have dual-source-root complexity — they read from the fork and write to MVEL3 — which needs more thought. That's a follow-up, not a blocker.
