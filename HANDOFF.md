# HANDOFF — mvel

## Last Session (2026-12-31 — Phase 2 design and planning)

Brainstormed and designed the MVEL Shell Phase 2 architecture, evolving
the Phase 1 REPL into a multi-viewed notebook architecture. Produced a
comprehensive spec (26 decisions) and implementation plan (15 tasks,
8 batches).

### What was designed

- **Unified backend:** ReplSession → MvelShell with ContextManager
  supporting 1..n named MvelContexts. Qualified cross-context
  references via `ctx::var` syntax.
- **Four-layer reuse:** MvelShell (eval) → ShellPresenter (presentation
  logic) → Page model (CaseHub Pages rendering spec) → Frontend renderer
- **Three frontends in parallel:** JLine (retrofit), Tamboui (new),
  VS Code notebook (new). Developed in horizontal increments — each
  feature level across all three before going deeper.
- **Tamboui UI:** PanelManager with dynamic add/remove, shell panel
  (output + TextInput), state panel (toggle pills + chronological
  snippet list), dependency graph overlay (Ctrl+G), progressive syntax
  highlighting (lexer instant → parser async).
- **VS Code extension:** Notebook API with MvelShell as kernel process
  (JSON-RPC over stdio), variable inspector sidebar, dependency webview.
- **CaseHub Pages rendering:** Declarative component tree as universal
  output format, capability profiles per renderer, three-tier rendering
  (native / preview+link / link only).

### Future directions captured (not Phase 2 scope)

- Interactive tutorials: MVEL scripts driving the shell with narration
  panel, chapters/sections/steps from CaseHub playbook prior art
- CaseHub LLM integration: NLP for voice/text, connectors for TTS/STT,
  peered Tambouis for multi-surface coordination
- MVEL as playbook source for CaseHub NLP catalogs
- Live dashboards as catalog entries
- Ad-hoc LLM agent management via the shell

### Design review findings

17 findings from light review (R1-01 to R1-17), incorporated into the
implementation plan's global constraints. Key items:
- R1-01: `::` grammar resolved at semantic level, not grammar change
- R1-02: SnippetStore.replace must remove+re-insert for chronological order
- R1-03: Clear dependency graph edges before re-add on redefinition
- R1-04: Add :context/:contexts to ShellCommandHandler
- R1-09: Fire onVariableChanged for STATEMENT reassignments (diff before/after)

### Artifacts produced

- **Spec:** `.notes/specs/issue-500-mvel-repl/2026-12-31-phase2-tamboui-console-design.md`
- **Decisions:** `.notes/specs/issue-500-mvel-repl/decisions.md` (D1-D26)
- **Plan:** `.notes/plans/2026-12-31-mvel-shell-phase2.md` (15 tasks, 8 batches)
- **Diary:** `docs/blog/2026-12-31-mdp07-the-notebook-that-isnt.md`
- **Memory:** `project_mvel_shell_vision.md` — vision captured for future sessions

### Next steps

**Execute the implementation plan.** Start with Batch 1 (Backend
Foundation): data model updates, MvelContext + MvelShell + ShellListener,
ShellFrontend + ShellCommandHandler + JLineView retrofit. The plan is
self-contained at `.notes/plans/2026-12-31-mvel-shell-phase2.md`.

### Queue state

Branch: `issue-500-mvel-repl`
Active: #500 — mvel-repl (Phase 2 designed and planned, implementation pending)
