# HANDOFF — mvel

## Last Session (2026-12-31 — Cleanup + Backend Queue)

Closed three review items from Shell Extension SPI work, then pivoted
to compiler/bytecode backend queue.

### Completed

- **#815** (XS/Low) — Fixed `StaticAnalysisAdvisor.suggestImport()`.
  Was using `msg.contains(key)` which matched "Path" inside "Paths".
  Added `isWholeWord()` using `Character.isJavaIdentifierPart()` boundaries.
  Test: `importSuggestionPrefersExactClassName`.
- **#816** (XS/Low) — Fixed `ExtensionManager.stopAll()` to fire
  `onExtensionDetached()` on each listener before clearing state.
  Test: `stopAllFiresDetachNotifications`.
- **#810** — Already implemented. `MvelContext.splitStatements()` already
  handles line comments, block comments, and text blocks. 7 tests in
  `SplitStatementsTest` pass. Closed as resolved.
- **#500** — MVEL REPL marked done (Phase 3 complete, 309 tests).

### Deferred

- **#804** — JBang interactive shell. Blocked on creating a JBang fork
  in the MVEL org (#806).

### Queue state

Branch: `issue-500-mvel-repl`
Active: #805 — close IrBuilder fallback gaps (L/High)
Queued: #794 — TwoPassCompiler discards diagnostics (S/Low)
Queued: #760 — wire file-level imports + ClassFilter (S/Low)

### Context for next session

- 309 tests passing in mvel3-runner (307 + 2 new for #815/#816)
- #805 is about eliminating the ~33 `UnsupportedConstructException`
  throw sites in `IrBuilder.java` that force fallback to javac.
  Start by running the fallback report to identify which constructs
  actually fire in practice, then close gaps by frequency.
- #794 is a small fix: `TwoPassCompiler` collects diagnostics into
  a local list but never returns them. Needs a result record.
- #760 is S/Low: `MvelFileInterpreter` collects imports but never
  wires them into `EvalContext`. Pass imports through and enforce
  ClassFilter at import resolution time.
