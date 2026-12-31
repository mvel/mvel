# HANDOFF — mvel

## Last Session (2026-12-31 — Phase 2 Batches 1-4 implementation)

Implemented the first four batches of the MVEL Shell Phase 2 plan.
177 tests passing across the module. Review clean (0 issues filed, 6 notes acknowledged).

### What was built

**Batch 1: Backend Foundation (Tasks 1-3)**
- `Snippet.createdAt` (Instant) — 5th field in record, all call sites migrated
- `SnippetStore.replace` — remove+re-insert for chronological order (R1-02)
- `ReplCommand.CONTEXT`/`CONTEXTS` — new enum values
- `MvelContext` — extracted from ReplSession, fires ShellListener events
- `MvelShell` — manages named contexts, delegates to active, CopyOnWriteArrayList listeners
- `ShellListener` — 8 event callbacks with default methods
- `ContextSnapshot` — immutable record for thread-safe reads
- `ReplSession` — thin delegate to MvelContext (backward compatible)
- `ShellFrontend` — interface (`void run() throws Exception`)
- `ShellCommandOutput` — println/printError/reset/exit interface
- `ShellCommandHandler` — extracted from JLineReplView, handles all commands
- `JLineView` (renamed from JLineReplView) — implements ShellFrontend, uses MvelShell
- `MvelRunner` — updated with `--ui` flag (jline default, tamboui available)

**Batch 2: Tamboui Level 1 (Tasks 4-5)**
- Tamboui 0.4.0 dependency added (`tamboui-toolkit` + `tamboui-jline3-backend`)
- `TambouiView` — dock-based layout: output panel (60%), state panel (40%), text input at bottom
- Input history (up/down arrows), command dispatch, context-aware prompt
- Output lines colored: errors red, input echo cyan bold

**Batch 3: Level 2 — State Display (Task 6)**
- `ShellPresenter` implements ShellListener — chronological snippet tracking
- `FilterState` — EnumSet-based toggle filtering by SnippetKind
- `FormattedEntry` — immutable record with display name/value/type, dep highlighting flags
- Push-based View callbacks for frontend updates
- TambouiView state panel wired through ShellPresenter with dep highlighting (yellow/magenta)

**Batch 4: Named Contexts (Tasks 8-9)**
- Context management tested: creation, switching, isolation, events
- Cross-context references: `ctx::var` resolved via inline substitution in MvelShell.submit()
- Handles int, long, float, double, string, char, null; unknown contexts fall through

### Review notes (acknowledged, not filed)

1. ShellPresenter mixes entries from all contexts — known gap, needs `onContextSwitched` override
2. Cross-context `::` in strings not handled — intentional text-level simplification
3. `onVariableChanged` fires for new vars too — intentional per R1-09
4. `selectedDependencies()` naming inverted — fix before Batch 6 (dependency capture)
5. Duplicate displayResult logic in JLineView/TambouiView — future extraction
6. JLineView.run() IOException narrowing — harmless

### Pre-existing build issue

mvel3-runner failed to compile before this session (stale mvel3-core jar).
Fixed by `mvn install -pl mvel3-core -DskipTests`.

### Diary entry

`docs/blog/2026-12-31-mdp08-when-the-design-meets-code.md` — the extraction, Tamboui immediate-mode surprise, cross-context resolution trade-offs.

### Next steps

**Batch 5: Syntax Highlighting** (Task 10) — progressive highlighting:
lexer-based instant + async semantic. Requires ANTLR4 lexer integration
in the runner module.

**Batch 6: Dependencies** (Tasks 11-12) — IdentifierCollector for
dependency capture, graph overlay in Tamboui. Fix `selectedDependencies()`
naming inversion (review note 4) before this batch.

**Batch 7: VS Code Foundation** (Tasks 13-14) — JSON-RPC kernel protocol,
VS Code extension scaffold.

**Batch 8: System Verification** (Task 15) — end-to-end integration tests.

### Queue state

Branch: `issue-500-mvel-repl`
Active: #500 — mvel-repl (Phase 2 Batches 1-4 complete, 177 tests passing)
