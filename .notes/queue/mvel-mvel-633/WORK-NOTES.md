# mvel/mvel#633 — JavaParser-printer-ConditionalExpr-precedence

## Status
Not started. Active in queue.

## Session 2026-12-13

This session completed five issues from epic #625 (public API cleanup):
- #653 fuzzy value serialization (branch: issue-653-fuzzy-value-serial)
- #634 move runtime helpers (branch: issue-634-move-runtime-helpers)
- #635 builder convenience (branch: issue-635-builder-convenience)
- #637 hide internals/error messages (branch: issue-637-hide-internals-error-msgs)
- #638 comprehensive API test (branch: issue-638-comprehensive-apitest)

Also filed #660 (imperfect reasoning algebra types) from CaseHub integration analysis.

All five branches are stacked and waiting for work end to land them.

## Session 2026-12-13 (2)

Housekeeping session. Branch `issue-633-condexpr-parens-printer` created but no code changes.
Labeled all 10 open queue issues on GitHub with scale and complexity.

No brainstorm needed — the fix is well-scoped: javaparser-mvel's `DefaultPrettyPrinterVisitor`
must parenthesize `ConditionalExpr` when it appears as a child of `BinaryExpr`.

## What's next
Implement the fix in javaparser-mvel. The MVEL3 workaround (`EnclosedExpr` wrapping in elvis
lowering) can be removed once the printer handles it correctly.
