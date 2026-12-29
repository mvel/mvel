# Multi-File Error Recovery

**Issue:** mvel/mvel#775
**Status:** Design
**Refs:** #731, #734, #736

## Problem

When one `.mvel` file has a parse or type error, the compiler produces misleading
secondary errors or fails to compile unrelated files. The three failure modes:

1. **Discovery errors halt everything.** `MvelProjectCompiler.compile()` returns
   immediately with zero compilation units if any discovery diagnostic is ERROR.
   Files that parsed fine are discarded.

2. **Missing type registrations cause confusing errors.** When a file fails pass1
   in `TwoPassCompiler`, its types are never registered in `MvelSourceTypeSolver`.
   Files that reference those types get `UnsolvedSymbolException` in pass2 — a
   confusing secondary error that doesn't point to the root cause.

3. **All-or-nothing javac.** `TranspileBackend` sends all units to
   `KieMemoryCompiler.compileNoLoad()` as a single batch. One type error fails the
   entire batch — zero bytecode for any file.

4. **Lost diagnostics.** `TwoPassCompiler.compile()` collects diagnostics in a local
   list but never returns them. Parse errors and semantic analysis errors are silently
   dropped.

## Design

### Fix 1: TwoPassCompiler returns diagnostics

Introduce `TwoPassCompiler.Result`:

```java
record Result(List<MvelCompilationUnit> units, List<MvelDiagnostic> diagnostics) {}
```

Change `compile()` to return `Result` instead of `List<MvelCompilationUnit>`.
`MvelProjectCompiler` merges these diagnostics into `ProjectCompilationResult`.

### Fix 2: MvelProjectCompiler filters instead of stopping

Remove the early return at line 49. Instead:

1. Collect the set of files that had discovery errors (by path).
2. Filter those files out of the list passed to `TwoPassCompiler`.
3. Merge discovery diagnostics + TwoPassCompiler diagnostics into the result.

Files unrelated to the discovery error compile normally. Files that depend on
errored types get clear diagnostics via Fix 3.

### Fix 3: Dependency-aware diagnostics in TwoPassCompiler

Track a `Set<String>` of FQNs from files that failed pass1. In pass2, when
symbol resolution throws for an unresolved type:

1. Check if the unresolved type name is in the failed FQN set.
2. If yes: emit a `DEPENDS_ON_ERRORED_FILE` diagnostic with the failed file name.
3. If no: emit the existing `ANALYSIS_ERROR` diagnostic.

The diagnostic message: `"Type 'com.example.Patient' is unavailable — Patient.mvel
has errors"`. This tells the developer exactly where to look.

Pass1 also needs to track which FQNs were *supposed* to be registered from each
file. When a file fails to parse, any types it declares are unknown. We track the
mapping from file path to the FQNs it would have registered (extractable from the
file name and package, or from partial parse results when available).

For simplicity in the initial implementation: when pass1 fails for a file, record
the file path in a failed set. In pass2, when `UnsolvedSymbolException` or similar
is caught, wrap it with a message mentioning that some files had parse errors. The
exact FQN-to-file mapping is a refinement for later.

### Fix 4: TranspileBackend per-file retry

When the batch `KieMemoryCompiler.compileNoLoad()` throws:

1. Identify which files caused errors from the `KieMemoryCompilerException` diagnostics.
2. Retry compilation for each non-errored unit individually.
3. Units that compile independently succeed and produce bytecode.
4. Units that fail individually get their diagnostics mapped via `SourcePositionMap`.

The same approach applies to `BytecodeBackend`'s fallback path, which delegates to
`TranspileBackend` for units that fail IR building.

### Discovery error classification

Not all discovery errors should be treated equally for filtering:

- **SCHEMA_PARSE_ERROR**: Per-file — filter the errored schema file, continue.
- **TYPE_COLLISION**: Two files claim the same FQN — both are problematic, filter both.
- **SCHEMA_COLLISION**: Two schemas claim the same FQN — filter both.
- **SCHEMA_CYCLE**: Circular dependency — filter all files in the cycle.

The key: `MvelSourceDiscovery` already records which file each error pertains to
(the `file` field of `MvelDiagnostic`). Use this to build the exclusion set.

## Test Plan

### New test resources

- `projects/error-type/` — Type error (not parse error) in one file, independent
  file compiles. Verifies Fix 4.
- `projects/error-dependency/` — File B depends on errored file A. Verifies Fix 3:
  B gets `DEPENDS_ON_ERRORED_FILE`, not `UnsolvedSymbolException`.

### Test cases

1. **Parse error isolation** (existing `compileMultipleFilesFromErrorProject` +
   enhanced assertions): verify diagnostics are present for Bad.mvel, verify
   Good.mvel compiles and executes.

2. **Diagnostic propagation**: verify that `ProjectCompilationResult.diagnostics()`
   contains parse errors from TwoPassCompiler (Fix 1).

3. **Type error isolation**: project with a type error in one file. The other file
   (no dependency) compiles and loads.

4. **Dependency-aware diagnostic**: file B references a type from file A. File A
   has a parse error. B's diagnostic says "depends on file with errors", not
   `UnsolvedSymbolException`.

5. **Discovery error filtering**: schema parse error in one file. Unrelated .mvel
   files compile normally.

6. **BytecodeBackend error isolation**: same scenarios through the bytecode path.

## References

- `TwoPassCompiler.java` — two-pass compilation, pass1 registration, pass2 resolution
- `MvelProjectCompiler.java:49-53` — early return on discovery errors
- `TranspileBackend.java:49-68` — batch javac compilation
- `BytecodeBackend.java:68-88` — IR build with fallback
- `MvelDiagnostic.java` — diagnostic record and phases
- `ProjectCompilationResult.java` — front-end result type
- mvel/mvel#734 — javac diagnostic mapping (landed)
- mvel/mvel#731 — direct-to-bytecode backend (landed)
