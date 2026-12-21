---
layout: post
title: "Fingerprints, Not Faith"
date: 2026-12-21
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [shadow-companion, schema-validation, transpiler, safety]
series: issue-669-runtime-schema-validation
---

# Fingerprints, Not Faith

The shadow companion architecture bakes integer indices into generated Java code. When the transpiler sees `diagnosis.name#cf`, it resolves the dimension index for `cf` and the property index for `name` at compile time — say `0` and `2` — and emits `shadow.get(0, 2)` as a literal in the evaluator class. Fast, direct, no runtime lookup.

The problem is what happens when the POJO changes after compilation. Add a property to `Diagnosis`, and suddenly index `2` points at a different slot. No exception. No diagnostic. Just silently wrong certainty factors flowing through your inference chain.

The spec for #658 acknowledged this as a deployment constraint: "treat compiled MVEL expressions as build artifacts that are invalidated whenever the POJO class changes." That's correct advice, but advice isn't enforcement. Someone will forget to recompile, and the failure mode — silent data corruption — is the worst kind.

## The design conversation

The first instinct was per-access validation: check every `shadow.get()` against the expected dimension tag. One string comparison per access in the hot path. But that's paying for insurance on every evaluation when the compilation pipeline already handles POJO changes. If the class changes, you recompile. The indices update. The only failure is deploying a stale compiled expression against a new POJO — a startup problem, not a hot-path problem.

A one-time check at evaluator instantiation catches that failure at zero hot-path cost.

The next question was what to check. A content hash — SHA of the property names and dimension tags — would be compact. But a hash collision would produce the exact failure mode we're trying to prevent: validation passes, indices are wrong, data is silently corrupt. The collision probability is astronomically low for a handful of short strings, but "astronomically low" is what people say before it happens to them.

The answer is a canonical string fingerprint: `"name,severity|cf"`. Properties sorted, then dimensions sorted, joined by commas, separated by a pipe. Compared once with `String.equals()` when the evaluator constructor runs. No collision. No hash. And when it fails, the error message shows you both fingerprints — what was compiled and what the live schema looks like now.

![Schema fingerprint validation flow](images/schema-fingerprint-flow.svg)

## Where the fingerprint lives

`ShadowSchema` gained two methods: `fingerprint()` to produce the canonical string, and `validateFingerprints(Map<String, String>, ShadowRegistry)` to compare baked fingerprints against live schemas. The map key is the POJO class name; the value is the fingerprint baked at compile time.

The transpiler collects fingerprints during rewriting. Each time `tryShadowAccess` or `processShadowAssign` resolves a schema, it records the class name and fingerprint on the `TranspilerContext`. After the rewrite completes, `MVELTranspiler` emits the fingerprint map as a `static final` field and a `validateFingerprints()` call in the evaluator's constructor.

For POJOs that implement `Shadowed` directly — no registry — the generated evaluator previously had no constructor at all. Now it gets one, with the validation call passing `null` for the registry argument. The validation method tries the registry first (if non-null), then falls back to `ShadowSchema.fromClass()`.

One thing we caught during testing: `Class.forName()` needs the binary name (`Outer$Inner`) but `getCanonicalName()` returns the source name (`Outer.Inner`). The fix was using `getName()` instead — a silent failure that would have surfaced only with inner-class POJOs in production.

## What it costs

One `String.equals()` per POJO class per evaluator instantiation. The string is typically under 50 characters. The check runs once — when the evaluator is created — and never again during evaluation. The hot path is completely untouched. The interpreter doesn't need this at all, since it resolves schemas live on every access.

The `SchemaVersionMismatchException` is unchecked. A stale compiled expression against a changed POJO is a deployment error — there's nothing to recover from except recompiling the expression.

This is the kind of safety net that should be invisible: cheap enough to always run, loud enough that you can't miss it when it fires, and specific enough that the fix is obvious from the error message.
