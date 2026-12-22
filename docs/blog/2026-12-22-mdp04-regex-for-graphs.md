---
layout: post
title: "Regex for Graphs"
date: 2026-12-22
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [oopath, graph-traversal, pattern-matching, nfa, type-safety]
series: issue-701-oopath-recursive-descent
---

# Regex for Graphs

We started the day trying to add recursive descent to OOPath. jq has `..`, XPath has `//`, Gremlin has `repeat/until/emit`. MVEL3 had none of these. The original issue framed it as "find Employee anywhere in the graph."

The first attempt was `find()` as a method with a type witness: `org.<Employee>find(e -> e.salary > 50000)`. The type witness provided compile-time type safety on the lambda parameters — standard Java generics, nothing invented. That part worked. But then we needed to specify *how* to traverse: which types to enter, which properties to follow, how deep.

That question — how to specify traversal constraints — is what broke the design open.

## The Traversal Specification Problem

The sub-DSL started small. `.traverse(departments)` to constrain properties. `.traverseOver(Department)` to constrain types. Each needed predicates. Each needed include/exclude semantics. `!` for exclusion (Ant-style). Per-type predicates via `.<Department>traverseOver(d -> d.budget > 0)`.

Then the realisation: each OOPath segment could itself be a find. The `..` prefix on any segment means "recursive descent at any depth." `org./..departments` finds the `departments` property anywhere. `org./..<Employee>()` finds Employee nodes anywhere.

And once every segment can be recursive, the question becomes: what cardinality? Zero-or-more Departments, then one-or-more Teams, then Employee. That's regex quantifiers over a type graph. `Department* / Team+ / <Employee>`.

![NFA-driven graph pattern matching](images/2026-12-22-graph-pattern-nfa.svg)

## The Pattern Language

The final design is a graph pattern algebra embedded in OOPath:

```mvel
org./ (Department | Division)* / Team? / <Employee>[salary > 50000]
```

Each step has a type (what to match), a quantifier (how many), and an optional predicate. Steps compose with `/` (concatenation) and `|` (alternation). Grouping with `()`. The `<Type>` marker distinguishes selection (emit into results) from traversal (pass through).

The pattern compiles to an NFA via Thompson's construction — the same algorithm that compiles regex. At runtime, the NFA drives graph traversal: at each node, check NFA transitions against the node's type, advance the state machine, emit when an accept state is reached. Cycle detection via ancestry-path tracking prevents infinite loops on circular graphs.

## Two Axes, One Pattern

The design crystallised into two orthogonal concerns:

1. **What you traverse over** — which types to enter, which properties to follow. This is the navigation scaffolding.
2. **What you're looking for** — which nodes to emit. This is the selection.

Alternation and union types are fine in the traversal pattern — `(Department | Division)*` doesn't affect the return type. Only the selection step must be a single type. Type safety on the return, flexibility on the route.

## What No Existing Language Has

Gremlin has graph traversal but no compile-time type safety. XPath has path patterns but no type system. Cypher has regex path patterns but no compile-time verification. jq has recursive descent but no types at all. CEP engines have pattern matching with cardinality and alternation, but over temporal event streams, not spatial graph structures.

MVEL3's graph pattern algebra combines all of these: type-safe pattern matching with regex cardinality, alternation, and predicates over typed object graphs, backed by any data store via the DataAccessor SPI. The NFA compilation model is well-understood theory applied to a novel domain.

## What's Next

The implementation plan has five batches: wire OOPath to the DataAccessor SPI (the type fix that was always needed), build the pattern data model and NFA compiler, build the graph traversal engine, integrate with the ANTLR grammar and interpreter, and add transpiler support. The simple `..` syntax is sugar for the common case — `org./..<Employee>` desugars to `org./ * / <Employee>`, which is "any type, zero-or-more, then select Employee."

The pattern language is the architecture. Everything else is implementation.
