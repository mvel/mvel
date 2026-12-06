# Work Notes — mvel/mvel#548

## Pre-session context

This epic picks up where #535 left off. 49 genuine interpreter gaps remain (118 were closed in session 1).

### Child issues (in order)

1. **#549** — Generics stripping + inner class resolution (29 tests) — biggest bang for effort
2. **#550** — Array indexed assignment (5 tests)
3. **#551** — Misc interpreter gaps (13 tests)
4. **#546** — Trait-based Map proxy (2 tests) — may defer if traits need broader design

### Key context from session 1

- Interpreter architecture: `Mvel3InterpreterVisitor` walks ANTLR4 parse tree
- `EvalContext.resolveClass` is the entry point for type resolution — #549 fixes go here
- `handleAssignment` + `extractAssignmentTarget` are the entry points for assignment — #550 fixes go here
- Grammar was extended with `blockStatement+ EOF` — all block tests now parse
- `MethodInvoker` has two-pass resolution (exact match, then numeric widening)
- `Mvel2UnportedTest` holds .class literals and def tests — don't port those

### Design decisions not yet made

- OOPath (#545) grammar placement: new expression alternative vs separate grammar
- Traits (#546) scope: interpreter-only or dual-mode from the start
- Whether MVEL2 projection syntax `(x in list)` should exist alongside OOPath (decided: no)
