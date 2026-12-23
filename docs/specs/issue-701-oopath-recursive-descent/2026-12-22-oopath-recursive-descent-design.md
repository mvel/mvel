# OOPath Graph Pattern Algebra — Design Spec

**Issue:** mvel/mvel#701
**Date:** 2026-12-22
**Status:** Draft (revised)

## Overview

This issue delivers two things in one coherent design:

1. **OOPath type system fix** — retrofit existing OOPath to use the
   DataAccessor SPI and type solver, following the permuplate generics
   trick that was designed for but never implemented in #545.

2. **Graph Pattern Algebra** — a type-safe pattern language for graph
   traversal, embedded in OOPath. Patterns describe the SHAPE of paths
   through an object graph using type constraints, cardinality
   (regex-like quantifiers), alternation, and predicates. A compiled
   NFA drives the traversal at runtime.

No existing query language combines type-safe pattern matching, regex
cardinality over types, compile-time type checking, and pluggable
backing stores. Gremlin has graph traversal but no type safety. XPath
has path patterns but no type system. Cypher has regex path patterns
but no compile-time verification. jq has no type system at all.

The bottom-up strategy means the type fix lands first (Part 1), then
the pattern algebra builds on the typed foundation (Part 2).

## Part 1: OOPath Type System Fix

### Current gaps

The existing OOPath interpreter (`Mvel3InterpreterVisitor.java:1836-1910`)
has three gaps:

1. **Bypasses DataAccessor SPI** — uses `getProperty()` (raw Map check
   then reflection) instead of `MetaModel.findAccessor()`. OOPath
   doesn't work over JSON-P, Jackson, or any pluggable backing store
   from #677.

2. **Predicates bypass PropertyResolver chain** — `populateOoPathScope()`
   uses `java.beans.Introspector` directly. TraitProxy-wrapped objects
   in predicates are not handled correctly.

3. **Type extraction stubbed** — `MvelTypeExtractor.visit(OOPathExpr)`
   returns `objectReferenceType`. No actual type inference.

### Fix: DataAccessor-based property access

Replace `getProperty()` calls in `visitOoPathNavigationExpression` with
`MetaModel.findAccessor()` → `DataAccessor.get()`. Replace
`populateOoPathScope()` introspection with `DataAccessor.propertyNames()`
+ `DataAccessor.get()`.

**Fallback:** When `MetaModel.findAccessor()` returns null (plain POJOs
with no MetaModel registration), fall back to `ReflectiveDataAccessor`.
This preserves compatibility with existing OOPath tests.

### Fix: Type solver integration

Update `MvelTypeExtractor.visit(OOPathExpr)` to resolve the element type
at each segment from the type solver. Collection properties unwrap to
their element type. The final segment's type is the expression's resolved
type.

### Fix: Typed code generation

The transpiler generates typed Java for OOPath expressions:

```java
// person./addresses[city == "London"]/zipCode
person.getAddresses().stream()
    .filter((Address __a) -> __a.getCity().equals("London"))
    .map((Address __a) -> __a.getZipCode())
    .collect(Collectors.toList())
```

## Part 2: Graph Pattern Algebra

### Design Insight

The pattern language emerged from specifying traversal constraints.
Each step was forced by the previous one:

`find()` → `..` operator → `traverseOver` with per-type predicates →
property predicates → "every segment is a find" → cardinality →
alternation → **the pattern IS the traversal specification**.

The entire sub-DSL (`traverseOver`, `traverse`, `depth`, `prune`)
collapses into the pattern syntax. A pattern is both a navigation
specification AND a structural constraint on the paths it matches.

### Two Concerns, One Pattern

A graph pattern expresses two orthogonal things:

1. **What you traverse over** — which types/properties form valid paths
   (the navigation scaffolding)
2. **What you're looking for** — which nodes to emit into results
   (the selection)

The pattern describes the shape of valid paths. The `<Type>` marker
distinguishes selection steps (emit) from traversal steps (pass through).

### Syntax

The pattern language extends OOPath segments:

```
pattern     → step ('/' step)*
step        → atom quantifier? predicate?
atom        → TypeName                           // match by type (UpperCamelCase)
            | propertyName                       // navigate by property (lowerCamelCase)
            | '<' TypeName '>'                   // SELECTION step (emit, return type)
            | '(' alternation ')'               // grouping + alternation (arbitrary nesting)
            | '*'                                // any type (wildcard)
alternation → pattern ('|' pattern)*             // alternation within group
quantifier  → '*' | '+' | '?' | '{' n '}' | '{' n ',' m '}'
predicate   → '[' expression ']'                 // OOPath bracket predicate
```

Groups nest to arbitrary depth: `((A|B)/C)+`, `(((A|B)/C)/D){2}`.
The NFA compilation handles this via recursive `buildGroupFragment →
buildFragment` dispatch. The interpreter's `buildAtomStep` delegates
to `buildGroupStep` for nested `graphPatternAlternation` contexts.

**Convention:** UpperCamelCase = type name, lowerCamelCase = property
name. Standard Java convention — unambiguous in practice.

### Examples

```mvel
// Find Employee anywhere in the graph (the degenerate case)
// * = any type, * quantifier = zero or more, <Employee> = select
org./ * / <Employee>[salary > 50000]

// Find Employee reachable through Department chain
org./ Department* / <Employee>[active]

// Exactly 2 levels of Department, then Team, then Employee
org./ Department{2} / Team / <Employee>[salary > 50000]

// Departments OR Divisions, then find Employee
org./ (Department | Division)* / <Employee>[salary > 50000]

// Sub-pattern: (Department followed by Team) repeats
org./ (Department / Team)+ / <Employee>[active]

// Optional intermediary: Team may or may not be there
org./ Department+ / Team? / <Employee>[salary > 50000]

// Mixed property + type: navigate 'departments' then pattern match
org./ departments / Team* / <Employee>[active]

// Bounded depth: at most 5 levels of anything
org./ *{0,5} / <Employee>[salary > 50000]

// Predicates on traversal steps (filter which nodes to traverse through)
org./ Department[budget > 100000]* / <Employee>[salary > 50000]

// Simple recursive descent (syntactic sugar: * / <Type> is the common case)
org./..<Employee>[salary > 50000]
// Equivalent to: org./ * / <Employee>[salary > 50000]
```

### Concatenation Semantics: "Eventually Followed By"

The `/` separator between graph pattern steps means **"eventually
followed by"** — ancestor-descendant, not parent-child. `A / B`
matches when B appears somewhere below A in the graph, not only as
a direct child.

This follows from the DFS execution model: the NFA simulation checks
transitions at every visited node, and non-matching nodes don't
consume or kill NFA states. States are carried through non-matching
nodes until a matching node advances the NFA, or the traversal
exhausts the sub-graph.

**Consequence:** `Department / Employee` finds employees at any depth
below a Department, not only direct members. To express "direct child
only," use a property step: `departments / Employee` navigates the
`departments` property first, constraining the relationship.

### Syntactic Sugar: `..` for Simple Recursive Descent

The common case — "find this type anywhere" — is so frequent it
deserves shorthand. `..` before a selection step is sugar for `* /`:

```mvel
org./..<Employee>[salary > 50000]
// Desugars to:
org./ * / <Employee>[salary > 50000]
```

This preserves the jq `..` and XPath `//` familiarity for the
simple case while the full pattern language handles the complex cases.

### Grammar Integration

New grammar rules in `Mvel3Parser.g4`:

```antlr
ooPathSegment
    : identifier graphPatternQuantifier ('[' expression ']')?   // type step with quantifier
    | '<' identifier '>' ('[' expression ']')?                  // selection step <Type>
    | '*' graphPatternQuantifier? ('[' expression ']')?         // wildcard step
    | '(' graphPatternAlternation ')' graphPatternQuantifier? ('[' expression ']')?  // group
    | '..' '<' identifier '>' ('[' expression ']')?             // .. sugar: ..<Type>[pred]
    | identifier ('[' expression ']')?                          // property access (existing)
    | '[' expression ']'                                        // predicate only (existing)
    ;

graphPatternAlternation
    : graphPatternSequence ('|' graphPatternSequence)*
    ;

graphPatternSequence
    : graphPatternStep ('/' graphPatternStep)*
    ;

graphPatternStep
    : graphPatternAtom graphPatternQuantifier? ('[' expression ']')?
    ;

graphPatternAtom
    : '<' identifier '>'                       // selection (emit)
    | '(' graphPatternAlternation ')'          // nested group
    | identifier                               // type name
    | '*'                                      // wildcard
    ;

graphPatternQuantifier
    : '*' | '+' | '?'
    | '{' DECIMAL_LITERAL '}'
    | '{' DECIMAL_LITERAL ',' DECIMAL_LITERAL '}'
    ;
```

**Note:** `ooPathSegment` alternatives are ordered by specificity —
the parser tries `identifier graphPatternQuantifier` before bare
`identifier`, so `Department+` is parsed as a type step with quantifier,
not a property access followed by an error. The `..` sugar is a
dedicated alternative using `RANGE_EXCL` (`..`) from the lexer.

### State Machine Compilation

The pattern compiles to an NFA (Thompson's construction). Each
pattern step becomes NFA states and transitions:

```
Pattern: Department* / Team? / <Employee>[salary > 50000]

                    Department
           ┌──────────────┐
           ▼              │
    ┌──────────┐    ┌──────────┐    ┌──────────┐
───▶│  State 0  │───▶│  State 1  │───▶│  ACCEPT   │
    │  Dept*    │    │  Team?    │    │  Employee │
    └──────────┘    └──────────┘    └──────────┘
         │                │
         │   Employee     │  Employee
         └────────────────┴──────────▶ ACCEPT
              (Team was optional)
```

**Compilation rules:**

| Pattern construct | NFA construction |
|---|---|
| `Type` (single) | State with transition on `instanceof Type` |
| `Type*` | Epsilon loop: state transitions to itself on Type |
| `Type+` | At least one: mandatory transition, then epsilon loop |
| `Type?` | Epsilon bypass: skip state via epsilon transition |
| `Type{n}` | Chain of n mandatory states |
| `Type{n,m}` | n mandatory + (m-n) optional (epsilon bypass each) |
| `A / B` | Concatenation: connect A's accept to B's start |
| `A \| B` | Alternation: epsilon from start to both A and B |
| `(group)` | Sub-NFA with its own start/accept |
| `<Type>` | Transition on `instanceof Type` → ACCEPT (emit) |
| `*` (wildcard) | Transition on any non-terminal type |
| `[pred]` | Guard on the transition — predicate must pass |

**Predicate guards:** A transition `Type[pred]` only fires if the node
is an instance of Type AND the predicate evaluates to true with the
node's properties in scope (OOPath-style implicit scoping).

### NFA Execution Against the Graph

At runtime, the NFA drives graph traversal:

```java
class GraphPatternEngine<T> {
    private final PatternNFA nfa;
    private final Class<T> selectType;    // from <Type> marker

    Iterator<T> match(Object root, DataAccessor accessor) {
        // DFS traversal of the object graph
        // At each node:
        //   1. Compute active NFA state set for this path
        //   2. For each active state, check transitions against node type
        //   3. If transition matches: advance state, recurse into children
        //   4. If ACCEPT state reached: emit the node as T
        //   5. Cycle detection: ancestry-path tracking (push/pop)
        //   6. Terminal type check: don't descend into String, Number, etc.
    }
}
```

**Key properties:**
- **Non-determinism:** Multiple NFA states can be active simultaneously
  (e.g., `Department*` can stay in State 0 or advance to State 1).
  Standard NFA simulation handles this via state sets.
- **Per-path state:** Each path through the graph maintains its own NFA
  state set. Different paths can be in different pattern positions.
- **Lazy evaluation:** The iterator advances the traversal on demand.
  `first()` short-circuits after the first ACCEPT.

### Type Safety

**Selection step typing:** The `<Type>` marker declares the return type.
All nodes emitted by ACCEPT states are guaranteed to be instances of
this type. The compile-time return type is `Finder<Type>`.

**Predicate typing:** Predicates on selection steps (`<Employee>[salary > 50000]`)
are type-checked against the selection type. Predicates on traversal
steps (`Department[budget > 100000]`) are type-checked against that
step's type.

**No union return types:** Only one `<Type>` selection is allowed per
pattern (v1). Subtypes are matched via `MetaModel.isSubtype()` or
`Class.isAssignableFrom()`.

**Traversal steps are untyped in the return:** `Department*` and
`(A | B)+` can use alternation and mixed types freely because they
don't affect the return type. Union types in traversal scaffolding
are fine — only the selection step must be a single type.

**Subtype matching (dual path):**
- MetaModel-registered types: `MetaModel.isSubtype(typeName, targetTypeName)`
- Unregistered Java types: `targetType.isAssignableFrom(candidate.getClass())`

### Terminal Types

Traversal never descends into these types (they are leaf values):
- Java primitives and wrappers
- `String`, `Number` and all subclasses, `Enum`
- `java.time.*`, `UUID`, `Class`, `URI`, `URL`

Extensible via `MetaModel.markTerminal(Class<?>)` for user-defined
value objects.

### Cycle Detection

Ancestry-path tracking via IdentityHashSet with push-on-enter,
pop-on-exit. A node is a cycle if it appears in its own ancestry.

Correctly distinguishes cycles from DAG convergence — the same object
reached via independent paths is emitted multiple times (permitted by
default; suppress with `.dedup()`).

### Duplicate Results (DAG Semantics)

Permitted by default. If a Manager is referenced by both DeptA and
DeptB, the pattern emits them once per path. `.dedup()` suppresses
duplicates when needed.

### Map Handling

Map-valued properties: traverse `map.values()`, ignore keys. This
applies to both MetaModel-registered types with `Cardinality.MAP`
and unregistered types via runtime `instanceof Map` check.

### Runtime: `Finder<T>`

`Finder<T>` wraps the `GraphPatternEngine` with consumption control.
Immutable copy-on-write builder. Each `iterator()` creates independent
traversal state.

```java
package org.mvel3.oopath;

public class Finder<T> implements Iterable<T> {

    private final GraphPatternEngine<T> engine;

    // Consumption control (the pattern handled traversal specification)
    public Finder<T> limit(int n);
    public Finder<T> dedup();
    public Finder<T> breadthFirst();
    public Finder<T> depthFirst();

    // Terminal operations
    public List<T> toList();
    public T first();
    public long count();

    @Override
    public Iterator<T> iterator();  // lazy traversal
}
```

The pattern language handles ALL traversal specification. Finder
handles only consumption:

| Was sub-DSL method | Now pattern syntax |
|---|---|
| `.traverseOver(Department)` | `Department*` in pattern |
| `.traverseOver(Dept, d -> d.budget > 0)` | `Department[budget > 0]*` |
| `.traverse(departments)` | `departments` as a step |
| `.depth(3)` | `*{0,3}` cardinality |
| `.prune(pred)` | Predicate on traversal step |
| `.where(pred)` | Predicate on selection step |
| `.traverseOver(!Archive)` | Absent from pattern |

### OOPath Continuation

After a pattern, results feed back into OOPath navigation:

```mvel
org./ Department* / <Employee>[active] / address / city
//   ^^^^^^^^^^^^   ^^^^^^^^^^^^^^^^^   ^^^^^^^^^^^^^
//   pattern        selection           OOPath continuation
```

The `Finder<Employee>` is `Iterable<Employee>`. When OOPath encounters
an `Iterable` as a segment root, it flatMaps over the elements. The
type solver knows the element type from `<Employee>`, so `address/city`
is verified against Employee → Address → String.

### Interpreter Implementation

The interpreter handles graph patterns in two phases:

1. **Parse phase:** The ANTLR visitor builds a `GraphPattern` AST from
   the `graphPatternStep` rules. The pattern AST is compiled to a
   `PatternNFA` once per expression.

2. **Execution phase:** `visitOoPathNavigationExpression` detects
   pattern steps in the segment list. When a pattern segment is
   encountered, it creates a `GraphPatternEngine` with the NFA,
   the current element as root, and the MetaModel. The engine
   returns an iterator that drives the traversal.

Property access during traversal uses `DataAccessor.get()` with
`ReflectiveDataAccessor` fallback for unregistered types. Property
access exceptions are skipped (resilient traversal).

### Transpiler Implementation

The transpiler compiles graph patterns to Java code that constructs
a `PatternNFA` and wraps it in a `Finder<T>`:

```java
// org./ Department* / <Employee>[salary > 50000]
PatternNFA __nfa = PatternNFA.builder()
    .traverse(Department.class).star()
    .select(Employee.class).where(e -> e.getSalary() > 50000)
    .build();
Finder<Employee> __f = new Finder<>(org, __nfa, __metaModel);
```

The builder API mirrors the pattern syntax in Java. Type arguments
flow through generics — lambda parameters are typed automatically.

## Test Plan

### TCK tests (MVELCompilerTest)

Themed examples — organizational hierarchy:

**Part 1 — OOPath type fix:**
- Existing OOPath tests pass with DataAccessor-based implementation
- OOPath over Map-backed objects (via MapDataAccessor)
- OOPath over trait-proxied objects (via TraitProxy + DataAccessor)
- Type inference produces correct types (not objectReferenceType)

**Part 2 — Graph Pattern Algebra:**

*Simple patterns (degenerate cases):*
- `org./ * / <Employee>()` — find all employees anywhere
- `org./..<Employee>[salary > 50000]` — syntactic sugar for above
- `org./ * / <Manager>()` — subtype matching

*Type patterns with cardinality:*
- `org./ Department* / <Employee>[active]` — zero-or-more Departments
- `org./ Department+ / <Employee>()` — one-or-more (fails on flat graph)
- `org./ Department{2} / <Employee>()` — exactly 2 levels
- `org./ Department{1,3} / <Employee>()` — bounded range
- `org./ Department* / Team? / <Employee>()` — optional step

*Alternation:*
- `org./ (Department | Division)* / <Employee>()` — either type
- `org./ (Department / Team)+ / <Employee>()` — sub-pattern sequence

*Mixed property + type steps:*
- `org./ departments / Team* / <Employee>[active]`
- `org./ departments[size > 30] / <Employee>()`

*Predicates on traversal steps:*
- `org./ Department[budget > 100000]* / <Employee>()` — filtered traversal

*Consumption:*
- `.toList()` — eager materialization
- `.first()` — short-circuit
- `.count()` — count without materialization
- `.dedup()` — identity-based deduplication
- `.limit(3)` — take first N
- `.breadthFirst()` — BFS order

*Graph semantics:*
- Cycle detection — circular references don't infinite-loop
- DAG duplicates — same object via multiple paths
- Null properties mid-graph — skipped
- Mixed backing stores — POJO + Map in same graph
- MAP-cardinality properties — values only

*OOPath continuation:*
- `org./ Department* / <Employee>[active] / address / city`
- Lazy for-each consumption

*Type safety:*
- Predicate type checking against step type
- Selection step type flows to Finder<T>
- OOPath continuation type checking after pattern

### Transpiler tests (MVELTranspilerTest)

Verify generated Java:
- Pattern compiles to `PatternNFA.builder()` chain
- Type arguments flow through generics
- Predicates have typed parameters
- OOPath continuation generates correct stream operations

## Future Work (not in #701)

- **Named bindings / multi-capture:** `<$dept: Department> / <$emp: Employee>`
  for tuple returns
- **Negation in patterns:** `!Archive` as a step meaning "not this type"
- **Back-references in predicates:** `Employee[manager == $dept.head]`
- **NFA → DFA optimization:** for frequently-used patterns
- **Pattern composition:** named patterns that can be referenced in
  other patterns

## References

- mvel/mvel#701 — OOPath recursive descent issue
- mvel/mvel#545 — OOPath navigation syntax (predecessor)
- mvel/mvel#677 — Pluggable data accessors (DataAccessor SPI)
- permuplate `RuleOOPathBuilder.java` — type parameter sliding pattern
- permuplate `2026-04-06-mdp01-making-joins-type-safe.md` — generics trick
- TinkerPop Gremlin `repeat/until/emit` — competitive baseline
- jq `..` recursive descent operator
- XPath `//` descendant axis
- Thompson's construction — NFA from regular expressions
- Regular Path Queries (RPQs) — graph database theory
- CEP pattern matching — Drools, Esper, Flink (without temporal operators)
- `Mvel3InterpreterVisitor.java:1836-1910` — existing OOPath interpreter
- `MvelTypeExtractor.java:186-191` — stubbed type extraction
- `MetaModel.java` — type registry and subtype/property resolution
- `DataAccessor.java` — pluggable property access SPI
- `ReflectiveDataAccessor.java` — JavaBeans fallback accessor
- `TraitProxy.java` — trait proxying with autoCast
