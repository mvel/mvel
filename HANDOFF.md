# HANDOFF — mvel

## Last Session (2026-12-25 — PathBuilder API parity + type algebra)

Completed #726 (XS bug fix: ReflectiveDataAccessor exception propagation) and #725 (M: PathBuilder API parity). Filed and tracked two permuplate issues (#148, #149) — both resolved same day — then landed the deferred items (combinators, bridge methods, inline=false migration).

Started #724 (pathN type-safe entry). No spec or plan written yet.

### Key decisions

- **BaseTuple directly as context type** — no PathContext wrapper (D1 from #725 spec)
- **Platform type algebra** — FunctionN/PredicateN/ConsumerN with combinators + TupleN bridge methods (map/test/apply). 3 Permuplate templates → 48 generated types
- **`@PermuteOmit`** replaces runtime UnsupportedOperationException for PathBuilder8 method suppression
- **PathBuilder now `inline=false`** — top-level classes, `PathBuilders` container deleted
- **Filter composition** uses AND semantics (not overwrite)

### What didn't work

- `@PermuteFilter` on methods: didn't suppress methods as expected (used `@PermuteOmit` instead)
- `@PermuteReturn`/`@PermuteBody` on interface `default` methods and with `inline=false`: both required permuplate fixes (#148, #149)

### Cross-module state

- permuplate `1.0.0-alpha1` locally rebuilt with #148/#149 fixes — not yet released to GitHub Packages

## Orientation for Next Session

**Read issue #725 first** — it was revised with an "API Design Decisions" section capturing decisions from the #720 session. These decisions are binding for #724:

1. **Both entry patterns coexist** — `query().path().path()` (step-by-step, no arity needed) AND `pathN()` (upfront types, compile-time tuple safety). Not one replaces the other.
2. **`pathN()` is a countdown builder** — `.<Department, Team, Doctor>path3()` returns a countdown builder. Each `.path()` call validates against declared types and counts down. Same method names as PathBuilder (`path`, `pathArray`, `pathSingle`, `filter`, `fn`).
3. **Terminal knows full tuple type** — at the bottom of the countdown, `fn()` receives a typed `TupleN` instead of untyped `BaseTuple`.
4. **MVEL transpiler generates `pathN()` automatically** — users write `hospital./departments/teams/members`, the compiler resolves types and arity, generates `.<Department, Team, Doctor>path3()`. Same mechanism as CoerceRewriter/OverloadRewriter.
5. **`path()` not `step()`** — already renamed and landed.
6. **Varargs type witnessing everywhere** — `query(T... v)`, `select(T... v)`, `as(T... v)` — not `Class<T>`.

**Permuplate state:** `1.0.0-alpha1` locally rebuilt with #148/#149 fixes (default method annotations, inline=false). Not released to GitHub Packages yet. The countdown template will need these features.

**Drools reference:** `~/dev/permuplate/permuplate-mvn-examples/.../drools/RuleOOPathBuilder.java` — the `Path1` through `Path6` countdown pattern is the target. MVEL3 extends to arity 8.

**Task:** Write spec and plan for the countdown Permuplate template, then implement.

## References

- Spec: `~/claude-workspace/writing-styles/specs/issue-725-pathbuilder-api-parity/2026-12-25-pathbuilder-api-parity-design.md`
- Plan: `~/claude-workspace/writing-styles/plans/2026-12-25-pathbuilder-api-parity.md`
- Diary: `docs/blog/2026-12-25-mdp09-when-the-types-compose.md`
- Template: `mvel3-core/src/main/permuplate/org/mvel3/oopath/PathBuilder.java`
- Drools reference: `~/dev/permuplate/permuplate-mvn-examples/.../drools/RuleOOPathBuilder.java`
