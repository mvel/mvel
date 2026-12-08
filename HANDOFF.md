# HANDOFF — mvel

## Last Session

Designed unit-aware quantities for #577. Extensive brainstorming, adversarial
design review (3 dimensions, 54 issues, $190), then began implementation.

**Design decisions (captured in spec + memory):**
- `#` operator unified for units, format tags, and inline casts
- Three forms: `5s` (bare suffix), `5#s` (hash on numeric), `"5"#s` (hash on string)
- Two-tier imports: `import Type` for `#Type`, `import static` for bare suffix
- d/f/l: lexer keeps standard Java behaviour, rewriter shadows when unit alias imported
- Compound quantities via structural lexer rule `COMPOUND_QUANTITY`, opt-in `CompoundSupport<D>`
- Aliased imports: `import static TemporalUnits.m as min` (Kotlin precedent)
- Compile-time rewrite path for constant folding (`3h6m` → `11160000L`)

**Implemented (Batch 1 — Type Model):**
- `Dimension`, `UnitType<D>`, `@AliasFor` interfaces
- `Quantity<D>` record with BigDecimal SI conversion
- `TemporalUnits` with Duration bridge (`toDuration()`, `fromDuration()`, `toMillis()`)
- 25 unit tests passing, full suite green (2696 tests, 0 failures)

**Design correction mid-session:** Tried overriding lexer d/f/l rules (broke 42 tests).
Reverted. Correct approach: shadowing via imports at the rewriter level.

## Immediate Next Step

Resume from revised plan `docs/plans/2026-12-08-unit-aware-quantities.md`.
Next task: remove hardcoded temporal tokens from lexer (keep d/f/l as Java).
Then: AST nodes, parser rules, rewriter lowering, temporal operator integration.

**Branch has revert commits** that will need squashing before landing.

## Key Findings

- Kotlin/Groovy use `5.seconds` (dot) specifically to avoid `5s` / `5d` lexer conflicts
- F# is the gold standard (Abelian group solver, zero runtime cost) but requires language-level support
- No Java JEPs for user-defined literal suffixes — MVEL3 design is in unclaimed space
- Project Valhalla (JDK 28) makes `Quantity<D>` as `value record` zero-overhead

## References

- Spec: `docs/specs/issue-577-unit-aware-quantities/2026-12-08-unit-aware-quantities-design.md`
- Plan: `docs/plans/2026-12-08-unit-aware-quantities.md`
- Blog: `docs/blog/2026-12-08-mdp02-designing-units-for-mvel3.md`
- Review workspaces: `~/reviews/mvel/unit-aware-quantities-{coherence,structure,robustness}-*`
- Memory: `~/.claude/projects/-Users-mdproctor-dev-mvel/memory/project_unit_design_decisions.md`

## Test Suite

2696 tests, 0 failures, 79 skipped (4 blocked by #577)
