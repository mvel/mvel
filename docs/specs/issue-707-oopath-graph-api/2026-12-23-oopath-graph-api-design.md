# OOPath over Generic Graph API — Design Spec

**Issue:** mvel/mvel#707
**Date:** 2026-12-23
**Status:** Draft

## Overview

Extend the graph pattern algebra (#701) to work over generic graph APIs
(TinkerPop, JGraphT, Neo4j embedded, etc.) via the existing DataAccessor
SPI. No new SPI, no new pattern syntax — graph support is a DataAccessor
implementation plus MetaModel schema registration.

The key insight: the existing pattern language already models graphs.
Type steps (UpperCamelCase) match vertex labels. Property steps
(lowerCamelCase) navigate edge labels. The only gap is in the runtime
layer — how the engine resolves types and navigates relationships when
the backing data isn't POJOs.

## Design Principles

1. **No dynamic language behavior.** Graph nodes are schema-registered.
   Every type name and edge label in a pattern is validated against the
   MetaModel at compile time. A misspelled edge label is a compilation
   error, not a silent runtime no-match.

2. **Property access only.** Graph nodes support string-keyed property
   access. No method calls, no arbitrary expressions on graph node
   values. Predicates evaluate scalar properties by name.

3. **DataAccessor is sufficient.** The existing SPI (`get`, `set`,
   `has`, `propertyNames`) covers graph property access and edge
   traversal. No new SPI needed.

4. **MetaModel is the universal schema.** Graph providers map their
   backend's schema (JanusGraph management, Neo4j constraints, manual
   registration) into TypeDescriptor/PropertyDescriptor. MVEL3 doesn't
   depend on any external schema standard.

## Conceptual Mapping

| POJO world | Graph world | Pattern syntax |
|---|---|---|
| Java class name | Vertex label | Type step: `Department` |
| Field/getter name | Edge label | Property step: `teams` |
| Field return type | Adjacent vertex label | Type of property in schema |
| Property value (String, int) | Vertex property | Predicate: `[salary > 50000]` |
| `instanceof` check | Label string comparison | NFA guard |

## Schema Registration

Graph support requires MetaModel registration before pattern
compilation. This is the contract that enables compile-time validation.

### Manual Registration

For schema-less backends or prototyping:

```java
MetaModel mm = new MetaModel();

mm.register(new TypeDescriptor("Department", null, Map.of(
    "name",   new PropertyDescriptor("name", "String", SINGLE, false, false),
    "budget", new PropertyDescriptor("budget", "Integer", SINGLE, false, false),
    "teams",  new PropertyDescriptor("teams", "Team", LIST, false, false)
), List.of()));

mm.register(new TypeDescriptor("Team", null, Map.of(
    "name",    new PropertyDescriptor("name", "String", SINGLE, false, false),
    "members", new PropertyDescriptor("members", "Employee", LIST, false, false)
), List.of()));

mm.register(new TypeDescriptor("Employee", null, Map.of(
    "name",   new PropertyDescriptor("name", "String", SINGLE, false, false),
    "salary", new PropertyDescriptor("salary", "Integer", SINGLE, false, false),
    "active", new PropertyDescriptor("active", "Boolean", SINGLE, false, false)
), List.of()));
```

Note: `javaType` is null for graph-only types. These exist only as
MetaModel schema entries — there is no Java class backing them.

### Auto-population from Backend Schema

For schema-aware backends, the DataAccessor implementation can
populate MetaModel from the backend's native schema:

```java
// JanusGraph example
JanusGraphDataAccessor accessor = new JanusGraphDataAccessor(graph);
accessor.registerSchema(mm);  // reads JanusGraphManagement, creates TypeDescriptors

// Now patterns compile against the auto-populated schema
```

The `registerSchema` method is a convention on DataAccessor
implementations, not a required interface method. Each backend
translates its own schema format into TypeDescriptors and
PropertyDescriptors.

## DataAccessor Implementation

A graph DataAccessor bridges the graph library's API into the
string-keyed property access model:

```java
public class TinkerPopDataAccessor implements DataAccessor {

    @Override
    public Object get(Object target, String property) {
        Vertex v = (Vertex) target;
        // Try edge traversal first
        Iterator<Edge> edges = v.edges(Direction.OUT, property);
        if (edges.hasNext()) {
            List<Vertex> adjacent = new ArrayList<>();
            edges.forEachRemaining(e -> adjacent.add(e.inVertex()));
            return adjacent;
        }
        // Fall back to vertex property
        VertexProperty<?> vp = v.property(property);
        return vp.isPresent() ? vp.value() : null;
    }

    @Override
    public boolean has(Object target, String property) {
        Vertex v = (Vertex) target;
        return v.edges(Direction.OUT, property).hasNext()
            || v.property(property).isPresent();
    }

    @Override
    public Set<String> propertyNames(Object target) {
        Vertex v = (Vertex) target;
        Set<String> names = new LinkedHashSet<>();
        // Edge labels (navigable)
        v.edges(Direction.OUT).forEachRemaining(e -> names.add(e.label()));
        // Vertex properties (scalar, for predicates)
        v.keys().forEach(names::add);
        return names;
    }

    @Override
    public void set(Object target, String property, Object value) {
        ((Vertex) target).property(property, value);
    }
}
```

This is illustrative — MVEL3 does not ship TinkerPop implementations.
The contract is DataAccessor; implementations are user/library provided.

## NFA Guard: Label-Based Type Matching

The current NFA guard in `PatternNFA.buildTypeFragment()` uses
`step.type().isInstance(o)`. This requires a Java `Class` object,
which graph-only types don't have.

### Change: Dual-Path Type Matching

The NFA transition guard needs a dual path:

1. **Java class available** (`TypeDescriptor.javaType() != null`):
   use `instanceof` as today — fast, exact.

2. **Label-based** (`TypeDescriptor.javaType() == null`): resolve the
   node's type name and compare against the step's expected type name,
   including subtype checking via `MetaModel.isSubtype()`.

#### Resolving a Node's Type Name

The engine needs to determine what "type" a graph node is. Two cases:

- **POJO nodes:** `node.getClass().getSimpleName()` or
  `MetaModel.getTypeForClass(node.getClass()).name()`.
- **Graph nodes:** The DataAccessor or MetaModel must provide this.

Add a method to DataAccessor:

```java
default String getTypeName(Object target) {
    return null;  // default: use class-based matching
}
```

Graph DataAccessor implementations override this:

```java
// TinkerPop
@Override
public String getTypeName(Object target) {
    return ((Vertex) target).label();
}
```

When `getTypeName()` returns non-null, the NFA guard uses string-based
label matching against the MetaModel. When it returns null, the guard
falls back to `instanceof`.

#### Guard Construction

`PatternNFA.buildTypeFragment()` changes from:

```java
Predicate<Object> guard = o -> step.type().isInstance(o) && step.predicate().test(o);
```

To accepting either a `Class<?>` or a type name string:

```java
// Class-based (POJO path, unchanged)
Predicate<Object> guard = o -> type.isInstance(o) && predicate.test(o);

// Label-based (graph path)
Predicate<Object> guard = o -> {
    String label = accessor.getTypeName(o);
    return label != null
        && metaModel.isSubtype(label, expectedTypeName)
        && predicate.test(o);
};
```

The MetaModel and DataAccessor must be available during NFA compilation
for the graph path. Currently `PatternNFA.compile()` is static and
takes only `List<PatternStep>`. This needs to accept a context that
includes MetaModel and DataAccessor resolution.

### PatternStep Changes

`PatternStep.TypeStep` currently holds `Class<?> type`. For graph
types, there is no class. The step needs to support either:

```java
record TypeStep(Class<?> type, String typeName, Quantifier quantifier,
                Predicate<Object> predicate) implements PatternStep {
    // type is null for graph-only types
    // typeName is always set (class simple name for POJOs, label for graph)
}
```

Similarly for `SelectionStep` — holds both `Class<?>` (nullable) and
`String typeName`.

## Finder Return Type

For POJO patterns, `Finder<Employee>` gives a typed result. For graph
patterns where `<Employee>` is a label with no Java class:

**`Finder<Object>`** — the selection step filters by label, but the
Java generic is the runtime node type (`Vertex`, `Map`, etc.). The
caller knows what graph library they're using and can cast:

```java
Finder<Object> finder = new Finder<>(root, nfa, Object.class, metaModel);
List<Object> employees = finder.toList();
// Each result is a Vertex with label "Employee"
// The user casts to their graph library's vertex type
```

Alternatively, the user parameterizes Finder with their vertex type:

```java
Finder<Vertex> finder = new Finder<>(root, nfa, Vertex.class, metaModel);
List<Vertex> employees = finder.toList();
```

The `selectType` in `Finder` and `GraphPatternEngine` becomes the
backing node type (Vertex, Map, Object), not the logical type. Label
matching happens in the NFA guard; the Java generic provides the cast.

## End-to-End User Code

### TinkerPop graph with manual schema

```java
// 1. Set up MetaModel with graph schema
MetaModel mm = new MetaModel();
mm.register(new TypeDescriptor("Department", null, Map.of(
    "teams", new PropertyDescriptor("teams", "Team", LIST, false, false),
    "name",  new PropertyDescriptor("name", "String", SINGLE, false, false)
), List.of()));
mm.register(new TypeDescriptor("Team", null, Map.of(
    "members", new PropertyDescriptor("members", "Employee", LIST, false, false)
), List.of()));
mm.register(new TypeDescriptor("Employee", null, Map.of(
    "name",   new PropertyDescriptor("name", "String", SINGLE, false, false),
    "salary", new PropertyDescriptor("salary", "Integer", SINGLE, false, false)
), List.of()));

// 2. Register DataAccessor for TinkerPop vertices
mm.registerAccessor(TinkerVertex.class, new TinkerPopDataAccessor());

// 3. Pattern — same syntax as POJO graphs
// Department* / <Employee>[salary > 50000]
PatternNFA nfa = PatternNFA.compile(List.of(
    PatternStep.type("Department").star(),
    PatternStep.select("Employee").where(e -> {
        DataAccessor a = mm.findAccessor(e);
        return ((Integer) a.get(e, "salary")) > 50000;
    })
), mm);

Finder<Vertex> finder = new Finder<>(orgVertex, nfa, Vertex.class, mm);
List<Vertex> highPaid = finder.toList();
```

### JanusGraph with auto-populated schema

```java
// 1. Create accessor — auto-populates MetaModel from JanusGraph schema
JanusGraphDataAccessor accessor = new JanusGraphDataAccessor(graph);
MetaModel mm = new MetaModel();
accessor.registerSchema(mm);
mm.registerAccessor(JanusGraphVertex.class, accessor);

// 2. Same pattern API
PatternNFA nfa = PatternNFA.compile(List.of(
    PatternStep.type("Department").star(),
    PatternStep.select("Employee")
), mm);

Finder<JanusGraphVertex> finder = new Finder<>(root, nfa, JanusGraphVertex.class, mm);
```

### MVEL expression (interpreted mode)

```mvel
// With MetaModel and DataAccessor registered on the context:
org./ Department* / teams / <Employee>[salary > 50000]
```

The interpreter resolves `Department` as a type step (vertex label),
`teams` as a property step (edge label), and `<Employee>` as a
selection step (vertex label) — all validated against MetaModel.

## Interpreter Integration

The interpreter (`Mvel3InterpreterVisitor`) builds PatternStep objects
from the ANTLR AST during `visitOoPathNavigationExpression`. Currently
it resolves type names to `Class<?>` via the type solver. For graph
types with no Java class:

1. When the type solver can't resolve a name to a class, check
   MetaModel for a TypeDescriptor with that name.
2. If found and `javaType` is null, create a label-based TypeStep
   (using the string overload `PatternStep.type(String)`).
3. If not found in either, compilation error — unknown type.

Property steps work unchanged — edge labels resolve through the
DataAccessor at runtime. The interpreter validates property names
against the TypeDescriptor's property map when MetaModel is available.

## Implementation Scope

### Changes Required

1. **DataAccessor** — add `default String getTypeName(Object target)`
2. **PatternStep.TypeStep** — add `String typeName` field, make
   `Class<?> type` nullable
3. **PatternStep.SelectionStep** — same treatment
4. **PatternStep factory methods** — add `type(String)` and
   `select(String)` overloads for label-based steps
5. **PatternNFA.compile()** — accept MetaModel context for label-based
   guard construction
6. **GraphPatternEngine** — use `DataAccessor.getTypeName()` for
   label resolution in guards
7. **Finder** — works as-is; Java generic is the backing node type

### Not In Scope

- Shipping DataAccessor implementations for specific graph libraries
  (TinkerPop, JGraphT, Neo4j) — users provide these
- Edge properties in pattern predicates — edges are navigation only
  in v1
- Bidirectional edge traversal — outgoing edges only in v1
- Multi-label vertices — one label per vertex in v1
- Graph mutation through patterns — read-only traversal

## Test Plan

### TCK Tests (MVELCompilerTest)

Themed examples — social network graph:

**Schema registration and validation:**
- Register graph types with null javaType, verify pattern compilation
- Misspelled type name in pattern → compile error
- Misspelled edge label in pattern → compile error
- Edge label used as type step → compile error
- Scalar property used as navigation step → compile error

**Label-based traversal (using Map-backed nodes):**
- Simple type matching by label: `* / <Employee>`
- Type matching with quantifier: `Department* / <Employee>`
- Edge navigation: `Department / teams / <Employee>`
- Predicate on graph node: `<Employee>[salary > 50000]`
- Nested patterns: `(Department | Division)* / <Employee>`
- Eventually-followed-by: `Department / <Employee>` across depth
- Mixed POJO + graph nodes in same traversal

**Subtype matching:**
- Register `Manager` as subtype of `Employee`, pattern `<Employee>`
  matches Manager nodes

**Resilient traversal:**
- Missing edge label on a node → no match, no error
- Null property value in predicate → no match, no error
- Heterogeneous graph (not all vertices have same edge labels)

### Unit Tests

- `DataAccessor.getTypeName()` default returns null
- Label-based NFA guard matches by type name
- Label-based NFA guard checks subtypes via MetaModel.isSubtype()
- PatternStep.type(String) creates label-based TypeStep
- PatternStep.select(String) creates label-based SelectionStep
- PatternNFA.compile() with MetaModel context builds label-based guards

## Future Work (not in #707)

- **Edge properties in predicates:** `Department / teams[since > 2020] / <Employee>` — predicate on the edge, not the vertex
- **Bidirectional traversal:** `<-` or `<->` edge direction syntax
- **Multi-label vertices:** vertices with multiple labels (supported by some graph DBs)
- **Graph mutation patterns:** update/delete nodes matched by patterns
- **Shipped providers:** optional modules with DataAccessor implementations for popular graph libraries
- **MVEL expression syntax integration:** parsing `Department* / teams / <Employee>[salary > 50000]` from MVEL source, resolving against MetaModel during transpilation

## References

- mvel/mvel#707 — OOPath over generic graph API issue
- mvel/mvel#701 — OOPath recursive descent / graph pattern algebra
- mvel/mvel#677 — Pluggable data accessors (DataAccessor SPI)
- DataAccessor.java — existing SPI (get, set, has, propertyNames)
- MetaModel.java — type registry, subtype checking, accessor resolution
- TypeDescriptor.java — type name, javaType (nullable), properties, supertypes
- PropertyDescriptor.java — property name, type name, cardinality
- GraphPatternEngine.java — NFA-driven traversal, getChildren()
- PatternNFA.java — NFA compilation from PatternSteps
- PatternStep.java — sealed interface: TypeStep, PropertyStep, WildcardStep, SelectionStep, GroupStep
- Finder.java — traversal result wrapper with limit/dedup
- TerminalTypes.java — leaf type detection (String, Number, etc.)
- MapDataAccessor.java — existing string-keyed DataAccessor (reference implementation)
- ReflectiveDataAccessor.java — existing POJO DataAccessor (getter/setter reflection)
