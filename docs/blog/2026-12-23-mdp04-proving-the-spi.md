---
layout: post
title: "Proving the SPI"
date: 2026-12-23
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [oopath, graph, spi, tinkerpop, jgrapht, dataaccessor]
series: issue-707-oopath-graph-api
---

# Proving the SPI

The DataAccessor SPI from #707 was designed to make OOPath graph patterns work over any backing store — not just POJOs. The question was whether the interface was general enough, or whether it was secretly shaped by the POJO assumptions it replaced. The only way to answer that is to implement it against two graph libraries with fundamentally different models and see what breaks.

TinkerPop and JGraphT were chosen deliberately. TinkerPop's Vertex carries its own topology — you ask the vertex for its edges and adjacent vertices. JGraphT's `Graph<V,E>` holds the topology externally — a vertex is a plain Java object, and you ask the Graph for edges and targets. If the DataAccessor interface works for both without modification, it's general. If it doesn't, the interface needs redesigning before more code builds on it.

It works. No SPI changes were needed.

## What Edges as Properties Looks Like

The key design decision: graph edges appear as properties through the same `get(target, propertyName)` method that returns scalar values. When TinkerPopDataAccessor receives `get(vertex, "departments")`, it checks for outgoing edges with that label before checking vertex properties. If edges exist, it returns the adjacent vertices as a List. The GraphPatternEngine doesn't need to know the difference — it calls `propertyNames()` to discover children and `get()` to traverse them.

For JGraphT, the same principle but with an inverted lookup. The accessor holds a reference to the `Graph` and calls `graph.outgoingEdgesOf(target)`, filtering by edge class name. Edge labels are the edge class's simple name — `EmployeesEdge`, `DepartmentsEdge` — because JGraphT edges are Java objects, not labeled connections.

![DataAccessor SPI — two graph models, one interface](images/dataccessor-spi-two-models.svg)

## The instanceof Guard

The first integration test run threw a `ClassCastException`. The pattern NFA walks the entire reachable graph, and when the TinkerPopDataAccessor encountered a String property value (a vertex's "name"), it tried to cast it to Vertex. The fix: every DataAccessor method now guards with `instanceof Vertex` and returns null/empty for non-Vertex objects. The GraphPatternEngine already handles null returns gracefully — terminal types like String and Integer are skipped by the TerminalTypes check in `getChildren()`, but the NFA guard evaluation happens before `getChildren()` is called.

This was a gap in #707's design that only surfaced with a real graph library. The Map-backed test accessor used in #707 never hit it because Map's `get()` doesn't throw on wrong types — it returns null. TinkerPop's vertex API is strict.

## JSON Schema Loading

`MetaModel.fromJson(Path)` reads a declarative graph schema — types with scalar properties and typed edges — into the MetaModel's type registry. The schema separates properties from edges explicitly, which maps cleanly to `PropertyDescriptor` cardinality: properties get `SINGLE`, edges get `LIST`.

One thing the code review caught: the initial implementation registered types in document order, which would fail if a JSON schema declared Manager before Employee. A topological sort by supertype dependencies fixed it — supertypes are always registered first, regardless of declaration order.

## What This Proves

The DataAccessor SPI generalises across both models without modification. 33 tests pass across three modules. The MetaModel type registry, the NFA pattern engine, and the Finder traversal wrapper all work with both TinkerPop vertices (label-based identity, vertex-centric topology) and JGraphT POJOs (class-based identity, external topology).

The next step is unifying these graph patterns with temporal CEP patterns (#709) — same NFA algebra, different traversal semantics. The fact that the SPI already handles label-based and class-based type identity means the temporal extension can build on it without forking the type matching logic.
