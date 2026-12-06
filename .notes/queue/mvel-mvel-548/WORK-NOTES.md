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

### Session 2 — completed

All 49 INTERPRETED mode gaps closed. Zero `assumeTrue(mode != ExecutionMode.INTERPRETED)` skips remain.

**What was done:**
- #550 (6 tests): array indexed assignment, multi-dim array creation
- #551 (16 tests): property assignment via setters, block scope isolation, nested type dispatch, Map fallback, ClassRef wrapper, InfixOperatorExpression grammar misparse handling
- #549 (27 tests): inner class $-separator fallback, generics stripping in resolveClass
- #546 (2 tests): resolved as part of #551 (mapAccessProperty, nestedNumInMapKey)
- Review finding: for-each and catch variables changed to declareVariable

**Key implementation decisions:**
- `ClassRef` wrapper distinguishes class references from `Class<?>` instances — prevents static dispatch on method return values
- `InfixOperatorExpression` visitor detects cast+indexed-access grammar misparse (mirrors `InfixOperatorExpressionConverter` in compiled path)
- `EvalContext.setVariable` walks parent scope chain; `declareVariable` always writes current scope
- `resolveClass` strips generics at entry; `loadClassWithInnerFallback` handles all forName paths

**Filed:**
- #552 — epic: close COMPILED mode gaps (153 tests)
- #553 — ClassRef wrapper leak in method arguments (low priority)

### What's next

#552 is queued. Focus shifts to transpiler/compiler pipeline — completely different codebase area (MVELTranspiler, Mvel3ToJavaParserVisitor, KieMemoryCompiler). Fresh session recommended.
