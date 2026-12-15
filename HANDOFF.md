# HANDOFF — mvel

## Last Session (2026-12-15 — Shadow Companion Follow-ups)

Completed #663 (shadow-companion-followups). Branch: `issue-663-shadow-companion-followups`.

### What Was Built

**#663 — Shadow write syntax + interpreter compound assignment + thread-safe registry**

Four items implemented across 5 feature commits:

1. **Transpiler shadow write** — `processShadowAssign` method in `MVELToJavaRewriter`. Handles simple (`name#cf = 0.7#certainty`) and compound (`name#cf += x`) assignment. Compound path builds explicit binary expression against the actual dimension type to avoid `Object` erasure from `shadow.set()`.

2. **Interpreter shadow write** — `handleShadowAssignment` method in `Mvel3InterpreterVisitor`. Mirrors transpiler detection logic. Also fixed `MVELBuilder.buildInterpretedEvaluator()` to merge `staticImports` into the interpreter's import set — static imports were silently dropped, breaking hashtag factory syntax (`0.7#certainty`) in interpreted mode.

3. **Interpreter compound assignment** — Extended `handleCompoundAssignment` to support `MemberReferenceExpression` (property), `SquareBracketExpression` (indexed), and `HashTagExpression` (shadow) targets. Added `applyCompoundOp` with convention-resolved operator dispatch before `ArithmeticOps` fallback. Previously only bare variables worked.

4. **Thread-safe ShadowRegistry** — `volatile` immutable map (COW, synchronized register) for schemas. `ConcurrentHashMap<IdentityKey, Shadow>` for shadows. `IdentityKey extends WeakReference<Object>` with cached `System.identityHashCode()`. `java.lang.ref.Cleaner` for automatic stale entry removal.

3803 tests pass, 0 failures.

### Key Decisions

- D1: Null disambiguation uses `null` in `Object[][]` (no `BitSet`) — `BitSet` deferred until `double[]` scalar optimization (D6) lands
- D2: Shadow write via LHS rewrite — grammar already parses `HashTagExpr` on assignment LHS
- D3: Interpreter compound assignment fixed broadly (all targets), not just shadow
- D4: Compound assignment semantics are type-determined — shadow is transparent
- D5: Thread-safe registry uses `IdentityKey` + `ConcurrentHashMap` + `Cleaner` (no deps)
- D-B: Shadow writes are dynamically typed — no write-site validation, `ClassCastException` deferred to read site
- Full decisions: `specs/issue-663-shadow-companion-followups/decisions.md` (8 decisions, adversarially reviewed)

### What's Deferred

- **double[] scalar optimization** (Item 4 from spec) — designed but deferred to separate session. Requires transpiler co-design for `getScalar()` calls in comparison contexts.
- **resolveShadowAccess extraction** — the shadow detection logic is duplicated across `tryShadowAccessInterpreted`, `handleShadowAssignment`, and `handleCompoundAssignment`. Extraction into a reusable helper is desirable but deferred. Each copy has distinct error semantics.
- **mvel/mvel#669** — Runtime schema version validation. Filed during wrap, queued.

### Queue State

- #663 marked done on branch, not yet landed
- #657 (multi-valued-epistemic-types) is the next active item — not started

### Design Artifacts

- Spec: `docs/specs/issue-663-shadow-companion-followups/2026-12-15-shadow-companion-followups-design.md`
- Plan: `plans/2026-12-15-shadow-companion-followups.md` (workspace)
- Decisions: `specs/issue-663-shadow-companion-followups/decisions.md` (workspace)
- Decision review: `/Users/mdproctor/reviews/mvel3/issue-663-decision-20261215-164133/`
- Spec review: `/Users/mdproctor/reviews/mvel3/issue-663-spec-20261215-175255/`
- Diary: `docs/blog/2026-12-15-mdp03-shadows-learn-to-write.md`
