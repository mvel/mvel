---
layout: post
title: "Three Modules and a Registry"
date: 2026-12-05
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, javaparser, maven, architecture, multi-module]
series: issue-532-move-extension-generators
---

# Three Modules and a Registry

The [previous entry](2026-12-05-mdp05-extension-generator-pipeline.md) landed the extension generator pipeline — generators as tools that run against the fork's source tree, modify files, commit the results. That worked for the five generators that modify node classes in place. But the two remaining generators in the fork — `ExtensionVisitorClassGenerator` and `ExtensionTypeCastingGenerator` — create entirely new files. They don't modify existing source; they generate visitor classes and type-casting utilities from scratch. That difference changes where they can run.

I wanted these generators to run at Maven build time, outputting to `target/generated-sources/` so the generated visitors never land in version control. The hand-written visitors in MVEL3 would be deleted, replaced by generated output that stays in sync with node definitions automatically.

One problem: the generators are in `src/main/java`. The generated visitors are needed at compile time. `generate-sources` runs before `compile`. The generators haven't been compiled yet when they need to run.

## The chicken and the egg

This is the standard reason multi-module Maven projects exist. The javaparser fork itself uses it — `javaparser-core` and `javaparser-core-generators` are separate modules. The generators compile first, then run against the core source.

MVEL3 was a single-module project. I restructured it into three:

- **mvel3-ast** — extension node classes and their MetaModel descriptions. Compiles first. This is the foundation everything else builds on.
- **mvel3-generators** — code generators that produce boilerplate from MetaModel metadata. Depends on mvel3-ast.
- **mvel3-core** — the compiler, transpiler, and parser. Depends on both. Gets generated visitors at build time from the generators module.

![Multi-module structure](images/multi-module-structure.svg)

The parent POM at the root holds shared properties, dependency management, and plugin versions. Each module POM is minimal — it declares only its own dependencies and build plugins.

## MetaModelRegistry — decoupling the fork

The fork's node classes hardcode references to `MvelMetaModel` and `DrlMetaModel`. That's MVEL-specific knowledge baked into the fork's base infrastructure. For the MetaModel classes to move out of the fork, the fork needs a generic discovery mechanism.

I added `MetaModelRegistry` — a concurrent registry where extension metamodels register themselves at class-load time. `MvelMetaModel` and `DrlMetaModel` now register in their static initialiser blocks. The fork's node infrastructure can eventually dispatch through the registry instead of referencing MVEL classes directly.

The registry itself is small — a `ConcurrentHashMap<String, List<BaseNodeMetaModel>>` with register/unregister/query methods. Thread-safe, idempotent, no magic. The interesting part isn't the implementation; it's what it enables: the fork can become genuinely generic, with MVEL-specific metamodels living entirely in MVEL3's source tree.

## What moved, what didn't

The 33 extension node source files and 35 MetaModel classes are now in `mvel3-ast`. Both compile. All 2308 MVEL3 tests pass against the restructured build.

But the fork still has copies of everything. I tried deleting them — the fork's `DefaultPrettyPrinterVisitor` and `ConcreteSyntaxModel` reference extension node types directly. The printer needs its own decoupling before the fork copies can go. That's a follow-up issue, not a blocker for the generator work.

The duplicate classes on the classpath are harmless. Maven resolves mvel3-ast before the fork JAR (dependency ordering in the POM), so the mvel3-ast versions win. They're byte-identical right now. When they diverge — when MVEL3's copies start evolving independently — the fork copies become dead code waiting to be removed.

## What's next

Batch 3: move the five existing generators from mvel3-core to mvel3-generators, port the two new generators from the fork, wire `exec-maven-plugin` to run them during `generate-sources`, and delete the hand-written visitor files. The incremental generation check — timestamp comparison of generator classes and input files — prevents unnecessary regeneration on clean builds.

One thing the review flagged worth watching: `mvel3-generators` is declared with `provided` scope in mvel3-core. The `exec:java` goal uses compile+runtime classpath by default and excludes provided dependencies. The exec plugin configuration may need explicit classpath management when the generators actually run.
