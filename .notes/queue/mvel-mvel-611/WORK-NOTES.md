# Work Notes — #611 imperfect reasoning operators

## Session 2026-12-12

### Completed before #611

Three items landed in this session before #611 was activated:

- **#654** (qualified/parameterized # modifier) — Grammar, interpreter, transpiler, AST all updated. `qualifiedHashTag` rule supports `provider.setName(args)`. Branch: `issue-654-qualified-param-hash-mod`.
- **#639** (compile mode unification) — `Mode` enum added, `compile(Mode)` on builder, all callers migrated, old API deprecated. Branch: `issue-639-compile-mode-unification`.
- **#636** (raw type cleanup) — `Declaration.of()`, `Type`, `MVEL.pojo()`, `MVELBuilder` generics parameterized. Branch: `issue-636-fix-raw-types`.

All three are done on their branches, waiting for `work end` to land.

### #611 status

**Design complete.** Branch `issue-611-imperfect-reasoning` created. Spec written and reviewed at `docs/specs/issue-611-imperfect-reasoning/2026-12-13-imperfect-reasoning-operators-design.md`. 13 decisions captured in workspace `specs/issue-611-imperfect-reasoning/decisions.md`. Diary entry committed.

**Key design outcomes:**

1. **General operator overloading** (D1) — the OverloadRewriter becomes convention-based. If a type has `add()` then `+` works, `and()` then `&&` works. Not imperfect-reasoning-specific — applies to all types.

2. **Java-style naming** (D2) — `add`/`subtract`/`multiply`/`and`/`or`/`not`. Matches existing types. No Kotlin-style `times`/`plus` bridging.

3. **`&&`/`||` dispatched by type** (D3) — no prefix. FuzzyValue operands → eager `and()`. Boolean operands → short-circuit. `±` prefix is needed for comparison operators only (D13, layer 2).

4. **Shadow companion architecture** (D11) — POJOs hold crisp values. Generated shadow holds imperfect degrees per property. `@Imperfect(certainty=true)` on domain class. Each property mapped to junction tree marginals. Layer 2.

5. **MVEL owns imperfect reasoning, Drools is formalism-agnostic** (D8) — engine evaluates expressions, doesn't understand the formalism. Decision points (join, fire) are MVEL expression slots.

6. **Ship Probability and CertaintyFactor** (D7) — two single-scalar types that exercise the full operator pipeline.

7. **Marginalization contract** (D12) — every imperfect type defines `toCrisp()`. Shadow syncs POJO to MAP when distribution changes.

### Next session

- **Run `work continue`** — pipeline state is POST_SPEC_REVIEW, next step is `writing-plans` to create the implementation plan from the spec.
- The spec covers: convention-based OverloadRewriter refactoring (~240 lines removed, ~80 added), Probability and CertaintyFactor records, `#` factory syntax, FuzzyValue migration, interpreted mode MethodHandle caching.
- BigDecimal retains its own handler (MathContext injection).
- Existing handlers (Quantity, Point, UncertainQuantity, FuzzyValue) migrate to convention — they already conform.
