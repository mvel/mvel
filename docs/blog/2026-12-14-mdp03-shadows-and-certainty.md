---
layout: post
title: "Shadows and Certainty"
date: 2026-12-14
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [imperfect-reasoning, shadow-companion, architecture, transpiler]
---

# Shadows and Certainty

A diagnosis has a name. The name is "flu." That's the crisp value — the
thing Java knows about. But a medical expert system also knows *how
certain* it is that the name is "flu." That certainty doesn't belong on
the `String`. It belongs on the relationship between the POJO and its
property.

This is the shadow companion. The POJO holds the facts. The shadow holds
the degrees.

## The Problem: Where Does 0.7 Live?

I'd been thinking about this since the imperfect reasoning work landed.
We had `FuzzyValue`, `Probability`, `CertaintyFactor` — the value types
worked, the operators dispatched by convention, `&&` on two
`Probability` operands produced `P(A)·P(B)`. But there was no way to
say "this particular property of this particular object has a certainty
of 0.7."

The options were obvious and mostly wrong:
- **Wrapper types** (`Imperfect<String, CertaintyFactor>`) — changes every
  field type in the domain model. Leaks framework types into the API.
- **Sidecar map** (`Map<Object, Map<String, Degree>>`) — no compile-time
  safety, weak-ref lifetime management, `HashMap` on every access.
- **Shadow companion** — a parallel object that mirrors the POJO's
  properties but holds degrees instead of values.

The shadow wins because the POJO stays a plain Java object. No framework
types in the API. No `HashMap` on the hot path. The shadow is a separate
object with the same shape, holding the metadata the POJO can't.

## Two Paths to the Shadow

Not every POJO can be modified. Third-party classes, legacy models,
generated code — you can't add `implements Shadowed` to something you
don't own. So two resolution strategies:

![Shadow resolution — two paths, one contract](images/2026-12-14-mdp03-shadow-resolution.svg)

The `Shadowed` interface is the fast path: `pojo.shadow()` is a direct
method call, resolved at transpile time, zero runtime cost. The registry
is the fallback: an `IdentityHashMap` lookup for POJOs you can't touch.
Both converge on the same `Shadow` object — the access path differs, the
contract doesn't.

## Hijacking the Hash

The `#` token already did four things in MVEL3: unit conversion
(`85#fahrenheit`), currency exchange (`price#gbp`), fuzzy evaluation
(`temperature#hot`), and static method dispatch (the fallback). Shadow
access needed to become the fifth — and it needed to go first.

![# dispatch pipeline — five priority levels](images/2026-12-14-mdp03-hashtag-priority.svg)

Shadow gets Priority 0 because it's the most specific check: the
receiver type must have a registered `ShadowSchema` *and* the tag must
match a declared dimension name. If either condition fails, it falls
through to the existing pipeline unchanged. No grammar changes, no new
AST nodes — just a new check at the top of an existing priority chain.

The tricky part was getting the receiver type. For `diagnosis.name#cf`,
the inner expression resolves to `String` — that's what
`calculateResolvedType()` gives you. But the shadow isn't on the
`String`. It's on the `Diagnosis`. The detection has to look one level
deeper: extract the receiver from the `FieldAccessExpr`, resolve *its*
type, and check that type for a `ShadowSchema`.

## Arrays, Not Maps

Performance mattered for the storage. The shadow holds one `Object[]`
per dimension (certainty, probability, etc.), each indexed by an integer
property index. No `HashMap`. No string lookups on the hot path. The
indices are assigned deterministically — records use
`getRecordComponents()` declaration order, non-record POJOs use
alphabetical — and baked into the compiled bytecode as integer constants.

```java
// What the transpiler generates for diagnosis.name#cf:
((CertaintyFactor) diagnosis.shadow().get(0, 0))
```

Two constants, one array lookup, one cast. The `ShadowSchema` does the
string-to-index mapping once at registration time. After that, the
compiled code never touches a string.

## The Interpreter Challenge

The compiled mode was relatively straightforward — the transpiler has
full type information and can resolve everything at transpile time. The
interpreter was harder.

The existing interpreter evaluates `visit(ctx.expression())` immediately
— for `diagnosis.name#cf`, that evaluates `diagnosis.name` and gives you
back `"flu"`. The receiver object is gone. You can't ask a `String`
whether it has a shadow.

The fix: inspect the ANTLR parse tree *before* evaluating. If the inner
expression is a `MemberReferenceExpressionContext`, extract the receiver
sub-expression and the property identifier separately. Evaluate only the
receiver. Check its class for a `ShadowSchema`. If it matches, do the
shadow lookup. If not, fall through to the existing pipeline that
evaluates the full expression.

## What This Unlocks

The shadow companion is layer 2 of the imperfect reasoning architecture.
Layer 1 gave us the value types and operators. Layer 2 gives us the
place to put the degrees — per property, per POJO instance.

With shadows in place, `±` prefix operators (#659) are unblocked.
`diagnosis1.name ±== diagnosis2.name` can now factor in both operands'
uncertainty, because the shadow provides the certainty factors that the
`±` prefix changes the return type to reflect.

Further out: APT code generation eliminates the boilerplate of
`implements Shadowed`. `.mvel` class files generate shadow support
automatically. Junction trees sync marginals to shadow values. The
runtime contract is designed so all of these plug in without changing
the access path — same `shadow.get(dim, prop)`, different generation
strategy.
