# HANDOFF — mvel

## Last Session (2026-12-31 — event matching engine spike)

Built the Phase 1 spike for #809 — event matching engine with structural pattern matching.

### What was built

New module `mvel3-event-matcher` with trie + alpha network architecture:

- **Pattern model** (`mvel3-core/org.mvel3.pattern`) — `StructuralPattern`, `FieldPredicate`, `PredicateType`, `WhereGuard` records
- **PatternParser** — recursive descent parser for `{ field: pred } where guard` syntax
- **ByteTrie** — byte-level trie for exact and prefix string matching, O(value-length)
- **AlphaNetwork** — `NumericRangeNode` for numeric range constraints with AND/OR semantics
- **ExpressionNode** — `InterpretedEvaluator`-backed MVEL predicates for arbitrary expressions
- **WhereClauseNode** — cross-field guard expressions evaluated against nested events
- **MatchingMachine** — routes predicates to trie/alpha/expression, intersects results
- **EventMatcher** — public API: `create()`, `addRule(name, pattern)`, `match(json|map)`
- **EventFlattener** — nested map → dotted-path key flattener

### Design decisions

1. Structural patterns as MVEL language feature — no separate DSL or JSON format
2. `match` keyword distinct from `instanceof`/`switch`/`matches` — structural vs type matching
3. Trie + alpha + expression nodes — three subsystems routed by pattern analyzer
4. `where` clause for cross-field guards — evaluated against nested (not flattened) events
5. Future DRLX `rule` construct shares OOPath/expression substrate with `match()`
6. Bare `/` for DRLX root navigation creates grammar ambiguity with division — open design question

### Benchmark results (head-to-head vs Event Ruler, same JSON input)

| Scenario | MVEL | Event Ruler | Ratio |
|----------|------|-------------|-------|
| Exact match, 100 rules | 1.5M/sec | 1.7M/sec | 0.92x |
| Exact match, 1000 rules | 2.8M/sec | 2.7M/sec | 1.04x |
| Multi-field, 101 rules | 228K/sec | 1.4M/sec | 0.16x |

Exact match at parity. Multi-field 6x slower — AND intersection needs optimisation.

### Issues filed

- #811 — EXACT_OR trie registration structurally brittle
- #812 — Regex pattern injection via string concatenation

### Key files

- `mvel3-event-matcher/pom.xml` — new module, depends on mvel3 (core) + jackson
- `mvel3-core/src/main/java/org/mvel3/pattern/` — pattern model (4 files)
- `mvel3-event-matcher/src/main/java/org/mvel3/eventmatcher/` — matching engine (7 files)
- `mvel3-event-matcher/src/test/java/` — 65 tests including TCK and benchmark
- `docs/specs/event-ruler/` — design spec
- `docs/blog/2026-12-31-mdp01-event-matching-engine.md` — diary entry

### What's next

Phase 2 scope (from spec):
- Suffix, wildcard matching in the trie
- CIDR matching
- OOPath in patterns (recursive descent, collection filtering)
- Multi-field AND performance optimisation (the 6x gap)
- `anything-but` and `exists` semantics
- Rule deletion
- ANTLR grammar integration (`match` as an expression in MVEL source)

### Queue state

Branch: `event-ruler`
Active: #809 — Event matching engine (Phase 1 spike complete, more phases remain)

### Note on dependency

The `mvel3-event-matcher` pom uses `mvel3` as the artifactId for the core dependency (not `mvel3-core` — the directory name and artifactId differ).
