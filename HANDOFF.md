# HANDOFF — mvel

## Last Session

Branch: `issue-805-close-irbuilder-fallback-gaps`

Closed 5 more IrBuilder fallback gaps (10 → 5 errors). Three commits:
external field constants via ASM ConstantValue attribute, interface-aware
method handles and call dispatch, script-defined type resolution via
classNamedInMethod fallback in namedClass and fieldAccess.

The solver-mismatch discovery was non-obvious: the solver sometimes resolves
Greeter.END to a declaration with isStatic()=false, so the fix needed a
try-catch fallback, not just a d==null check.

## Immediate Next Step

Inner class qualified access — `Account.Card` as a type and `Account.this`
as a receiver. Needs `classNamedInMethod` wired into type resolution (not
just expression resolution). Most self-contained of the remaining 5 errors.

## References

- Work notes: `.notes/queue/issue-805-close-irbuilder-fallback-gaps/WORK-NOTES.md`
- Diary entry: `docs/blog/2026-12-31-mdp13-closing-the-fallback-gaps.md`
- Run tests: `mvn test -pl mvel3-core -Dtest="ScriptTypesTest,DeclaredTypeTest,ModeParityTest"`
