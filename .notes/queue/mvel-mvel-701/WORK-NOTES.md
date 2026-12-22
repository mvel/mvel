# Work Notes — mvel/mvel#701

## Session 2026-12-22: Design Complete, Implementation Pending

### What was accomplished

Design brainstorming produced a **graph pattern algebra** — a type-safe
pattern language for graph traversal that compiles to an NFA and drives
traversal at runtime. This is significantly more powerful than the
original "recursive descent find()" concept:

- **Pattern syntax:** Type steps with regex-like quantifiers (`*`, `+`,
  `?`, `{n,m}`), alternation (`|`), grouping (`()`), predicates (`[]`)
- **NFA compilation:** Thompson's construction from pattern → NFA at
  parse time
- **Selection vs traversal:** `<Type>` marker distinguishes nodes to
  emit from navigation scaffolding. Alternation is fine in traversal
  (doesn't affect return type)
- **`..` as sugar:** `org./..<Employee>` desugars to `org./ * / <Employee>`
- **Finder<T>:** Immutable, lazy consumption wrapper — `.toList()`,
  `.first()`, `.count()`, `.dedup()`, `.limit()`

Design artifacts:
- Spec: `docs/specs/issue-701-oopath-recursive-descent/2026-12-22-oopath-recursive-descent-design.md`
- Decisions (17): `~/claude-workspace/mvel/specs/issue-701-oopath-recursive-descent/decisions.md`
- Plan (5 batches, 8 tasks): `~/claude-workspace/mvel/plans/2026-12-22-oopath-graph-pattern-algebra.md`
- Diary: `docs/blog/2026-12-22-mdp04-regex-for-graphs.md`

Decision review (standard, 3 rounds) completed. Spec review (standard)
completed on the earlier version — findings incorporated. Design evolved
significantly during the session (from `find()` to `..` to full pattern
algebra).

### Design evolution during session

The design went through several stages:
1. `find()` as a method with type witness → collision with existing `find()` methods
2. `..` as an OOPath operator → every segment could be recursive
3. `traverseOver` / `traverse` sub-DSL → "what you traverse over" vs "what you're looking for"
4. Cardinality on type steps → regex over the type graph
5. Alternation + grouping → full graph pattern algebra with NFA

The key insight: the traversal specification IS the pattern language.
No sub-DSL methods needed for traversal control. The pattern handles
everything; Finder handles only consumption.

### What is next

**Implementation — start with Batch 1 (OOPath DataAccessor Integration).**
The plan is at `~/claude-workspace/mvel/plans/2026-12-22-oopath-graph-pattern-algebra.md`.
Tasks are injected into the queue.

Batch 1 is prerequisite: wire existing OOPath to DataAccessor SPI
(replace getProperty with DataAccessor.get, replace populateOoPathScope
with DataAccessor.propertyNames). All existing OOPath tests must continue
passing.

### What the next session must know

1. The spec was revised multiple times — read the LATEST version on disk
2. The design evolved FROM `find()` TO `..` operator TO full pattern
   algebra — the decisions.md captures the journey but the spec is
   authoritative for the current design
3. Issue #701 scale was updated from M to L
4. Filed #707 for generic Node/Edge graph API support (future work)
5. Branch is `issue-679-declaration-time-trait-proxy` (inherited from
   previous work, will be renamed or stacked when implementation begins)
