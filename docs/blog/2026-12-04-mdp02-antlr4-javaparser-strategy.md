---
layout: post
title: "Why ANTLR4, and What the Fork Actually Costs"
date: 2026-12-04
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [antlr4, javacc, javaparser, architecture, parser]
---

# Why ANTLR4, and What the Fork Actually Costs

I'd been carrying an open question since the original ANTLR4 migration: was
moving away from JavaCC the right call? JavaCC is what JavaParser uses natively.
ANTLR4 meant maintaining a bridge layer — a visitor with 40 converter classes
that translate ANTLR4 parse trees into JavaParser AST nodes. That's not free.
The question resurfaced during the infix operator work (#505), where adding a
single new expression type meant touching both the ANTLR4 grammar and hand-writing
a node class in the javaparser-mvel fork.

So I spent a session digging into it properly.

## The parser question is settled

The comparison isn't close. ANTLR4 wins on every dimension that matters for MVEL3:

**LSP and language tooling** — the reason we migrated in the first place. JavaCC
has no LSP ecosystem. ANTLR4 has production LSP servers (Ballerina, Groovy) and
first-class tooling. This alone is decisive.

**Fault-tolerant parsing** — JavaCC's error recovery is 4 hand-rolled `try/catch`
blocks in a 6520-line grammar. ANTLR4's `DefaultErrorStrategy` produces partial
parse trees from broken input out of the box. We haven't enabled this in MVEL3
yet — the visitor can't handle incomplete trees — but the capability is there
when we need it.

**Grammar modularity** — MVEL3's ANTLR4 grammar is 246 lines. It imports the
Java grammar (829 lines) and overrides what it needs. The JavaCC equivalent is
a 6520-line monolithic fork of JavaParser's grammar. Adding a new syntax feature
in ANTLR4 means editing the 246-line file. In JavaCC it means surgery inside a
monolith that must stay in sync with upstream.

**Parsing algorithm** — ANTLR4's ALL(*) handles arbitrary lookahead automatically.
JavaCC's LL(k) requires 96 manual `LOOKAHEAD` annotations. Each one is a
hand-tuned disambiguation the grammar author has to reason about.

One concern worth noting: ANTLR4 development has slowed significantly — 243
commits in 2023 down to 3 in 2026. The runtime is stable and mature, but no
new features (incremental parsing, for instance) are coming. For now this is
fine. The feature set is complete for what we need.

## The real problem is the fork

The investigation changed direction when I looked at how AST nodes are actually
generated. I'd assumed the JavaCC grammar was generating the node classes. It
isn't — not directly. Both parsers (JavaCC and ANTLR4) construct the same
JavaParser AST nodes. The node classes themselves are Java source files, and
JavaParser's `MetaModelGenerator` + `CoreGenerator` pipeline fills in the
boilerplate: `accept()`, `clone()`, visitors, metamodel.

But here's what the pipeline does that hurts: when MVEL nodes are registered in
the generator's `ALL_NODE_CLASSES` list, it injects MVEL-specific visit methods
into 15 base JavaParser files — `GenericVisitor`, `VoidVisitor`, `CloneVisitor`,
`EqualsVisitor`, all the adapters. It also generates `isHalfBinaryExpr()` /
`asHalfBinaryExpr()` convenience methods into `Expression.java` and
`Statement.java`.

That's the fork's real cost. Every upstream JavaParser release means rebasing
across all those modified files. The 3.28.2 rebase was a large merge for exactly
this reason.

![Fork model vs extension model](images/507-fork-to-extension.svg)

## The extension model

The fix is architectural: MVEL nodes should be an **extension** of JavaParser,
not an injection into it.

The pattern already exists in the codebase. The Drl visitor layer —
`DrlGenericVisitor extends GenericVisitor`, `DrlVoidVisitor extends VoidVisitor`
— is exactly this: extension visitors that add MVEL visit methods without
touching base interfaces. It was originally hand-written as a workaround, but
it's actually the right design.

The target architecture:

- **Canonical JavaParser** stays as a dependency. The `.jj` grammar compiles as
  part of its build; MVEL never touches it.
- **javaparser-mvel fork** carries only the generator extension infrastructure —
  teaching `MetaModelGenerator` and `CoreGenerator` to produce extension classes
  instead of modifying base files.
- **MVEL module** is self-contained: MVEL node classes, generated MVEL visitors,
  generated MVEL metamodel, ANTLR4 grammar. Zero base files modified.

The fork doesn't disappear — it still exists to hold the generator changes. But
its diff against canonical JavaParser shrinks from 15+ modified files to a
focused infrastructure change. If the JavaParser project ever accepts the
extension mechanism upstream, the fork diff drops to near zero.

If they don't, we're still better off. Rebasing becomes trivial instead of
painful. That alone justifies the restructuring.

## What surfaced along the way

`InfixOperatorExpr` from the recent #505 work was hand-written without going
through the generator pipeline. Every other MVEL node was added properly — the
git history shows commits like "add HalfBinaryExpr. generators done" going back
to the original port. The process is: write the node class with fields, add to
`ALL_NODE_CLASSES`, run the generators. `InfixOperatorExpr` skipped this and is
missing generated methods, metamodel registration, and proper visitor entries.
That needs fixing.

The investigation also confirmed that MVEL3 doesn't use the JavaCC parser at all.
`MvelParser.Factory` has `USE_ANTLR = true` with a comment about eventually
removing the JavaCC path. The `JavaParserMvelParser`, `StaticMvelParser`, and all
the `ParseStart` references to `GeneratedMvelParser` are dead code kept for
reference during the port. Cleaning that up is straightforward once the extension
model is in place.

The design doc identifies eight follow-up items, from fixing `InfixOperatorExpr`
generation to proposing the extension mechanism upstream. The generator
infrastructure change is the linchpin — everything else follows from it.
