---
layout: post
title: "Six Layers of Incremental"
date: 2026-12-30
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [compiler, incremental-compilation, mvel3-compiler, architecture]
---

# Six Layers of Incremental

The MVEL3 compiler recompiles everything from scratch on every invocation. For a project with twenty files, that's fine. For a project with two hundred, it's a wall. I'd been putting off incremental compilation because the prerequisites didn't exist — the compiler had no concept of which file depends on which, no way to tell whether a file's public API had changed, and nowhere to store that information between runs.

This session built all six layers, bottom-up.

## The Dependency Graph

The first problem: when file A changes, which other files might be affected? The answer lives in the type resolver. During Pass 1, `MvelSourceTypeSolver` registers every type that each `.mvel` file defines. During Pass 2, when the solver resolves a type reference, we now record the edge — this file depends on that FQN.

The tricky part was name resolution. Types in the same package are referenced by simple name (`StockReport`), not FQN (`com.example.StockReport`). The solver stores FQNs. I had to resolve simple names through three paths: the name itself (for FQN references), package-qualified (`packageName + "." + name`), and import-resolved (both explicit imports and wildcard imports). The initial implementation using `type.resolve()` through JavaParser's symbol solver failed silently — the exceptions were caught and swallowed, producing empty dependency sets. The manual resolution approach is less elegant but reliable.

The result is a `Map<Path, Set<Path>>` on `ProjectCompilationResult` — file to files it depends on. Combined with the FQN-to-file mapping from Pass 1, the full graph is queryable.

## The ABI Snapshot

Knowing dependencies isn't enough. If file A changes but its public API stays the same, files that depend on A don't need recompilation. The ABI snapshot captures the public surface of each file: type kind, modifiers, supertypes, implemented interfaces, public and protected fields (name + type), public and protected methods (signature), constructors, enum constants, record components, and sealed permitted types.

![ABI surface — what gets hashed vs excluded](images/2026-12-30-mdp01-abi-surface.svg)

Private members are excluded — they can't affect dependents. Everything is sorted alphabetically before hashing, so reordering methods in the source doesn't change the hash. The output is a 64-character SHA-256 hex string, computed after Pass 1 from the parsed `TypeDeclaration<?>` nodes.

## The State Model

The compiler needs to remember what it knew last time. `IncrementalState` is a versioned JSON file containing per-file records: source path, last-modified timestamp, content hash, ABI hash, output class names, and dependency FQNs. `IncrementalStateStore` handles read/write with atomic saves (write to temp, rename) and graceful fallback — missing, corrupted, or version-incompatible state triggers a full rebuild instead of a crash.

I promoted Jackson from test to compile scope in `mvel3-compiler` for this. The state model is simple enough to serialise manually, but writing a correct JSON parser by hand is exactly the kind of shortcut that breaks at 2am.

## The Dirty Set Algorithm

The core logic: given previous state and current files, compute the minimal recompilation set. Change detection uses timestamp-first, hash-on-mismatch — check the timestamp (free), and only compute the content hash (cheap but not free) when timestamps differ. Files with changed content, new files, and dependents of deleted files enter the initial dirty set.

Then the fixpoint loop. For each dirty file, compare its new ABI hash against the cached one. If the ABI changed, every file that depends on it becomes dirty. Repeat until no new files are added.

![Fixpoint propagation — chain example](images/2026-12-30-mdp01-fixpoint.svg)

A safety threshold catches pathological cases: if the dirty set exceeds 50% of total files, fall back to a full rebuild. The quadratic worst case of iterative propagation isn't worth it when you're recompiling most files anyway.

## Partial Recompilation

The final layer wires it together. `TwoPassCompiler.compileIncremental()` runs Pass 1 on all files but Pass 2 on dirty files only. This is the key insight: Pass 1 (parsing and signature registration) is cheap. Pass 2 (semantic analysis with full type resolution) is expensive. The type solver needs all signatures populated for cross-file resolution, so Pass 1 must run on everything. But we only pay the Pass 2 cost for files that actually changed or were affected by a change.

![Incremental compilation pipeline](images/2026-12-30-mdp01-ic-pipeline.svg)

`MvelProjectCompiler` gains `.incrementalCacheDir(Path)` on the builder. When set, it loads previous state, runs the dirty set algorithm, compiles incrementally, and persists the updated state. When unset or when state is missing, it falls back to a full build.

## What the Review Caught

A fresh review of the whole pipeline found a nasty bug: `saveIncrementalState` was only saving dirty file entries, discarding clean file state. The next build would see every clean file as "added" and do a full rebuild — incremental compilation that works exactly once. The fix merges previous state with dirty file updates, preserving clean file entries. The same review caught that the dependency graph for ABI propagation was built from dirty-only units, missing clean→clean and clean→dirty edges. Both are the kind of bug you don't catch in unit tests because each test starts from scratch.

## Stale Output Cleanup

Incremental compilation that only recompiles dirty files has a silent failure mode: when a source file is deleted or a type is renamed, the old `.class` files stay behind. The output directory no longer matches what a clean build would produce. The build appears to work — until something classpath-scans the output directory and picks up a class that no longer has a source.

The fix uses the data the state model already tracks. `FileState.outputClassNames()` records which FQNs each source file produced. When `DirtySetComputer.detectChanges()` reports a deleted file, every class name in its output set is stale. When a recompiled file produces different type names than it did last time (a rename inside the file), the old-minus-new set is also stale.

![Stale output detection — deleted and renamed sources](images/2026-12-30-mdp01-stale-cleanup.svg)

`KieMemoryCompiler.deleteStaleClasses()` is the inverse of `persist()` — it maps class names to file paths and removes them. The Maven mojo calls it before writing new bytecode, so stale classes are gone before new ones land.

A subtle correctness issue: when a deleted file has no dependents, the dirty set is empty and the early return skipped saving state. The deleted file's entries persisted, causing every subsequent build to re-detect the same deletion and re-attempt the same cleanup. The fix saves state on the delete-only path, pruning the entries once.

The incremental pipeline is infrastructure. It doesn't change what the compiler can do — it changes how fast it does it. One gap remains: the Maven plugin doesn't set `incrementalCacheDir` yet, so the pipeline runs only when invoked programmatically. Wiring it into the mojo is next.
