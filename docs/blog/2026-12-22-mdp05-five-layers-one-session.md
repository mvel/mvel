---
layout: post
title: "Five Layers, One Session"
date: 2026-12-22
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [oopath, graph-traversal, nfa, implementation, data-accessor]
series: issue-701-oopath-recursive-descent
---

# Five Layers, One Session

Continuing from [Regex for Graphs](2026-12-22-mdp04-regex-for-graphs.md), which ended with "everything else is implementation." This is that implementation.

The design spec had five batches and eight tasks. We built seven of them in one session — all the way from DataAccessor wiring to end-to-end MVEL expressions like `hospital./..<Doctor>[active]/name` returning `["Dr. Smith", "Dr. Wilson"]`. Only the transpiler (compiled mode) remains.

## The Architecture That Made It Possible

Each layer does one thing and can be tested independently:

![Graph pattern compilation pipeline](images/2026-12-22-graph-pattern-pipeline.svg)

**PatternStep** — sealed interface hierarchy. Five record types: `TypeStep`, `SelectionStep`, `WildcardStep`, `PropertyStep`, `GroupStep`. Each carries a `Quantifier` and an optional predicate. Immutable builder methods return new instances: `PatternStep.type(Department.class).star()`.

**PatternNFA** — compiles a list of `PatternStep` into a nondeterministic finite automaton via Thompson's construction. Each step becomes NFA states and transitions. Quantifiers map to standard NFA transformations: `*` = epsilon loop, `+` = match then loop, `?` = epsilon bypass. Groups with alternation become multiple epsilon branches.

**GraphPatternEngine** — the traversal core. DFS over an object graph with NFA simulation running alongside. At each node: advance active NFA states against the node's type, check for accept states (emit if matched), enumerate children via `DataAccessor`, push children onto the stack with the advanced state set. Identity-based visited set for cycle detection. Terminal types (primitives, String, java.time, UUID) stop the descent.

**Finder\<T\>** — immutable consumption wrapper. `.toList()`, `.first()`, `.count()`, `.limit(n)`, `.dedup()`. Each call creates a fresh engine and iterator, so a Finder is reusable.

**Interpreter integration** — the visitor walks OOPath segments, detects graph pattern constructs (`<Type>`, quantifiers, wildcards, groups, `..` sugar), builds `PatternStep` lists from the parse tree, compiles to NFA, and runs the engine. Remaining plain segments (like `/name`) continue processing normally after the pattern match.

This layering meant 90 tests across the stack before the interpreter was even touched. When the end-to-end wiring failed, I knew exactly which layer to look at.

## Two Bugs Worth Knowing About

**ReflectiveDataAccessor didn't understand records.** The accessor looks for `getName()` and `isActive()` patterns. Java records expose `name()` and `active()` — no prefix. The engine traversed the graph but found nothing because it couldn't enumerate record properties. The fix: check `clazz.isRecord()` and use `RecordComponent.getAccessor()`. But that wasn't enough — record accessor methods on package-private inner classes (like test records) throw `IllegalAccessException` when invoked from a different package. `trySetAccessible()` on each method at cache-build time fixed it. The getter cache means this cost is paid once per class.

**The lexer ate the recursive descent syntax.** `..<Employee>` should be `RANGE` (`..`) followed by `LT` (`<`). But the MVEL lexer already has `RANGE_EXCL` defined as `..<` — the exclusive range operator. Longest match wins: `..<` tokenises as `RANGE_EXCL`, not `RANGE` + `LT`. The fix was simple — use the `RANGE_EXCL` token directly in the grammar rule instead of trying to compose `RANGE LT`. The lexer was already doing the right thing; the grammar just needed to agree with it.

## The Grammar Design

The OOPath segment rule grew from two alternatives to seven:

```
ooPathSegment
    : identifier quantifier '[' pred ']'?       // Department*
    | '<' identifier '>' '[' pred ']'?           // <Employee>[active]
    | '*' quantifier? '[' pred ']'?              // wildcard
    | '(' alternation ')' quantifier?            // (Dept|Div)*
    | '..<' identifier '>' '[' pred ']'?         // ..<Type> sugar
    | identifier '[' pred ']'?                   // property access (existing)
    | '[' pred ']'                               // predicate only (existing)
    ;
```

ANTLR4's adaptive prediction handles the disambiguation. `Department*` can't match the plain `identifier` alternative because `*` isn't in the follow set. `<Employee>` can't match because `<` isn't an identifier. The existing OOPath tests pass unchanged — the new alternatives only match when graph pattern syntax is present.

## What This Opens Up

The pattern language works over any object graph reachable via `DataAccessor`. JSON documents via `MapDataAccessor`. Domain models via `ReflectiveDataAccessor`. Custom backing stores — Jackson's `JsonNode`, JPA entities, whatever — just register an accessor. The NFA doesn't care how properties are enumerated; it only cares about types and transitions.

The transpiler (Batch 5) will generate Java code that constructs `PatternNFA` at compile time and runs `Finder<T>` at runtime. The interpreted mode is the proof that the algebra works. Compiled mode makes it fast.
