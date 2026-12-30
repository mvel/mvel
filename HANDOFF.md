# HANDOFF — mvel

## Last Session (2026-12-30 — incremental compilation pipeline complete)

Built the full incremental compilation pipeline across 5 issues (#787–#791):

1. **#787 — File-level dependency graph**: `MvelSourceTypeSolver` tracks FQN→Path, `referencedMvelSourceTypes` on `MvelCompilationUnit`, `buildFileDependencyGraph` produces `Map<Path, Set<Path>>`. Resolves simple names via same-package, explicit imports, and wildcard imports.

2. **#788 — ABI snapshot**: `AbiSnapshot` class computes deterministic SHA-256 of public API surface (type kind, modifiers, supertypes, fields, methods, constructors, enum constants, record components). Private members excluded. Sorted for determinism. Stored as `abiHash` on `MvelCompilationUnit`.

3. **#789 — Incremental state model**: `FileState` and `IncrementalState` records, `IncrementalStateStore` with Jackson JSON persistence, atomic writes, graceful fallback. Promoted Jackson from test to compile scope.

4. **#790 — Dirty set computation**: `DirtySetComputer` with timestamp-then-hash change detection, deletion/addition handling, ABI-aware fixpoint propagation via reverse dependency graph, 50% safety threshold.

5. **#791 — Incremental TwoPassCompiler**: `compileIncremental(allFiles, dirtyFiles)` runs Pass 1 on all files, Pass 2 on dirty only. `MvelProjectCompiler.incrementalCacheDir(Path)` wires the full flow. Review caught and fixed state-merge bug (clean files were being overwritten).

### Review and fixes

- **State-merge bug fixed**: `saveIncrementalState` now merges previous state with dirty updates instead of overwriting
- **Multi-type support**: output class names capture all types per file, not just the first
- **Merged dep graph**: ABI propagation uses edges from both previous state and dirty files
- **Filed #794**: TwoPassCompiler diagnostics discarded (pre-existing, not from this session)

### Rebase resolved

`issue-775-multi-file-error-recovery` rebased onto main with this session's changes. `TwoPassCompiler.compile()` now returns `Result` record (from #775) containing both units and diagnostics. `compileIncremental` updated to match.

### Landing blocked

Work-end's landing step failed: done items span branches from multiple sessions. 8 items waiting to land. Need a fresh session to land them in order.

### Queue state

Branch: `issue-791-incremental-twopass`
Active: #792 — stale output cleanup (not started)

Queue order:
1. #792 — stale output cleanup ← **next**
2. #793 — Maven plugin wire incremental
3. #786 — annotation processing support
4. #777 — member record declarations
5. #500 — mvel-repl

Done items waiting to land (8): #787, #788, #789, #790, #791, #775, #771, #772

### Key files modified

- `mvel3-compiler/src/main/java/org/mvel3/compiler/TwoPassCompiler.java`
- `mvel3-compiler/src/main/java/org/mvel3/compiler/MvelProjectCompiler.java`
- `mvel3-compiler/src/main/java/org/mvel3/compiler/AbiSnapshot.java` (new)
- `mvel3-compiler/src/main/java/org/mvel3/compiler/DirtySetComputer.java` (new)
- `mvel3-compiler/src/main/java/org/mvel3/compiler/FileState.java` (new)
- `mvel3-compiler/src/main/java/org/mvel3/compiler/IncrementalState.java` (new)
- `mvel3-compiler/src/main/java/org/mvel3/compiler/IncrementalStateStore.java` (new)
- `mvel3-compiler/src/main/java/org/mvel3/compiler/MvelCompilationUnit.java`
- `mvel3-compiler/src/main/java/org/mvel3/compiler/ProjectCompilationResult.java`
- `mvel3-compiler/src/main/java/org/mvel3/compiler/typesolver/MvelSourceTypeSolver.java`
