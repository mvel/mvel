# Design: Close INTERPRETED Mode Gaps (Epic #535)

## Summary

The TCK reorganization (#534) identified 357 tests that skip INTERPRETED mode via `assumeTrue`. This design covers closing all 9 child issues systematically.

## Architecture Context

The interpreter (`Mvel3InterpreterVisitor`, ~1083 lines) walks the ANTLR4 parse tree directly, evaluating expressions by visiting AST nodes. The compiled path transpiles MVEL → Java source → javac bytecode. Both paths share the same ANTLR4 grammar (`Mvel3Parser.g4`, `Mvel3Lexer.g4`).

The 357 test skips fall into two categories:

1. **Parse-level gap** (#544): bare block statements fail to parse because `mvelStart` doesn't accept `blockStatement+` without braces. The visitor code for blocks, control flow, var declarations, and return is already complete — it's never reached because parsing fails first.

2. **Visitor-level gaps** (#536-543): missing operator cases, missing visitor methods, incomplete resolution logic. All are surgical fixes to existing code.

## Implementation Order (D1)

```
#544 (block routing) → #543 (imports) → #536 → #537 → #538 → #539 → #540 → #541 → #542
```

#544 first because it's the linchpin — a grammar fix that unblocks ~125 tests and reveals the true scope of #543 (many of its 26 tests fail on blocks, not imports). Easy issues (#536-539) follow because they're independent and quick. Medium issues (#540-542) last because some may partially depend on earlier fixes.

## Per-Issue Design

### #544 — Block statements (~125 tests)

**Root cause:** `mvelStart` has two alternatives — `mvelExpression SEMI? EOF` and `block EOF`. The `block` rule requires braces: `'{' blockStatement* '}'`. MVEL block expressions like `var a = "foo"; return a;` have no braces, so ANTLR4 tries the expression alternative and fails on `var ... =`.

**Fix (D2):** Extend `mvelStart` grammar rule with a third alternative:

```antlr
mvelStart
    : mvelExpression SEMI? EOF
    | block EOF
    | blockStatement+ EOF
    ;
```

- Update `Mvel3InterpreterVisitor.visitMvelStart()` to handle the new alternative — visit each `blockStatement`, return the last value
- Verify no regression in COMPILED path (grammar change affects both paths)
- Risk: visitor methods are complete but untested — latent bugs may surface. TDD each control flow construct.

### #543 — Import/type resolution (~26 tests, overlap with #544)

**Root cause:** `EvalContext.resolveClass()` only does exact import matching (`imp.endsWith("." + simpleName)`). Wildcard imports like `java.util.*` are never expanded.

**Fix:** Extend `resolveClass()` to try `Class.forName(packagePrefix + simpleName)` for wildcard `.*` entries. After #544 is solved, re-count which tests actually fail on imports vs blocks — the effective import-only count is lower.

**Relationship to #493:** Complementary, not overlapping. #493 is about threading `Declaration` type info into the interpreter for pre-resolved execution. #543 is about runtime import resolution.

### #536 — Shift operators (6 tests)

**Root cause:** Missing cases in `visitBinaryOperatorExpression` switch. The switch handles `+`, `-`, `*`, `/`, `%`, comparisons, `&`, `|`, `^` but not `<<`, `>>`, `>>>`.

**Fix:** Add 3 switch cases to the visitor. Add `shiftLeft`, `shiftRight`, `unsignedShiftRight` methods to `ArithmeticOps`. Note: shift ops are parsed as separate tokens (`'<' '<'` / `'>' '>' '>'`), not single tokens.

### #537 — Power operator (8 tests)

**Root cause:** `**` is parsed as a separate `PowerExpression` grammar rule (not a `BinaryOperatorExpression`), so it needs its own visitor method. No `visitPowerExpression` exists — falls through to base visitor default (returns null).

**Fix:** Add `visitPowerExpression` method. Add `pow` method to `ArithmeticOps` using `Math.pow()` with appropriate type coercion.

### #538 — Escape sequences (4 tests)

**Root cause:** `unescapeJavaString` handles `\n`, `\t`, `\r`, `\b`, `\f`, `\\`, `\'`, `\"` but the default branch emits `\` + next char literally. Does not handle octal digit sequences (`\0`-`\377`) or `\uXXXX` unicode escapes.

**Fix:** Extend the default case in `unescapeJavaString` to detect octal digits (`0-7`) and `u` prefix. ~20 lines of additional logic.

### #539 — Array `.length` + 2D arrays (5 tests)

**Root cause (`.length`):** `ReflectivePropertyResolver.buildAccessor` tries `getLength()`, `isLength()`, `length()` methods, then `clazz.getField("length")`. Java arrays don't expose `.length` through reflection — it's a JVM intrinsic.

**Fix (`.length`):** Add `target.getClass().isArray()` check returning `java.lang.reflect.Array.getLength(target)`.

**Root cause (2D arrays):** `visitObjectCreationExpression` iterates `arrayInitializer.variableInitializer()` and calls `vi.expression()`, but for 2D arrays each sub-element is a nested `arrayInitializer`, not an expression.

**Fix (2D arrays):** Handle `vi.arrayInitializer()` recursively for multi-dimensional arrays.

### #540 — Cast annotation `#type#` (5 tests)

**Root cause:** Zero handling in the interpreter. The `#type#` syntax is MVEL-specific, already parsed by the grammar as `InlineCastExpression` (line 84 of `Mvel3Parser.g4`), but no `visitInlineCastExpression` exists in the visitor.

**Fix:** Add `visitInlineCastExpression` — resolve the type from the `typeType` node, cast the evaluated expression value. Can reuse existing cast logic.

### #541 — Static method resolution (5 tests)

**Root cause:** `visitMemberAccessExpression` doesn't detect when the target evaluates to a `Class<?>` object. For `Math.sin(1)`, `Math` resolves as a class, then `.sin(1)` needs static dispatch — but the member access path assumes instance dispatch.

**Fix:** In `visitMemberAccessExpression`, check if the target is an instance of `Class<?>` and route to `MethodInvoker.dispatchStatic()`.

### #542 — Cast/null arg/nested method (7 tests)

Three independent sub-gaps:

1. **Cast+access chaining** (3 tests): `((Foo) funMap["foo"]).happy()` — after a cast expression, the result doesn't chain into subsequent member access. Fix: ensure cast result flows into the access chain.

2. **Null argument resolution** (2 tests): `base.readBack(null)` — `null` literal needs resolution before `MethodInvoker.findMethod`. Fix: handle null args in visitor before dispatch.

3. **Nested method in map index** (2 tests): `base.map[base.aMethod(1)]` — the index expression isn't evaluated. Fix: evaluate inner expression before using as map index.

## Testing Strategy

Each issue follows the same pattern:
1. Remove the `assumeTrue` skip for the category's tests
2. Run failing tests to confirm the gap
3. Implement the fix (TDD — write/enable test first, then implement)
4. Run `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.**"` to confirm 0 failures with fewer skips

## Verification

Epic is complete when all `assumeTrue` skips for INTERPRETED mode are removed and all TCK tests pass in both COMPILED and INTERPRETED modes.

## References

- `Mvel3Parser.g4:13-16` — `mvelStart` rule (parse routing)
- `Mvel3Parser.g4:84` — `InlineCastExpression` grammar rule
- `Mvel3Parser.g4:119` — `PowerExpression` grammar rule
- `Mvel3Parser.g4:125` — shift operator grammar rule
- `Mvel3Parser.g4:209` — `block` rule (requires braces)
- `Mvel3InterpreterVisitor.java` — interpreter visitor (~1083 lines)
- `InterpretedEvaluator.java` — interpreter entry point, parse routing
- `ArithmeticOps.java` — arithmetic operator dispatch
- `EvalContext.java` — variable/import resolution
- `MethodInvoker.java` — reflective method dispatch
- `ReflectivePropertyResolver.java` — property access resolution
- `MVEL.java:189` — COMPILED vs INTERPRETED routing
- GitHub #534 — TCK reorganization that surfaced these gaps
- GitHub #493 — declaration-aware type resolution (complementary to #543)
