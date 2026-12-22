# OOPath Recursive Descent — Design Spec

**Issue:** mvel/mvel#701
**Date:** 2026-12-22
**Status:** Draft

## Overview

This issue delivers two things in one coherent design:

1. **OOPath type system fix** — retrofit existing OOPath to use the
   DataAccessor SPI and type solver, following the permuplate generics
   trick (type parameter sliding) that was designed for but never
   implemented in #545.

2. **`find()` recursive descent** — typesafe deep traversal via
   `org.<Employee>find(e -> e.salary > 50000)`, returning a lazy
   `Finder<T>` with a richer sub-DSL competitive with Gremlin's
   `repeat/until/emit`.

The bottom-up strategy (D9) means the type fix lands first, then
`find()` builds on the typed foundation.

## Part 1: OOPath Type System Fix

### Current gaps

The existing OOPath interpreter (`Mvel3InterpreterVisitor.java:1836-1910`)
has three gaps:

1. **Bypasses DataAccessor SPI** — uses `getProperty()` (raw Map check
   then reflection) instead of `MetaModel.findAccessor()`. This means
   OOPath doesn't work over JSON-P, Jackson, or any pluggable backing
   store from #677.

2. **Predicates bypass PropertyResolver chain** — `populateOoPathScope()`
   uses `java.beans.Introspector` directly instead of the pluggable
   `PropertyResolver` chain. TraitProxy-wrapped objects in predicates
   are not handled correctly.

3. **Type extraction stubbed** — `MvelTypeExtractor.visit(OOPathExpr)`
   returns `objectReferenceType`. No actual type inference for OOPath
   expressions.

### Fix: DataAccessor-based property access

Replace `getProperty()` calls in `visitOoPathNavigationExpression` with
`MetaModel.findAccessor()` → `DataAccessor.get()`. Replace
`populateOoPathScope()` introspection with `DataAccessor.propertyNames()`
+ `DataAccessor.get()`.

This makes OOPath work uniformly over POJOs, Maps, JSON-P, Jackson, and
any future DataAccessor implementation.

### Fix: Type solver integration

Update `MvelTypeExtractor.visit(OOPathExpr)` to resolve the element type
at each segment from the type solver:

- Each segment's field resolves to a property type via the type solver
- Collection properties (List, Set, array) unwrap to their element type
- The final segment's type is the OOPath expression's resolved type
- This enables the transpiler to generate typed stream operations

### Fix: Typed code generation

The transpiler should generate typed Java for OOPath expressions. For
`person./addresses[city == "London"]/zipCode`:

```java
person.getAddresses().stream()
    .filter((Address __a) -> __a.getCity().equals("London"))
    .map((Address __a) -> __a.getZipCode())
    .collect(Collectors.toList())
```

Not the current untyped approach. The type solver provides `Address` and
`String` at transpile time.

## Part 2: Recursive Descent via `find()`

### Syntax

Java type witness with vararg lambda predicates and chained modifiers:

```mvel
// Basic find — all Employees anywhere in the graph
org.<Employee>find()

// With predicate
org.<Employee>find(e -> e.salary > 50000)

// Multiple predicates (AND)
org.<Employee>find(e -> e.active, e -> e.salary > 50000)

// With sub-DSL modifiers
org.<Employee>find(e -> e.salary > 50000)
    .traverse(departments, teams)
    .depth(5)
    .breadthFirst()

// Compose with OOPath continuation
org.<Employee>find(e -> e.active)./address/city

// Lazy consumption
var seniors = org.<Employee>find(e -> e.yearsOfService > 10);
var list = org.<Employee>find(e -> e.active).toList();
var cto = org.<Employee>find(e -> e.title == "CTO").first();
var count = org.<Employee>find(e -> e.salary > 100000).count();
```

The `<Employee>` type witness:
- Declares what type to search for (and subtypes via `MetaModel.isSubtype()`)
- Flows through `Finder<Employee>` to type all lambda parameters
- Standard Java syntax — parser already handles `typeArguments` on method calls
- Transpiler emits as valid Java — no special code generation

### Sub-DSL — Orthogonal Steps

Five independent concerns, each a chained method on `Finder<T>`:

| Concern | Method | Default | Gremlin equivalent |
|---------|--------|---------|--------------------|
| What to follow | `.traverse(prop1, prop2)` | MetaModel-inferred | `out("edge")` in `repeat()` |
| When to stop descending | `.prune(pred)` | No pruning | `until(cond)` |
| What to include | `.where(pred)` | Vararg predicates from `find()` | `emit(cond)` + `has()` |
| How deep | `.depth(n)` | Unlimited | `times(n)` |
| Traversal order | `.breadthFirst()` / `.depthFirst()` | DFS pre-order (D12) | Implicit |

Terminal operations on `Finder<T>`:

| Method | Returns | Behaviour |
|--------|---------|-----------|
| (iterate) | `Iterable<T>` | Lazy — traverses on consumption |
| `.toList()` | `List<T>` | Eager materialization |
| `.first()` | `T` (nullable) | Short-circuit — stops at first match |
| `.count()` | `int` | Count without materializing |
| `.dedup()` | `Finder<T>` | Identity-based deduplication |
| `.limit(n)` | `Finder<T>` | Take first N results |
| `.paths()` | `Finder<List<Object>>` | Include path to each result |

### Traversal Mechanics

**MetaModel-inferred traversal (D3):** Given `org.<Employee>find()`,
the system builds a reachability map from the type graph. For each type
encountered during traversal, it checks which properties could lead to
the target type (directly or transitively). Only those properties are
descended into.

**Terminal types (D11):** Traversal never descends into: primitives and
wrappers, `String`, `Number` subclasses, `Enum`, `java.time.*`, `UUID`,
`Class`, `URI`, `URL`. These are leaf values in domain models.

**Cycle detection (D7):** Ancestry-path tracking via IdentityHashSet
with push-on-enter, pop-on-exit. A node is a cycle if it appears in its
own ancestry path. This correctly distinguishes cycles from DAG
convergence — the same object reached via independent paths is emitted
multiple times (D10), but an object that is its own ancestor is skipped.

**Duplicate results (D10):** Permitted. If a Manager is referenced by
both DeptA and DeptB, `find(Manager)` returns them once per path. Users
can `.dedup()` explicitly.

**Traversal order (D12):** Depth-first pre-order. A matching node is
emitted before recursing into its children. `.breadthFirst()` switches
to BFS.

**Type filter gates emission, not recursion (D3, D11):** The target type
filter determines what gets EMITTED, not what gets TRAVERSED. Traversal
follows all non-terminal properties. A Department is traversed (its
properties are explored) but not emitted when searching for Employee.
Only Employee instances pass the emission filter.

### Runtime: `Finder<T>` class

```java
package org.mvel3.oopath;

public class Finder<T> implements Iterable<T> {

    private final Object root;
    private final Class<T> targetType;
    private final MetaModel metaModel;
    private final List<Predicate<T>> predicates;

    // Sub-DSL state
    private Set<String> traverseProperties;  // null = MetaModel-inferred
    private Predicate<Object> prunePredicate;
    private int maxDepth = Integer.MAX_VALUE;
    private boolean breadthFirst = false;

    public Finder<T> traverse(String... properties);
    public Finder<T> prune(Predicate<T> predicate);
    public Finder<T> where(Predicate<T> predicate);
    public Finder<T> depth(int maxDepth);
    public Finder<T> breadthFirst();
    public Finder<T> depthFirst();
    public Finder<T> limit(int n);
    public Finder<T> dedup();

    public List<T> toList();
    public T first();
    public int count();

    @Override
    public Iterator<T> iterator();
}
```

The `iterator()` method implements the actual traversal — lazy,
cycle-safe, using the DataAccessor SPI for property access and the
MetaModel for type-guided descent.

### Interpreter Implementation

In `Mvel3InterpreterVisitor`, recognize `.<Type>find(predicates...)`
method calls:

1. Resolve the type witness `<Type>` from the parse tree's `typeArguments`
2. Create a `Finder<T>` with the root object, target type, and MetaModel
3. Apply vararg predicate lambdas
4. If further chained methods (`.traverse()`, `.depth()`, etc.), apply them
5. If consumed as `Iterable` (for-each) or coerced to `List`, trigger
   traversal

### Transpiler Implementation

The transpiler recognizes `.<Type>find(predicates...)` and generates:

```java
new Finder<Employee>(root, Employee.class, __metaModel)
    .where(e -> e.getSalary() > 50000)
    .traverse("departments", "teams")
    .depth(5)
```

The type witness flows through Java generics — lambda parameters are
typed automatically. The generated code is valid, compilable Java.

### Grammar Integration

`find()` is a regular method call with a type witness — no grammar
changes needed. The existing ANTLR4 rule for method calls:

```
expression '.' typeArguments? identifier '(' expressionList? ')'
```

...already parses `org.<Employee>find(e -> e.salary > 50000)`. The
`<Employee>` between `.` and `find` is unambiguous — it's flanked by
`.` and an identifier, so it cannot be a comparison.

The transpiler/interpreter recognizes `find` as a special method name
when a type witness is present and routes to `Finder<T>` construction.
This is the same pattern as `with` statement recognition — a known
method name with syntactic context that triggers special handling. No
marker interface on the root object is needed; any object can be the
root of a `find()` traversal.

### OOPath Continuation

After `find()`, results can be further navigated with `./`:

```mvel
org.<Employee>find(e -> e.active)./address/city
```

The `Finder<Employee>` is `Iterable<Employee>`. When OOPath encounters
an `Iterable` as a segment root, it flatMaps over the elements — this
already works in the existing OOPath interpreter. The type solver knows
the element type is `Employee`, so `/address/city` is verified against
Employee → Address → String.

## Test Plan

### TCK tests (MVELCompilerTest)

Themed examples — organizational hierarchy:

**Part 1 — OOPath type fix:**
- Existing OOPath tests pass with DataAccessor-based implementation
- OOPath over Map-backed objects (via MapDataAccessor)
- OOPath over trait-proxied objects (via TraitProxy + DataAccessor)
- OOPath predicates work with TraitProxy-wrapped elements
- Type inference produces correct types (not objectReferenceType)

**Part 2 — find() recursive descent:**

*Basic find:*
- `org.<Employee>find()` — find all employees in nested structure
- `org.<Employee>find(e -> e.salary > 50000)` — with predicate
- `org.<Employee>find(e -> e.active, e -> e.salary > 50000)` — multiple predicates (AND)
- `org.<Manager>find()` — subtype matching (Manager extends Employee)
- `org.<Employee>find()` on flat structure (no nesting) — returns direct matches only

*Sub-DSL modifiers:*
- `.traverse("departments")` — constrain to specific properties
- `.depth(2)` — bounded depth
- `.first()` — short-circuit on first match
- `.count()` — count without materialization
- `.toList()` — eager materialization
- `.breadthFirst()` — BFS order
- `.dedup()` — identity-based deduplication
- `.limit(3)` — take first N

*Graph semantics:*
- Cycle detection — circular references don't infinite-loop
- DAG duplicates — same object via multiple paths appears multiple times
- Null properties mid-graph — skipped, no NPE
- Empty collections mid-graph — traversal continues through other paths
- Mixed backing stores — POJO + Map in same graph

*OOPath composition:*
- `org.<Employee>find(e -> e.active)./address/city` — find then navigate
- `org./departments.<Employee>find()` — navigate then find
- Lazy for-each consumption

*Type safety:*
- Lambda parameter type verified at compile time
- Property access in predicates verified against target type
- OOPath continuation after find verified against element type

### Transpiler tests (MVELTranspilerTest)

Verify generated Java code structure for:
- `find()` with type witness generates `new Finder<Type>(...)`
- Predicate lambdas have typed parameters in generated code
- Sub-DSL modifiers generate correct method calls
- OOPath continuation after find generates correct stream operations

## Design Constraints

**Future consideration: Generic graph APIs.** The `find()` traversal
must not assume POJO-only backing. It works through `DataAccessor`,
which could be implemented for generic Node/Edge graph APIs in the
future. The design does not preclude this but does not explicitly
target it.

**No union return types.** `find()` returns exactly one type `T`.
Subtypes are found via `MetaModel.isSubtype()`. Unrelated types
require separate `find()` calls.

## References

- mvel/mvel#701 — OOPath recursive descent issue
- mvel/mvel#545 — OOPath navigation syntax (predecessor)
- mvel/mvel#677 — Pluggable data accessors (DataAccessor SPI)
- permuplate `RuleOOPathBuilder.java` — type parameter sliding pattern
- permuplate `OOPathStep.java` — runtime step pattern
- permuplate `2026-04-06-mdp01-making-joins-type-safe.md` — generics trick
- TinkerPop Gremlin `repeat/until/emit/times/simplePath` — competitive baseline
- `Mvel3InterpreterVisitor.java:1836-1910` — existing OOPath interpreter
- `MvelTypeExtractor.java:186-191` — stubbed type extraction
- `MetaModel.java` — type registry and subtype/property resolution
- `DataAccessor.java` — pluggable property access SPI
- `TraitProxy.java` — trait proxying with autoCast
