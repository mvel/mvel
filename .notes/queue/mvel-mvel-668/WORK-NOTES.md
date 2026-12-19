# Work Notes — #668 Bayesian Inference Algorithms

## Session 2026-12-19

### Completed

- **Batch 2 complete**: Moved imperfect types from mvel3-core to mvel3-imperfect

### What was done

Moved 35 source files and 31 test files (23 unit + 6 TCK + 2 shadow) from mvel3-core to mvel3-imperfect using IntelliJ's ide_move_file refactoring.

**Discovery during move:** FuzzyValue (stays in core) references BlendOperator, CompensatoryAndOperator, and IntuitionisticFuzzy. Plan specified 5 files staying in core; we kept 8 to avoid a circular dependency. All 3 additional files only depend on core types (FuzzyValue, operator annotations).

**8 files remain in mvel3-core:**
- FuzzySetProvider, FuzzyOps, FuzzyValue, MembershipFunction, AbstractMembershipFunction (plan specified)
- BlendOperator, CompensatoryAndOperator, IntuitionisticFuzzy (added — FuzzyValue depends on them)

**POM changes:**
- mvel3-core: added maven-jar-plugin test-jar goal (exports DualModeTest, ExecutionMode)
- mvel3-imperfect: added test-jar dependency on mvel3-core, logback-classic, surefire config

**Tests moved to mvel3-imperfect:**
- 23 unit tests from org.mvel3.imperfect
- 6 TCK tests: ImperfectReasoningTest, BayesOperatorTest, DempsterShaferTest, EpistemicStateTest, FuzzyTest, ShadowCompanionTest
- 2 shadow tests: ShadowSchemaTest, ShadowRegistryTest (import CertaintyFactor/Probability)
- WeightedFuzzyOperatorTest stays in core (only imports BlendOperator/CompensatoryAndOperator/FuzzyValue)

**Result:** 498 tests pass in mvel3-imperfect (0 failures). Pre-existing failures in core unchanged.

### Current state

- Branch: `issue-668-bayesian-inference-algos`
- Batches 1-2 of 6 done. Batch 3 (BJT extraction from CaseHub) is next.
- `mvel3-imperfect` has 35 source files, 498 passing tests
- Pre-existing test failures in core unchanged (AssignmentTest, ControlFlowTest, etc.)

## Session 2026-12-18

### Completed

- Full brainstorm and design spec with 12 decisions (D1–D12)
- Design review (decision review: light, spec review: standard) — all findings addressed in spec
- Implementation plan: 6 batches, 10 tasks
- **Batch 1 complete**: mvel3-imperfect module created, @Imperfect boolean shortcuts removed

### Key design decisions to remember

- **D2**: BJT adopts MVEL3's existing types — Probability for posteriors, MassFunction for DS→Bayesian bridge. No duplication.
- **D7/D10**: SPI interfaces where genuinely pluggable (InferenceEngine, StructureLearnerSpi, ParameterLearnerSpi, CausalReasoner). NOT everything gets an interface.
- **D9**: BJT is infrastructure, not an expression operand. Dual materialization: crisp property + shadow probability.
- **D11**: ServiceLoader for operator registration when module split is complete.
- CaseHub neocortex changes require explicit user approval before proceeding.

### Key files

- Spec: `docs/specs/issue-668-bayesian-inference-algos/2026-12-18-bayesian-inference-algorithms-design.md`
- Decisions: `docs/specs/issue-668-bayesian-inference-algos/decisions.md`
- Plan: `docs/plans/2026-12-18-bayesian-inference-algorithms.md`
- CaseHub BJT source: `~/claude/casehub/neocortex/inference-bayes/src/main/java/`
- CaseHub NB source: `~/claude/casehub/ras/runtime/src/main/java/io/casehub/ras/runtime/NaiveBayesGanglion.java`
