---
layout: post
title: "Shadows Learn to Write"
date: 2026-12-15
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [imperfect-reasoning, shadow-companion, transpiler, interpreter, concurrency]
series: issue-663-shadow-companion-followups
---

# Shadows Learn to Write

Yesterday's shadow companion gave MVEL expressions read access to
imperfect metadata — `diagnosis.name#cf` returned the certainty factor
attached to a property. Today the shadow layer learned to write.

```java
diagnosis.name#cf = 0.7#certainty
```

One line. The transpiler rewrites it to `diagnosis.shadow().set(0, 0,
certainty("0.7"))`. The interpreter does the equivalent at runtime. Both
modes, both paths (Shadowed interface and ShadowRegistry), same syntax.

## The Assignment Problem

The grammar already parsed `HashTagExpr` on the left side of assignment
— ANTLR's assignment rule uses `expression` on both sides, not a
restricted LHS non-terminal. The problem was downstream: `processAssignExpr`
in the transpiler dispatches on the target type (`ArrayAccessExpr`,
`FieldAccessExpr`, `NameExpr`), and `HashTagExpr` wasn't in the list.
Same story in the interpreter's `handleAssignment`.

The fix mirrors the shadow read path. `tryShadowAccess` extracts receiver,
property, and tag from the `HashTagExpr`, resolves the schema, and
generates `shadow.get(dimIdx, propIdx)`. The write path does the same
extraction and generates `shadow.set(dimIdx, propIdx, value)`.

![Shadow write dispatch in processAssignExpr](images/shadow-write-dispatch.svg)

Compound assignment (`name#cf += x`) was more interesting. The
transpiler's `rewriteAssign` desugars compound operators by resolving
the target type from the setter's parameter. For `shadow.set(int, int,
Object)`, that parameter type is `Object` — and the convention resolver
excludes `java.lang.Object` from lookup. We had to build the compound
path explicitly: cast the shadow read to the actual dimension type, call
the overloader against that type, then wrap the result in `shadow.set()`.

Whether compound assignment works depends entirely on the imperfect type.
`CertaintyFactor` has no `add()` method, so `name#cf += x` fails at
transpile time. `MassFunction` has `add()` (which aliases Dempster
combination), so `massFn += other` works. The shadow layer is transparent
— it doesn't add or restrict operators.

## The Broader Fix

Here's the thing that wasn't obvious from the issue description: the
interpreter's compound assignment was broken for *everything* that
wasn't a bare variable.

`obj.prop += 1` — threw. `arr[0] += 1` — threw.
`handleCompoundAssignment` called `extractAssignmentTarget`, which only
recognized bare identifiers. Property access, indexed access, shadow
access — all rejected.

And it got worse. Even for bare variables, compound assignment went
straight to `ArithmeticOps` — numeric-only. `certaintyFactor += other`
threw an `ArithmeticException` even though `certaintyFactor + other`
worked fine in a binary expression, because `visitBinaryOperatorExpression`
uses convention resolution (`lookupBinaryConvention`) while compound
assignment bypassed it entirely.

![Interpreter compound assignment — before and after](images/compound-assignment-fix.svg)

Two orthogonal gaps, one fix. Target dispatch got an instanceof chain
matching `handleAssignment`. Operator dispatch got `applyCompoundOp` —
same two-tier resolution as binary expressions: convention first
(`add`/`shift` for `+=`, `subtract`/`unshift`/`distance` for `-=`,
`multiply`/`multiplyBy` for `*=`, `divideBy`/`divide` for `/=`), then
`ArithmeticOps` as fallback. `%=` goes straight to `ArithmeticOps` with
no convention attempt, matching the binary path.

## The Registry Problem

`ShadowRegistry` stored its POJO→Shadow mappings in an `IdentityHashMap`
— not thread-safe, not GC-safe. For Drools multi-threaded evaluation,
both matter.

The JDK doesn't have a concurrent identity map with weak references. No
Guava or Caffeine in the dependency tree, and adding one for a single
map felt wrong. The solution: `IdentityKey extends WeakReference<Object>`
with `System.identityHashCode()` cached at construction, backed by
`ConcurrentHashMap`. The `equals()` contract is subtle — two stale keys
(where `get()` returns null after GC) must NOT compare equal, otherwise
`ConcurrentHashMap` could return the wrong shadow for a hash collision.
The correct contract: `this == obj` first (identity shortcircuit), then
`a != null && a == other.get()` (live-key identity).

`java.lang.ref.Cleaner` handles stale entry removal automatically — no
manual `ReferenceQueue` polling needed on Java 17+.

The schemas map got a simpler treatment: `volatile` reference to an
immutable `Map` with copy-on-write on `register()`. Schema registration
is write-once at startup; schema lookup is read-many at evaluation time.
Lock-free reads, synchronized writes.

## The Accidental Discovery

While testing shadow writes in interpreted mode, `0.7#certainty` on the
RHS threw "Cannot apply '#' modifier with tag 'certainty' on Double."
The hashtag factory syntax — which the transpiler handles via static
imports — was silently broken in the interpreter. `MVELBuilder` was
passing `imports` but dropping `staticImports` when building the
`InterpretedEvaluator`. A one-line fix (merge both sets), but it means
every static import–dependent hashtag expression had been silently failing
in interpreted mode since the imperfect reasoning operators landed.

## What This Opens

Shadow write completes the read/write story for imperfect metadata in
MVEL expressions. The next natural step is `modify()` integration for
Drools — `modify($d) { name#cf = 0.7#certainty }` triggering agenda
re-evaluation. That needs Drools working memory awareness, which is out
of scope here, but the syntax and runtime are ready for it.

The `double[]` scalar optimization is designed but deferred. The analysis
showed the issue's "boxing avoidance" premise was misleading — no boxing
occurs in `Object[][]` with record types. The real win is memory footprint
and cache efficiency, which requires transpiler co-design to generate
`getScalar()` calls that bypass wrapper construction in comparison
contexts. That's a separate session's work.
