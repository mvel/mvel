# HANDOFF — mvel

## Last Session (2026-12-30 — #772 design complete, #787 ready)

Designed the incremental compilation epic (#772) through collaborative brainstorm. Key decisions:

1. **Engine in `mvel3-compiler`**, not Maven plugin — LSP is primary consumer
2. **Compiler-owns-state, caller-provides-directory** (Kotlin model)
3. **Timestamp-first, hash-on-mismatch** change detection
4. **ABI = Pass 1 signatures** — if a file's registered types don't change, dependents stay clean
5. **Iterative fixpoint propagation** — recompile dirty files, diff ABI, propagate if changed
6. **File-level deps initially**, designed for name-level later

Created 7 sub-issues (#787–#793) plus #786 (APT support, after the epic).

### Queue state

Branch: `issue-787-file-level-dependency-graph` (stacked on `issue-772-incremental-compilation`)
Active: #787 — extract file-level dependency graph (S/Low)

Queue order:
1. #787 — extract file-level dependency graph ← **active, ready to implement**
2. #788 — ABI snapshot from Pass 1 signatures
3. #789 — incremental state model and persistence
4. #790 — dirty set computation and fixpoint
5. #791 — incremental TwoPassCompiler — partial recompilation
6. #792 — stale output cleanup
7. #793 — Maven plugin wire incremental
8. #786 — annotation processing support
9. #777 — member record declarations
10. #500 — mvel-repl

### What #787 needs

Extend `TwoPassCompiler` Pass 2 to track all MVEL-source type references (not just schema types). The `MvelSourceTypeSolver` already knows what types each file defines (Pass 1 registrations). During Pass 2, when the symbol solver resolves a type through `MvelSourceTypeSolver`, record the edge. Result: a `Map<Path, Set<String>>` of file → referenced FQNs.

Key files:
- `mvel3-compiler/src/main/java/org/mvel3/compiler/TwoPassCompiler.java` — the two-pass pipeline
- `mvel3-compiler/src/main/java/org/mvel3/compiler/MvelCompilationUnit.java` — compilation unit record (has `referencedSchemaTypes`, needs broadening)
- `mvel3-compiler/src/main/java/org/mvel3/compiler/typesolver/MvelSourceTypeSolver.java` — type solver with FQN→TypeDeclaration registry

### Done items waiting to land

3 done items on branches: #775 (multi-file-error-recovery), #771 (fallback-report-file), #772 (incremental-compilation design)
Plus 8 from prior sessions: #730, #733, #734, #735, #736, #731, #767, #769

## Design artifacts

- Decisions: `.notes/specs/issue-772-incremental-compilation/decisions.md`
- Epic issue: https://github.com/mvel/mvel/issues/772

## References

- #786 — APT support (filed during design, comes after epic)
- Kotlin IC research informed decisions D3 (state ownership), D5 (fixpoint propagation), D6 (granularity)
