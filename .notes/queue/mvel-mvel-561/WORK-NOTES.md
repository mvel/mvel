# Work Notes — mvel/mvel#561 misc-compiled-gaps

## Session 2026-12-07

**Status:** Complete — all 10 tests enabled, all passing.

### What was done

Six independent fixes across MVELToJavaRewriter, CoerceRewriter, and MVELCompiler:

1. **String indexing** — `s[0]` → `s.charAt(0)` in `rewriteArrayAccessExpr()`
2. **instanceof widening** — variables in `instanceof` declared as `Object` in Map `evalPre`
3. **CastExpr coercion** — new `processCastExpr()` + `boxedNumberToNarrowerPrimitiveCoercion()` in CoerceRewriter
4. **Variable creation** — undeclared `x = 10` → `Object x = 10; map.put("x", x)` in `processAssignExpr()`
5. **Error messages** — javac "does not exist" prefixed with "Cannot resolve type"
6. **Compact-with** — ReturnStmt handling; modify suppresses `update()` via `generatedSuperName()` gate

### Review notes (not filed as issues)

- instanceof widening only covers Map context — List/POJO are pre-existing gaps
- CHAR target omitted from boxed-to-narrower coercions — no test exercises it
- Variable creation has code duplication between ReturnStmt and ExpressionStmt branches

### Next in queue

- mvel/mvel#563 — void forEach return (~4 tests)
- mvel/mvel#564 — overloaded method reference resolution (~3 tests)
- mvel/mvel#565 — lambda body type resolution NPE (~3 tests)
- mvel/mvel#566 — implicit variable creation in lambda body (~3 tests)
