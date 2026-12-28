# HANDOFF — mvel

## Last Session (2026-12-28 — #731 complete, all 4 batches done)

Completed the file-mode bytecode backend: `BytecodeBackend` with three-phase compilation (register → build IR → emit), cross-file resolution via upgraded `MvelSourceTypeSolver` (now uses `JavaParserClassDeclaration`/`JavaParserEnumDeclaration` instead of lightweight `MvelSourceTypeDeclaration`), Maven plugin `<backend>` parameter (javac/prefer/require), enum registration in `TwoPassCompiler.pass1()`, and DrlNameExpr normalization. Full integration pass: 15 backend tests + 15 Maven ITs all green, parity verified between javac and bytecode backends for mixed-construct projects.

Queue discussion: #500 (mvel-repl) and #737 (mvel-lsp) are unrelated to the bytecode backend — they predate this branch. Next work is reorganizing the MVEL org: flat repo layout under `~/claude/mvel/`, then VS Code + IntelliJ IDE plugins with comprehensive E2E test suite.

## Immediate Next Step

1. **Local mvel org** — set up `~/claude/mvel/` with `mvel`, `javaparser-mvel`, `mvel-lsp` as flat sibling checkouts, `mvel-all` as aggregator POM
2. **IDE plugins** — VS Code client (exists in `mvel-lsp/client/`), IntelliJ hybrid (LSP4IJ + native run configs/project wizard/build integration)
3. **E2E IDE test suite** — diagnostics latency, completion, cross-file nav, error recovery, scale (50+ files)

## References

- Plan: `.notes/plans/2026-12-28-file-mode-bytecode-backend.md`
- Spec: `docs/specs/issue-731-direct-bytecode-backend/2026-12-28-file-mode-bytecode-backend-design.md`
- Filed: #767 (static nested class support — deferred from Task 4)
- Filed: #768 (negative IT for require mode failure — from code review)
- 6 done items (#730, #733, #734, #735, #736, #731) waiting to land via `work end`
- LSP repo: `~/claude/mvel/mvel-all/mvel-lsp/` (has server + VS Code client)
- IntelliJ approach: LSP4IJ (Red Hat) for language intelligence + native plugin for run configs
