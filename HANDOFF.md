# HANDOFF — mvel

## Last Session (2026-12-25 — PathBuilder API parity + type algebra)

Completed #726 (XS bug fix: ReflectiveDataAccessor exception propagation) and #725 (M: PathBuilder API parity). Filed and tracked two permuplate issues (#148, #149) — both resolved same day — then landed the deferred items (combinators, bridge methods, inline=false migration).

Started #724 (pathN type-safe entry). Design is settled from the #725 brainstorm: countdown builder with `pathN()` factory entry, same method surface as PathBuilder, typed tuple at the terminal. No spec or plan written yet.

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

## Immediate Next Step

#724: write spec and plan for `pathN()` countdown builders. Design settled — implement the Permuplate countdown template.

## References

- Spec: `~/claude-workspace/writing-styles/specs/issue-725-pathbuilder-api-parity/2026-12-25-pathbuilder-api-parity-design.md`
- Plan: `~/claude-workspace/writing-styles/plans/2026-12-25-pathbuilder-api-parity.md`
- Diary: `docs/blog/2026-12-25-mdp09-when-the-types-compose.md`
- Template: `mvel3-core/src/main/permuplate/org/mvel3/oopath/PathBuilder.java`
- Drools reference: `~/dev/permuplate/permuplate-mvn-examples/.../drools/RuleOOPathBuilder.java`
