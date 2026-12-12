---
layout: post
title: "Three Kinds of Cleanup"
date: 2026-12-12
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [grammar, api-design, type-safety, fuzzy-logic]
---

# Three Kinds of Cleanup

Three issues landed today, and each one is a different species of cleanup: a grammar extension, an API simplification, and a raw type sweep. What connects them is that none changes what MVEL3 can do — they change how clearly the system expresses what it already does.

## Qualified Hash Tags (#654)

The `#` modifier has been bare-identifier only since it was introduced: `temperature#hot` resolves a tag named "hot" and applies it to the expression. That worked for the initial fuzzy membership implementation, but the design decisions from the fuzzy epic (#610) call for namespaced providers: `temperature#climate.hot` says "resolve 'hot' from the provider named 'climate'." Without the grammar change, the parser sees `(temperature#climate).hot` — member access on the wrong result.

The fix is a new `qualifiedHashTag` rule:

```antlr
qualifiedHashTag
    : identifier ('.' identifier)* ('(' expressionList? ')')?
    ;
```

![Hash tag grammar before and after](images/654-qualified-hashtag-grammar.svg)

The optional parenthesised arguments handle the parameterised case — `temperature#climate.hot(0.7)` — where configuration values (thresholds, weights, t-norms) pass through to the evaluation. Nothing consumes those parameters yet; the plumbing is in place for when the imperfect reasoning operators arrive.

One thing we caught during implementation: the new rule created an ambiguity with inline cast syntax (`l#ArrayList#removeRange(0, 10)`). The parser was matching `l#ArrayList` as a `HashTagExpression`, then trying to parse `#removeRange(0, 10)` as a second nested hash tag. Reordering the alternatives — `InlineCastExpression` before `HashTagExpression` — fixed it. ANTLR's adaptive prediction tries both, but with the inline cast first, the longer match wins when a second `#` follows.

## Compile Mode Unification (#639)

`MVEL.COMPILED` and `MVEL.INTERPRETED` were static instances of the `MVEL` class — compiled versus interpreted was an identity question (which MVEL object am I calling?), not a parameter. This is backwards. The expression is the same. The types are the same. The result is the same. Only the execution strategy differs, and that's a configuration choice.

The fix: a `Mode` enum and `compile(Mode)` on the builder.

```java
// Before
MVEL.INTERPRETED.executeExpression(expr, imports, vars);

// After
MVEL.executeExpression(Mode.INTERPRETED, expr, imports, vars);
builder.compile(Mode.INTERPRETED);
```

The old API is deprecated with `@Deprecated(forRemoval = true)` and all callers in the codebase are migrated. The static instances remain as deprecated fields until downstream consumers have time to update.

## Raw Type Cleanup (#636)

`Declaration.of()` returning raw `Declaration` instead of `Declaration<Y>`. `Type.MAP` declared as `Type<Map>` instead of acknowledging the raw constraint. `MVEL.pojo(Class cls)` with an unparameterised `Class`. Every call site produced unchecked cast warnings that trained developers to ignore warnings — the worst possible outcome for a type system.

The fixes are mechanical: parameterise return types, widen `Class` parameters to `Class<? extends C>` where subtype flexibility matters, and add `@SuppressWarnings` only at the genuine erasure boundaries (where `Type.MAP` meets a parameterised constructor). The cascading effect was larger than expected — stricter `Declaration` generics broke type inference in test code that had been hiding behind raw types. `CompilerParameters<Object, Void, Boolean>` where the actual type was `CompilerParameters<Person, Void, Boolean>` — silent before, compilation error after. Each one is a bug that raw types were masking.

## What Connects Them

All three are about the gap between what the system means and what the code says. The hash tag grammar said "bare identifier" when it meant "qualified path." The compile API said "pick an MVEL instance" when it meant "choose a mode." The generics said `Object` when they meant `Person`. Each fix narrows that gap. None adds a feature. All three make the existing features more honest.
