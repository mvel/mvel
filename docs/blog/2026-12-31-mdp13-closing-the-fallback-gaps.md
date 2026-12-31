---
layout: post
title: "Closing the Fallback Gaps"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [bytecode, irbuilder, enum, switch, tri-mode]
series: issue-805-close-irbuilder-fallback-gaps
---

# Closing the Fallback Gaps

The tri-mode TCK surfaced 15 constructs that IrBuilder can't compile — where the bytecode backend catches `UnsupportedConstructException` and falls back to javac. This session started closing them. Five down, ten to go.

The first thing I had to do was land 119 commits from `issue-500-mvel-repl` onto main. That branch had accumulated the REPL, the tri-mode TCK, bytecode record support, sealed types, and a CVE fix across months of work. Without it on main, the new branch couldn't even see the errors it was meant to fix. Squash-merged, resolved five conflicts, stamped the branch.

## The Enum Surprise

Four of the fifteen failures were enum declarations in methods. IrBuilder had `localEnumImpl()` fully written — the scaffolding, the constant fields, the synthetic constructor, the `Enums.addSynthetics` call — but the method above it, `localEnum()`, threw before reaching any of that code.

The comment said: *"ClassManager cannot load a local enum class by the name the evaluator references it (the evaluator uses `$EnumName` but javac/nameClasses uses `$1EnumName`)."*

That was no longer true. `nameClasses` already assigns the `$1EnumName` pattern for local enums, and `declareClass` reads it back via `getData(NAME_OF_CLASS)`. The naming mismatch had been fixed in a later commit, but nobody re-enabled the method.

The dead code wasn't quite right either. It rejected enums with constructor arguments, enums with constant-specific bodies, and enums that captured local variables — none of which the top-level `buildEnum` restricts. And it called `Enums.addSynthetics` instead of `buildEnumClinit`, which meant it couldn't generate the `<clinit>` for enums with arguments or class bodies.

![Local enum compilation pipeline](images/irbuilder-enum-pipeline.svg)

The rewrite follows `buildEnum`'s pattern: `declareClass` for naming, manual context management so `buildEnumClinit` runs while `cls` points at the enum class, `ACC_ABSTRACT` when constants have bodies. One thing that caught me: `build()` saves and restores the class context in a try/finally. If you call `buildEnumClinit` after `build()` returns, `cls` has already been restored to the outer evaluator class, and the clinit ends up on the wrong class. The `<clinit>` has to be built inside the enum's context window.

Three smaller fixes fell out of the enum work. `getEnumConstants()` returns null for script-defined enum types that haven't been loaded yet — the switch statement builder was calling `Arrays.stream()` on that null. Interface fields need `public static final` even when the source omits the keywords — `ClassRules.modifiers()` was returning 0x0 for implicit modifiers. And `default` as a method modifier needs to be skipped like `sealed` and `non-sealed` — it has no JVM access flag.

## Switch Expression Widening

The last fix was switch expressions with mixed types. `var grade = switch (onHand) { case 5 -> 'm'; default -> 0; }` — char and int in the same switch. The common type calculator only knew about int, long, float, and double. Adding char was straightforward, but the semantics are subtle: when an int constant fits in a char, the common type stays char. When it doesn't, it widens to int. And for `var stock = switch (x) { case 5 -> 1; default -> "none"; }` — int and String — the common type is Object with boxing.

## What Remains

![IrBuilder gap progress](images/irbuilder-gap-progress.svg)

Ten errors remain. The deepest problem is symbol resolution for script-defined types. When MVEL compiles `interface I { int X = 98; } Object o = I.X;`, the bytecode builder tries to resolve `I` through JavaParser's symbol solver — which knows nothing about types defined within the same script. The same issue blocks `Greeter.of("Ann")`, `Account.this`, and any static access on a local type.

The constant narrowing gaps are self-contained — ternary expressions where one branch is a narrowing constant and the other is a char. Pattern matching in switch (`case A a -> a.v`) and generic type parameter resolution (`new T<X>()`) are each individual features that need their own implementations. They're real gaps, but they're bounded.

The symbol resolution issue isn't bounded. It's a design question about how much of JavaParser's type system the bytecode backend should replicate versus intercept.
