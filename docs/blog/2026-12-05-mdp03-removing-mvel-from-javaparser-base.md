---
layout: post
title: "Removing MVEL from JavaParser's Base Classes"
date: 2026-12-05
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [javaparser-mvel, generators, fork-diff, visitors, metamodel]
---

# Removing MVEL from JavaParser's Base Classes

The javaparser-mvel fork has carried MVEL nodes inside JavaParser's core infrastructure since the beginning. Every MVEL node — InlineCastExpr, DrlNameExpr, NullSafeFieldAccessExpr, all thirty of them — was registered in `ALL_NODE_CLASSES`, which meant the generators injected MVEL visit methods into base CloneVisitor, EqualsVisitor, HashCodeVisitor, and thirteen other visitor files. Expression.java gained twenty-odd `isInlineCastExpr()` / `asInlineCastExpr()` methods. JavaParserMetaModel registered every MVEL node alongside the standard Java ones. The fork diff across these base files was around 4,500 lines.

Every upstream JavaParser release required rebasing across all of them.

The generator extension mode from #511 built the infrastructure to generate MVEL visitors as separate extension classes — MvelCloneVisitor extends CloneVisitor, MvelEqualsVisitor extends EqualsVisitor, and so on. What it didn't do was the final step: actually removing the MVEL entries from the base generator lists.

That's what #515 does. Remove thirty node registrations from `ALL_NODE_CLASSES`. Generate standalone `MvelMetaModel` and `DrlMetaModel` as static registries. Generate `MvelExpressions` and `DrlExpressions` as static utility classes replacing the instance type-casting methods. After regeneration, the base visitor files have zero MVEL imports, zero MVEL methods.

![Before and after: base visitor files](images/515-three-layer-before-after.svg)

## What the generators exposed

The design looked clean on paper: remove nodes from the base list, extension generators handle the rest. In practice, the generated code is deeply tangled with the base infrastructure in ways the design didn't anticipate.

**The bootstrap problem.** MetaModelGenerator needs to compile javaparser-core before it can run (it uses reflection on the node classes). But javaparser-core can't compile when MVEL nodes reference `JavaParserMetaModel.inlineCastExprMetaModel` — a field that no longer exists after removing from `ALL_NODE_CLASSES`. I had to strip `getMetaModel()` from all thirty MVEL node classes to break the cycle, then regenerate. The generator needed static wildcard imports (`import static MvelMetaModel.*`) so DrlMetaModel could reference MvelMetaModel's fields without qualification.

**The stale code problem.** The base generators only add or update methods — they don't remove methods for nodes no longer in the metamodel. After regeneration, CloneVisitor still had all its MVEL visit methods. Expression.java still had all its MVEL type-casting methods. The MVEL node classes still had `@Generated` property setters referencing `ObservableProperty` enum values that the regenerated enum no longer contained. Each category needed its own cleanup pass.

**The clone/equals factory gap.** This was the big one. `Node.clone()` calls `accept(new CloneVisitor(), null)`. Every node class has a generated `clone()` method with this hardcoded instantiation. When MethodCallExpr clones itself and its scope happens to be a DrlNameExpr, the base CloneVisitor hits the default method on GenericVisitor — which throws `UnsupportedOperationException`. Same pattern for EqualsVisitor (singleton) and HashCodeVisitor (singleton).

The fix: pluggable factories. `CloneVisitor.create()` replaces `new CloneVisitor()`, backed by a static `Supplier<CloneVisitor>` that defaults to the base constructor. MVEL3 registers `MvelCloneVisitor::new` at startup. Same pattern for EqualsVisitor and HashCodeVisitor. Three files, fifteen lines of infrastructure. The CloneGenerator template changed one token: `new CloneVisitor()` → `CloneVisitor.create()`.

This is the smallest change that solves the problem, and it rebases cleanly — the factory is purely additive (new field, new method, existing signatures untouched). If upstream JavaParser never accepts it, the rebase surface is three files with no conflicts.

## What's still open

Two gaps surfaced that need their own work:

**InfixOperatorExpr integration (#517).** This node was hand-written without generator support and newly added to `MVEL_NODE_CLASSES` in this change. It needs print visitor support — `DefaultPrettyPrinterVisitor` (used by `Node.toString()`) throws when it encounters one. Fourteen test failures, all from this single node.

**SymbolResolver layering (#518).** The symbol solver in `javaparser-symbol-solver-core` traverses the AST for type resolution. It doesn't know about MVEL nodes and was never considered in the three-layer extension model. This needs investigation — the resolver operates on a different axis than the visitor pattern and may need its own extension mechanism.

**Extension node generators (#519).** The base generators (PropertyGenerator, GetMetaModelGenerator, RemoveMethodGenerator, etc.) no longer process MVEL nodes. The generated property setters, `getMetaModel()`, `remove()`, and `replace()` methods were stripped rather than regenerated. Extension equivalents of these generators are needed.

The core goal of #515 — zero MVEL diff in base JavaParser files — is achieved. The remaining work is about completing the extension generator suite so MVEL nodes are fully generated through the new layered pipeline rather than partially hand-maintained.
