# HANDOFF — mvel

## Last Session (2026-12-24 — Permuplate arity types implementation)

Implemented #717: replaced 7 hand-written Tuple records + sealed Tuple interface with Permuplate-generated inheritance-chained classes. Added Function1-8, Consumer1-8, Predicate1-8 from two additional templates. 3 templates → 32 generated types. Net -155 lines.

Also completed #718 (Permuplate groupId migration) in prior session — done on its branch, waiting to land.

### Key deviations from spec

- **Inner classes** — Permuplate's `generateTopLevel` doesn't support `@PermuteExtendsChain`. Tuple1-8 are inner classes of `BaseTuple`. Import path: `org.mvel3.units.BaseTuple.Tuple2`.
- **No `of()` factories** — `@PermuteDeclr` field propagation corrupts static method bodies. Construction uses `new Tuple2<>(a, b)` and `BaseTuple.withKey(tuple, sk)`.
- **Diamond operator** — JavaParser's `ObjectCreationExpr` requires explicit `setTypeArguments(empty)` to emit `<>`. Without it, `var` infers raw types.

### API migration summary

| Old | New |
|-----|-----|
| `component1()` | `getA()` |
| `arity()` | `size()` |
| `component(int)` | `get(int)` |
| `Tuple2.of(a, b, sk)` | `BaseTuple.withKey(new Tuple2<>(a, b), sk)` |
| `import org.mvel3.units.Tuple2` | `import org.mvel3.units.BaseTuple.Tuple2` |

### CI fix

Added GitHub Packages authentication for Permuplate dependency resolution in both `pr-mvel.yml` and `snapshot-deploy.yml`.

## Immediate Next Step

Queue has #716 (tuple-based MatchContext), #715 (multi-step negation sub-patterns), #720 (OOPath Permuplate PathBuilders) remaining. #716 is next — it depends directly on the Tuple hierarchy just built.

## References

- Spec: `docs/specs/issue-717-adopt-permuplate-arity-types/2026-12-23-permuplate-arity-types-design.md`
- Plan: `~/claude-workspace/writing-styles/plans/2026-12-24-adopt-permuplate-arity-types.md`
- Diary: `docs/blog/2026-12-24-mdp07-when-the-generator-pushes-back.md`
- Template: `mvel3-core/src/main/permuplate/org/mvel3/units/BaseTuple.java`
- Generated output: `mvel3-core/target/generated-sources/permuplate/org/mvel3/units/BaseTuple.java`
