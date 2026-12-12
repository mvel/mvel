# Work Notes — #611 imperfect reasoning operators

## Session 2026-12-12

### Completed before #611

Three items landed in this session before #611 was activated:

- **#654** (qualified/parameterized # modifier) — Grammar, interpreter, transpiler, AST all updated. `qualifiedHashTag` rule supports `provider.setName(args)`. Branch: `issue-654-qualified-param-hash-mod`.
- **#639** (compile mode unification) — `Mode` enum added, `compile(Mode)` on builder, all callers migrated, old API deprecated. Branch: `issue-639-compile-mode-unification`.
- **#636** (raw type cleanup) — `Declaration.of()`, `Type`, `MVEL.pojo()`, `MVELBuilder` generics parameterized. Branch: `issue-636-fix-raw-types`.

All three are done on their branches, waiting for `work end` to land.

### #611 status

Not started. Activated in queue but no branch created, no work done.

### Next session

- #611 is a large design issue (four formalisms: fuzzy, Bayesian, certainty factors, Dempster-Shafer). Depends on #577, #602, #610.
- The qualified hash tag infrastructure from #654 is the foundation — #611 operators will use `#` modifier with qualified providers.
- Consider brainstorming before implementation — this is a design issue, not a mechanical one.
