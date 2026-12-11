# Work Notes — #622 Array Type [T] and Unified Creation Literal

## 2026-12-11 — Design session complete

### What was finished

- **Brainstorming** — explored grammar placement, disambiguation, `var[]` semantics, common denominator inference, collection type mapping
- **Design spec** at `docs/specs/issue-622-array-type-unified-literal/2026-12-11-array-type-unified-literal-design.md`
- **Rough edges doc** at `docs/specs/issue-622-array-type-unified-literal/rough-edges.md`
- **Decision review** (light) — 6 decisions captured, all validated
- **Spec review** (standard, 3 rounds) — 19 issues raised, 17 resolved, 2 deferred. Key improvements: rewriting order constraints, `declaredVars` migration plan, per-element dispatch for multi-dim, ternary walking algorithm, `typeType` scope table
- **Implementation plan** at workspace `plans/2026-12-11-array-type-unified-literal.md` — 7 tasks across 4 batches
- **Diary entry** committed
- **Issues filed:** #631 (multi-dim exotic syntaxes — can likely be closed, grammar handles it), #632 (interpreter gaps — deferred)

### Current state

Design complete. Implementation not started. Branch `issue-622-array-type-unified-literal` exists with spec, rough edges doc, and diary entry committed.

### What is next

Execute the implementation plan. 7 tasks:
1. Grammar — add `mvelArrayType` rule and `var[]` alternative
2. Visitor — convert `[T]` to `ArrayType`, `var[]` to `ArrayType(VarType)`
3. Rewriter — `declaredVars` migration, literal-to-array conversion
4. Rewriter — `var[]` common denominator inference
5. Rewriter — collection type mapping, `AssignExpr` support
6. Rewriter — inline cast override
7. End-to-end compile-and-execute tests

### Must-know for next session

- The spec was substantially improved by the review — read the final version, not the first draft
- `declaredVars` migration (Set→Map) touches ~10 call sites across the rewriter — do this first in the rewriter work, it underpins everything else
- The rewriting order constraint is critical: target-type check must happen BEFORE `rewriteNode(initializer)`, otherwise the `ListCreationLiteralExpression` is destroyed
- Multi-dim (`[int[]]`, `[[int]]`, `[int][]`) all work naturally from the grammar — no special visitor/rewriter work needed beyond what single-dim requires
- `var[]` is a configurable feature (feature flag in MVELBuilder) — not implemented in the initial plan, noted as follow-up
