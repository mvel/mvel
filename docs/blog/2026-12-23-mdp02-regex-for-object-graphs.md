---
layout: post
title: "Regex for Object Graphs"
date: 2026-12-23
entry_type: article
subtype: explanation
projects: [mvel/mvel]
tags: [oopath, graph-traversal, pattern-matching, nfa, type-safety, mvel3]
---

# Regex for Object Graphs

Every language that navigates object graphs makes you spell out the path. XPath gives you `//employee`, jq gives you `..`, Gremlin gives you `repeat/until/emit`. They all assume you know the shape of the graph — or they give up type safety entirely and hand you untyped results.

MVEL3 takes a different approach. Graph traversal patterns are type-safe regular expressions over the type graph, compiled to NFAs via Thompson's construction, and executed against any object graph reachable through the DataAccessor SPI.

## The Pattern Language

A hospital has departments. Departments have teams. Teams have doctors. Finding all doctors looks like this:

```mvel
hospital./..<Doctor>
```

The `..` is sugar. It desugars to `*` (any type, zero or more) followed by `<Doctor>` (select Doctor nodes). The angle brackets distinguish selection — what you want back — from traversal — what you pass through. The full unsugared form:

```mvel
hospital./ * / <Doctor>
```

Add a predicate and the selection filters:

```mvel
hospital./..<Doctor>[salary > 130000]
```

This is where it gets interesting. The traversal path isn't fixed — it's a pattern with quantifiers:

```mvel
hospital./ (Department / Team)+ / <Doctor>[active]
```

One or more Department-then-Team pairs, then select active Doctors. The quantifiers are the same as regex: `*` (zero or more), `+` (one or more), `?` (optional), `{n}` (exactly n), `{n,m}` (range).

Inside groups, bare identifiers are type names — not properties. This is where the full power shows up. If the hierarchy has both Departments and Divisions:

```mvel
company./ (Department | Division)* / <Doctor>
```

Any mix of Department or Division nodes, terminated by Doctor selection. Groups compose with quantifiers and nest to arbitrary depth:

```mvel
company./ ((Department | Division) / Team)+ / <Doctor>[active]
```

One or more repetitions of "either Department or Division, followed by Team," terminated by an active Doctor. Outside a group, a bare name like `departments` is a property access — the grammar uses syntactic markers (quantifiers, angle brackets, groups) to tell types from properties.

The result is always typed. `<Doctor>` means the expression returns `List<Doctor>`. Predicates filter but don't change the type. Property continuation chains naturally:

```mvel
hospital./..<Doctor>[active]/name
```

Returns `List<String>` — the names of all active doctors, wherever they sit in the hierarchy.

## How It Works

![Pattern compilation and graph traversal](images/2026-12-23-mdp02-pattern-to-traversal.svg)

Each pattern step compiles to NFA states and transitions via Thompson's construction. `Department*` becomes a state with a self-loop on Department-typed nodes. `<Doctor>` becomes a transition to an accept state that emits. Alternation becomes epsilon branches. Groups become sub-NFAs with their own quantifier wrappers.

At runtime, the engine runs DFS over the object graph with NFA simulation alongside. At each node: advance active NFA states against the node's type, check for accept states, enumerate children via DataAccessor, push children with the advanced state set. Identity-based ancestry tracking prevents cycles. Terminal types — primitives, String, java.time, UUID — stop the descent automatically.

The DataAccessor SPI is what makes this work over any backing store. `ReflectiveDataAccessor` handles POJOs and Java records. `MapDataAccessor` handles `Map<String, Object>` — which means JSON documents, configuration objects, anything map-shaped. Register a custom accessor and graph patterns work over JPA entities, Jackson `JsonNode` trees, or protocol buffer messages without the pattern language knowing or caring.

## What This Gives You

Gremlin has graph traversal but no compile-time type safety — results come back as `Object`. XPath has path patterns but no type system at all. Cypher has regex-like path patterns but no compile-time verification. jq has recursive descent but is dynamically typed end to end. CEP engines have pattern matching with cardinality and alternation, but over temporal event streams, not spatial object structures.

MVEL3's graph patterns combine type-safe selection with regex cardinality, alternation, and predicates over typed object graphs. The NFA compilation model is well-understood theory — Thompson's construction has been compiling regex since 1968 — applied to a domain where nobody has used it before.

The pattern language works in both interpreted and compiled modes. In interpreted mode, the engine builds PatternStep objects from the parse tree and runs the NFA directly. In compiled mode, the transpiler generates Java source that constructs the NFA at load time and runs `Finder<T>` at evaluation time. Both modes produce identical results — verified by cross-path consistency tests that run every pattern in both modes and compare outputs.

The patterns compose with the rest of OOPath. Plain property segments before or after graph patterns work normally. `hospital./departments[budget > 400000]/..<Doctor>/name` navigates departments with a budget filter, then recursively finds all doctors, then extracts their names. Each segment does one thing. They chain.
