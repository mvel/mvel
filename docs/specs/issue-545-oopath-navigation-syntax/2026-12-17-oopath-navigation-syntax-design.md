# OOPath Navigation Syntax — Design Spec

**Issue:** mvel/mvel#545
**Date:** 2026-12-17
**Status:** Draft

## Overview

OOPath provides XPath-style object graph traversal as a first-class MVEL3
expression. It navigates through nested properties, flattens collections at
each depth level, applies per-segment predicates, and is inherently null-safe.

OOPath replaces MVEL2 projections for complex cases and complements Java
lambdas/streams for the simple ones.

## Syntax

The `./` operator (dot-slash) transitions from an expression into path
navigation mode. Each subsequent `/segment[predicate]` descends one level.

```mvel
person./addresses[city == "London"]/zipCode
```

### Grammar

```
expr ./  segment  [pred]  /  segment  [pred]  / segment
 ^    ^     ^       ^     ^     ^       ^          ^
root  |  property  filter |  property  filter   terminal
      |                   |                     property
   path-nav            separator
```

### Full syntax examples

```mvel
// Multi-level traversal with predicates
person./addresses[city == "London"]/zipCode

// Predicate on root collection itself
people./[age > 25]/children[age < 18]/name

// Expression root (method call)
getCompany()./departments[budget > 100000]/employees[role == "engineer"]/name

// No predicates — just traverse
person./manager/department/name

// Compound predicates
person./addresses[city == "London" && active]/zipCode

// In a for-each loop — lazy, no collect
for (String zip : person./addresses[active]/zipCode) {
    // ...
}
```

### Lexer

`./` is lexed as a single `PATH_NAV` token in `Mvel3Lexer.g4`. This is
unambiguous because `.` in member access is always followed by an identifier
(a letter), never `/`.

```antlr
PATH_NAV : '.' '/' ;
```

### Parser

New grammar rule in `Mvel3Parser.g4`:

```antlr
ooPathExpression
    : expression PATH_NAV ooPathSegment ('/' ooPathSegment)*
    ;

ooPathSegment
    : identifier ('[' expression ']')?
    | '[' expression ']'
    ;
```

A segment must have at least an identifier or a predicate. Added as an
expression alternative:

```antlr
| ooPathExpression                                    #OoPathNavigationExpression
```

A segment with no identifier (just `[pred]`) filters the current elements
without descending. A segment with no predicate descends without filtering.

## Predicate Scoping

Predicates inside `[...]` see the current element's properties via implicit
scoping — like a `with` block. `city` inside `[city == "London"]` resolves
to the current element's `city` property, not a context variable.

Element properties shadow context variables (closest scope wins). If a
context variable and an element property share a name, the element property
takes precedence inside the predicate.

## Collection Traversal — Type-Aware

Each segment's iteration strategy is resolved once from the property's
declared type, not checked dynamically per evaluation.

| Property type | Strategy |
|---|---|
| `Collection` / `Iterable` | Iterate directly |
| Array | `Arrays.asList(arr)` or `Arrays.stream(arr)` |
| Single object | Null-safe singleton: `obj != null ? List.of(obj) : List.of()` |
| `null` | Empty — stops iteration for that branch |

All types are normalized to `Iterable<?>` at step construction time, following
the permuplate `OOPathStep` pattern.

### Transpiler

The transpiler knows the property type via the type solver and generates
type-specific code:

- `List<Address>` → `addresses.stream().filter(a -> ...).flatMap(...)`
- `Address[]` → `Arrays.stream(addresses).filter(...)`
- Single `Address` → null check + direct predicate

### Interpreter

The interpreter resolves the property type via reflection on the first pass
and caches the iteration strategy per segment. No `instanceof` dispatch on
the hot path.

## Return Type

The last segment's declared type is the element type `T`.

- **Collection path** (any segment encountered a collection/array): result
  is a collection of `T`. The collection type adapts to usage context:
  - Assignment to `List<T>` → `.collect(toList())`
  - Assignment to `Set<T>` → `.collect(toSet())`
  - Assignment to `T[]` → `.toArray(...)`
  - `for-each` → `Iterable<T>` / `Stream<T>`, no collect (lazy)
  - Method argument → inferred from parameter type
  - No target type → default to `List<T>`

- **Scalar path** (no segment encountered a collection): result is `T`
  directly. Must match the target type.

## Null Safety

OOPath is inherently null-safe. Null at any segment stops iteration for
that branch — no NPE. A null root produces an empty result. A null property
mid-traversal means that element contributes nothing to the output.

This is always-on. If you want NPE-on-null behaviour, use regular `.`
member access instead of OOPath.

## Runtime Pipeline

### OOPathStep

Each path segment compiles to a type-erased `OOPathStep` with two functions:

```java
public class OOPathStep {
    final BiFunction<Object, Object, Iterable<?>> traversal;
    final Predicate<Object> filter;
}
```

- `traversal`: given the current element, resolve the property and return
  an `Iterable<?>` of children (normalized from collection, array, or single)
- `filter`: given a child, evaluate the predicate (returns true to keep)

### Pipeline Execution

Recursive traversal, following permuplate's `executePipeline` pattern:

```
executePipeline(currentElements, stepIndex):
    if stepIndex >= steps.size():
        return currentElements  // leaf — collect results
    step = steps[stepIndex]
    results = []
    for element in currentElements:
        children = step.traversal(element)
        for child in children:
            if step.filter(child):
                results.addAll(executePipeline([child], stepIndex + 1))
    return results
```

The step list is allocated once per compiled expression, not per evaluation.

## AST Changes (javaparser-mvel)

### OOPathExpr

Add a `root` field:

```java
public class OOPathExpr extends Expression {
    private Expression root;           // NEW — the expression before ./
    private NodeList<OOPathChunk> chunks;
}
```

### OOPathChunk

Change condition type from `DrlxExpression` to `Expression`:

```java
public class OOPathChunk extends Expression {
    private SimpleName field;
    private SimpleName inlineCast;     // keep (optional)
    private NodeList<Expression> condition;  // CHANGED from DrlxExpression
    private boolean singleValue;       // keep (Drools may use)
    private boolean passive;           // keep (Drools may use)
}
```

## Implementation Layers

### 1. Lexer (`Mvel3Lexer.g4`)

Add `PATH_NAV` token: `'.' '/'`.

### 2. Parser (`Mvel3Parser.g4`)

Add `ooPathExpression` rule and `ooPathSegment` sub-rule. Add as expression
alternative.

### 3. AST (`mvel3-ast` / javaparser-mvel)

Modify `OOPathExpr` (add root), `OOPathChunk` (conditions → `Expression`).
Regenerate meta-model and extension visitors.

### 4. ANTLR Visitor (`Mvel3ToJavaParserVisitor`)

New `visitOoPathNavigationExpression`: convert ANTLR parse tree to
`OOPathExpr` JavaParser AST node with root expression and chunk list.

### 5. Interpreter (`Mvel3InterpreterVisitor`)

New `visitOoPathNavigationExpression`:
- Evaluate root expression
- For each segment: resolve property, determine iteration strategy (cached),
  iterate, apply predicate with implicit scoping
- Collect results based on whether any collection was encountered

### 6. Transpiler (`MVELToJavaRewriter` or dedicated rewriter)

Rewrite `OOPathExpr` AST node into Java stream/iteration code:
- Generate `OOPathStep` construction
- Generate `executePipeline` call or inline stream chain
- Apply target-type inference for the terminal operation

### 7. Runtime support class

`org.mvel3.oopath.OOPathStep` — the type-erased step record (traversal +
filter). Minimal runtime footprint.

## Test Plan

### TCK tests (MVELCompilerTest)

Themed examples — employee/department/address scenarios:

- Single-level traversal: `person./addresses/city`
- Multi-level traversal: `person./addresses/residents/name`
- With predicates: `person./addresses[city == "London"]/zipCode`
- Compound predicates: `person./addresses[city == "London" && active]/zipCode`
- Predicate on root: `people./[age > 25]/name`
- Expression root: `getManager()./reports[active]/name`
- Null root → empty result
- Null mid-path → that branch contributes nothing
- Empty collection → empty result
- Single-value segment (non-collection property): `person./manager/name`
- Mixed: collection then single then collection
- Array property traversal
- Set property traversal
- For-each loop usage (lazy iteration)
- Target-type inference: List, Set, array assignments
- Predicate scoping: element property shadows context variable
- Nested OOPath in larger expression

### Transpiler tests (MVELTranspilerTest)

Verify generated Java code structure for each traversal variant.

## References

- mvel/mvel#545 — OOPath navigation syntax issue
- mvel/mvel#535 — epic: close INTERPRETED mode gaps
- `OOPathExpr.java`, `OOPathChunk.java` — existing AST nodes in mvel3-ast
- `MVELPrintVisitor.java:425-449` — existing OOPath print logic
- `Mvel3InterpreterVisitor.java:1761` — null-safe expression pattern
- `EvalContext.java` — property resolution chain
- permuplate `OOPathStep.java` — runtime step pattern
- permuplate `RuleDefinition.executePipeline()` — recursive pipeline
- permuplate `RuleOOPathBuilder.java` — path/pathArray/pathSingle normalization
