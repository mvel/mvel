# HANDOFF — mvel

## Last Session (2026-12-23 — Permuplate migration + arity type design)

Completed #718: migrated Permuplate from `io.quarkiverse.permuplate` to `org.mvel.permuplate` in the `mvel/permuplate` repo. CI green, `1.0.0-alpha1` published to GitHub Packages.

Designed #717: spec for adopting Permuplate to generate Tuple (replacing hand-written records with inheritance-chained classes), Function, Predicate, and Consumer type families. Key decision: classes with `@PermuteExtendsChain` instead of records — Tuple3 IS-A Tuple1, enabling OOPath progressive binding with same instance.

Filed #719 (MVEL3 `org.mvel3` → `org.mvel` package rename), #720 (OOPath PathBuilder generation), permuplate#143 (cross-type generation), permuplate#144 (portable test paths).

## Immediate Next Step

Invoke `writing-plans` on the #717 spec at `docs/specs/issue-717-adopt-permuplate-arity-types/2026-12-23-permuplate-arity-types-design.md`, then execute the plan.

## References

- Spec: `docs/specs/issue-717-adopt-permuplate-arity-types/2026-12-23-permuplate-arity-types-design.md`
- Decisions: `~/claude-workspace/writing-styles/specs/issue-717-adopt-permuplate-arity-types/decisions.md`
- Diary: `docs/blog/2026-12-23-mdp06-permuplate-comes-home.md`
- Permuplate clone: `/Users/mdproctor/dev/permuplate` (on main, branch stamped)
- Language survey note: `.notes/2026-12-23-arity-varied-language-survey.md`
