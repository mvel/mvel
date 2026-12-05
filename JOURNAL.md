# Design Journal — issue-532-move-extension-generators

## 2026-12-05 — Session 1: Registry + Multi-module + Node/MetaModel move

**Completed:** Batches 1-2 of 3.

**Batch 1 (fork):** Added `MetaModelRegistry` to javaparser-mvel fork. MvelMetaModel
and DrlMetaModel self-register at class-load time. 4 tests, all passing.

**Batch 2 (MVEL3):** Restructured as three-module Maven project:
- `mvel3-ast` — 33 extension node classes + 35 MetaModel classes (copied from fork)
- `mvel3-generators` — empty skeleton, ready for Batch 3
- `mvel3-core` — all existing source moved from root `src/`

**Discovery:** Fork's `DefaultPrettyPrinterVisitor` and `ConcreteSyntaxModel` directly
reference extension node types. Can't delete nodes from fork until printer is decoupled.
Filed as mvel/mvel#533. Extension files remain duplicated (fork JAR + mvel3-ast) for now.

**Remaining (Batch 3):**
- Move 5 existing generators + tests from mvel3-core to mvel3-generators
- Port `ExtensionVisitorClassGenerator` (~470 lines) and `ExtensionTypeCastingGenerator` from fork
- Add `outputSourceRoot` to `ExtensionGenerator` base class
- Wire `exec-maven-plugin` for build-time generation
- Implement timestamp-based incremental generation (.generator-state)
- Delete 20 hand-written visitor files from mvel3-core

**Watch:** `mvel3-generators` declared with `provided` scope in mvel3-core.
`exec:java` excludes provided from classpath by default — may need explicit
classpath config when generators actually run.
