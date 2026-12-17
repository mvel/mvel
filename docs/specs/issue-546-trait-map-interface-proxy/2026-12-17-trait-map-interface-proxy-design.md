# Trait-Based Meta-Model and Typed Proxy System

**Issue:** mvel/mvel#546
**Date:** 2026-12-17
**Status:** Draft

## Overview

Implement a meta-model-first trait system for MVEL3 that provides type-safe, Java-like
syntax for accessing data in heterogeneous backing stores (Map, POJO, JsonObject, etc.).
Casting a value to an interface, abstract class, or meta-model-defined type produces a
proxy or generates accessor calls that delegate to the underlying data.

```mvel
// someMap = {"department": {"manager": {"name": "Alice"}}, "active": true}
((Employee) someMap).department.manager.name   // → "Alice"
((Employee) someMap).active                    // → true
```

The expression is the same regardless of whether `someMap` is a `Map`, a POJO, a
`JsonObject`, or a Casehub `Thing`. Type safety comes from the meta-model at compile
time. Only the access strategy varies underneath.

## Motivation

Three use cases drive this design:

1. **Type-safe access to untyped data** — Maps, JSON, document stores. Java-like property
   navigation syntax with compile-time type checking, zero data copying.

2. **Semantic ontological modeling** — entities dynamically acquire typed views based on
   their data. A knowledge graph node becomes a `Customer`, `Supplier`, or `Employee`
   based on its properties, not its Java class.

3. **Pluggable data types** — MVEL works natively over any data with a schema. The
   meta-model is the universal type system; backing stores are interchangeable.

## Architecture

```
Schema Source (Java interface / JSON Schema / abstract class / builder)
  → MetaModel registry
      → TypeDescriptor (name, properties, supertypes, optional Java type)
          → PropertyDescriptor (name, typeName, cardinality, required)
      → DataAccessor (pluggable get/set per backing-store type)
          → Proxy (JDK Proxy / ByteBuddy / direct accessor calls)
```

The meta-model is the vocabulary, not an engine. It captures type hierarchies and
property descriptions but includes no reasoning, rule evaluation, or inference logic.
Consumers (Casehub's trait rules, Drools' Rete, a future DL reasoner) layer reasoning
on top.

## Package and Module

- **Package:** `org.mvel3.trait`
- **Module:** `mvel3-core` — the meta-model integrates with both interpreter and transpiler

## Core API

### TypeDescriptor

```java
public record TypeDescriptor(
    String name,                                // "Employee", "Department"
    Class<?> javaType,                          // nullable — meta-model-only types have no Java class
    Map<String, PropertyDescriptor> properties,
    List<String> supertypes                     // ["Person"] — for hierarchy/subsumption
) {}
```

- `name` is the primary key in the registry
- `javaType` is nullable: when present, enables JDK Proxy (interface) or ByteBuddy
  (abstract class); when absent, the interpreter/transpiler resolves properties
  directly against the meta-model
- `supertypes` as names, resolved lazily through the registry

### PropertyDescriptor

```java
public record PropertyDescriptor(
    String name,                                // "department"
    String typeName,                            // "Department", "String", "int"
    Cardinality cardinality,                    // SINGLE, LIST, SET, MAP
    boolean required                            // drives missing-property behavior
) {}
```

- `typeName` references another TypeDescriptor by name, or a Java type name
- When `typeName` refers to another TypeDescriptor, properties of that type are nested —
  a property with a TypeDescriptor target implicitly defines a relation

### Cardinality

```java
public enum Cardinality { SINGLE, LIST, SET, MAP }
```

### MetaModel (Registry)

```java
public class MetaModel {
    // Type lookup
    TypeDescriptor getType(String name);
    TypeDescriptor getTypeForClass(Class<?> clazz);

    // Registration
    void register(TypeDescriptor type);
    void registerAccessor(Class<?> targetType, DataAccessor accessor);

    // Resolution
    DataAccessor findAccessor(Object target);       // walks class hierarchy
    TypeDescriptor resolve(String typeName);         // resolves through supertypes
    boolean isSubtype(String child, String parent);  // subsumption check
}
```

The `MetaModel` instance is passed to the MVEL compiler/interpreter at setup time — not
a global singleton. Multiple MetaModel instances can coexist for different domains.

### DataAccessor

```java
public interface DataAccessor {
    Object get(Object target, String propertyName);
    void set(Object target, String propertyName, Object value);
    boolean has(Object target, String propertyName);
    Set<String> propertyNames(Object target);
}
```

Built-in accessors:
- `MapDataAccessor` — `map.get(key)` / `map.put(key, value)`
- `ReflectiveDataAccessor` — getter/setter methods via reflection

External accessors (not in MVEL, provided by consumers):
- `ThingDataAccessor` — Casehub neocortex `Thing.property(name)`
- `JsonObjectDataAccessor` — Jakarta JSON / Jackson / Gson
- Database-backed accessors — Casehub's table/triple storage

### SchemaAdapter

```java
public interface SchemaAdapter<S> {
    TypeDescriptor fromSource(S source);
}
```

Built-in:
- `InterfaceSchemaAdapter` — reflects on Java interface methods using JavaBean conventions:
  `getX()` / `isX()` → read property "x", `setX(T)` → marks property as writable.
  Zero-arg methods not matching get/is patterns → read property named after the method
  (e.g. `name()` → property "name"). Return type → `typeName`. `List<T>` return →
  cardinality LIST. `Set<T>` → SET. `Map<K,V>` → MAP. Methods from `Object`
  (`toString`, `hashCode`, `equals`) are excluded.

External:
- `JsonSchemaAdapter` — JSON Schema → TypeDescriptor
- `SchemaFieldAdapter` — Casehub's SchemaField records → TypeDescriptor

## Proxy Strategy

Three strategies based on what the TypeDescriptor provides:

| TypeDescriptor.javaType | Strategy | Dependency |
|---|---|---|
| Interface | JDK `Proxy.newProxyInstance` | None |
| Abstract class | ByteBuddy subclass generation | ByteBuddy (new dep) |
| null (meta-model-only) | Direct accessor calls | None |

### TraitInvocationHandler (for JDK Proxy)

Handles method calls on interface proxies:
- **Getter** (`getX()` / `isX()` / `x()`) → `accessor.get(target, "x")` with type coercion
- **Setter** (`setX(v)`) → `accessor.set(target, "x", v)`
- **Nested proxying**: if the return type is another TypeDescriptor and the value is
  accessible, auto-proxy the nested value
- **Collection proxying**: if cardinality is LIST and element type is a TypeDescriptor,
  proxy each element
- **`toString`** → `"TypeName{target}"`
- **`hashCode`** → `Objects.hash(target, typeDescriptor)`
- **`equals`** → same target + same type

### ByteBuddy Proxy (for abstract classes)

Same delegation as TraitInvocationHandler, but generates a subclass of the abstract
class. Generated proxy *classes* (not instances) are cached in the MetaModel to amortize
ByteBuddy's class creation cost. Instance caching is future work.

### Direct Accessor Calls (meta-model-only types)

No proxy object created. The interpreter wraps the value in a `TraitView` — a lightweight
holder of (target, TypeDescriptor, DataAccessor) that the interpreter recognizes during
property resolution. When visiting member access on a TraitView, the interpreter looks up
the property in the TypeDescriptor and calls `accessor.get(target, name)`.

```java
public record TraitView(Object target, TypeDescriptor type, DataAccessor accessor) {}
```

The transpiler generates accessor calls directly:
```java
Object __t1 = accessor.get(someMap, "department");
String __t2 = (String) accessor.get(__t1, "name");
```

## Type Coercion

Reuses the interpreter's existing `castTo()` coercion logic:
- Numeric narrowing/widening (int ↔ long ↔ double ↔ float)
- String-to-number parsing (`Integer.parseInt`, etc.)
- Null passthrough

Applied in the proxy's invocation handler when the accessor returns a value that
doesn't match the expected return type.

## Missing Property Behavior

- **Required property missing** → throw `TraitPropertyException` (data error — the value
  doesn't conform to the type)
- **Optional property missing** → return null

Driven by `PropertyDescriptor.required`. When no TypeDescriptor is registered for the
target type (plain cast), existing cast behavior is unchanged.

## Interpreter Integration

In `Mvel3InterpreterVisitor.visitCastExpression()` (line 1189):

1. Evaluate inner expression → `value`
2. Resolve type name → check MetaModel first, then existing `resolveClass()`
3. If MetaModel has the type AND `findAccessor(value)` succeeds:
   a. Interface `javaType` → `Proxy.newProxyInstance` with `TraitInvocationHandler`
   b. Abstract class `javaType` → ByteBuddy-generated subclass
   c. null `javaType` (meta-model-only) → wrap as `TraitView` for interpreter property
      resolution
4. If not in MetaModel → existing cast behavior (`type.cast(value)`, unchanged)

Same logic applies to `visitInlineCastExpression()` and the cast-infix workaround in
`visitInfixOperatorExpression()`.

## Compiled Mode Integration

The transpiler detects trait casts at compile time:

1. `processCastExpr()` checks if the target type is in the MetaModel
2. If yes and interface/abstract class: generates `TraitProxy.create(metaModel, "TypeName", value)`
3. If yes and meta-model-only: generates direct accessor calls with type casts
4. If not in MetaModel: existing transpilation (unchanged)

Property access on the resulting proxy/value is type-safe at compile time — the
transpiler resolves property types from the MetaModel, same as it resolves from Java
classes today.

## Nested and Collection Proxying

### Nested Types

When property `department` has `typeName = "Department"` and `Department` is a registered
TypeDescriptor, accessing `employee.department` returns a proxied view of the nested
value:

```mvel
((Employee) data).department.manager.name
// department → proxy(Department, data.get("department"))
// manager   → proxy(Manager, department.get("manager"))
// name      → manager.get("name") → "Alice"
```

Auto-proxying is recursive: each nested TypeDescriptor-typed property is proxied on access.

### Collections

When property `reports` has `cardinality = LIST` and `typeName = "Employee"`, accessing
`manager.reports` returns a list where each element is proxied:

```mvel
((Manager) data).reports[0].name
// reports → ProxiedList(Employee, data.get("reports"))
// [0]     → proxy(Employee, reports.get(0))
// name    → employee.get("name")
```

## Subsumption and Type Hierarchy

TypeDescriptor `supertypes` establishes an is-a relationship:

```java
TypeDescriptor employee = new TypeDescriptor("Employee", Employee.class,
    Map.of("name", ..., "department", ..., "salary", ...),
    List.of("Person"));

TypeDescriptor person = new TypeDescriptor("Person", Person.class,
    Map.of("name", ..., "age", ...),
    List.of());
```

`metaModel.isSubtype("Employee", "Person")` returns true. An Employee proxy also
satisfies `instanceof Person`. Properties are inherited: Employee has name, age
(from Person) plus department, salary (own).

## Dependencies

| Dependency | Purpose | Status |
|---|---|---|
| ASM 9.7.1 | Already used by lambda extractor | Existing |
| ByteBuddy | Abstract class proxy generation | New |

## Scope and Future Work

### In scope (#546)
- MetaModel, TypeDescriptor, PropertyDescriptor, Cardinality
- DataAccessor interface + MapDataAccessor + ReflectiveDataAccessor
- InterfaceSchemaAdapter (reflect on Java interfaces)
- TraitInvocationHandler (JDK Proxy for interfaces)
- ByteBuddy proxy for abstract classes
- Interpreter integration (visitCastExpression, visitInlineCastExpression)
- Compiled mode integration (processCastExpr, processInlineCastExpr)
- Nested proxying (recursive)
- Collection proxying (List elements)
- Type coercion in proxies
- Missing property behavior (null/throw based on required)
- TCK tests covering all context types (MAP, LIST, POJO) in both modes

### Future work (separate issues)
- JSON Schema adapter
- Casehub SchemaField adapter
- Multi-trait composition (one object wearing multiple interfaces)
- Rule-driven trait inference
- Dynamic trait lifecycle (gain/lose traits as data changes)
- DL reasoner integration
- Proxy instance caching (same map cast twice → same proxy)
- Thread safety guarantees

## Prior Art

### Casehub
- **Neocortex**: `Thing.as(Interface.class)` → JDK Proxy via ThingProxyHandler.
  Read-only, string-keyed properties, no nesting. SchemaField for type metadata.
- **Platform**: `ModelDescriptor` → `TypeDescriptor` + `PropertyDescriptor` +
  `RelationDescriptor`. ValueKind enum. ReflectionModelProvider. FactObject
  with `Map<MemberId, Object>`.

### Drools
- Original inspiration. `don()`/`shed()` API. JDK Proxy or bytecode generation.
  Multi-trait composition, trait hierarchies.

### Other Languages
- **Groovy** `withTraits()` — closest mainstream precedent, runtime trait projection (buggy with state)
- **Kotlin** `by` delegation — compile-time interface delegation to backing object
- **TypeScript** structural typing / **Python** protocols — shape-based type satisfaction
- **Self** slot-based objects — philosophical ancestor (property bags + delegation)
- **No mainstream language** combines runtime trait projection, pluggable meta-model, and
  interpreted-mode dynamic access — this is novel

## References

- mvel/mvel#546 — issue
- mvel/mvel#542 — cast/null-arg/nested method (surfaced the Map cast problem)
- mvel/mvel#535 — epic: close INTERPRETED mode gaps
- `Mvel3InterpreterVisitor.java:1189` — `visitCastExpression`
- `Mvel3InterpreterVisitor.java:1357` — `castTo()` helper
- `MVELToJavaRewriter.java:1738` — `processCastExpr()`
- `MethodInvoker.java:252` — existing SAM proxy creation pattern
- Casehub neocortex `ThingProxyHandler` — JDK Proxy pattern
- Casehub platform `ModelDescriptor` — meta-model pattern
- JavaParser `BaseNodeMetaModel` / `PropertyMetaModel` — property metadata pattern
