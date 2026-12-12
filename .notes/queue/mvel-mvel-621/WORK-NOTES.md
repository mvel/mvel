# Work Notes — mvel/mvel#621: Non-null assertion operator (!.)

## Session 2026-12-11/12

### What was done

Rescoped #621 from "compile-time null safety with String? nullable types" to just `!.` non-null assertion. Full nullable types don't work for a transpiler that delegates to Java's type system — most MVEL expressions call Java methods whose return types carry no nullability information.

Implementation: re-added `EXCL_DOT` token (freed by #620's switch to `?.`) with assertion semantics. `foo!.name` asserts foo is non-null — throws NPE with a clear message if null, proceeds with regular member access if not. Transpiler lowers to `Objects.requireNonNull(scope, "scope").member()`.

Tests: non-null/null x field/method, chained `!.`, combined with `?.` and `?:`. All 3153 tests pass.

### Status

Complete. Branch `issue-621-non-null-assertion`. Review clean.
