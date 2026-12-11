# Work Notes — mvel/mvel#620: Switch null-safe from !. to ?. and add ?: elvis

## Session 2026-12-11

### What was done

Complete implementation of #620:

1. **Grammar**: Renamed `EXCL_DOT` → `QUESTION_DOT` (`?.`), added `ELVIS` (`?:`) token. Elvis rule sits between logical OR and ternary, right-associative. No lexer conflict — ANTLR maximal munch picks `?:` (2 chars) over `?` (1 char).

2. **Interpreter**: `visitElvisExpression` — null-coalescing with short-circuit (right side not evaluated when left is non-null).

3. **Transpiler**: `visitElvisExpression` — lowers `a ?: b` to `a != null ? a : b`. Wraps left in `EnclosedExpr` when it's a `NullSafeFieldAccessExpr`/`NullSafeMethodCallExpr` to preserve correct precedence after the rewriter expands to `ConditionalExpr`.

4. **Migration**: All `!.` references in test strings, comments, and MVELPrintVisitor updated to `?.`.

5. **Tests**: 4 TCK tests (compiled + interpreted) for elvis, 2 transpiler lowering tests including combined `?.` + `?:`. All 3143 tests pass.

### Follow-up filed

- mvel/mvel#633 — JavaParser printer doesn't parenthesize `ConditionalExpr` inside `BinaryExpr`. Current workaround via `EnclosedExpr` is correct.

### Status

Complete. Branch `issue-620-null-safe-elvis-operators`. Review clean.
