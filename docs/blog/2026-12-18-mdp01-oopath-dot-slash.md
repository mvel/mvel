---
layout: post
title: "Every Single-Character Punctuation Mark Is Taken"
date: 2026-12-18
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [oopath, grammar, antlr4, interpreter, syntax-design]
---

# Every Single-Character Punctuation Mark Is Taken

OOPath is XPath-style object graph traversal — navigate through nested properties, flatten collections at each depth, filter with predicates, and get back what survived. The Drools OOPath used a leading `/` as the path separator, which works inside rule patterns where the root is always the pattern-bound variable. MVEL3 is different: OOPath is a standalone expression, rooted on any expression, not just a variable name.

That distinction kills the leading-`/` syntax. MVEL expressions run in single-expression contexts where multi-statement pre-assignment is not available. If the root is `getCompany()`, you can't write `var x = getCompany(); /x/departments[budget > 100000]`. You need `getCompany()./departments[budget > 100000]`. The root must be an arbitrary expression.

## The Exhaustive Search

I went through every approach systematically:

**Prefix operators** (no root expression): `/`, `~`, `@`, `$` — only `/` is unambiguous as a prefix (ANTLR4's precedence climbing means no-left-operand position can't match division), but it can't root on expressions. The others collide with existing operators.

**Infix operators** (expression root): `expr/segment` is ambiguous with division. `expr->` conflicts with lambdas. `expr~>` feels arbitrary. Only `expr./` works — `.` before `/` never occurs in valid Java/MVEL because member access always expects an identifier after `.`, never `/`.

**Semantic overloading of `.`**: Make regular `.` flatten collections and `[pred]` filter instead of index. Breaks immediately — the grammar can't distinguish flatMap from member access without type information. `person.addresses.size()` — is that the list's size, or flatMap each address's size? Not viable.

**Filter brackets** (`[?pred]` like JSONPath): Still needs flatMap semantics for `.` through collections. Same problem.

The conclusion: no single ASCII punctuation character is available. Every one is spoken for by Java or MVEL operators. `./` is two characters, but it's one lexer token and it's unambiguous.

## The Grammar

```antlr
PATH_NAV : '.' '/' ;

// In expression alternatives:
| expression PATH_NAV ooPathSegment ('/' ooPathSegment)*  #OoPathNavigationExpression

ooPathSegment
    : identifier ('[' expression ']')?
    | '[' expression ']'
    ;
```

Placed at the same precedence level as method references and member access — `./` binds tightly to its left-hand expression. The segment rule allows property-only (`/addresses`), property-with-predicate (`/addresses[city == "London"]`), and predicate-only (`/[age > 25]`).

## The Pipeline

Each segment does the same thing: resolve property, detect collection, iterate, filter, pass survivors to the next segment.

![OOPath evaluation pipeline](images/oopath-pipeline.svg)

The collection detection is type-aware. `List`, `Set`, any `Iterable`, arrays (including primitive arrays via `java.lang.reflect.Array`) — all handled. If the property returns a single object, it's treated as a one-element traversal. If it returns null, that branch stops silently.

Predicate scoping is implicit: `[city == "London"]` sees the current element's properties directly. `city` resolves to `element.getCity()`, not to a context variable. Element properties shadow context variables — closest scope wins, like lexical scoping.

The return type depends on whether any segment encountered a collection. If yes, the result is a `List` of whatever the last segment's type is. If no segment hit a collection (a chain like `person./manager/name`), the result is a scalar — just the value.

## What the Permuplate DSL Taught Us

I'd already built an OOPath runtime in the permuplate Drools DSL sandbox. The key pattern: `OOPathStep` — a type-erased step with a `traversal` function (parent → `Iterable<?>` of children) and a `filter` predicate (child → boolean). All collection types normalise into `Iterable<?>` at step construction: arrays wrap to `Arrays.asList()`, single objects wrap to null-safe singletons. The pipeline recurses through steps, and at the leaf, collects results.

The MVEL3 interpreter inlines this pattern directly. We cached `PropertyDescriptor` arrays per class to avoid repeated introspection — a `ConcurrentHashMap<Class<?>, PropertyDescriptor[]>` keyed on the element type, populated once per class via `Introspector.getBeanInfo()`.

## What's Next

The interpreter is done. Three follow-up issues are queued:

**#687 — Transpiler support.** The transpiler knows property types at compile time via the type solver. It can generate type-specific stream code — `addresses.stream().filter(a -> ...).flatMap(...)` for lists, `Arrays.stream(arr)` for arrays — and adapt the terminal operation to the assignment target (`collect(toList())`, `collect(toSet())`, `toArray()`, or no collect at all for `for-each` loops where lazy iteration suffices).

**#688 — Additional test coverage.** Array traversal, expression roots, Set properties. The interpreter handles them all, but the tests don't exercise every path yet.

**#689 — Recursive descent.** The one genuinely useful capability from JQ that OOPath currently lacks. `/**/name` to find every `name` property at any depth, without knowing the structure. Needs cycle detection and depth limits, but the semantics are clean.
