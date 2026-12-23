# Graph Provider Modules — Design Spec

**Issue:** mvel/mvel#714
**Date:** 2026-12-23
**Status:** Draft

## Overview

Ship three things that prove the graph DataAccessor SPI (#707) works
across different graph libraries:

1. **JSON schema loader** in `mvel3-core` — `MetaModel.fromJson(Path)`
   reads a declarative graph schema and populates TypeDescriptors and
   PropertyDescriptors. Uses Jackson (optional dependency).

2. **`mvel3-tinkerpop` module** — `TinkerPopDataAccessor` implementing
   `DataAccessor` for TinkerPop 3. `getTypeName()` → `vertex.label()`,
   `get()` → edge traversal + vertex properties.

3. **`mvel3-jgrapht` module** — `JGraphTDataAccessor` implementing
   `DataAccessor` for JGraphT. `getTypeName()` →
   `target.getClass().getSimpleName()`. Requires a `Graph` reference
   since JGraphT holds topology externally.

Two graph libraries with fundamentally different models (label-based vs
generics-based) ensure the DataAccessor SPI isn't overfit to one
library's conventions.

## Prerequisites

Depends on #707's label-based type matching work:

- `DataAccessor.getTypeName(Object)` — default method for label-based
  type resolution
- `TypeStep` and `SelectionStep` with `String typeName` field (class
  nullable for graph-only types)
- `PatternNFA.compile(steps, metaModel, accessor)` — dual-path NFA
  guards: instanceof for class-based, label+subtype via MetaModel for
  string-based steps

## Part 1: JSON Schema Loader

### Schema Format

```json
{
  "types": {
    "Department": {
      "properties": {
        "name": { "type": "String" },
        "budget": { "type": "Integer" }
      },
      "edges": {
        "teams": { "target": "Team", "cardinality": "LIST" }
      }
    },
    "Employee": {
      "supertypes": ["Person"],
      "properties": {
        "name": { "type": "String" },
        "salary": { "type": "Integer" }
      }
    },
    "Manager": {
      "supertypes": ["Employee"],
      "properties": {
        "level": { "type": "String" }
      }
    }
  }
}
```

### Mapping Rules

| JSON element | Maps to |
|---|---|
| Key in `types` | `TypeDescriptor` with that name |
| `properties` entry | `PropertyDescriptor(name, typeName, SINGLE, false, true)` |
| `edges` entry | `PropertyDescriptor(edgeName, targetType, cardinality, false, false)` |
| `supertypes` array | `TypeDescriptor.supertypes()` |
| `cardinality` on edge | `Cardinality` enum value (defaults to `LIST`) |

`javaType` on TypeDescriptor is null for schema-only types — these are
graph nodes identified by label, not by Java class.

### Implementation

`MetaModel.fromJson(Path)` delegates to a package-private
`JsonSchemaLoader` class that handles Jackson parsing. This keeps
MetaModel's public API clean and the parsing logic isolated.

Jackson is added as an `<optional>true</optional>` dependency in
mvel3-core's pom. Users who don't call `fromJson()` don't need Jackson
at runtime.

### API

```java
MetaModel mm = MetaModel.fromJson(Path.of("hospital-graph.json"));
mm.registerAccessor(Vertex.class, new TinkerPopDataAccessor());
```

## Part 2: mvel3-tinkerpop Module

### TinkerPopDataAccessor

Implements `DataAccessor` for TinkerPop 3's `Vertex` model.

| Method | Implementation |
|---|---|
| `getTypeName(target)` | `((Vertex) target).label()` |
| `get(target, property)` | Edges first: `vertex.edges(OUT, property)` → collect adjacent vertices as List. If no edges, vertex property: `vertex.property(property).orElse(null)` |
| `set(target, property, value)` | `vertex.property(property, value)` |
| `has(target, property)` | Vertex property present OR outgoing edges with that label exist |
| `propertyNames(target)` | Union of `vertex.keys()` and distinct outgoing edge labels |

**Edge-as-property semantics:** `get(vertex, "teams")` traverses
outgoing edges labeled "teams" and returns adjacent vertices as a
`List<Vertex>`. This makes edges naturally traversable by the
GraphPatternEngine — `getChildren()` calls `propertyNames()` + `get()`,
so edge-connected vertices appear as children.

### TinkerPopDataAccessorProvider

```java
public class TinkerPopDataAccessorProvider implements DataAccessorProvider {
    @Override
    public void registerOn(MetaModel metaModel) {
        metaModel.registerAccessor(Vertex.class, new TinkerPopDataAccessor());
    }
}
```

ServiceLoader registration via
`META-INF/services/org.mvel3.trait.DataAccessorProvider`.

### Package

`org.mvel3.graph.tinkerpop`

### Dependencies

- `org.apache.tinkerpop:gremlin-core:3.7.3` (compile)
- `org.apache.tinkerpop:tinkergraph-gremlin:3.7.3` (test — in-memory
  graph for tests)

## Part 3: mvel3-jgrapht Module

### Key Difference from TinkerPop

JGraphT's `Graph<V,E>` is external to its vertices. The graph object
holds the topology, not the vertices themselves. A vertex is a plain
Java object; edge connectivity is queried on the `Graph` instance.

This means `JGraphTDataAccessor` needs a reference to the `Graph` to
resolve edges.

### JGraphTDataAccessor

Constructor: `JGraphTDataAccessor(Graph<?,?> graph)`

| Method | Implementation |
|---|---|
| `getTypeName(target)` | `target.getClass().getSimpleName()` |
| `get(target, property)` | Reflective property access first. If no such property, outgoing edges: `graph.outgoingEdgesOf(target)` filtered by edge type, `graph.getEdgeTarget(edge)` collected as List |
| `set(target, property, value)` | Reflective setter |
| `has(target, property)` | Reflective check OR outgoing edges exist for that label |
| `propertyNames(target)` | Reflective property names PLUS distinct edge type names |

**Edge label convention:** JGraphT edges are Java objects, not labeled
strings. The accessor uses the edge class's simple name as the edge
label. For `DefaultEdge`, users define typed edge subclasses (e.g.,
`class TeamsEdge extends DefaultEdge {}`) or use MetaModel schema edge
names mapped to traversal targets.

### No ServiceLoader

Unlike TinkerPop, JGraphT's accessor requires a `Graph` instance at
construction time. Users register manually:

```java
MetaModel mm = MetaModel.fromJson(schemaPath);
mm.registerAccessor(Object.class, new JGraphTDataAccessor(graph));
```

### Package

`org.mvel3.graph.jgrapht`

### Dependencies

- `org.jgrapht:jgrapht-core:1.5.2` (compile)

## Module POM Structure

Three changes to the build:

1. **mvel3-core** — add Jackson as `<optional>true</optional>` dependency
2. **mvel3-tinkerpop** — new module
3. **mvel3-jgrapht** — new module

Parent pom `<dependencyManagement>` additions:
- `org.apache.tinkerpop:gremlin-core:3.7.3`
- `org.apache.tinkerpop:tinkergraph-gremlin:3.7.3`
- `org.jgrapht:jgrapht-core:1.5.2`

Parent pom `<modules>` additions:
- `<module>mvel3-tinkerpop</module>`
- `<module>mvel3-jgrapht</module>`

## Test Plan

### JSON Schema Loader (mvel3-core)

- `MetaModel.fromJson()` loads schema with correct TypeDescriptors
- Property entries create SINGLE-cardinality PropertyDescriptors
- Edge entries create LIST-cardinality PropertyDescriptors with target type
- Supertypes are preserved: `mm.isSubtype("Manager", "Employee")` → true
- Missing file throws meaningful error
- Malformed JSON throws meaningful error

### TinkerPop Integration (mvel3-tinkerpop)

Hospital hierarchy built with TinkerGraph (in-memory):

- Hospital → Department("Surgery", budget=200000) → Team("CardiacTeam")
  → Employee("Alice", salary=80000), Manager("Bob", salary=90000,
  level="VP")
- Hospital → Department("Research", budget=50000) → Employee("Dave",
  salary=60000)

*Graph patterns as first-class MVEL expressions:*
- `hospital./ Department* / <Employee>[salary > 50000]` — returns
  Alice, Bob, Carol
- Pattern in for loop — iterate found employees, collect names
- Pattern assigned to variable — `highPaid = hospital./ ...`
- Pattern in conditional — `if (hospital./ ... .size() > 0)`
- Predicate on traversal step — `Department[budget > 100000]*` filters
  to Surgery only
- Subtype matching — `<Manager>` matches Manager but not Employee
- `getTypeName()` returns vertex label

### JGraphT Integration (mvel3-jgrapht)

Same hospital hierarchy built with `SimpleDirectedGraph`:

- Vertices are POJOs (Department, Employee, Manager classes)
- Typed edge subclasses for edge discrimination
- Same expression patterns as TinkerPop — proves SPI generality
- `getTypeName()` returns class simple name
- Edge traversal via `graph.outgoingEdgesOf()` + `getEdgeTarget()`

### Cross-Backing-Store (mvel3-core)

- Mixed Map-backed + MetaModel-registered types in one graph
- DataAccessor fallback chain works across heterogeneous nodes

## Trade-offs

- **Jackson as optional dependency in mvel3-core** — users who don't
  call `fromJson()` don't need Jackson at runtime. The alternative
  (separate module) was rejected as over-engineered for a single static
  method.
- **Edge/property namespace collision** — edges and scalar properties
  share the `get()`/`propertyNames()` namespace. Unlikely in practice
  but possible. A separate `getEdgeTargets()` method was rejected to
  avoid SPI changes.
- **JGraphT edge labeling** — requires typed edge subclasses or
  MetaModel schema mapping. `DefaultEdge` alone doesn't carry
  discriminating information. This is inherent to JGraphT's design,
  not a limitation of the accessor.

## References

- mvel/mvel#714 — Graph provider modules issue
- mvel/mvel#707 — OOPath over generic graph API (DataAccessor SPI +
  label-based type matching)
- mvel/mvel#701 — OOPath recursive descent / graph pattern algebra
- `DataAccessor.java` — pluggable property access SPI
- `DataAccessorProvider.java` — ServiceLoader-based accessor discovery
- `MetaModel.java` — type registry, accessor lookup, subtype resolution
- `GraphPatternEngine.java` — NFA-driven graph traversal
- `Finder.java` — traversal wrapper with consumption control
- `PatternStep.java` — TypeStep/SelectionStep with label-based overloads
  (commit 5b0dfd72)
- `PatternNFA.java` — dual-path NFA guard compilation (commit e8239fea)
- `mvel3-trait-jackson/` — existing module pattern for DataAccessor +
  DataAccessorProvider + ServiceLoader
- TinkerPop 3 Vertex/Edge API
- JGraphT Graph<V,E> API
