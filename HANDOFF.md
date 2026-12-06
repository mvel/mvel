# HANDOFF — mvel

## Last Session

Designed and started implementing #534: reorganize test suite into TCK-style architecture. Audited all 141 test files (~2,595 tests). Found two real test patterns: source assertion (transpiler) and behaviour assertion (everything else). Established that "compiler" and "interpreter" test labels were misleading — both test expression behaviour. Confirmed `with`, `!.` null-safe, custom operators already implemented; `empty` and `isdef` genuinely missing.

Created infrastructure (`ExecutionMode` enum, `DualModeTest` interface) and migrated all `Mvel3InterpreterTest` methods into 14 TCK category classes. 464 tests passing dual-mode. Original test file deleted.

## Immediate Next Step

Resume from Batch 4 of the plan. Run `work continue` and follow `docs/plans/2026-12-06-test-tck-reorg.md`.

Remaining batches:
- **Batch 4:** Migrate `MVELCompilerTest` + `TypesAndInferenceTest` → TCK/API
- **Batch 5:** Absorb compat/mvel3 adapted tests (~830 tests) → TCK
- **Batch 6:** Handle compat/mvel2 remnants → `tck.compat` for limbo features
- **Batch 7:** Reorganize non-behaviour test packages (internal, parser, lambda)
- **Batch 8:** Final verification + cleanup

## Key Decisions

- TCK categories: Arithmetic, String, Collection, ControlFlow, Operator, PropertyAccess, MethodInvocation, TypeCoercion, Assignment, Lambda, Import, MutationBlock, CastAndConversion + API
- `empty`/`isdef` tests → `tck.compat/` as `@Disabled` (living feature-gap documentation)
- compat/mvel2 and compat/mvel3 adapted are 1:1 pairs (both by Toshiya, same PRs #460-#470) — adapted versions are primary, mvel2 originals serve as reference only
- No tests deleted during reorg — dedup later with 100% overlap confirmation
- 2 pre-existing errors in `ImportTest` (FQCN resolution in COMPILED mode) — not a regression

## References

- `docs/plans/2026-12-06-test-tck-reorg.md` — implementation plan (8 batches, 11 tasks)
- `docs/specs/test-tck-reorg/2026-12-06-test-tck-architecture-design.md` — design spec
- `.plan` — queue (drained from previous work, needs update for #534)
- Branch: `wip/test-tck-reorg`, issue: mvel/mvel#534

## Previous Sessions

### Session 12 (this session)
#534 test TCK reorganization. Full audit of 141 test files. Design spec + implementation plan. Batches 1-3 complete: infrastructure + Mvel3InterpreterTest → 14 TCK categories. 464 dual-mode tests passing.

### Session 11
#533 printer decoupling. Deleted extension visit methods from fork's DPPV (463 lines). Cleaned ConcreteSyntaxModel stubs. Added visitExtensionNode to MVELPrintVisitor.

### Session 10
Batch 3 of #532. Moved generators to mvel3-generators module. Closed #529, #530.

### Session 9
#529/#530/#532 combined. MetaModelRegistry. Three-module restructure.

### Session 8
#531 extension generator pipeline.

### Session 7
#528 move extension visitors.

### Session 6
#527 visitExtensionNode cascade.
