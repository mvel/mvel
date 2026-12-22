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

The bottom-up strategy means the type fix lands first (Part 1), then
`find()` builds on the typed foundation (Part 2). Both parts share the
DataAccessor SPI as the uniform property-access layer.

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

**Fallback for unregistered types:** When `MetaModel.findAccessor()`
returns `null` (no accessor registered for the type — including all plain
POJOs that have no MetaModel registration), fall back to
`ReflectiveDataAccessor` — which provides JavaBeans-style property access
via reflection, matching the previous `getProperty()` behaviour. The same
fallback applies in `populateOoPathScope()`: use
`ReflectiveDataAccessor.propertyNames()` + `get()` when no DataAccessor
is found. This preserves compatibility with existing OOPath tests that use
plain POJOs without any MetaModel configuration.

This makes OOPath work uniformly over POJOs, Maps, JSON-P, Jackson, and
any future DataAccessor implementation.

### Fix: Type solver integration

Update `MvelTypeExtractor.visit(OOPathExpr)` to resolve the element type
at each segment from the type solver:

- Each segment's field resolves to a property type via the type solver
- Collection properties (List, Set, array) unwrap to their element type
- The final segment's type is the OOPath expression's resolved type
- This enables the transpiler to generate typed stream operations

### New: Typed code generation (transpiler)

The transpiler currently has zero OOPath support — `MVELToJavaRewriter`
contains no OOPath visitor and `MvelTypeExtractor.visit(OOPathExpr)`
returns a stub. Part 1 adds OOPath support to the transpiler from scratch.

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

**Note:** The existing `@TODO` at `MVELToJavaRewriter.java:1461`
("does not work for method calls without scopes") affects method coercion
for `find()` calls. This TODO is in scope for Part 2's transpiler work
and must be resolved before the generated `Finder<T>` construction is
correct.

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
    .traverse("departments", "teams")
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
- Declares what type to search for (and subtypes — see §Traversal Mechanics)
- Flows through `Finder<Employee>` to type all lambda parameters
- Standard Java syntax — parser already handles `typeArguments` on method calls
- Transpiler emits as valid Java — no special code generation
- No marker interface on the root object is needed; any object can be the
  root of a `find()` traversal

### Sub-DSL — Orthogonal Steps

Five independent concerns, each a chained method on `Finder<T>`:

| Concern | Method | Default | Gremlin equivalent |
|---------|--------|---------|--------------------|
| What to follow | `.traverse(prop1, prop2)` | MetaModel-inferred | `out("edge")` in `repeat()` |
| When to stop descending | `.prune(Predicate<Object>)` | No pruning | `until(cond)` |
| What to include | `.where(pred)` | Vararg predicates from `find()` | `emit(cond)` + `has()` |
| How deep | `.depth(n)` | Unlimited | `times(n)` |
| Traversal order | `.breadthFirst()` / `.depthFirst()` | DFS pre-order | Implicit |

**On `.prune(Predicate<Object>)`**: Pruning is a traversal gate — it
determines whether to recurse into a node's children. That node may be
any type in the graph (e.g., `Department`, `Team`), not just the target
type `T`. A `Predicate<T>` would only fire on nodes that are already
instances of `T`, making it impossible to prune non-target-type subtrees.
The signature is `Predicate<Object>` so callers can inspect any node with
an `instanceof` check. Example: `.prune(n -> n instanceof Department d && d.isLocked())`.

Terminal operations on `Finder<T>`:

| Method | Returns | Behaviour |
|--------|---------|-----------|
| (iterate) | `Iterable<T>` | Lazy — traverses on consumption |
| `.toList()` | `List<T>` | Eager materialization |
| `.first()` | `T` (nullable) | Short-circuit — stops at first match |
| `.count()` | `long` | Count without materializing |
| `.dedup()` | `Finder<T>` | Identity-based deduplication |
| `.limit(n)` | `Finder<T>` | Take first N results |
| `.paths()` | `List<PathStep<T>>` | Include path to each result |

**On `.paths()`**: Terminal operation (like `toList()`). Returns a list
of `PathStep<T>` values. Each `PathStep<T>` holds the matched node and
the sequence of `(propertyName, node)` pairs traversed to reach it,
giving callers enough to reconstruct the navigation. See `PathStep`
inner class below.

### Traversal Mechanics

**MetaModel-inferred traversal:** Given `org.<Employee>find()`, Finder
must decide which properties of each encountered node to descend into.
The algorithm:

1. On initial `Finder` creation (the `find()` call), if a MetaModel is
   available, Finder pre-computes a reachability map: for each type
   registered in MetaModel, which of its properties could transitively
   reach the target type? The reachability map is shared by reference
   across all copies created by DSL methods (it depends only on root
   type, target type, and MetaModel — none of which change). This
   requires a new MetaModel API:

   ```java
   // Returns the set of property names on fromType that could transitively
   // reach targetType (or any of its subtypes). Used by Finder to prune
   // the traversal to only productive branches.
   public Set<String> getReachableProperties(Class<?> fromType, Class<?> targetType);
   ```

   Implementation: BFS over the type graph starting from `fromType`,
   following property types. A property is reachable if its type is the
   target type, a subtype, or itself has reachable properties. Uses
   `typesByClass` and `TypeDescriptor.properties()`.

2. During traversal, for each node of class `C`:
   - If `C` is registered in MetaModel: descend only into properties
     returned by `getReachableProperties(C, targetType)`.
   - If `C` is NOT registered in MetaModel: fall back to full-width
     exploration — descend into all non-terminal properties discovered
     via `ReflectiveDataAccessor.propertyNames()`. The reachability
     constraint is relaxed because the type graph is unknown.

3. Null properties and empty collections are skipped silently during
   traversal. Property access exceptions (`TraitPropertyException`,
   `ReflectiveOperationException`) are also skipped — the failing
   property is treated like a null and traversal continues through
   other paths. A single broken property should not abort a deep
   graph search.

**Subtype matching:** A candidate node passes the type gate when:
- For MetaModel-registered types: `MetaModel.isSubtype(typeName, targetTypeName)`
  where `typeName` is derived from `MetaModel.getTypeForClass(candidate.getClass())`
- For Java-only types (not registered in MetaModel): `targetType.isAssignableFrom(candidate.getClass())`

Both checks are applied: registered-type check first (for semantic
subtyping defined in MetaModel), falling back to Java subtyping for
unregistered types. Example: `find(Manager.class)` where
`Manager extends Employee` but neither is in MetaModel correctly matches
Manager instances via Java's `isAssignableFrom`.

**Terminal types:** Traversal never descends into nodes of these types
(they are leaf values in domain models): Java primitives and their
wrappers, `String`, `Number` and all subclasses, `Enum`, any type in
`java.time.*`, `UUID`, `Class`, `URI`, `URL`.

**Terminal type extension:** Users can register additional terminal types
via `MetaModel.markTerminal(Class<?>)`. This lets users declare their own
value objects (e.g., `Money`, `PhoneNumber`, `EmailAddress`) as opaque
leaves. Without this, immutable value objects get traversed internally,
wasting traversal time and potentially causing unexpected finds inside them.

**Cycle detection:** Ancestry-path tracking via `IdentityHashSet` with
push-on-enter, pop-on-exit (maintained per Iterator, not per Finder). A
node is a cycle if it appears in its own ancestry path. This correctly
distinguishes cycles from DAG convergence — the same object reached via
independent paths is emitted multiple times (permitted by default;
suppress with `.dedup()`), but an object that is its own ancestor is
skipped.

**Duplicate results:** Permitted by default. If a Manager is referenced by
both DeptA and DeptB, `find(Manager)` returns them once per path. Use
`.dedup()` explicitly to suppress duplicates.

**Traversal order:** Depth-first pre-order by default. A matching node is
emitted before recursing into its children. `.breadthFirst()` switches to
BFS.

**Type filter gates emission, not recursion:** The target type filter
determines what gets EMITTED, not what gets TRAVERSED. Traversal follows
all non-terminal properties within the reachability-inferred set. A
Department is traversed (its properties are explored) but not emitted when
searching for Employee. Only Employee instances pass the emission filter.

**Map handling:** During traversal, when a property value is a `Map`
instance, Finder iterates `map.values()` and treats each value as a child
node — identically to how `List`/`Set`/array elements are treated. Keys
are ignored. This applies in two contexts:

- For MetaModel-registered types with `Cardinality.MAP` properties, the
  `PropertyDescriptor` signals Map cardinality and the traversal iterates
  values.
- For unregistered types (ReflectiveDataAccessor fallback), the runtime
  `instanceof Map` check catches Map property values directly.
  `java.util.Map` does NOT implement `Iterable`, so without this explicit
  check, Map values are silently lost — `ReflectiveDataAccessor.propertyNames()`
  on a `HashMap` discovers only `getClass()` (terminal), making all
  contained objects invisible to the traversal.

### Runtime: `Finder<T>` class

`Finder<T>` is a configuration object: DSL methods return a new `Finder`
snapshot with updated state (copy-on-write / immutable builder pattern).
This makes composition order unambiguous, supports independent iterators
from the same Finder instance, and is safe to share across threads for
configuration purposes.

Each call to `iterator()` creates an independent traversal with its own
cycle-detection set and dedup set. Calling `iterator()` twice on the same
Finder produces two fully independent traversals with no shared mutable state.

`Finder<T>` is NOT thread-safe for concurrent traversal from the same
iterator — use independent iterators for parallel traversal.

```java
package org.mvel3.oopath;

import java.util.*;
import java.util.function.Predicate;

public class Finder<T> implements Iterable<T> {

    private final Object root;
    private final Class<T> targetType;
    private final MetaModel metaModel;             // may be null for plain interpretations
    private final List<Predicate<T>> predicates;
    private final Map<Class<?>, Set<String>> reachabilityMap;  // computed once, shared across copies

    // Sub-DSL state (frozen — DSL methods return new Finder snapshots)
    private final Set<String> traverseProperties;  // null = MetaModel-inferred
    private final Predicate<Object> prunePredicate;
    private final int maxDepth;                    // Integer.MAX_VALUE = unlimited
    private final boolean breadthFirst;
    private final boolean dedup;
    private final int limit;                       // Integer.MAX_VALUE = unlimited

    // DSL configuration methods — each returns a new Finder with updated state
    public Finder<T> traverse(String... properties);
    public Finder<T> prune(Predicate<Object> predicate);
    public Finder<T> where(Predicate<T> predicate);
    public Finder<T> depth(int maxDepth);
    public Finder<T> breadthFirst();
    public Finder<T> depthFirst();
    public Finder<T> limit(int n);
    public Finder<T> dedup();

    // Terminal operations
    public List<T> toList();
    public T first();
    public long count();
    public List<PathStep<T>> paths();

    @Override
    public Iterator<T> iterator();

    public static class PathStep<T> {
        private final T node;
        private final List<Step> path;   // ordered list from root to node

        public record Step(String propertyName, Object node) {}

        public T getNode() { return node; }
        public List<Step> getPath() { return path; }
    }
}
```

The `iterator()` method implements the actual traversal — lazy,
cycle-safe, using the DataAccessor SPI for property access and the
MetaModel for type-guided descent.

SETTLED: Finder DSL methods are immutable (copy-on-write); each call returns a new Finder.
SETTLED: iterator() calls are independent; each creates its own traversal state.
SETTLED: count() returns long for correctness over large graphs.
SETTLED: Reachability map computed once on initial find() call, shared by reference across DSL copies.
SETTLED: paths() is a terminal operation returning List<PathStep<T>>, not Finder<PathStep<T>>.
SETTLED: Real methods on the target take precedence over Finder construction; find() is a fallback.
SETTLED: Property access exceptions during traversal are skipped (resilient); traversal continues.
SETTLED: Map values traversed via runtime instanceof Map check for unregistered types.
SETTLED: OOPath Iterable expansion applies to all Iterables, not just Finder.
SETTLED: Non-find generic method calls propagate errors when no matching method exists.

### Interpreter Implementation

`org.<Employee>find(...)` parses as `MemberReferenceExpression` with an
`explicitGenericInvocation` child (`Mvel3Parser.g4:93-100`). The current
`dispatchInstance()` at `Mvel3InterpreterVisitor.java:1591` throws
`"Unsupported member reference"` for this case — it only handles
`methodCall` and `identifier`. An explicit `explicitGenericInvocation`
branch must be added to `dispatchInstance()` before any `find()`
handling can work.

In `Mvel3InterpreterVisitor`, the updated `dispatchInstance()` handles
`explicitGenericInvocation` as follows:

1. Detect `ctx.explicitGenericInvocation() != null`
2. Extract the method name from `explicitGenericInvocationSuffix.identifier()`
3. **Method-first resolution:** attempt `MethodInvoker.invoke(target, methodName, args)`.
   If the target type has a matching method with compatible arity, dispatch
   to it — standard Java semantics. This prevents `find()` from shadowing
   real generic `find()` methods (e.g., JPA's `EntityManager.<T>find(Class<T>, Object)`).
4. **Finder fallback:** only when `MethodInvoker.invoke()` finds no
   matching method AND the method name is `"find"`, route to Finder
   construction. If the method name is NOT `"find"` and no matching
   method exists, propagate the error from `MethodInvoker.invoke()` —
   generic method calls on non-existent methods are errors, not Finder
   triggers. Route to Finder construction:
   a. Resolve the type witness `<Type>` from the parse tree's `typeArguments`
   b. Create a `Finder<T>` with the root object, target type, and MetaModel
      from `evalContext.getMetaModel()` (may be null — Finder handles null MetaModel
      by falling back to full-width ReflectiveDataAccessor exploration)
   c. Convert each `InterpretedLambda` argument to `Predicate<T>` via
      `MethodInvoker.createSAMProxy(Predicate.class, lambda)` and pass
      to `Finder.where()`
   d. If further chained methods (`.traverse()`, `.depth()`, etc.), apply them
   e. If consumed as `Iterable` (for-each) or coerced to `List`, trigger
      traversal

### Transpiler Implementation

The transpiler applies the same method-first precedence as the
interpreter. The existing `handleExplicitGenericInvocation` path in
`MemberReferenceExpressionConverter` (line 248) emits a plain
`MethodCallExpr` for all generic method calls via `createGenericMethodCall`
(line 268). The Finder interception is added in this converter:

1. Use the type solver to resolve the scope type of the
   `explicitGenericInvocation`.
2. Check whether the scope type has a matching method named `find` with
   compatible arity. If yes, emit a standard `MethodCallExpr` as today
   (the generated Java calls the real method — e.g., JPA's
   `em.<Employee>find(Employee.class, id)`).
3. If no matching method exists AND the method name is `"find"`, rewrite
   to `Finder` construction:

```java
new Finder<Employee>(root, Employee.class, __metaModel)
    .where(e -> e.getSalary() > 50000)
    .traverse("departments", "teams")
    .depth(5)
```

The type witness flows through Java generics — lambda parameters are
typed automatically. The generated code is valid, compilable Java.

The `@TODO` at `MVELToJavaRewriter.java:1461` ("does not work for method
calls without scopes") must be resolved as part of this work: `find()` is
a method call with a scope (the root expression), so the existing path
applies, but the coercion logic needs to handle the `Finder<T>` return
type correctly.

### Grammar Integration

`find()` with a type witness parses as `MemberReferenceExpression`
(Mvel3Parser.g4:93-100) with an `explicitGenericInvocation` child — not
as a plain `methodCall`. The `explicitGenericInvocation` rule is:
`nonWildcardTypeArguments explicitGenericInvocationSuffix`. No grammar
changes are needed: the existing rule already handles
`org.<Employee>find(e -> e.salary > 50000)`.

The interpreter recognizes `find` as a special method name when invoked
through `explicitGenericInvocation` — but only as a fallback when no
matching method exists on the target type. Real methods always take
precedence (see §Interpreter Implementation for the full dispatch
sequence).

### OOPath Continuation

After `find()`, results can be further navigated with `./`:

```mvel
org.<Employee>find(e -> e.active)./address/city
```

The `Finder<Employee>` is `Iterable<Employee>`. The existing OOPath
interpreter does NOT automatically handle an `Iterable` as the segment
root — it adds the root as a single opaque object to `current` and calls
`getProperty(element, fieldName)` on it directly, which would call
`getProperty(Finder, "address")` and fail.

This requires new code in `visitOoPathNavigationExpression`: before
calling `getProperty(element, fieldName)` on each element in `current`,
detect if `element` implements `Iterable` and expand it inline —
flatMapping over its elements before applying the property access. The
check is `Iterable`, not `Finder` specifically — this also fixes the
pre-existing limitation where a `List` root with a named field segment
fails (e.g., `people./name` where `people` is `List<Person>` currently
calls `getProperty(List, "name")` and throws). After expansion, the
`current` list contains the actual domain objects (`Employee`, `Person`,
etc.), and property access proceeds normally.

The type solver knows the element type is `Employee` (via `Finder<T>`'s
type parameter), so `/address/city` is verified against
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
- `.prune(n -> n instanceof Department d && d.isLocked())` — subtree pruning at non-target type

*Graph semantics:*
- Cycle detection — circular references don't infinite-loop
- DAG duplicates — same object via multiple paths appears multiple times
- Null properties mid-graph — skipped, no NPE
- Empty collections mid-graph — traversal continues through other paths
- Mixed backing stores — POJO + Map in same graph
- MAP-cardinality properties — only values traversed, not keys
- Map properties on unregistered POJOs — values discovered via `instanceof Map` check

*OOPath composition:*
- `org.<Employee>find(e -> e.active)./address/city` — find then navigate (Iterable root expansion)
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

**Future consideration: Generic graph APIs** (tracked as GitHub issue — to
be filed; mvel repository issues are currently disabled). The `find()`
traversal must not assume POJO-only backing. It works through
`DataAccessor`, which could be implemented for generic Node/Edge graph APIs
in the future (e.g., TinkerPop Gremlin, JGraphT). The design does not
preclude this but does not explicitly target it. When issues are
re-enabled, file: "Finder traversal via generic Node/Edge graph API
(DataAccessor-backed)."

**No union return types.** `find()` returns exactly one type `T`.
Subtypes are found via the dual subtype check (MetaModel + Java
`isAssignableFrom`). Unrelated types require separate `find()` calls.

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
- `ReflectiveDataAccessor.java` — JavaBeans fallback accessor
- `TraitProxy.java` — trait proxying with autoCast
