---
layout: post
title: "Three Modules and a Registry"
date: 2026-12-05
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, javaparser, maven, architecture, multi-module, code-generation]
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

The 33 extension node source files and 35 MetaModel classes are now in `mvel3-ast`. The five existing generators and their tests moved from `mvel3-core` to `mvel3-generators`. Both compile. All tests pass against the restructured build.

But the fork still has copies of the nodes and MetaModel classes. The fork's `DefaultPrettyPrinterVisitor` and `ConcreteSyntaxModel` reference extension node types directly. The printer needs its own decoupling before the fork copies can go. That's a follow-up issue (#533), not a blocker for the generator work.

The duplicate classes on the classpath are harmless. Maven resolves mvel3-ast before the fork JAR (dependency ordering in the POM), so the mvel3-ast versions win. They're byte-identical right now. When they diverge — when MVEL3's copies start evolving independently — the fork copies become dead code waiting to be removed.

## Porting the generators

The fork's `ExtensionVisitorClassGenerator` is the heavyweight — it produces ten visitor classes per layer: two interfaces (generic and void), plus eight implementations (clone, equals, hashcode, modifier, two adapters, two with-defaults). With two layers (MVEL and DRL), that's 20 visitor files. `ExtensionTypeCastingGenerator` adds two more utility classes with `is/as/to/if` methods for each concrete extension node.

Porting meant adapting both from the fork's `Generator` base to MVEL3's `ExtensionGenerator`. The main change: adding an `outputSourceRoot` to the base class so generators that create new files can write to a different location than the input source. A backward-compatible two-arg constructor keeps the existing five generators working without changes.

One gap the diff comparison caught: the generated visitors were missing `visitExtensionNode` dispatch methods. The concrete visitors — clone, equals, hashcode, modifier, the adapters — need a method that routes from the generic `visitExtensionNode(Node n, A arg)` callback to the type-specific `visit(BigDecimalLiteralExpr n, A arg)` calls. Without it, calling `accept()` on an extension node reaches `visitExtensionNode` but stops there. Added generation of these dispatch methods to all six concrete visitor types.

## Build-time generation

The `ExtensionGeneratorRunner` now has two modes. With one argument (output directory), it runs only the visitor and type-casting generators — the build-time path. With two arguments (output + node source root), it also runs the node-modifying generators for development-time regeneration.

`exec-maven-plugin` calls the runner during `generate-sources` with the output pointing at `target/generated-sources/extension-generators/`. `build-helper-maven-plugin` adds that directory to the compile source path. The generated files never enter version control.

![Build-time generation pipeline](images/build-time-generation.svg)

With the pipeline wired, I deleted all 22 hand-written visitor and type-casting files. That's 5,823 lines of boilerplate that was being maintained by hand. When a new extension node is added to the MetaModel, the visitors now regenerate automatically — no manual editing of 22 files.

## What the `provided` scope does

The journal from the previous session flagged a potential classpath issue: `mvel3-generators` is declared with `provided` scope in `mvel3-core`, meaning it won't be packaged in the final JAR. The `exec:java` goal defaults to runtime classpath, which excludes provided. Setting `classpathScope` to `compile` in the plugin configuration solved it — provided dependencies are on the compile classpath, they're just not on the runtime classpath.

## What's next

The fork's extension nodes and MetaModel classes are still duplicated — MVEL3 has the authoritative copies in `mvel3-ast`, and the fork has copies that the printer depends on. Issue #533 tracks decoupling the fork's `DefaultPrettyPrinterVisitor` and `ConcreteSyntaxModel` from extension node types. Once that lands, the fork copies can be deleted, and the fork diff shrinks substantially.
