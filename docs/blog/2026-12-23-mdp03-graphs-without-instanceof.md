---
layout: post
title: "Graphs Without instanceof"
date: 2026-12-23
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [oopath, graph-patterns, data-accessor, metamodel, type-matching]
---

# Graphs Without instanceof

The graph pattern algebra (#701) is built on a simple assumption: nodes
have Java types. `Department*` compiles to an NFA guard that calls
`Department.class.isInstance(node)`. The whole system — TypeStep,
SelectionStep, the NFA guard predicates, the `Finder<T>` return type —
relies on `Class<?>` objects existing for every type name in a pattern.

That assumption breaks the moment someone wants to traverse a TinkerPop
graph. A TinkerPop `Vertex` is just `Vertex`. Its "type" is a string
label — `vertex.label()` returns `"Department"`, not `Department.class`.
There's no `instanceof` to call.

The question was whether this means a new SPI, new pattern syntax,
or a fundamental redesign. It turned out to be none of those.

## The Insight: DataAccessor Is Already Enough

I spent time thinking about a `GraphProvider` interface with methods
like `getAdjacent()`, `getAllAdjacent()`, `getLabel()`. Then I realised
the existing `DataAccessor` already does what graph traversal needs —
string-keyed property access. The conceptual mapping is clean:

| Object graph | Generic graph | Pattern syntax |
|---|---|---|
| Java class name | Vertex label | Type step: `Department` |
| Getter method | Edge label | Property step: `teams` |
| Field return type | Adjacent vertex label | Schema property type |
| Property value | Vertex property | Predicate: `[salary > 50000]` |

Edge labels map to property names. Vertex labels map to type names.
`DataAccessor.get(vertex, "teams")` returns adjacent vertices via
"teams" edges. The pattern language already has both concepts — type
steps and property steps. No syntax changes needed.

## The Type Safety Question

The hard design question was whether to allow schema-less graph
traversal. Without a schema, `Departmnet*` (typo) silently matches
nothing at runtime. You'd have no way to know why your query returned
empty results.

The answer: MetaModel registration is required. If you want to
traverse a graph with patterns, you register your vertex labels as
`TypeDescriptor` entries — with their properties, cardinalities, and
subtype relationships. The pattern compiler validates against the
schema at compile time, same as it does for POJOs through the type
solver.

This isn't a burden. Production graphs have schemas. JanusGraph has
`JanusGraphManagement`. Neo4j has constraints. Schema-less graphs are
prototyping tools, not production infrastructure. And for prototyping,
manual registration is a few lines of code that forces you to think
about your graph structure — which you should be doing anyway.

## Dual-Path NFA Guards

The implementation came down to one change in `PatternNFA`: the guard
predicate construction. When a `TypeStep` has a `Class<?>`, the guard
does `instanceof` as before. When the class is null (graph-only type),
the guard calls `DataAccessor.getTypeName(node)` to get the vertex
label, then `MetaModel.isSubtype(label, expectedType)` to check
against the schema — including subtype matching.

![Dual-path type matching in NFA guards](images/707-dual-path-guard.svg)

The `DataAccessor` interface gained one default method:

```java
default String getTypeName(Object target) {
    return null;
}
```

Existing implementations return null (use `instanceof`). Graph
implementations override it to return the vertex label. The engine
doesn't need to know which path answered the question.

## What Graph Code Looks Like

A `MapGraphDataAccessor` that uses `Map<String, Object>` nodes with
a `"__type"` key convention:

```java
MetaModel mm = new MetaModel();
mm.register(new TypeDescriptor("Department", null, Map.of(
    "teams", new PropertyDescriptor("teams", "Team", LIST, false, false),
    "name",  new PropertyDescriptor("name", "String", SINGLE, false, false)
), List.of()));
// ... register Team, Doctor ...
mm.registerAccessor(Map.class, new MapGraphDataAccessor());

var nfa = PatternNFA.compile(List.of(
    PatternStep.wildcard().star(),
    PatternStep.select("Doctor")
), mm, accessor);

Finder<Object> finder = new Finder<>(hospital, nfa, Object.class, mm);
List<Object> doctors = finder.toList();
```

Same pattern syntax. Same NFA compilation. Same Finder API. The only
difference is the backing data and the type resolution path.

## Property Access, Not Method Calls

One constraint kept the design safe: graph nodes support property
access only. No method calls, no arbitrary expressions on node values.
If `salary` doesn't exist on a node, the predicate evaluator gets
null — no match, no error. The blast radius of "wrong type" is just
"pattern doesn't match," not a `NoSuchMethodException` from calling a
nonexistent getter.

This matters because it bounds the risk of dynamic typing. You can't
write `vertex.calculateBonus().formatCurrency()` on something that
might not be an Employee. You can only write `[salary > 50000]` where
`salary` either resolves to a value or doesn't.

## What This Opens Up

The graph pattern algebra now works over any backing store that can
implement `DataAccessor` — TinkerPop, JGraphT, Neo4j embedded, plain
Maps, anything with vertices and edges. MVEL3 doesn't ship provider
implementations (no new dependencies), but the contract is there for
users or library maintainers to build on.

The next interesting question is edge properties in predicates —
`Department / teams[since > 2020] / <Employee>` where the predicate
is on the edge, not the vertex. That's a v2 problem. For now, edges
are navigation-only, and that's enough to make graph patterns useful.
