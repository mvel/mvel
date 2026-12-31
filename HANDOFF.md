# HANDOFF — mvel

## Last Session (2026-12-31 — Phase 2 Batches 7-8 implementation)

Implemented the kernel protocol server and VS Code extension scaffold,
then wrote system-level integration tests. 264 tests passing across
the runner module. All Phase 2 batches (1-8) are complete.

### What was built

**Batch 7: VS Code Foundation (Tasks 13-14)**
- `KernelProtocol` — JSON-RPC 2.0 error codes and constants
- `KernelServer` — newline-delimited JSON-RPC server over stdio; handles execute, variables, contextCreate, contextSwitch, contextList, loadFile, shutdown; pushes stateUpdate notifications after each execution
- Wired into `MvelRunner` via `--ui kernel` flag
- VS Code extension scaffold in `vscode-extension/` (co-located, not separate repo):
  - `MvelKernel` TypeScript client matching the KernelServer protocol
  - `MvelNotebookSerializer` for `.mvel-notebook` JSON cell format
  - `MvelNotebookController` using VS Code Notebook API
  - `extension.ts` entry point with activation on `mvel3-notebook` type
  - TypeScript compiles cleanly

**Batch 8: System Verification (Task 15)**
- `ShellIntegrationTest` — 14 end-to-end tests covering the full pipeline:
  - MvelShell + ShellPresenter (submit, filter, context accumulation)
  - Multi-context isolation with cross-context references (ctx::var)
  - Dependency graph population and presenter highlighting
  - Redefinition with invalidation propagation
  - Syntax highlighting token coverage and contiguous gap-free spans
  - Kernel protocol round-trips (execute, variables, contexts, file load)
  - Multi-request kernel session via BufferedReader with shutdown
  - Full pipeline: submit → evaluate → observe → reset
- Made KernelServer.handleRequest, run(BufferedReader), isRunning public (API surface)

### Design decision: extension co-location

VS Code extension lives in `vscode-extension/` within the mvel repo rather
than a separate `mvel/mvel-vscode` repo. The extension is tightly coupled
to the kernel protocol — protocol changes should land in one commit.

### Next steps

**#810** — splitStatements missing comment/text-block awareness (in queue)

**#804** — jbang-interactive-shell (next in queue after #500 completes)

**Phase 2 is complete.** #500 covers Phase 1 (minimal REPL) and Phase 2
(rich console UI). Phases 3-5 (LLM integration, agent mode, notebook
surface) are future work — file separate issues when ready.

### Queue state

Branch: `issue-500-mvel-repl`
Active: #500 — mvel-repl (Phase 2 Batches 1-8 complete, 264 tests passing)
