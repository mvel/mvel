# Event Matching Engine — Design Spec

**Issue:** mvel/mvel#809
**Branch:** event-ruler
**Date:** 2026-12-31
**Scale:** L | **Complexity:** High

## Problem

AWS Event Ruler provides high-throughput declarative event matching (220K events/sec
exact match) via a compiled byte-level finite automaton. But it's limited to pattern
primitives — no cross-field conditions, no computed transformations, no collection
comprehension, no recursive navigation.

MVEL already understands hierarchical data — its expression language, OOPath navigation,
and trait system provide type-safe access across JSON, YAML, Maps, and POJOs. The
question is whether we can deliver Event Ruler's throughput on primitives while adding
the expressiveness MVEL already has.

## Design Direction

**Structural pattern matching as an MVEL language feature.** Rules are MVEL structural
patterns — they look like JSON but with real predicates. No separate DSL, no separate
JSON rule format. MVEL IS the format. The event matching engine compiles pattern ASTs
into an optimized matching machine (trie + alpha network).

This is a language feature, not just a library. It touches the ANTLR grammar, the
parser, the visitor, and introduces a new module for the matching engine.

## Syntax

### Basic structural pattern

```mvel
match(event) {
  { source: "aws.ec2",
    detail: {
      state: "running" | "initializing",
      cCount: value > 0 && value <= 5,
      sourceIp: cidr("10.0.0.0/24")
    }
  }
}
```

The structural pattern mirrors the document hierarchy. Curly braces nest to match
nested structure. Field predicates use MVEL expression syntax:

| Predicate form | Meaning | Engine routing |
|----------------|---------|----------------|
| `"running"` | Exact string match | Trie |
| `"running" \| "stopped"` | OR of exact matches | Trie (multiple entries) |
| `prefix("m5.")` | String prefix | Trie (prefix transitions) |
| `value > 0 && value <= 5` | Numeric range | Alpha network |
| `cidr("10.0.0.0/24")` | CIDR block | Alpha network |
| `matches("^A.*")` | Regex | Alpha network |
| Arbitrary MVEL expression | Computed predicate | Compiled expression node |

### Cross-field guard (`where`)

```mvel
match(event) {
  { detail: {
      cpuUtilization: > 90.0,
      memoryUtilization: > 80.0
    }
  } where detail.cpuUtilization + detail.memoryUtilization > 160
}
```

The `where` clause is a full MVEL expression over the event. It evaluates only when
all field predicates pass. Compiles through the existing MVEL transpiler pipeline.

### OOPath in patterns (Phase 2+)

OOPath navigation works inside structural patterns, extending matching beyond
fixed paths:

```mvel
// Recursive descent — match 'severity' at any depth
match(event) {
  { ..severity: > 8 }
}

// Collection filtering — match if any item satisfies a compound predicate
match(order) {
  { items./[status == "backorder" && priority == "high"] }
}

// Wildcard — match any child field
match(httpLog) {
  { headers: { /*: matches("(?i).*(cors|csp).*") } }
}

// Nested collection traversal
match(company) {
  { departments./employees/[age > 63 && status == "active"] }
}
```

Collection comprehension is a fundamental differentiator vs Event Ruler:

| Capability | Event Ruler | MVEL match() |
|-----------|-------------|--------------|
| Fixed-path value test | Yes | Yes (trie) |
| Array-consistent field match | Yes (limited) | Yes (via OOPath) |
| Compound predicate on array element | No | `./[pred1 && pred2]` |
| Count filtered results | No | `where col./[pred].size() > N` |
| Cross-element aggregation | No | `where col.sum(e -> e.price) > N` |
| Recursive descent | No | `..field` |
| Nested collection traversal | No | `./outer/inner/[pred]` |

### Keyword differentiation

`match` is semantically distinct from existing MVEL constructs:

| Construct | Question | Mechanism |
|-----------|----------|-----------|
| `instanceof` pattern | What type is this? | Type hierarchy deconstruction |
| `switch` pattern | Which type branch? | Type-based dispatch |
| `matches` infix | Regex match? | String regex evaluation |
| **`match`** | **What shape/values?** | **Structural pattern matching** |

### DRLX compatibility

`match()` is single-event structural matching (trie + alpha, no joins). DRLX
`rule` constructs are multi-fact pattern matching with Datalog-style reasoning
(join network, recursion, transitive closure). Both use OOPath
(`ooPathSegment`, `graphPattern*` rules already in `Mvel3Parser.g4:314-347`).

DRLX rule syntax (draft):

```mvel
// Rule body is comma-separated OOPath bindings + group operators
rule EmailPeopleInParis {
    a : /locations[city == "paris"],       // root navigation syntax TBD
    p : /persons[locationId == a.id],
    fn { Email email = new Email();
         email.to(p.emailAddress).body("my message").send(); }
}

// Recursive rules — Datalog-style transitive closure
rule Trusts(Thing a, Thing b) {
  or(/trusts(a, b),
    (/trusts(a, z), /trusts(z, b)))
}
```

**Shared syntax layer:**

| Element | `match()` | `rule` | Same? |
|---------|-----------|--------|-------|
| OOPath `./` for collections | `items./[pred]` | `/things[pred]` | Same grammar |
| OOPath predicates `[pred]` | `[status == "x"]` | `[city == "paris"]` | Identical |
| Bare identifiers for leaf access | `source: "aws.ec2"` | `a.name == "test"` | MVEL expressions |
| `where` guard | `where expr` | `where expr` | Identical |
| `modify`/`with` | N/A (returns set) | `fn { modify(...) }` | Existing MVEL |

**Where they diverge (and should):**

- `rule` has `var name :` binding — needs handles for joins and `fn`
- `rule` has group operators: `not()`, `exists()`, `accumulate()`, `or()`
- `rule` supports recursion and transitive closure
- `match()` has structural patterns `{ field: pred }` — mirrors document shape
- `match()` compiles to trie + alpha; `rule` compiles to RETE/PHREAK

**Syntax consistency constraint:** No bare `/` as root navigator — that jars with
MVEL where `/` is division. Leaf POJOs use bare identifiers (normal MVEL property
resolution). For collections, the `./` OOPath operator works naturally after property
names inside patterns (`items./[pred]`), but reads poorly as a root navigator
(`/things` is ugly). How DRLX navigates into working memory collections without
`./` or bare `/` is an open DRLX design question — not gated by `match()`.

**Pattern matching continuum:**

```
MVEL expressions          <- predicates, the shared substrate
  |-- match()             <- single-event structural matching (trie + alpha)
  `-- rule                <- multi-fact joins, recursion, Datalog (RETE/PHREAK)
```

`match()` is the entry point. Someone starts with structural patterns for event
filtering, graduates to `rule` when they need joins, negation, transitive reasoning.
The DRLX grammar redesign will build on what MVEL learned.

## Architecture

### Compilation pipeline

```
MVEL source with match()
  -> ANTLR4 parser (extended grammar)
  -> Pattern AST nodes (StructuralPattern, FieldPattern, WhereGuard)
  -> Pattern Analyzer:
      |-- Fixed-path exact/prefix   -> TrieBuilder
      |-- Numeric range/CIDR/exists -> AlphaNodeBuilder
      |-- OOPath navigation         -> AlphaNodeBuilder (Phase 2)
      |-- Arbitrary expressions     -> MVEL compilation pipeline
      |                                (ANTLR -> JavaParser -> Rewriters -> javac)
      `-- where clauses             -> MVEL compilation pipeline
  -> MatchingMachine (trie + alpha nodes + compiled Evaluator instances)
```

### Matching machine components

**Trie (byte-level string discrimination)**

A compiled finite automaton operating on UTF-8 bytes. All rules merge into a single
shared trie — matching time is O(value-length), independent of rule count.

The trie handles:
- Exact string match — full byte sequence in the trie
- Prefix match — partial byte sequence with accept state
- Suffix match — reversed byte sequence (Phase 2)
- Wildcard match — NFA with epsilon transitions (Phase 2)

Each field in the event feeds its value through the trie. The trie returns the set
of rules whose value pattern matches.

**Alpha network (per-field constraint nodes)**

Non-string constraints that can't be encoded in the trie:
- Numeric range — interval tree or sorted boundary list
- CIDR — IP address range (Phase 2)
- Exists — field presence/absence check
- Regex — compiled Pattern evaluation

Alpha nodes are per-field. Each field value flows through its constraint nodes
independently.

**Expression nodes (compiled MVEL evaluators)**

Arbitrary MVEL predicates compiled via the existing pipeline:
- OOPath collection filters — `./[pred]` (Phase 2)
- Recursive descent — `..field` (Phase 2)
- Cross-field guards — `where` clause
- Any predicate the analyzer can't classify as trie or alpha

Expression nodes wrap `Evaluator<C, W, O>` instances. They evaluate last, only on
events that survived trie and alpha filtering.

### Event evaluation flow

1. Event arrives (JSON string, Map, POJO)
2. Flatten to field-path -> value pairs via MVEL trait-based property access
3. For each field:
   a. Feed value bytes through the trie — returns candidate rule set
   b. Feed value through alpha nodes for this field — filter candidates
4. Intersect surviving rules across all fields (AND semantics)
5. Evaluate expression nodes on survivors
6. Evaluate `where` clauses on remaining survivors
7. Return matching rule set

### Module structure

New module: `mvel3-event-matcher`

Dependencies:
- `mvel3-core` — MVEL expression parsing, evaluation, trait-based property access
- `mvel3-ast` — pattern AST node types
- Jackson — JSON parsing (already a transitive dependency via core)

No dependency on Drools, mvel3-compiler, or mvel3-generators.

## API

```java
// Create a matching machine
EventMatcher matcher = EventMatcher.create();

// Add rules — MVEL structural patterns as strings
matcher.addRule("ec2-running", """
    { source: "aws.ec2",
      detail: { state: "running" | "initializing" }
    }
    """);

matcher.addRule("high-load", """
    { detail: {
        cpuUtilization: > 90.0,
        memoryUtilization: > 80.0
      }
    } where detail.cpuUtilization + detail.memoryUtilization > 160
    """);

// Match against events — format-agnostic
Set<String> matches = matcher.match(jsonString);     // JSON string
Set<String> matches = matcher.match(eventMap);        // Map<String, Object>
Set<String> matches = matcher.match(eventPojo);       // Java POJO

// Delete rules (Phase 2)
matcher.deleteRule("ec2-running");
```

### Parameterized rules

```java
// Generic rule names
EventMatcher<MyRuleType> matcher = EventMatcher.create();
matcher.addRule(myRuleObject, patternString);
Set<MyRuleType> matches = matcher.match(event);
```

## Phase 1 Scope

**In scope:**
1. Grammar extension — `match` construct, structural pattern AST nodes, `where` clause
2. Pattern analyzer — classify field predicates into trie/alpha/expression categories
3. Trie — byte-level string discrimination for exact match and prefix
4. Alpha network — numeric range nodes
5. Expression nodes — compiled MVEL predicates for anything not indexable
6. `where` clause — compiled cross-field guard expressions
7. `EventMatcher` API — `create()`, `addRule(name, pattern)`, `match(event)`
8. Event inputs — JSON strings (parsed to Maps) and Java Maps
9. TCK tests — themed, real-world scenarios demonstrating each match type
10. Benchmark against Event Ruler on exact-match workload

**Out of scope (Phase 2+):**
- Suffix, wildcard matching in the trie
- CIDR matching
- OOPath in patterns (recursive descent, collection filtering, wildcards)
- `anything-but` semantics
- `exists` matching
- POJO events via traits
- Pattern composition (named patterns, `&`/`|` operators)
- `switch` integration for structural cases
- Rule deletion
- Concurrent read/write thread safety
- Half-binary expression syntax in pattern predicates (grammar change needed)

## Performance Target

Same order of magnitude as Event Ruler on primitives:
- Exact match: 100K+ events/sec (Event Ruler: 220K)
- Matching time independent of rule count for trie-indexed predicates

## Future Direction

- **DRLX integration** — `match()` and `rule` share OOPath, expressions,
  `modify`/`with`. The DRLX grammar redesign will inform whether `match()`
  syntax needs adjustment.
- **Structural patterns in `switch`** — `case { field: pattern } ->` as a natural
  extension of Java's pattern matching
- **Pattern composition** — named patterns as reusable MVEL values, combinable
  with `&` (AND) and `|` (OR)

## References

- [AWS Event Ruler](https://github.com/aws/event-ruler) — baseline comparison
- [Tim Bray: Hello, Ruler](https://www.tbray.org/ongoing/When/202x/2022/09/02/Hello-Ruler) — architecture insights
- [AWS blog: Open Sourcing Event Ruler](https://aws.amazon.com/blogs/opensource/open-sourcing-event-ruler/) — context
- `Mvel3Parser.g4:314-347` — existing OOPath/graph pattern grammar
- `Mvel3Parser.g4:216-228` — existing modify/with statements (Drools-originated)
- `Mvel3Parser.g4:270-297` — named infix operators (contains, matches, etc.)
- Issue #809 — original problem statement and phase breakdown
