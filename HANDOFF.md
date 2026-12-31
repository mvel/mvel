# HANDOFF — mvel

## Last Session (2026-12-31 — Phase 3: Shell Extension SPI)

Designed and implemented the Shell Extension SPI for MVEL REPL (#500).
307 tests passing (36 new). Review clean (2 fixes applied, 2 issues
filed, 3 notes acknowledged).

### What was built

**Phase 3: Shell Extension SPI (D27-D34)**
- `ShellExtension` SPI — 8 types in `org.mvel3.shell.spi`:
  `ShellExtension`, `ShellExtensionHost`, `ShellEvent` (sealed, 8 variants),
  `ShellEventType`, `ExtensionEvent` (sealed, 4 variants),
  `ExtensionListener`, `ExtensionManager`, `SessionSnapshot`
- `ExtensionManager` — ServiceLoader discovery, lifecycle, event routing,
  command registration. Implements `ShellListener`, translates to `ShellEvent`.
  Thread-safe `publish()` via `CopyOnWriteArrayList`.
- Error callback on `MvelShell` — `setErrorCallback()` fires `ErrorOccurred`
  before re-throwing `ReplException`, enabling reactive error advisors
- `MvelShell.snapshot()` — builds immutable `SessionSnapshot` from active
  context (variables with values, recent history from SnippetStore, imports,
  method/type names, last error)
- `ShellCommandHandler` refactored — new `handle(String, String, ShellCommandOutput)`
  accepts raw command names, falls through to `ExtensionManager` for
  extension commands before reporting unknown
- All frontends updated: `JLineView` (inline suggestions), `ShellPresenter`
  (stream buffering, advisory events), `KernelServer` (JSON-RPC
  `extensionEvent` notifications + `extensionCommand` requests)
- `MvelRunner` wires `ExtensionManager` → `ShellPresenter` → frontends
- Built-in `StaticAnalysisAdvisor` — Levenshtein did-you-mean for variables,
  common JDK import suggestions. ServiceLoader registered.

### Review fixes applied

1. TambouiView double listener registration — removed duplicate `addListener`
   from 3-arg constructor
2. StaticAnalysisAdvisor `extractIdentifiers` — filter tokens shorter than
   2 chars to prevent empty-string false positives

### Issues filed

- #814 — CaseHub LLM advisor (ShellExtension implementation with Langchain4j)
- #815 — Import suggestion substring matching (HashMap matches LinkedHashMap)
- #816 — ExtensionManager.stopAll() missing onExtensionDetached notifications
- #817 — PF4J plugin architecture + JSON-RPC remoting bridge

### Design decisions

- D27: Single `ShellExtension` SPI with bidirectional `ShellExtensionHost`
  (not method-per-capability, not multiple SPIs)
- D28: Sealed `ExtensionEvent` with streaming support via `streamId`
- D29: Advisory panel via `PanelManager.addPanel()` when extensions attach
- D30: Custom commands via `host.registerCommand()`
- D31: `SessionSnapshot` for advisory context (richer than `ContextSnapshot`)
- D32: Built-in `StaticAnalysisAdvisor` as SPI proof-of-concept
- D33: Horizontal delivery across all three frontends
- D34: SPI in `mvel3-runner`, not a separate API module

### Plugin architecture vision (#817)

PF4J for in-process plugins with classloader isolation. The remoting
bridge is itself a PF4J plugin — the shell only ever sees plugins.
Remote extensions (Python, TypeScript, remote CaseHub) connect to the
bridge over JSON-RPC. One plugin system, no special cases.

### Diary entry

`docs/blog/2026-12-31-mdp11-the-socket-in-the-shell.md` — SPI design
rationale, extension model, plugin vision. 3 SVG diagrams.

### Next steps

- #815 + #816 — XS fixes from review (queued)
- #804 — JBang interactive shell (queued)
- #814 — CaseHub LLM advisor (when queue clears)
- #817 — PF4J plugin architecture (L/High, future)
- Phase 4 — LLM agent mode (extensions calling `shell.submit()`)

### Queue state

Branch: `issue-500-mvel-repl`
Active: #500 — mvel-repl (Phase 3 complete, 307 tests, Phase 4+ next)
